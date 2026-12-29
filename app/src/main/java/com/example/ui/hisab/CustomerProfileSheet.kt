package com.example.ui.hisab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomerLedgerSummary
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataTransaction
import com.example.data.model.ShopProfile
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.UberCharcoal
import com.example.ui.theme.ZomatoCrimson
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.HisabAnalyticsEngine
import com.example.util.KhataReminderScheduler
import kotlin.math.abs

private val ProfileHeroDeep = Color(0xFF151922)
private val ProfileHeroSlate = Color(0xFF242B3A)
private val ProfileMint = Color(0xFF6EE7B7)
private val ProfileRose = Color(0xFFFCA5A5)
private val ProfileBlue = Color(0xFF2563EB)
private val ProfileBlueBg = Color(0xFFEFF6FF)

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
    val isAdvance = summary.currentBalance < -0.01
    var confirmDeleteCustomer by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<KhataTransaction?>(null) }

    if (confirmDeleteCustomer) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCustomer = false },
            title = { Text("Delete Customer Profile?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This will permanently remove ${customer.name} and all ${summary.transactions.size} lifetime debt/payment records.")
            },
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
            title = { Text("Delete Ledger Entry?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove ${tx.type.label} of ${BarcodeAndReceiptUtils.formatRupees(tx.amount)} (${tx.reason})?")
            },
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Refined Profile Header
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
                            .background(if (summary.hasPendingBalance) CrimsonContainer else EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = summary.initials,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.hasPendingBalance) ZomatoCrimson else EmeraldGreenDeep
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            append(if (customer.phone.isNotBlank()) customer.phone else "No phone saved")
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
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Customer", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { confirmDeleteCustomer = true }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete Customer",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Profile", modifier = Modifier.size(22.dp))
                    }
                }
            }

            // Layered Lifetime Balance Hero Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(ProfileHeroDeep, UberCharcoal, ProfileHeroSlate)))
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = (if (summary.hasPendingBalance) ZomatoCrimson else EmeraldGreen).copy(alpha = 0.14f),
                            radius = size.minDimension * 0.65f,
                            center = Offset(size.width * 0.92f, size.height * 0.15f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.04f),
                            radius = size.minDimension * 0.5f,
                            center = Offset(size.width * 0.08f, size.height * 0.95f)
                        )
                    }
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = (if (summary.hasPendingBalance) ZomatoCrimson else EmeraldGreen).copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = when {
                                        summary.hasPendingBalance -> "BALANCE DUE"
                                        isAdvance -> "ADVANCE CREDIT"
                                        else -> "ALL SETTLED"
                                    },
                                    fontSize = 11.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    color = if (summary.hasPendingBalance) ProfileRose else ProfileMint,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "${summary.transactions.size} lifetime record${if (summary.transactions.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = PlusJakartaFontFamily,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }

                        Text(
                            text = if (isAdvance) {
                                BarcodeAndReceiptUtils.formatRupees(abs(summary.currentBalance))
                            } else {
                                BarcodeAndReceiptUtils.formatRupees(summary.currentBalance.coerceAtLeast(0.0))
                            },
                            style = MaterialTheme.typography.displaySmall,
                            color = if (isAdvance) ProfileMint else Color.White,
                            fontWeight = FontWeight.Bold
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.09f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = "Total Debt Given",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.66f)
                                    )
                                    Text(
                                        text = BarcodeAndReceiptUtils.formatRupees(summary.totalDebtGiven),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ProfileRose,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                VerticalDivider(
                                    modifier = Modifier.fillMaxHeight(),
                                    color = Color.White.copy(alpha = 0.14f)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = "Total Recovered",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.66f)
                                    )
                                    Text(
                                        text = BarcodeAndReceiptUtils.formatRupees(summary.totalRecovered),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ProfileMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sleek 3-Tile Communication Action Dock (Call / WhatsApp / Remind)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileActionTile(
                        icon = Icons.Rounded.Call,
                        label = "Call",
                        tint = ProfileBlue,
                        bg = ProfileBlueBg,
                        enabled = customer.phone.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = { KhataReminderScheduler.dialCustomer(context, customer.phone) }
                    )
                    ProfileActionTile(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        label = "WhatsApp",
                        tint = EmeraldGreenDeep,
                        bg = EmeraldContainer,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val msg = buildString {
                                append("Namaste ${customer.name} ji,\n")
                                append("Reminder from *${shopProfile.shopName.ifBlank { "My Shop" }}*:\n")
                                if (summary.currentBalance < -0.01) {
                                    append("Advance credit with us: *${BarcodeAndReceiptUtils.formatRupees(abs(summary.currentBalance))}*\n")
                                } else {
                                    append("Pending Hisab balance: *${BarcodeAndReceiptUtils.formatRupees(summary.currentBalance.coerceAtLeast(0.0))}*\n")
                                }
                                if (shopProfile.upiId.isNotBlank()) append("UPI: ${shopProfile.upiId}\n")
                                if (shopProfile.phone.isNotBlank()) append("Call: ${shopProfile.phone}\n")
                                append("Thank you!")
                            }
                            BarcodeAndReceiptUtils.sharePlainTextToWhatsApp(context, msg, "Send Reminder")
                        }
                    )
                    ProfileActionTile(
                        icon = Icons.Rounded.Alarm,
                        label = if (customer.nextReminderMillis != null) "Edit Alarm" else "Remind",
                        tint = SaffronOrange,
                        bg = SaffronContainer,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onSetReminder
                    )
                }
            }

            // Active reminder banner if set
            customer.nextReminderMillis?.let { remMillis ->
                item {
                    val containerColor = when {
                        summary.isReminderOverdue -> CrimsonContainer
                        summary.isReminderToday -> SaffronContainer
                        else -> ProfileBlueBg
                    }
                    val accentColor = when {
                        summary.isReminderOverdue -> ZomatoCrimson
                        summary.isReminderToday -> SaffronOrange
                        else -> ProfileBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = containerColor,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accentColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Alarm, contentDescription = null, tint = accentColor, modifier = Modifier.size(19.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        summary.isReminderOverdue -> "Overdue Call Reminder"
                                        summary.isReminderToday -> "Call Reminder Today"
                                        else -> "Scheduled Call Reminder"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = PlusJakartaFontFamily,
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = HisabAnalyticsEngine.formatDayMonthTime(remMillis),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (customer.reminderNote.isNotBlank()) {
                                    Text(
                                        text = customer.reminderNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                    )
                                }
                            }
                            TextButton(onClick = onSetReminder) {
                                Text("Change", fontWeight = FontWeight.Bold)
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
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Business Notes",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(customer.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Primary action buttons: Give Debt / Recover
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onAddDebt(false) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZomatoCrimson),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Give Debt", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    Button(
                        onClick = onCollectPayment,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Recover", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { onAddDebt(true) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Past / Old Business Debt Record", style = MaterialTheme.typography.labelLarge)
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lifetime Ledger",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${summary.transactions.size} entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (summary.transactions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No transactions yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Add a debt, old business record, or payment recovery above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(summary.transactions, key = { it.id }) { tx ->
                    val isDebt = tx.type.isDebt
                    val accent = if (isDebt) ZomatoCrimson else EmeraldGreenDeep
                    val bg = if (isDebt) CrimsonContainer else EmeraldContainer

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isDebt) Icons.AutoMirrored.Rounded.CallMade else Icons.AutoMirrored.Rounded.CallReceived,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = tx.reason.ifBlank { tx.type.label },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = HisabAnalyticsEngine.formatShortDate(tx.occurredAtMillis),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (tx.type == KhataEntryType.HISTORICAL_DEBT) SaffronContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = if (tx.type == KhataEntryType.HISTORICAL_DEBT) "Old Record" else tx.serviceCategory,
                                            fontSize = 10.sp,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (tx.type == KhataEntryType.HISTORICAL_DEBT) SaffronOrange
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    tx.account?.let { acct ->
                                        Text(
                                            text = acct.shortLabel,
                                            fontSize = 10.sp,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ProfileBlue
                                        )
                                    }
                                }
                                if (tx.notes.isNotBlank()) {
                                    Text(
                                        text = tx.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = (if (isDebt) "−" else "+") + BarcodeAndReceiptUtils.formatRupees(tx.amount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            IconButton(onClick = { pendingDeleteTx = tx }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete entry",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ProfileActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shadowElevation = if (enabled) 1.dp else 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.7f else 0.35f)),
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (enabled) bg else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
