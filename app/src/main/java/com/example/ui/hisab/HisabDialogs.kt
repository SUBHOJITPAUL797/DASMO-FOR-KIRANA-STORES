package com.example.ui.hisab

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.KHATA_SERVICE_CATEGORIES
import com.example.data.model.KhataCustomer
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.SaffronOrange
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.HisabAnalyticsEngine
import com.example.util.KhataReminderScheduler
import java.util.Calendar

private fun pickDate(
    context: android.content.Context,
    initialMillis: Long,
    onPicked: (Long) -> Unit
) {
    val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.MONTH, month)
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
            onPicked(cal.timeInMillis)
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

private fun pickDateTime(
    context: android.content.Context,
    initialMillis: Long,
    onPicked: (Long) -> Unit
) {
    val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.MONTH, month)
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
            TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    cal.set(Calendar.MINUTE, minute)
                    cal.set(Calendar.SECOND, 0)
                    onPicked(cal.timeInMillis)
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                false
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

private fun presetReminderMillis(daysAhead: Int, hourOfDay: Int = 10, hoursOffset: Int = 0): Long {
    val cal = Calendar.getInstance()
    if (hoursOffset > 0) {
        cal.add(Calendar.HOUR_OF_DAY, hoursOffset)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
    } else {
        cal.add(Calendar.DAY_OF_YEAR, daysAhead)
        cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
    }
    return cal.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerEditorSheet(
    existingCustomer: KhataCustomer? = null,
    onSave: (
        name: String,
        phone: String,
        address: String,
        notes: String,
        openingOldDebt: Double,
        openingDebtReason: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(existingCustomer) { mutableStateOf(existingCustomer?.name.orEmpty()) }
    var phone by remember(existingCustomer) { mutableStateOf(existingCustomer?.phone.orEmpty()) }
    var address by remember(existingCustomer) { mutableStateOf(existingCustomer?.address.orEmpty()) }
    var notes by remember(existingCustomer) { mutableStateOf(existingCustomer?.notes.orEmpty()) }
    var openingDebtText by remember { mutableStateOf("") }
    var openingReason by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Column {
                        Text(
                            text = if (existingCustomer == null) "New Customer Profile" else "Edit Customer Profile",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Track lifetime debts, reasons, payments & call reminders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = false
                },
                label = { Text("Customer Name *") },
                isError = nameError,
                supportingText = if (nameError) { { Text("Please enter customer name") } } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hisab_customer_name_input")
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Phone Number (for 1-tap Call)") },
                placeholder = { Text("e.g. 9876543210") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hisab_customer_phone_input")
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address / Area (Optional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Business Note / Details (Optional)") },
                placeholder = { Text("e.g. Regular monthly buyer, electrical work client") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )

            if (existingCustomer == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Previous Pending Balance (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = openingDebtText,
                            onValueChange = {
                                if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) openingDebtText = it
                            },
                            label = { Text("Old Debt Amount (₹)") },
                            prefix = { Text("₹ ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = openingReason,
                            onValueChange = { openingReason = it },
                            label = { Text("Reason / Previous Business Record") },
                            placeholder = { Text("e.g. Old 2025 balance for rice bags / repair") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (name.trim().isBlank()) {
                        nameError = true
                        return@Button
                    }
                    val oldDebt = openingDebtText.toDoubleOrNull() ?: 0.0
                    onSave(name, phone, address, notes, oldDebt, openingReason)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_customer_profile_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (existingCustomer == null) "Create Customer Profile" else "Save Changes",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddDebtOrRecordSheet(
    customer: KhataCustomer,
    initialIsHistorical: Boolean = false,
    onSave: (
        amount: Double,
        isHistoricalRecord: Boolean,
        reason: String,
        serviceCategory: String,
        notes: String,
        occurredAtMillis: Long,
        deductFromAccount: LedgerAccount?,
        reminderMillis: Long?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var amountText by remember { mutableStateOf("") }
    var isHistorical by remember(initialIsHistorical) { mutableStateOf(initialIsHistorical) }
    var reason by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(if (initialIsHistorical) "Old Balance" else KHATA_SERVICE_CATEGORIES.first()) }
    var notes by remember { mutableStateOf("") }
    var occurredAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var deductFromCash by remember { mutableStateOf(false) }
    var deductAccount by remember { mutableStateOf(LedgerAccount.DRAWER) }
    var reminderMillis by remember { mutableStateOf<Long?>(null) }
    var amountError by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    fun applyReminder(millis: Long?) {
        reminderMillis = millis
        if (millis != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !KhataReminderScheduler.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHistorical) "Add Old / Past Debt Record" else "Give Debt / Credit",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Customer: ${customer.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isHistorical,
                    onClick = { isHistorical = false },
                    label = { Text("New Debt") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = isHistorical,
                    onClick = {
                        isHistorical = true
                        if (selectedCategory == "Grocery / Goods") selectedCategory = "Old Balance"
                    },
                    label = { Text("Old / Past Record") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        amountText = it
                        amountError = false
                    }
                },
                label = { Text("Debt Amount (₹) *") },
                prefix = { Text("₹ ") },
                isError = amountError,
                supportingText = if (amountError) { { Text("Enter amount greater than ₹0") } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hisab_debt_amount_input")
            )

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Reason / Service / Item Details *") },
                placeholder = { Text("e.g. Motor repair, 10kg rice, personal loan") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Service / Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KHATA_SERVICE_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { pickDate(context, occurredAtMillis) { occurredAtMillis = it } },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Date: ${HisabAnalyticsEngine.formatShortDate(occurredAtMillis)}")
            }

            // Optional cash loan deduction
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cash paid out from Drawer / Bank?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Turn ON if giving cash loan so your Drawer/Bank balance reduces",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = deductFromCash, onCheckedChange = { deductFromCash = it })
                    }
                    AnimatedVisibility(visible = deductFromCash) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            FilterChip(
                                selected = deductAccount == LedgerAccount.DRAWER,
                                onClick = { deductAccount = LedgerAccount.DRAWER },
                                label = { Text("From Drawer") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = deductAccount == LedgerAccount.BANK,
                                onClick = { deductAccount = LedgerAccount.BANK },
                                label = { Text("From Bank") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Optional call reminder
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = reminderMillis?.let { "Call Reminder: ${HisabAnalyticsEngine.formatDayMonthTime(it)}" }
                                ?: "Set Call Reminder (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { applyReminder(presetReminderMillis(1, 10)) },
                            label = { Text("Tomorrow") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = false,
                            onClick = { applyReminder(presetReminderMillis(3, 10)) },
                            label = { Text("3 Days") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = false,
                            onClick = { applyReminder(presetReminderMillis(7, 10)) },
                            label = { Text("1 Week") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                pickDateTime(context, reminderMillis ?: presetReminderMillis(1, 10)) {
                                    applyReminder(it)
                                }
                            },
                            label = { Text("Pick Date & Time") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        if (reminderMillis != null) {
                            FilterChip(
                                selected = false,
                                onClick = { applyReminder(null) },
                                label = { Text("Clear") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Extra Notes (Optional)") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: 0.0
                    if (!amount.isFinite() || amount <= 0.0) {
                        amountError = true
                        return@Button
                    }
                    onSave(
                        amount,
                        isHistorical,
                        reason,
                        selectedCategory,
                        notes,
                        occurredAtMillis,
                        if (deductFromCash) deductAccount else null,
                        reminderMillis
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_debt_record_button")
            ) {
                Text(
                    text = if (isHistorical) "Save Old Debt Record" else "Save Debt Entry",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectPaymentSheet(
    customer: KhataCustomer,
    currentBalance: Double,
    onCollect: (
        amount: Double,
        account: LedgerAccount,
        notes: String,
        occurredAtMillis: Long,
        clearReminderIfSettled: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var amountText by remember(currentBalance) {
        mutableStateOf(
            if (currentBalance > 0.01) {
                if (currentBalance % 1.0 == 0.0) currentBalance.toLong().toString() else String.format(java.util.Locale.US, "%.2f", currentBalance)
            } else ""
        )
    }
    var account by remember { mutableStateOf(LedgerAccount.DRAWER) }
    var notes by remember { mutableStateOf("") }
    var occurredAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var clearReminder by remember { mutableStateOf(true) }
    var amountError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recover / Collect Payment", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${customer.name} • Pending ${BarcodeAndReceiptUtils.formatRupees(currentBalance.coerceAtLeast(0.0))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        amountText = it
                        amountError = false
                    }
                },
                label = { Text("Amount Recovered (₹) *") },
                prefix = { Text("₹ ") },
                isError = amountError,
                supportingText = if (amountError) { { Text("Enter amount greater than ₹0") } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hisab_collect_amount_input")
            )

            if (currentBalance > 0.01) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            amountText = if (currentBalance % 1.0 == 0.0) currentBalance.toLong().toString()
                            else String.format(java.util.Locale.US, "%.2f", currentBalance)
                        },
                        label = { Text("Full ${BarcodeAndReceiptUtils.formatRupees(currentBalance)}") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    if (currentBalance >= 100.0) {
                        val half = kotlin.math.round(currentBalance / 2.0)
                        FilterChip(
                            selected = false,
                            onClick = { amountText = half.toLong().toString() },
                            label = { Text("Half ${BarcodeAndReceiptUtils.formatRupees(half)}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Text("Deposit Received Money Into:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = account == LedgerAccount.DRAWER,
                    onClick = { account = LedgerAccount.DRAWER },
                    leadingIcon = { Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Cash Drawer") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = account == LedgerAccount.BANK,
                    onClick = { account = LedgerAccount.BANK },
                    leadingIcon = { Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Bank / UPI") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
            }

            OutlinedButton(
                onClick = { pickDate(context, occurredAtMillis) { occurredAtMillis = it } },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Date: ${HisabAnalyticsEngine.formatShortDate(occurredAtMillis)}")
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Note (Optional)") },
                placeholder = { Text("e.g. Paid via PhonePe / cash at shop") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Clear call reminder if fully settled",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = clearReminder, onCheckedChange = { clearReminder = it })
            }

            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (!amt.isFinite() || amt <= 0.0) {
                        amountError = true
                        return@Button
                    }
                    onCollect(amt, account, notes, occurredAtMillis, clearReminder)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_collect_payment_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Record Recovery", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetReminderSheet(
    customer: KhataCustomer,
    currentBalance: Double,
    onSaveReminder: (reminderMillis: Long?, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var reminderMillis by remember(customer) {
        mutableStateOf(customer.nextReminderMillis ?: presetReminderMillis(1, 10))
    }
    var note by remember(customer) { mutableStateOf(customer.reminderNote) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Set Call Reminder", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${customer.name}${if (customer.phone.isNotBlank()) " • ${customer.phone}" else ""} • Due ${BarcodeAndReceiptUtils.formatRupees(currentBalance.coerceAtLeast(0.0))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Scheduled Alert", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            text = reminderMillis?.let { HisabAnalyticsEngine.formatDayMonthTime(it) } ?: "No reminder set",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Text("Quick Presets", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { reminderMillis = presetReminderMillis(0, hoursOffset = 2) },
                    label = { Text("In 2 Hours") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = { reminderMillis = presetReminderMillis(1, 10) },
                    label = { Text("Tomorrow 10 AM") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = { reminderMillis = presetReminderMillis(3, 10) },
                    label = { Text("3 Days") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = { reminderMillis = presetReminderMillis(7, 10) },
                    label = { Text("1 Week") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = { reminderMillis = presetReminderMillis(30, 10) },
                    label = { Text("1 Month") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            OutlinedButton(
                onClick = {
                    pickDateTime(context, reminderMillis ?: presetReminderMillis(1, 10)) { picked ->
                        reminderMillis = picked
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose Custom Date & Time")
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Call Reminder Note") },
                placeholder = { Text("e.g. Ask for ₹2,000 pending balance") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (customer.nextReminderMillis != null) {
                    OutlinedButton(
                        onClick = { onSaveReminder(null, "") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !KhataReminderScheduler.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onSaveReminder(reminderMillis, note)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.4f).heightIn(min = 50.dp)
                ) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Reminder", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyEntrySheet(
    initialFlowType: MoneyFlowType = MoneyFlowType.SALE_EARNING,
    onSave: (
        flowType: MoneyFlowType,
        account: LedgerAccount,
        targetAccount: LedgerAccount?,
        amount: Double,
        cashTendered: Double,
        changeReturned: Double,
        title: String,
        notes: String,
        occurredAtMillis: Long
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var flowType by remember(initialFlowType) { mutableStateOf(initialFlowType) }
    var account by remember(initialFlowType) {
        mutableStateOf(
            when (initialFlowType) {
                MoneyFlowType.BANK_DEPOSIT, MoneyFlowType.BANK_WITHDRAWAL -> LedgerAccount.BANK
                else -> LedgerAccount.DRAWER
            }
        )
    }
    var amountText by remember { mutableStateOf("") }
    var noteReceivedText by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var occurredAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var amountError by remember { mutableStateOf(false) }

    val quickFlowOptions = remember {
        listOf(
            MoneyFlowType.SALE_EARNING,
            MoneyFlowType.DRAWER_DEPOSIT,
            MoneyFlowType.DRAWER_WITHDRAWAL,
            MoneyFlowType.EXPENSE,
            MoneyFlowType.BANK_DEPOSIT,
            MoneyFlowType.BANK_WITHDRAWAL,
            MoneyFlowType.TRANSFER,
            MoneyFlowType.NOTE_EXCHANGE,
            MoneyFlowType.OPENING_BALANCE
        )
    }

    val amountVal = amountText.toDoubleOrNull() ?: 0.0
    val noteVal = noteReceivedText.toDoubleOrNull() ?: 0.0
    val computedChange = if (flowType == MoneyFlowType.SALE_EARNING && noteVal > amountVal && amountVal > 0.0) {
        noteVal - amountVal
    } else if (flowType == MoneyFlowType.NOTE_EXCHANGE) {
        noteVal
    } else 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cash Drawer & Bank Entry", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Record sales with change, cash brought in, bank & expenses",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickFlowOptions.forEach { option ->
                    FilterChip(
                        selected = flowType == option,
                        onClick = {
                            flowType = option
                            account = when (option) {
                                MoneyFlowType.BANK_DEPOSIT, MoneyFlowType.BANK_WITHDRAWAL -> LedgerAccount.BANK
                                MoneyFlowType.NOTE_EXCHANGE, MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.DRAWER_WITHDRAWAL -> LedgerAccount.DRAWER
                                else -> account
                            }
                        },
                        leadingIcon = {
                            val icon = when (option) {
                                MoneyFlowType.SALE_EARNING -> Icons.Rounded.PointOfSale
                                MoneyFlowType.TRANSFER -> Icons.Rounded.SwapHoriz
                                MoneyFlowType.NOTE_EXCHANGE -> Icons.Rounded.CurrencyExchange
                                MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.BANK_DEPOSIT -> Icons.Rounded.Add
                                MoneyFlowType.DRAWER_WITHDRAWAL, MoneyFlowType.BANK_WITHDRAWAL, MoneyFlowType.EXPENSE -> Icons.Rounded.Remove
                                else -> Icons.Rounded.AccountBalance
                            }
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(option.shortLabel, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (flowType != MoneyFlowType.NOTE_EXCHANGE) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountText = it
                            amountError = false
                        }
                    },
                    label = {
                        Text(
                            when (flowType) {
                                MoneyFlowType.SALE_EARNING -> "Earning / Sale Amount (₹) *"
                                MoneyFlowType.EXPENSE -> "Expense Amount (₹) *"
                                MoneyFlowType.TRANSFER -> "Transfer Amount (₹) *"
                                else -> "Amount (₹) *"
                            }
                        )
                    },
                    prefix = { Text("₹ ") },
                    isError = amountError,
                    supportingText = if (amountError) { { Text("Enter amount greater than ₹0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hisab_money_amount_input")
                )
            }

            // Smart Change / Note Calculator for direct cash earnings & note exchanges!
            AnimatedVisibility(
                visible = (flowType == MoneyFlowType.SALE_EARNING && account == LedgerAccount.DRAWER) ||
                    flowType == MoneyFlowType.NOTE_EXCHANGE
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (flowType == MoneyFlowType.NOTE_EXCHANGE) {
                                "Note Exchange (No Earning)"
                            } else {
                                "Note Taken & Change Returned (Optional)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = OnEmeraldContainer
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(100, 200, 500, 1000, 2000).forEach { note ->
                                FilterChip(
                                    selected = noteReceivedText == note.toString(),
                                    onClick = { noteReceivedText = note.toString() },
                                    label = { Text("₹$note") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = noteReceivedText,
                            onValueChange = {
                                if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) noteReceivedText = it
                            },
                            label = {
                                Text(
                                    if (flowType == MoneyFlowType.NOTE_EXCHANGE) "Note Amount Changed (₹)"
                                    else "Customer Gave Note (₹) — e.g. 500"
                                )
                            },
                            prefix = { Text("₹ ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (flowType == MoneyFlowType.SALE_EARNING && amountVal > 0.0 && noteVal > amountVal) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldGreen
                            ) {
                                Text(
                                    text = "Return ${BarcodeAndReceiptUtils.formatRupees(computedChange)} change • Drawer +${BarcodeAndReceiptUtils.formatRupees(amountVal)} • Earning ${BarcodeAndReceiptUtils.formatRupees(amountVal)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        } else if (flowType == MoneyFlowType.SALE_EARNING && amountVal > 0.0 && noteVal > 0.0 && noteVal < amountVal) {
                            Text(
                                text = "Note entered is less than earning amount — change calculation skipped.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (flowType == MoneyFlowType.NOTE_EXCHANGE && noteVal > 0.0) {
                            Text(
                                text = "Records ₹${noteVal.toInt()} note changed into small cash (₹0 earning, net drawer ₹0).",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnEmeraldContainer
                            )
                        }
                    }
                }
            }

            if (flowType == MoneyFlowType.TRANSFER) {
                Text("Transfer Direction", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = account == LedgerAccount.DRAWER,
                        onClick = { account = LedgerAccount.DRAWER },
                        label = { Text("Drawer → Bank") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = account == LedgerAccount.BANK,
                        onClick = { account = LedgerAccount.BANK },
                        label = { Text("Bank → Drawer") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                }
            } else if (flowType in listOf(
                    MoneyFlowType.SALE_EARNING,
                    MoneyFlowType.EXPENSE,
                    MoneyFlowType.OPENING_BALANCE
                )
            ) {
                Text("Account", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = account == LedgerAccount.DRAWER,
                        onClick = { account = LedgerAccount.DRAWER },
                        leadingIcon = { Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Cash Drawer") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = account == LedgerAccount.BANK,
                        onClick = {
                            account = LedgerAccount.BANK
                            if (flowType == MoneyFlowType.SALE_EARNING) {
                                noteReceivedText = ""
                            }
                        },
                        leadingIcon = { Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Bank / UPI") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Label / Reason (Optional)") },
                placeholder = {
                    Text(
                        when (flowType) {
                            MoneyFlowType.SALE_EARNING -> "e.g. Service work / direct counter sale"
                            MoneyFlowType.DRAWER_DEPOSIT -> "e.g. Morning cash brought from home"
                            MoneyFlowType.EXPENSE -> "e.g. Shop tea, electricity bill, transport"
                            else -> "Short description"
                        }
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedButton(
                onClick = { pickDateTime(context, occurredAtMillis) { occurredAtMillis = it } },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("When: ${HisabAnalyticsEngine.formatShortDateTime(occurredAtMillis)}")
            }

            Button(
                onClick = {
                    if (flowType == MoneyFlowType.NOTE_EXCHANGE) {
                        if (noteVal <= 0.0) {
                            amountError = true
                            return@Button
                        }
                        onSave(
                            flowType,
                            LedgerAccount.DRAWER,
                            null,
                            0.0,
                            noteVal,
                            noteVal,
                            title,
                            notes,
                            occurredAtMillis
                        )
                    } else {
                        if (!amountVal.isFinite() || amountVal <= 0.0) {
                            amountError = true
                            return@Button
                        }
                        val target = if (flowType == MoneyFlowType.TRANSFER) {
                            if (account == LedgerAccount.DRAWER) LedgerAccount.BANK else LedgerAccount.DRAWER
                        } else null
                        val tendered = if (flowType == MoneyFlowType.SALE_EARNING &&
                            account == LedgerAccount.DRAWER &&
                            noteVal >= amountVal
                        ) noteVal else 0.0
                        val change = if (tendered > amountVal) tendered - amountVal else 0.0
                        onSave(flowType, account, target, amountVal, tendered, change, title, notes, occurredAtMillis)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = when (flowType) {
                        MoneyFlowType.EXPENSE, MoneyFlowType.DRAWER_WITHDRAWAL, MoneyFlowType.BANK_WITHDRAWAL -> MaterialTheme.colorScheme.error
                        MoneyFlowType.SALE_EARNING, MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.BANK_DEPOSIT -> EmeraldGreen
                        else -> SaffronOrange
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_money_entry_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save ${flowType.shortLabel}", fontWeight = FontWeight.Bold)
            }
        }
    }
}
