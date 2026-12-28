package com.example.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object KhataReminderScheduler {
    const val CHANNEL_ID = "khata_reminders"
    const val EXTRA_OPEN_CUSTOMER_ID = "open_customer_id"

    private const val EXTRA_CUSTOMER_ID = "extra_customer_id"
    private const val EXTRA_CUSTOMER_NAME = "extra_customer_name"
    private const val EXTRA_CUSTOMER_PHONE = "extra_customer_phone"
    private const val EXTRA_AMOUNT_DUE = "extra_amount_due"
    private const val EXTRA_NOTE = "extra_note"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Khata Payment Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts to call customers for pending Hisab / Udhaar dues"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestCodeFor(customerId: String): Int =
        ((customerId.hashCode() and 0x7FFFFFFF) % 1_000_000) + 1_000

    fun scheduleReminder(
        context: Context,
        customerId: String,
        customerName: String,
        phone: String,
        amountDue: Double,
        note: String,
        triggerAtMillis: Long
    ) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val intent = Intent(appContext, KhataReminderReceiver::class.java).apply {
            putExtra(EXTRA_CUSTOMER_ID, customerId)
            putExtra(EXTRA_CUSTOMER_NAME, customerName)
            putExtra(EXTRA_CUSTOMER_PHONE, phone)
            putExtra(EXTRA_AMOUNT_DUE, amountDue)
            putExtra(EXTRA_NOTE, note)
        }
        val reqCode = requestCodeFor(customerId)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                safeTrigger,
                pendingIntent
            )
        } catch (_: SecurityException) {
            // Fallback to basic inexact alarm if restricted by OEM/policy
            runCatching {
                alarmManager.set(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
            }
        }
    }

    fun cancelReminder(context: Context, customerId: String) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, KhataReminderReceiver::class.java)
        val reqCode = requestCodeFor(customerId)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            reqCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun dialCustomer(context: Context, phone: String) {
        val cleaned = phone.trim().filter { it.isDigit() || it == '+' }
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No phone number saved for this customer", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open phone dialer", Toast.LENGTH_SHORT).show()
        }
    }

    internal fun showReminderNotification(
        context: Context,
        customerId: String,
        customerName: String,
        phone: String,
        amountDue: Double,
        note: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CUSTOMER_ID, customerId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            requestCodeFor(customerId),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dueText = if (amountDue > 0.01) {
            "Due: ${BarcodeAndReceiptUtils.formatRupees(amountDue)}"
        } else {
            "Follow-up reminder"
        }
        val bodyText = buildString {
            append(dueText)
            if (note.isNotBlank()) append(" • $note")
            if (phone.isNotBlank()) append(" • $phone")
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("Call $customerName — Khata Reminder")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        val cleanedPhone = phone.trim().filter { it.isDigit() || it == '+' }
        if (cleanedPhone.isNotBlank()) {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanedPhone"))
            val dialPendingIntent = PendingIntent.getActivity(
                context,
                requestCodeFor(customerId) + 2_000_000,
                dialIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_stat_reminder,
                "Call Now",
                dialPendingIntent
            )
        }

        try {
            NotificationManagerCompat.from(context).notify(requestCodeFor(customerId), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun readCustomerId(intent: Intent?): String? =
        intent?.getStringExtra(EXTRA_CUSTOMER_ID)?.takeIf { it.isNotBlank() }

    fun readCustomerName(intent: Intent?): String =
        intent?.getStringExtra(EXTRA_CUSTOMER_NAME).orEmpty().ifBlank { "Customer" }

    fun readCustomerPhone(intent: Intent?): String =
        intent?.getStringExtra(EXTRA_CUSTOMER_PHONE).orEmpty()

    fun readAmountDue(intent: Intent?): Double =
        intent?.getDoubleExtra(EXTRA_AMOUNT_DUE, 0.0) ?: 0.0

    fun readNote(intent: Intent?): String =
        intent?.getStringExtra(EXTRA_NOTE).orEmpty()
}

class KhataReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val customerId = KhataReminderScheduler.readCustomerId(intent) ?: return
        KhataReminderScheduler.showReminderNotification(
            context = context,
            customerId = customerId,
            customerName = KhataReminderScheduler.readCustomerName(intent),
            phone = KhataReminderScheduler.readCustomerPhone(intent),
            amountDue = KhataReminderScheduler.readAmountDue(intent),
            note = KhataReminderScheduler.readNote(intent)
        )
    }
}

class KhataBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        Thread {
            try {
                val dao = com.example.data.local.KiranaDatabase.getInstance(appContext).hisabDao()
                kotlinx.coroutines.runBlocking {
                    val now = System.currentTimeMillis()
                    val customers = dao.getAllCustomersWithFutureReminders(now)
                    customers.forEach { c ->
                        val rem = c.nextReminderMillis ?: return@forEach
                        val txs = dao.getTransactionsForCustomer(c.userId, c.id)
                        val debt = txs.filter { it.type == "DEBT" || it.type == "HISTORICAL_DEBT" }.sumOf { it.amount }
                        val paid = txs.filter { it.type == "PAYMENT" }.sumOf { it.amount }
                        val due = (debt - paid).coerceAtLeast(0.0)
                        KhataReminderScheduler.scheduleReminder(
                            context = appContext,
                            customerId = c.id,
                            customerName = c.name,
                            phone = c.phone,
                            amountDue = due,
                            note = c.reminderNote,
                            triggerAtMillis = rem
                        )
                    }
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}
