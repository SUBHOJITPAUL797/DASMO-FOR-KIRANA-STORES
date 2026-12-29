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
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WbSunny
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
import com.example.data.model.AccountBalances
import com.example.data.model.KHATA_SERVICE_CATEGORIES
import com.example.data.model.KhataCustomer
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.ZomatoCrimson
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
                        Text(
                            text = "Scheduled Alert",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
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

private enum class SimpleMoneyGroup(
    val title: String,
    val subtitle: String,
    val accent: Color,
    val bg: Color
) {
    EARNED("Sale / Earned", "With change helper", EmeraldGreenDeep, EmeraldContainer),
    AEPS("AEPS Withdraw", "Give cash, get Online", Color(0xFF2563EB), Color(0xFFEFF6FF)),
    SPENT_OUT("Paid / Expense", "Spend or take out", ZomatoCrimson, CrimsonContainer),
    ADD_MOVE("Add / Move", "Cash, Transfer, Note", SaffronOrange, SaffronContainer)
}

private enum class AddMoveSubMode(val label: String) {
    ADD_CASH("Add Cash / Bank"),
    TRANSFER("Transfer"),
    BREAK_NOTE("Break Note")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoneyEntrySheet(
    initialFlowType: MoneyFlowType = MoneyFlowType.SALE_EARNING,
    currentBalances: AccountBalances = AccountBalances(),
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
    onSaveAeps: (
        amount: Double,
        commission: Double,
        commissionAccount: LedgerAccount,
        customerName: String,
        notes: String,
        occurredAtMillis: Long
    ) -> Unit = { _, _, _, _, _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fmt = BarcodeAndReceiptUtils::formatRupees

    var group by remember(initialFlowType) {
        mutableStateOf(
            when (initialFlowType) {
                MoneyFlowType.SALE_EARNING -> SimpleMoneyGroup.EARNED
                MoneyFlowType.AEPS_WITHDRAWAL -> SimpleMoneyGroup.AEPS
                MoneyFlowType.EXPENSE, MoneyFlowType.DRAWER_WITHDRAWAL, MoneyFlowType.BANK_WITHDRAWAL -> SimpleMoneyGroup.SPENT_OUT
                MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.BANK_DEPOSIT,
                MoneyFlowType.OPENING_BALANCE, MoneyFlowType.TRANSFER, MoneyFlowType.NOTE_EXCHANGE -> SimpleMoneyGroup.ADD_MOVE
                MoneyFlowType.DEBT_GIVEN, MoneyFlowType.DEBT_RECOVERED -> SimpleMoneyGroup.EARNED
            }
        )
    }
    var addMoveSub by remember(initialFlowType) {
        mutableStateOf(
            when (initialFlowType) {
                MoneyFlowType.TRANSFER -> AddMoveSubMode.TRANSFER
                MoneyFlowType.NOTE_EXCHANGE -> AddMoveSubMode.BREAK_NOTE
                else -> AddMoveSubMode.ADD_CASH
            }
        )
    }
    var isOpeningBalance by remember(initialFlowType) {
        mutableStateOf(initialFlowType == MoneyFlowType.OPENING_BALANCE)
    }
    var isPersonalWithdrawal by remember(initialFlowType) {
        mutableStateOf(initialFlowType == MoneyFlowType.DRAWER_WITHDRAWAL || initialFlowType == MoneyFlowType.BANK_WITHDRAWAL)
    }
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
    var aepsCommissionText by remember { mutableStateOf("") }
    var aepsFeeAccount by remember { mutableStateOf(LedgerAccount.DRAWER) }
    var aepsCustomerName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var occurredAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var amountError by remember { mutableStateOf(false) }

    val resolvedFlowType = when (group) {
        SimpleMoneyGroup.EARNED -> MoneyFlowType.SALE_EARNING
        SimpleMoneyGroup.AEPS -> MoneyFlowType.AEPS_WITHDRAWAL
        SimpleMoneyGroup.SPENT_OUT -> when {
            !isPersonalWithdrawal -> MoneyFlowType.EXPENSE
            account == LedgerAccount.BANK -> MoneyFlowType.BANK_WITHDRAWAL
            else -> MoneyFlowType.DRAWER_WITHDRAWAL
        }
        SimpleMoneyGroup.ADD_MOVE -> when (addMoveSub) {
            AddMoveSubMode.ADD_CASH -> when {
                isOpeningBalance -> MoneyFlowType.OPENING_BALANCE
                account == LedgerAccount.BANK -> MoneyFlowType.BANK_DEPOSIT
                else -> MoneyFlowType.DRAWER_DEPOSIT
            }
            AddMoveSubMode.TRANSFER -> MoneyFlowType.TRANSFER
            AddMoveSubMode.BREAK_NOTE -> MoneyFlowType.NOTE_EXCHANGE
        }
    }

    val amountVal = amountText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val noteVal = noteReceivedText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val feeVal = aepsCommissionText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val changeToReturn = if (resolvedFlowType == MoneyFlowType.SALE_EARNING &&
        account == LedgerAccount.DRAWER &&
        noteVal > amountVal &&
        amountVal > 0.0
    ) {
        noteVal - amountVal
    } else if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) {
        noteVal
    } else 0.0

    // Live Before -> After Balance Preview math so EVERY user understands the exact impact!
    val previewDrawerDelta = when (resolvedFlowType) {
        MoneyFlowType.SALE_EARNING, MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.OPENING_BALANCE ->
            if (account == LedgerAccount.DRAWER) amountVal else 0.0
        MoneyFlowType.EXPENSE, MoneyFlowType.DRAWER_WITHDRAWAL ->
            if (account == LedgerAccount.DRAWER) -amountVal else 0.0
        MoneyFlowType.TRANSFER -> if (account == LedgerAccount.DRAWER) -amountVal else amountVal
        MoneyFlowType.AEPS_WITHDRAWAL -> -amountVal + (if (aepsFeeAccount == LedgerAccount.DRAWER) feeVal else 0.0)
        else -> 0.0
    }
    val previewBankDelta = when (resolvedFlowType) {
        MoneyFlowType.SALE_EARNING, MoneyFlowType.BANK_DEPOSIT, MoneyFlowType.OPENING_BALANCE ->
            if (account == LedgerAccount.BANK) amountVal else 0.0
        MoneyFlowType.EXPENSE, MoneyFlowType.BANK_WITHDRAWAL ->
            if (account == LedgerAccount.BANK) -amountVal else 0.0
        MoneyFlowType.TRANSFER -> if (account == LedgerAccount.BANK) -amountVal else amountVal
        MoneyFlowType.AEPS_WITHDRAWAL -> amountVal + (if (aepsFeeAccount == LedgerAccount.BANK) feeVal else 0.0)
        else -> 0.0
    }
    val previewEarningDelta = when (resolvedFlowType) {
        MoneyFlowType.SALE_EARNING -> amountVal
        MoneyFlowType.AEPS_WITHDRAWAL -> feeVal
        else -> 0.0
    }
    val activeInputAmount = if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) noteVal else amountVal

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Clean Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Record Money",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pick what happened — see your Drawer & Online update live",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // STEP 1: Simple 2x2 Plain-English Action Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "1. What happened?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                SimpleMoneyGroup.entries.chunked(2).forEach { rowGroups ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowGroups.forEach { option ->
                            val selected = group == option
                            val icon = when (option) {
                                SimpleMoneyGroup.EARNED -> Icons.Rounded.PointOfSale
                                SimpleMoneyGroup.AEPS -> Icons.Rounded.Fingerprint
                                SimpleMoneyGroup.SPENT_OUT -> Icons.Rounded.Remove
                                SimpleMoneyGroup.ADD_MOVE -> Icons.Rounded.SwapHoriz
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) option.bg else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) option.accent else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 66.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        group = option
                                        amountError = false
                                        if (option != SimpleMoneyGroup.EARNED && option != SimpleMoneyGroup.ADD_MOVE) {
                                            noteReceivedText = ""
                                        }
                                        if (option == SimpleMoneyGroup.AEPS) {
                                            account = LedgerAccount.DRAWER
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) option.accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) option.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) option.accent else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = option.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Simple contextual sub-toggle (only when needed!)
            when (group) {
                SimpleMoneyGroup.SPENT_OUT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isPersonalWithdrawal,
                            onClick = { isPersonalWithdrawal = false },
                            label = { Text("Shop Expense", fontFamily = PlusJakartaFontFamily) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = isPersonalWithdrawal,
                            onClick = { isPersonalWithdrawal = true },
                            label = { Text("Took Cash Out", fontFamily = PlusJakartaFontFamily) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                }
                SimpleMoneyGroup.ADD_MOVE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AddMoveSubMode.entries.forEach { sub ->
                                FilterChip(
                                    selected = addMoveSub == sub,
                                    onClick = {
                                        addMoveSub = sub
                                        if (sub == AddMoveSubMode.BREAK_NOTE) {
                                            account = LedgerAccount.DRAWER
                                        } else {
                                            noteReceivedText = ""
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = sub.label,
                                            fontFamily = PlusJakartaFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (addMoveSub == AddMoveSubMode.ADD_CASH) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !isOpeningBalance,
                                    onClick = { isOpeningBalance = false },
                                    label = { Text("Extra Cash Added", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = isOpeningBalance,
                                    onClick = { isOpeningBalance = true },
                                    label = { Text("Opening Balance", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
                SimpleMoneyGroup.EARNED, SimpleMoneyGroup.AEPS -> Unit
            }

            // AEPS explainer banner
            AnimatedVisibility(visible = resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "How AEPS works: Customer withdraws from their bank → cash goes OUT of your Drawer (−) and enters your Online / AEPS account (+). Any commission you charge counts as your Income.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF1E3A8A),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            // STEP 2: Where? (Cash Drawer vs Bank / UPI, or Transfer Direction)
            if (resolvedFlowType != MoneyFlowType.NOTE_EXCHANGE && resolvedFlowType != MoneyFlowType.AEPS_WITHDRAWAL) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (resolvedFlowType == MoneyFlowType.TRANSFER) "2. Direction" else "2. Which money?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (resolvedFlowType == MoneyFlowType.TRANSFER) {
                            FilterChip(
                                selected = account == LedgerAccount.DRAWER,
                                onClick = { account = LedgerAccount.DRAWER },
                                label = { Text("Drawer → Bank", fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = account == LedgerAccount.BANK,
                                onClick = { account = LedgerAccount.BANK },
                                label = { Text("Bank → Drawer", fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        } else {
                            FilterChip(
                                selected = account == LedgerAccount.DRAWER,
                                onClick = { account = LedgerAccount.DRAWER },
                                leadingIcon = { Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = {
                                    Text(
                                        text = "Drawer (${fmt(currentBalances.drawerBalance)})",
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = account == LedgerAccount.BANK,
                                onClick = {
                                    account = LedgerAccount.BANK
                                    if (resolvedFlowType == MoneyFlowType.SALE_EARNING) {
                                        noteReceivedText = ""
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = {
                                    Text(
                                        text = "Online (${fmt(currentBalances.bankBalance)})",
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // STEP 3: Amount + Quick Note Chips
            if (resolvedFlowType != MoneyFlowType.NOTE_EXCHANGE) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when (resolvedFlowType) {
                            MoneyFlowType.SALE_EARNING -> "3. How much did you earn?"
                            MoneyFlowType.AEPS_WITHDRAWAL -> "2. Cash given to customer (₹)"
                            MoneyFlowType.EXPENSE -> "3. How much did you spend?"
                            MoneyFlowType.TRANSFER -> "3. How much to move?"
                            else -> "3. How much?"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                amountText = it
                                amountError = false
                            }
                        },
                        placeholder = {
                            Text(
                                if (resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL) "e.g. 2000"
                                else "Enter amount e.g. 300"
                            )
                        },
                        prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                        isError = amountError,
                        supportingText = if (amountError) {
                            { Text("Please enter an amount greater than ₹0") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hisab_money_amount_input")
                    )
                    val quickList = if (resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL) {
                        listOf(500, 1000, 2000, 3000, 5000, 10000)
                    } else {
                        listOf(100, 300, 500, 1000, 2000)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickList.forEach { quickAmt ->
                            FilterChip(
                                selected = amountText == quickAmt.toString(),
                                onClick = {
                                    amountText = quickAmt.toString()
                                    amountError = false
                                },
                                label = { Text("₹$quickAmt", fontFamily = PlusJakartaFontFamily) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    // Friendly overdraft alert for AEPS
                    if (resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL &&
                        amountVal > currentBalances.drawerBalance &&
                        amountVal > 0.0
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SaffronContainer,
                            border = BorderStroke(1.dp, SaffronOrange.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Heads up: Drawer shows ${fmt(currentBalances.drawerBalance)}. If you brought morning cash (e.g. ₹15,500), set 'Start My Day' so your Drawer stays accurate.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // AEPS Optional Commission & Customer Name
            AnimatedVisibility(visible = resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "3. Commission / Fee Earned (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = aepsCommissionText,
                            onValueChange = {
                                if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                    aepsCommissionText = it
                                }
                            },
                            placeholder = { Text("0 (or e.g. 20)") },
                            prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(0, 10, 20, 30, 50).forEach { fee ->
                                FilterChip(
                                    selected = (fee == 0 && aepsCommissionText.isBlank()) || aepsCommissionText == fee.toString(),
                                    onClick = { aepsCommissionText = if (fee == 0) "" else fee.toString() },
                                    label = { Text(if (fee == 0) "No Fee" else "₹$fee", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (feeVal > 0.0) {
                            Text(
                                text = "Where did customer pay the fee?",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = aepsFeeAccount == LedgerAccount.DRAWER,
                                    onClick = { aepsFeeAccount = LedgerAccount.DRAWER },
                                    label = { Text("Cash Drawer", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = aepsFeeAccount == LedgerAccount.BANK,
                                    onClick = { aepsFeeAccount = LedgerAccount.BANK },
                                    label = { Text("Online / AEPS", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = aepsCustomerName,
                            onValueChange = { aepsCustomerName = it },
                            label = { Text("Customer Name (Optional)") },
                            placeholder = { Text("e.g. Suresh Das") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Optional Big Note & Change Helper (ONLY for Cash Sale or Break Big Note)
            AnimatedVisibility(
                visible = (resolvedFlowType == MoneyFlowType.SALE_EARNING && account == LedgerAccount.DRAWER) ||
                    resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) {
                                "Which big note did you change?"
                            } else {
                                "Customer gave a bigger note? (Change Helper)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = OnEmeraldContainer
                        )
                        Text(
                            text = if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) {
                                "Records ₹0 earning — only tracks cash changed into small notes."
                            } else {
                                "Example: Earned ₹300, customer gave ₹500 → tap or type ₹500 below and we record ₹200 returned."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = OnEmeraldContainer.copy(alpha = 0.8f)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (resolvedFlowType == MoneyFlowType.SALE_EARNING) {
                                FilterChip(
                                    selected = noteReceivedText.isBlank(),
                                    onClick = { noteReceivedText = "" },
                                    label = { Text("Exact Cash", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                            listOf(100, 200, 500, 1000, 2000).forEach { note ->
                                FilterChip(
                                    selected = noteReceivedText == note.toString(),
                                    onClick = { noteReceivedText = note.toString() },
                                    label = { Text("₹$note", fontFamily = PlusJakartaFontFamily) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        // Custom note amount input (for ₹600, ₹1500, ₹50, etc.)
                        OutlinedTextField(
                            value = noteReceivedText,
                            onValueChange = {
                                if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                    noteReceivedText = it
                                    amountError = false
                                }
                            },
                            label = {
                                Text(
                                    if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) "Big note amount (₹)"
                                    else "Or type cash customer gave (₹)"
                                )
                            },
                            prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (resolvedFlowType == MoneyFlowType.SALE_EARNING && amountVal > 0.0 && noteVal > amountVal) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldGreen
                            ) {
                                Text(
                                    text = "Gave ${fmt(noteVal)} • Earned ${fmt(amountVal)} • Return ${fmt(changeToReturn)} change",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        } else if (resolvedFlowType == MoneyFlowType.SALE_EARNING && amountVal > 0.0 && noteVal > 0.0 && noteVal < amountVal) {
                            Text(
                                text = "Cash given is smaller than earning amount — change skipped.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE && amountError) {
                            Text(
                                text = "Please pick or enter which note you changed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // LIVE "After You Save" Impact Card!
            if (activeInputAmount > 0.0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "After you save:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) {
                            Text(
                                text = "Cash Drawer stays ${fmt(currentBalances.drawerBalance)} (${fmt(noteVal)} big note changed into small notes, ₹0 income).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val newDrawer = currentBalances.drawerBalance + previewDrawerDelta
                            val newBank = currentBalances.bankBalance + previewBankDelta
                            if (previewDrawerDelta != 0.0) {
                                val sign = if (previewDrawerDelta > 0) "+" else "−"
                                Text(
                                    text = "Cash Drawer: ${fmt(currentBalances.drawerBalance)} → ${fmt(newDrawer)} ($sign${fmt(kotlin.math.abs(previewDrawerDelta))})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (previewDrawerDelta > 0) EmeraldGreenDeep else ZomatoCrimson
                                )
                            }
                            if (previewBankDelta != 0.0) {
                                val sign = if (previewBankDelta > 0) "+" else "−"
                                Text(
                                    text = "Online / Bank / AEPS: ${fmt(currentBalances.bankBalance)} → ${fmt(newBank)} ($sign${fmt(kotlin.math.abs(previewBankDelta))})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (previewBankDelta > 0) EmeraldGreenDeep else ZomatoCrimson
                                )
                            }
                            if (resolvedFlowType == MoneyFlowType.SALE_EARNING && account == LedgerAccount.DRAWER && noteVal > amountVal && amountVal > 0.0) {
                                Text(
                                    text = "Change math: Received ${fmt(noteVal)} note − Returned ${fmt(changeToReturn)} change = +${fmt(amountVal)} net in Drawer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldGreenDeep
                                )
                            }
                            Text(
                                text = if (previewEarningDelta > 0.0) {
                                    "Today's Income: +${fmt(previewEarningDelta)} (${if (resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL) "AEPS fee earning" else "counts as shop earning"})"
                                } else {
                                    "Today's Income: unchanged (not counted as earning)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (previewEarningDelta > 0.0) EmeraldGreenDeep else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Optional Note & Date
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Short Note / Reason (Optional)") },
                placeholder = {
                    Text(
                        when (group) {
                            SimpleMoneyGroup.EARNED -> "e.g. Repair work, counter sale"
                            SimpleMoneyGroup.AEPS -> "e.g. Aadhaar withdrawal, bank ref"
                            SimpleMoneyGroup.SPENT_OUT -> "e.g. Shop tea, transport, rent"
                            SimpleMoneyGroup.ADD_MOVE -> "e.g. Brought from home / bank deposit"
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
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Date & Time: ${HisabAnalyticsEngine.formatShortDateTime(occurredAtMillis)}")
            }

            // Crystal-clear action-specific Save Button
            val saveLabel = when {
                resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE ->
                    if (noteVal > 0.0) "Save ${fmt(noteVal)} Note Exchange" else "Save Note Exchange"
                amountVal <= 0.0 -> "Save ${group.title}"
                resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL ->
                    if (feeVal > 0.0) "Save ${fmt(amountVal)} AEPS (+${fmt(feeVal)} Fee)"
                    else "Save ${fmt(amountVal)} AEPS Withdrawal"
                resolvedFlowType == MoneyFlowType.SALE_EARNING -> "Save ${fmt(amountVal)} Earning"
                resolvedFlowType == MoneyFlowType.EXPENSE -> "Save ${fmt(amountVal)} Expense"
                resolvedFlowType == MoneyFlowType.TRANSFER -> "Move ${fmt(amountVal)} Now"
                else -> "Save ${fmt(amountVal)}"
            }
            Button(
                onClick = {
                    if (resolvedFlowType == MoneyFlowType.NOTE_EXCHANGE) {
                        if (noteVal <= 0.0) {
                            amountError = true
                            return@Button
                        }
                        onSave(
                            resolvedFlowType,
                            LedgerAccount.DRAWER,
                            null,
                            0.0,
                            noteVal,
                            noteVal,
                            title,
                            "Changed ${fmt(noteVal)} big note into small notes",
                            occurredAtMillis
                        )
                    } else if (resolvedFlowType == MoneyFlowType.AEPS_WITHDRAWAL) {
                        if (amountVal <= 0.0) {
                            amountError = true
                            return@Button
                        }
                        onSaveAeps(
                            amountVal,
                            feeVal,
                            aepsFeeAccount,
                            aepsCustomerName,
                            title,
                            occurredAtMillis
                        )
                    } else {
                        if (amountVal <= 0.0) {
                            amountError = true
                            return@Button
                        }
                        val target = if (resolvedFlowType == MoneyFlowType.TRANSFER) {
                            if (account == LedgerAccount.DRAWER) LedgerAccount.BANK else LedgerAccount.DRAWER
                        } else null
                        val tendered = if (resolvedFlowType == MoneyFlowType.SALE_EARNING &&
                            account == LedgerAccount.DRAWER &&
                            noteVal >= amountVal
                        ) noteVal else 0.0
                        val change = if (tendered > amountVal) tendered - amountVal else 0.0
                        val autoNote = if (change > 0.01) {
                            "Received ${fmt(tendered)} note, returned ${fmt(change)} change"
                        } else ""
                        onSave(resolvedFlowType, account, target, amountVal, tendered, change, title, autoNote, occurredAtMillis)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = group.accent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_money_entry_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(saveLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatCleanAmountInput(amount: Double): String {
    if (!amount.isFinite() || amount == 0.0) return ""
    return if (amount % 1.0 == 0.0) amount.toLong().toString()
    else String.format(java.util.Locale.US, "%.2f", amount)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DailyOpeningSheet(
    currentBalances: AccountBalances,
    onSaveOpening: (
        targetDrawer: Double,
        targetBank: Double,
        addOnTop: Boolean,
        note: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val fmt = BarcodeAndReceiptUtils::formatRupees
    var addOnTop by remember { mutableStateOf(false) }
    var drawerText by remember {
        mutableStateOf(
            if (currentBalances.drawerBalance > 0.01) formatCleanAmountInput(currentBalances.drawerBalance) else ""
        )
    }
    var bankText by remember {
        mutableStateOf(
            if (currentBalances.bankBalance > 0.01) formatCleanAmountInput(currentBalances.bankBalance) else ""
        )
    }
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val drawerVal = if (drawerText.isBlank()) 0.0 else drawerText.toDoubleOrNull()
    val bankVal = if (bankText.isBlank()) 0.0 else bankText.toDoubleOrNull()
    val previewDrawer = if (drawerVal != null && drawerVal.isFinite()) {
        if (addOnTop) currentBalances.drawerBalance + drawerVal else drawerVal
    } else currentBalances.drawerBalance
    val previewBank = if (bankVal != null && bankVal.isFinite()) {
        if (addOnTop) currentBalances.bankBalance + bankVal else bankVal
    } else currentBalances.bankBalance

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            .background(SaffronContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = SaffronOrange,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Start My Day",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Set morning Cash Drawer & Online / AEPS balance",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // Simple Mode Switch — prevents accidental doubling!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !addOnTop,
                    onClick = {
                        addOnTop = false
                        drawerText = if (currentBalances.drawerBalance > 0.01) formatCleanAmountInput(currentBalances.drawerBalance) else ""
                        bankText = if (currentBalances.bankBalance > 0.01) formatCleanAmountInput(currentBalances.bankBalance) else ""
                        errorText = null
                    },
                    label = { Text("Exact Balance Now", fontFamily = PlusJakartaFontFamily, maxLines = 1) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = addOnTop,
                    onClick = {
                        addOnTop = true
                        drawerText = ""
                        bankText = ""
                        errorText = null
                    },
                    label = { Text("Add Fresh Cash", fontFamily = PlusJakartaFontFamily, maxLines = 1) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (!addOnTop) EmeraldContainer.copy(alpha = 0.6f) else SaffronContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (!addOnTop) {
                        "Type exactly how much cash & online balance you have this morning. We adjust only the difference — your money will NEVER double."
                    } else {
                        "Use this if you brought fresh money from home (e.g. ₹15,500) to add ON TOP of what is already in your Drawer."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            // Drawer Cash input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (!addOnTop) "Cash in Drawer (Galla) Now" else "Fresh Cash Brought for Drawer",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = drawerText,
                    onValueChange = {
                        if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            drawerText = it
                            errorText = null
                        }
                    },
                    placeholder = { Text("e.g. 15500") },
                    prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("opening_drawer_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(5000, 10000, 15500, 20000).forEach { amt ->
                        FilterChip(
                            selected = drawerText == amt.toString(),
                            onClick = {
                                drawerText = amt.toString()
                                errorText = null
                            },
                            label = { Text(fmt(amt.toDouble()), fontFamily = PlusJakartaFontFamily) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Online / Bank / AEPS input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (!addOnTop) "Online / Bank / AEPS Balance Now" else "Fresh Money Added Online / AEPS",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = bankText,
                    onValueChange = {
                        if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            bankText = it
                            errorText = null
                        }
                    },
                    placeholder = { Text("e.g. 5000") },
                    prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("opening_bank_input")
                )
            }

            errorText?.let { err ->
                Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            // Live Morning Balance Preview
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Your Morning Starting Balance:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Cash Drawer: ${fmt(currentBalances.drawerBalance)} → ${fmt(previewDrawer)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldGreenDeep
                    )
                    Text(
                        text = "Online / Bank / AEPS: ${fmt(currentBalances.bankBalance)} → ${fmt(previewBank)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF2563EB)
                    )
                    Text(
                        text = "Total Available Today: ${fmt(previewDrawer + previewBank)} (₹0 income counted)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (Optional)") },
                placeholder = { Text("e.g. Brought ₹15,500 cash for AEPS & change") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (drawerVal == null || bankVal == null || drawerVal < 0.0 || bankVal < 0.0) {
                        errorText = "Please enter valid numbers (₹0 or more)."
                        return@Button
                    }
                    onSaveOpening(drawerVal, bankVal, addOnTop, note)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SaffronOrange),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_daily_opening_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (!addOnTop) "Save Today's Opening Balance" else "Add Fresh Cash to Shop",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
