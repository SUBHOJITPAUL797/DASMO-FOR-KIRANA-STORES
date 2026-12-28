package com.example.ui.hisab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountBalances
import com.example.data.model.CustomerLedgerSummary
import com.example.data.model.EarningsPeriod
import com.example.data.model.KhataCustomer
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.data.model.MoneyLedgerEntry
import com.example.data.model.PeriodReport
import com.example.data.model.ShopProfile
import com.example.data.model.SmartAnswerAction
import com.example.data.model.SmartQueryAnswer
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.UberCharcoal
import com.example.ui.theme.UberSlate
import com.example.ui.theme.ZomatoCrimson
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.HisabAnalyticsEngine
import com.example.util.KhataReminderScheduler

private enum class CustomerFilter(val label: String) {
    ALL("All"),
    PENDING("Pending Due"),
    REMINDERS("Call Due")
}

private enum class MoneyFilter(val label: String) {
    ALL("All"),
    DRAWER("Drawer"),
    BANK("Bank"),
    CHANGE("Change")
}

@Composable
fun HisabScreen(
    shopProfile: ShopProfile,
    balances: AccountBalances,
    customerSummaries: List<CustomerLedgerSummary>,
    moneyEntries: List<MoneyLedgerEntry>,
    selectedPeriod: EarningsPeriod,
    periodReport: PeriodReport,
    todayReport: PeriodReport,
    monthReport: PeriodReport,
    smartAnswer: SmartQueryAnswer,
    onSelectPeriod: (EarningsPeriod) -> Unit,
    onAskQuestion: (String) -> Unit,
    onOpenNewCustomer: () -> Unit,
    onOpenCustomerProfile: (CustomerLedgerSummary) -> Unit,
    onQuickAddDebt: (CustomerLedgerSummary) -> Unit,
    onQuickCollect: (CustomerLedgerSummary) -> Unit,
    onQuickReminder: (CustomerLedgerSummary) -> Unit,
    onOpenMoneyEntry: (MoneyFlowType) -> Unit,
    onDeleteMoneyEntry: (MoneyLedgerEntry) -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Smart Ask, 1 = Customers, 2 = Drawer & Bank
    var questionInput by remember { mutableStateOf("") }
    var customerSearch by remember { mutableStateOf("") }
    var customerFilter by remember { mutableStateOf(CustomerFilter.ALL) }
    var moneyFilter by remember { mutableStateOf(MoneyFilter.ALL) }
    var pendingDeleteMoney by remember { mutableStateOf<MoneyLedgerEntry?>(null) }

    val dueCustomers = remember(customerSummaries) {
        customerSummaries.filter { it.isReminderOverdue || it.isReminderToday }
    }

    val filteredCustomers = remember(customerSummaries, customerSearch, customerFilter) {
        val q = customerSearch.trim().lowercase()
        customerSummaries.filter { s ->
            val matchesFilter = when (customerFilter) {
                CustomerFilter.ALL -> true
                CustomerFilter.PENDING -> s.hasPendingBalance
                CustomerFilter.REMINDERS -> s.isReminderOverdue || s.isReminderToday
            }
            val matchesQuery = q.isBlank() ||
                s.customer.name.lowercase().contains(q) ||
                s.customer.phone.lowercase().contains(q) ||
                s.customer.address.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val filteredMoney = remember(moneyEntries, moneyFilter) {
        moneyEntries.filter { entry ->
            when (moneyFilter) {
                MoneyFilter.ALL -> true
                MoneyFilter.DRAWER -> entry.account == LedgerAccount.DRAWER || entry.targetAccount == LedgerAccount.DRAWER
                MoneyFilter.BANK -> entry.account == LedgerAccount.BANK || entry.targetAccount == LedgerAccount.BANK
                MoneyFilter.CHANGE -> entry.changeReturned > 0.01 || entry.flowType == MoneyFlowType.NOTE_EXCHANGE
            }
        }
    }

    pendingDeleteMoney?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMoney = null },
            title = { Text("Delete Cash/Bank Entry?") },
            text = { Text("Remove \"${entry.title}\" (${BarcodeAndReceiptUtils.formatRupees(entry.amount)})? Your Drawer/Bank balance will recalculate automatically.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteMoney = null
                        onDeleteMoneyEntry(entry)
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMoney = null }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Crisp Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hisab Khata",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Drawer, Bank, Customer Profiles & Smart Day-End",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onOpenNewCustomer,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .testTag("hisab_add_customer_button")
                ) {
                    Icon(
                        Icons.Rounded.PersonAdd,
                        contentDescription = "Add Customer Profile",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = { onOpenMoneyEntry(MoneyFlowType.SALE_EARNING) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(EmeraldContainer)
                        .testTag("hisab_add_money_button")
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = "Record Cash, Sale or Bank Entry",
                        tint = EmeraldGreen
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // High-Contrast Hero Balance Card (Drawer + Bank + Receivable + Today)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(UberCharcoal, UberSlate)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "TOTAL CASH + BANK IN HAND",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaffronOrange
                                )
                                Text(
                                    text = BarcodeAndReceiptUtils.formatRupees(balances.totalCashAndBank),
                                    style = MaterialTheme.typography.displaySmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldGreen.copy(alpha = 0.22f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text("Today Earned", style = MaterialTheme.typography.labelSmall, color = Color(0xFF86EFAC))
                                    Text(
                                        text = BarcodeAndReceiptUtils.formatRupees(balances.todayEarning),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeroMiniStat(
                                label = "Cash Drawer",
                                value = BarcodeAndReceiptUtils.formatRupees(balances.drawerBalance),
                                accent = Color(0xFFFCD34D),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { activeTab = 2; moneyFilter = MoneyFilter.DRAWER }
                            )
                            HeroMiniStat(
                                label = "Bank / UPI",
                                value = BarcodeAndReceiptUtils.formatRupees(balances.bankBalance),
                                accent = Color(0xFF93C5FD),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { activeTab = 2; moneyFilter = MoneyFilter.BANK }
                            )
                            HeroMiniStat(
                                label = "Udhaar Due",
                                value = BarcodeAndReceiptUtils.formatRupees(balances.totalPendingDebt),
                                accent = Color(0xFFFCA5A5),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { activeTab = 1; customerFilter = CustomerFilter.PENDING }
                            )
                        }

                        if (balances.todayChangeReturned > 0.01) {
                            Text(
                                text = "Change returned today: ${BarcodeAndReceiptUtils.formatRupees(balances.todayChangeReturned)} (already adjusted in Cash Drawer)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            // Due Reminders Alert Banner
            if (dueCustomers.isNotEmpty()) {
                item {
                    val topDue = dueCustomers.first()
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CrimsonContainer,
                        border = BorderStroke(1.dp, ZomatoCrimson.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeTab = 1; customerFilter = CustomerFilter.REMINDERS }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ZomatoCrimson),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Alarm, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${dueCustomers.size} Call Reminder${if (dueCustomers.size == 1) "" else "s"} Due",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ZomatoCrimson
                                )
                                Text(
                                    text = "Next: ${topDue.customer.name} (${BarcodeAndReceiptUtils.formatRupees(topDue.currentBalance.coerceAtLeast(0.0))})",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (topDue.customer.phone.isNotBlank()) {
                                Button(
                                    onClick = { KhataReminderScheduler.dialCustomer(context, topDue.customer.phone) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ZomatoCrimson),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Call", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Segmented 3-Tab Switcher
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tabs = listOf(
                            Triple(0, "Ask & Report", Icons.Rounded.AutoAwesome),
                            Triple(1, "Customers (${customerSummaries.size})", Icons.Rounded.AccountBalanceWallet),
                            Triple(2, "Drawer & Bank", Icons.Rounded.AccountBalance)
                        )
                        tabs.forEach { (idx, label, icon) ->
                            val selected = activeTab == idx
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                shadowElevation = if (selected) 2.dp else 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { activeTab = idx }
                                    .testTag("hisab_tab_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // TAB 0: SMART ASK & PERIOD REPORT
            if (activeTab == 0) {
                item {
                    SmartAskCard(
                        questionInput = questionInput,
                        onQuestionChange = { questionInput = it },
                        onSubmitQuestion = { q ->
                            keyboard?.hide()
                            onAskQuestion(q)
                        },
                        smartAnswer = smartAnswer,
                        onAnswerAction = { action ->
                            when (action) {
                                SmartAnswerAction.OPEN_CUSTOMERS -> { activeTab = 1; customerFilter = CustomerFilter.PENDING }
                                SmartAnswerAction.OPEN_OVERDUE_REMINDERS -> { activeTab = 1; customerFilter = CustomerFilter.REMINDERS }
                                SmartAnswerAction.OPEN_DRAWER_BANK -> { activeTab = 2 }
                                SmartAnswerAction.NONE -> Unit
                            }
                        }
                    )
                }

                // Period Earnings Breakdown
                item {
                    PeriodBreakdownCard(
                        selectedPeriod = selectedPeriod,
                        report = periodReport,
                        onSelectPeriod = onSelectPeriod,
                        onShareDayEnd = {
                            val text = HisabAnalyticsEngine.buildDayEndShareText(
                                shopName = shopProfile.shopName.ifBlank { "My Kirana Store" },
                                balances = balances,
                                todayReport = todayReport,
                                monthReport = monthReport
                            )
                            BarcodeAndReceiptUtils.sharePlainTextToWhatsApp(context, text, "Share Day-End Hisab")
                        }
                    )
                }

                // Quick One-Tap Day-End Actions
                item {
                    Text(
                        text = "Quick Record",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                item {
                    QuickMoneyActionStrip(onOpenMoneyEntry = onOpenMoneyEntry)
                }
            }

            // TAB 1: LIFETIME CUSTOMER PROFILES
            if (activeTab == 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customerSearch,
                            onValueChange = { customerSearch = it },
                            placeholder = { Text("Search customer name, phone or area...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CustomerFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    CustomerFilter.ALL -> customerSummaries.size
                                    CustomerFilter.PENDING -> customerSummaries.count { it.hasPendingBalance }
                                    CustomerFilter.REMINDERS -> dueCustomers.size
                                }
                                FilterChip(
                                    selected = customerFilter == filter,
                                    onClick = { customerFilter = filter },
                                    label = { Text("${filter.label} ($count)") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredCustomers.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (customerSummaries.isEmpty()) "No Customer Profiles Yet"
                                    else "No customers match this filter",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Create profiles to track lifetime debts, old business records, reasons, payments & call reminders.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = onOpenNewCustomer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Create First Customer Profile", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredCustomers, key = { it.customer.id }) { summary ->
                        CustomerLedgerCard(
                            summary = summary,
                            onOpenProfile = { onOpenCustomerProfile(summary) },
                            onCall = { KhataReminderScheduler.dialCustomer(context, summary.customer.phone) },
                            onQuickDebt = { onQuickAddDebt(summary) },
                            onQuickCollect = { onQuickCollect(summary) },
                            onQuickReminder = { onQuickReminder(summary) }
                        )
                    }
                }
            }

            // TAB 2: CASH DRAWER & BANK LEDGER
            if (activeTab == 2) {
                item { QuickMoneyActionStrip(onOpenMoneyEntry = onOpenMoneyEntry) }

                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MoneyFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = moneyFilter == filter,
                                onClick = { moneyFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                if (filteredMoney.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(36.dp))
                                Text("No Drawer / Bank Entries Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Add your opening drawer cash, bank money, expenses, or a sale with ₹500 note → ₹200 change returned.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { onOpenMoneyEntry(MoneyFlowType.OPENING_BALANCE) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Set Opening Drawer / Bank Cash", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredMoney, key = { it.id }) { entry ->
                        MoneyLedgerCard(
                            entry = entry,
                            onDelete = { pendingDeleteMoney = entry }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun HeroMiniStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmartAskCard(
    questionInput: String,
    onQuestionChange: (String) -> Unit,
    onSubmitQuestion: (String) -> Unit,
    smartAnswer: SmartQueryAnswer,
    onAnswerAction: (SmartAnswerAction) -> Unit
) {
    val quickPrompts = remember {
        listOf(
            "Today earning?",
            "This week earning?",
            "This month earning?",
            "Quarter (3 months)?",
            "6 months earning?",
            "This year earning?",
            "Cash in drawer?",
            "Bank balance?",
            "Change given today?",
            "Debt recovered?",
            "Who owes me?",
            "Who to call today?",
            "Expenses this month?"
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SaffronContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SaffronOrange, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text("Ask Your Hisab", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text("Instant live answers from your shop ledger", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = onQuestionChange,
                    placeholder = { Text("Ask: today, 6 month, drawer cash, bank...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (questionInput.isNotBlank()) onSubmitQuestion(questionInput)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hisab_ask_input")
                )
                IconButton(
                    onClick = {
                        if (questionInput.isNotBlank()) onSubmitQuestion(questionInput)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("hisab_ask_send_button")
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Ask Hisab", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickPrompts.forEach { prompt ->
                    FilterChip(
                        selected = smartAnswer.question.equals(prompt, ignoreCase = true),
                        onClick = {
                            onQuestionChange(prompt)
                            onSubmitQuestion(prompt)
                        },
                        label = { Text(prompt, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Live Answer Highlight Box
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (smartAnswer.isPositive) EmeraldContainer.copy(alpha = 0.7f) else CrimsonContainer.copy(alpha = 0.75f),
                border = BorderStroke(
                    1.dp,
                    if (smartAnswer.isPositive) EmeraldGreen.copy(alpha = 0.4f) else ZomatoCrimson.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = smartAnswer.headlineLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (smartAnswer.isPositive) OnEmeraldContainer else ZomatoCrimson,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = smartAnswer.headlineValue,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = smartAnswer.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                    if (smartAnswer.metrics.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            smartAnswer.metrics.forEach { m ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                        Text(m.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(m.value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    AnimatedVisibility(visible = smartAnswer.action != SmartAnswerAction.NONE && smartAnswer.actionLabel.isNotBlank()) {
                        TextButton(
                            onClick = { onAnswerAction(smartAnswer.action) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("${smartAnswer.actionLabel} →", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodBreakdownCard(
    selectedPeriod: EarningsPeriod,
    report: PeriodReport,
    onSelectPeriod: (EarningsPeriod) -> Unit,
    onShareDayEnd: () -> Unit
) {
    val fmt = BarcodeAndReceiptUtils::formatRupees
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Earnings Report (Day → Year)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EarningsPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { onSelectPeriod(period) },
                        label = { Text(period.shortLabel, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportStatTile("Total Earnings", fmt(report.totalEarnings), EmeraldGreen, Modifier.weight(1f))
                ReportStatTile("Net Profit", fmt(report.netProfitAfterExpenses), if (report.netProfitAfterExpenses >= 0) SaffronOrange else ZomatoCrimson, Modifier.weight(1f))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            ReportRow("POS Sales (${report.posBillsCount} bills)", fmt(report.posSalesRevenue))
            ReportRow("Direct / Service Earnings (${report.directServiceCount})", fmt(report.directServiceEarnings))
            ReportRow("Debt Recovered", fmt(report.debtRecovered), EmeraldGreen)
            ReportRow("New Debt Given", fmt(report.debtGiven), ZomatoCrimson)
            ReportRow("Shop Expenses", fmt(report.totalExpenses), ZomatoCrimson)
            ReportRow("Cash Brought to Drawer", fmt(report.cashPutInDrawer))
            ReportRow("Bank Deposits / In", fmt(report.bankDeposits))
            ReportRow("Change Returned (${report.changeTransactionsCount}x)", fmt(report.totalChangeReturned))

            OutlinedButton(
                onClick = onShareDayEnd,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share Day-End Hisab Summary", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ReportStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun QuickMoneyActionStrip(onOpenMoneyEntry: (MoneyFlowType) -> Unit) {
    val actions = remember {
        listOf(
            Triple(MoneyFlowType.SALE_EARNING, "Sale + Change", Icons.Rounded.PointOfSale),
            Triple(MoneyFlowType.DRAWER_DEPOSIT, "Cash In", Icons.Rounded.Add),
            Triple(MoneyFlowType.EXPENSE, "Expense", Icons.Rounded.Remove),
            Triple(MoneyFlowType.TRANSFER, "Transfer", Icons.Rounded.SwapHoriz),
            Triple(MoneyFlowType.BANK_DEPOSIT, "Bank In", Icons.Rounded.AccountBalance),
            Triple(MoneyFlowType.NOTE_EXCHANGE, "Note Change", Icons.Rounded.CurrencyExchange)
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        actions.forEach { (type, label, icon) ->
            QuickActionPill(
                label = label,
                icon = icon,
                tint = when (type) {
                    MoneyFlowType.SALE_EARNING, MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.BANK_DEPOSIT -> EmeraldGreen
                    MoneyFlowType.EXPENSE -> ZomatoCrimson
                    else -> SaffronOrange
                },
                onClick = { onOpenMoneyEntry(type) }
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun CustomerLedgerCard(
    summary: CustomerLedgerSummary,
    onOpenProfile: () -> Unit,
    onCall: () -> Unit,
    onQuickDebt: () -> Unit,
    onQuickCollect: () -> Unit,
    onQuickReminder: () -> Unit
) {
    val customer = summary.customer
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                summary.isReminderOverdue -> ZomatoCrimson.copy(alpha = 0.55f)
                summary.isReminderToday -> SaffronOrange.copy(alpha = 0.6f)
                else -> MaterialTheme.colorScheme.outline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenProfile)
            .testTag("hisab_customer_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (summary.hasPendingBalance) CrimsonContainer else EmeraldContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.initials,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (summary.hasPendingBalance) ZomatoCrimson else OnEmeraldContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (customer.phone.isNotBlank()) append(customer.phone) else append("Tap to add phone")
                            append(" • ${summary.transactions.size} rec")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    val isAdvance = summary.currentBalance < -0.01
                    Text(
                        text = if (isAdvance) {
                            "Adv ${BarcodeAndReceiptUtils.formatRupees(kotlin.math.abs(summary.currentBalance))}"
                        } else {
                            BarcodeAndReceiptUtils.formatRupees(summary.currentBalance.coerceAtLeast(0.0))
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (summary.hasPendingBalance) ZomatoCrimson else EmeraldGreen
                    )
                    Text(
                        text = when {
                            summary.hasPendingBalance -> "Pending"
                            isAdvance -> "Advance Credit"
                            else -> "Settled"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (summary.hasPendingBalance) ZomatoCrimson else EmeraldGreen
                    )
                }
            }

            customer.nextReminderMillis?.let { remMillis ->
                val badgeColor = when {
                    summary.isReminderOverdue -> ZomatoCrimson
                    summary.isReminderToday -> SaffronOrange
                    else -> MaterialTheme.colorScheme.secondary
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = badgeColor, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${if (summary.isReminderOverdue) "Overdue: " else "Remind: "}${HisabAnalyticsEngine.formatDayMonthTime(remMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onQuickDebt,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("+ Debt", maxLines = 1, color = ZomatoCrimson, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onQuickCollect,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("Recover", maxLines = 1, color = EmeraldGreen, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onQuickReminder,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.Rounded.Alarm, contentDescription = "Set Reminder", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onCall,
                    enabled = customer.phone.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (customer.phone.isNotBlank()) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                ) {
                    Icon(
                        Icons.Rounded.Call,
                        contentDescription = "Call Customer",
                        tint = if (customer.phone.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MoneyLedgerCard(
    entry: MoneyLedgerEntry,
    onDelete: () -> Unit
) {
    val isInflow = entry.flowType in listOf(
        MoneyFlowType.SALE_EARNING,
        MoneyFlowType.DRAWER_DEPOSIT,
        MoneyFlowType.BANK_DEPOSIT,
        MoneyFlowType.DEBT_RECOVERED,
        MoneyFlowType.OPENING_BALANCE
    )
    val isNeutral = entry.flowType == MoneyFlowType.TRANSFER || entry.flowType == MoneyFlowType.NOTE_EXCHANGE
    val accent = when {
        isNeutral -> SaffronOrange
        isInflow -> EmeraldGreen
        else -> ZomatoCrimson
    }
    val container = when {
        isNeutral -> SaffronContainer
        isInflow -> EmeraldContainer
        else -> CrimsonContainer
    }
    val fmt = BarcodeAndReceiptUtils::formatRupees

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
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(container),
                contentAlignment = Alignment.Center
            ) {
                val icon = when (entry.flowType) {
                    MoneyFlowType.TRANSFER -> Icons.Rounded.SwapHoriz
                    MoneyFlowType.NOTE_EXCHANGE -> Icons.Rounded.CurrencyExchange
                    MoneyFlowType.SALE_EARNING -> Icons.Rounded.PointOfSale
                    MoneyFlowType.DEBT_RECOVERED -> Icons.Rounded.Payments
                    else -> if (entry.account == LedgerAccount.BANK) Icons.Rounded.AccountBalance else Icons.Rounded.Payments
                }
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val acctLabel = if (entry.flowType == MoneyFlowType.TRANSFER && entry.targetAccount != null) {
                    "${entry.account.shortLabel} → ${entry.targetAccount.shortLabel}"
                } else {
                    entry.account.shortLabel
                }
                Text(
                    text = "${HisabAnalyticsEngine.formatShortDateTime(entry.occurredAtMillis)} • $acctLabel • ${entry.flowType.shortLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.hasChangeBreakdown) {
                    Text(
                        text = if (entry.flowType == MoneyFlowType.NOTE_EXCHANGE) {
                            "Changed ${fmt(entry.cashTendered)} note (₹0 earning)"
                        } else {
                            "Note ${fmt(entry.cashTendered)} • Returned ${fmt(entry.changeReturned)} change • Net +${fmt(entry.amount)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                } else if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                val signText = when {
                    entry.flowType == MoneyFlowType.NOTE_EXCHANGE -> fmt(entry.cashTendered)
                    entry.flowType == MoneyFlowType.TRANSFER -> fmt(entry.amount)
                    isInflow -> "+${fmt(entry.amount)}"
                    else -> "−${fmt(entry.amount)}"
                }
                Text(
                    text = signText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                if (entry.billId.isNullOrBlank()) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete entry",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text("POS Bill", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
