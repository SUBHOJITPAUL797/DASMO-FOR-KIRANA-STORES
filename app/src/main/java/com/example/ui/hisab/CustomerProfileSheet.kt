package com.example.ui.hisab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerLedgerSummary
import com.example.data.model.KhataTransaction
import com.example.data.model.ShopProfile
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.UberCharcoal
import com.example.ui.theme.UberSlate
import com.example.ui.theme.ZomatoCrimson
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.HisabAnalyticsEngine
import com.example.util.KhataReminderScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerProfileSheet(
    summary: CustomerLedgerSummary,
    shopProfile: ShopProfile,
    onEditCustomer: () -> Unit,
    onDeleteCustomer: () -> Unit,
    onAddDebt: (isHistorical: Boolean) -> Unit,
    onCollectPayment: () -> Unit,
    onSetReminder: () -> Unit,
    onDeleteTransaction: (KhataTransaction) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val customer = summary.customer
    var confirmDeleteCustomer by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<KhataTransaction?>(null) }

    if (confirmDeleteCustomer) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCustomer = false },
            title = { Text("Delete Customer Profile?") },
            text = { Text("This will permanently remove ${customer.name} and all ${summary.transactions.size} lifetime debt/payment records.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteCustomer = false
                        onDeleteCustomer()
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteCustomer = false }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTx = null },
            title = { Text("Delete Ledger Entry?") },
            text = { Text("Remove ${tx.type.label} of ${BarcodeAndReceiptUtils.formatRupees(tx.amount)} (${tx.reason})?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTx = null
                        onDeleteTransaction(tx)
                    }
                ) { Text("Remove", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTx = null }) { Text("Cancel") }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(
                                if (summary.hasPendingBalance) MaterialTheme.colorScheme.errorContainer
                                else EmeraldContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = summary.initials,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (summary.hasPendingBalance) MaterialTheme.colorScheme.error else OnEmeraldContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (customer.phone.isNotBlank()) append(customer.phone) else append("No phone saved")
                            if (customer.address.isNotBlank()) append(" • ${customer.address}")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onEditCustomer) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Customer")
                    }
                    IconButton(onClick = { confirmDeleteCustomer = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Customer", tint = MaterialTheme.colorScheme.error)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Profile")
                    }
                }
            }

            // Lifetime Balance Hero Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(UberCharcoal, UberSlate)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val isAdvance = summary.currentBalance < -0.01
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isAdvance) "ADVANCE CREDIT" else "LIFETIME BALANCE DUE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (summary.hasPendingBalance) Color(0xFFFCA5A5) else Color(0xFF4ADE80)
                            )
                            Text(
                                text = "${summary.transactions.size} record(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                        Text(
                            text = if (isAdvance) {
                                BarcodeAndReceiptUtils.formatRupees(kotlin.math.abs(summary.currentBalance))
                            } else {
                                BarcodeAndReceiptUtils.formatRupees(summary.currentBalance.coerceAtLeast(0.0))
                            },
                            style = MaterialTheme.typography.displaySmall,
                            color = if (isAdvance) Color(0xFF4ADE80) else Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Total Debt Given", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f))
                                    Text(
                                        BarcodeAndReceiptUtils.formatRupees(summary.totalDebtGiven),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFFFCA5A5),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Total Recovered", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f))
                                    Text(
                                        BarcodeAndReceiptUtils.formatRupees(summary.totalRecovered),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF4ADE80),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Direct Call, WhatsApp & Reminder strip
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { KhataReminderScheduler.dialCustomer(context, customer.phone) },
                        enabled = customer.phone.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Call", maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val msg = buildString {
                                append("Namaste ${customer.name} ji,\n")
                                append("Reminder from *${shopProfile.shopName.ifBlank { "My Shop" }}*:\n")
                                if (summary.currentBalance < -0.01) {
                                    append("Advance credit with us: *${BarcodeAndReceiptUtils.formatRupees(kotlin.math.abs(summary.currentBalance))}*\n")
                                } else {
                                    append("Pending Hisab balance: *${BarcodeAndReceiptUtils.formatRupees(summary.currentBalance.coerceAtLeast(0.0))}*\n")
                                }
                                if (shopProfile.upiId.isNotBlank()) append("UPI: ${shopProfile.upiId}\n")
                                if (shopProfile.phone.isNotBlank()) append("Call: ${shopProfile.phone}\n")
                                append("Thank you!")
                            }
                            BarcodeAndReceiptUtils.sharePlainTextToWhatsApp(context, msg, "Send Reminder")
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("WhatsApp", maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onSetReminder,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remind", maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Active reminder banner if set
            customer.nextReminderMillis?.let { remMillis ->
                item {
                    val containerColor = when {
                        summary.isReminderOverdue -> CrimsonContainer
                        summary.isReminderToday -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val accentColor = when {
                        summary.isReminderOverdue -> ZomatoCrimson
                        summary.isReminderToday -> MaterialTheme.colorScheme.primary
                        else -> EmeraldGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = containerColor,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, tint = accentColor)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        summary.isReminderOverdue -> "OVERDUE CALL REMINDER"
                                        summary.isReminderToday -> "CALL REMINDER TODAY"
                                        else -> "SCHEDULED CALL REMINDER"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = HisabAnalyticsEngine.formatDayMonthTime(remMillis),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (customer.reminderNote.isNotBlank()) {
                                    Text(customer.reminderNote, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            TextButton(onClick = onSetReminder) {
                                Text("Edit", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Customer profile notes
            if (customer.notes.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("PROFILE NOTES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text(customer.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Primary action buttons: Add Debt / Old Record / Collect Payment
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onAddDebt(false) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Give Debt", maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onCollectPayment,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recover", maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { onAddDebt(true) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Previous / Old Business Debt Record")
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Lifetime Ledger History (${summary.transactions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (summary.transactions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No transactions yet. Add a debt, old business record, or payment recovery above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(summary.transactions, key = { it.id }) { tx ->
                    val isDebt = tx.type.isDebt
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isDebt) CrimsonContainer else EmeraldContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isDebt) "−" else "+",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (isDebt) ZomatoCrimson else EmeraldGreen,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tx.reason.ifBlank { tx.type.label },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildString {
                                    append(HisabAnalyticsEngine.formatShortDate(tx.occurredAtMillis))
                                    append(" • ")
                                    append(tx.serviceCategory)
                                    tx.account?.let { append(" • ${it.shortLabel}") }
                                    if (tx.type == com.example.data.model.KhataEntryType.HISTORICAL_DEBT) {
                                        append(" • Old Record")
                                    }
                                }
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (tx.notes.isNotBlank()) {
                                    Text(
                                        text = tx.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = (if (isDebt) "−" else "+") + BarcodeAndReceiptUtils.formatRupees(tx.amount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isDebt) ZomatoCrimson else EmeraldGreen
                                )
                                IconButton(
                                    onClick = { pendingDeleteTx = tx }
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete entry",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
