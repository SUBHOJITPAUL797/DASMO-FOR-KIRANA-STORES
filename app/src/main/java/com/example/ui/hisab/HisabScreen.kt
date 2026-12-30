package com.example.ui.hisab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountBalances
import com.example.data.model.CustomerLedgerSummary
import com.example.data.model.EarningsPeriod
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
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnSaffronContainer
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.UberCharcoal
import com.example.ui.theme.UberSlate
import com.example.ui.theme.WarmGold
import com.example.ui.theme.ZomatoCrimson
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.HisabAnalyticsEngine
import com.example.util.KhataReminderScheduler
import java.util.Calendar
import kotlin.math.abs

private enum class CustomerFilter(val label: String) {
    ALL("All"),
    PENDING("Pending Due"),
    REMINDERS("Call Due")
}

private enum class MoneyFilter(val label: String) {
    ALL("All"),
    DRAWER("Drawer"),
    BANK("My Bank"),
    AEPS("AEPS"),
    CHANGE("Change")
}

private val BankBlue = Color(0xFF2563EB)
private val BankBlueContainer = Color(0xFFEFF6FF)
private val AepsTeal = Color(0xFF0F766E)
private val AepsTealContainer = Color(0xFFCCFBF1)
private val AepsIndigo = Color(0xFF4F46E5)
private val AepsIndigoContainer = Color(0xFFEEF2FF)
private val HeroDeepNavy = Color(0xFF151922)
private val HeroCardSlate = Color(0xFF242B3A)
private val HeroGoldText = Color(0xFFFCD34D)
private val HeroBlueText = Color(0xFF93C5FD)
private val HeroTealText = Color(0xFF5EEAD4)
private val HeroIndigoText = Color(0xFFA5B4FC)
private val HeroMintText = Color(0xFF6EE7B7)
private val HeroRoseText = Color(0xFFFCA5A5)

private fun EarningsPeriod.compactPillLabel(): String = when (this) {
    EarningsPeriod.TODAY -> "1D"
    EarningsPeriod.WEEK -> "1W"
    EarningsPeriod.MONTH -> "1M"
    EarningsPeriod.QUARTER -> "3M"
    EarningsPeriod.HALF_YEAR -> "6M"
    EarningsPeriod.YEAR -> "1Y"
    EarningsPeriod.ALL_TIME -> "All"
}

private fun dateBucketLabel(millis: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = millis }
    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    if (sameYear && now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
        return "Today"
    }
    now.add(Calendar.DAY_OF_YEAR, -1)
    if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Yesterday"
    }
    return HisabAnalyticsEngine.formatShortDate(millis)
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
    answerPulse: Int = 0,
    onSelectPeriod: (EarningsPeriod) -> Unit,
    onAskQuestion: (String) -> Unit,
    onOpenNewCustomer: () -> Unit,
    onOpenCustomerProfile: (CustomerLedgerSummary) -> Unit,
    onQuickAddDebt: (CustomerLedgerSummary) -> Unit,
    onQuickCollect: (CustomerLedgerSummary) -> Unit,
    onQuickReminder: (CustomerLedgerSummary) -> Unit,
    onOpenMoneyEntry: (MoneyFlowType) -> Unit,
    onOpenDailyOpening: () -> Unit = {},
    onOpenVoiceAi: (Boolean) -> Unit = {},
    onDeleteMoneyEntry: (MoneyLedgerEntry) -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = Khata, 2 = Cashbook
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
                MoneyFilter.AEPS -> entry.flowType == MoneyFlowType.AEPS_WITHDRAWAL ||
                    entry.account.isAeps ||
                    entry.targetAccount?.isAeps == true ||
                    entry.id.startsWith(HisabAnalyticsEngine.AEPS_FEE_ID_PREFIX)
                MoneyFilter.CHANGE -> entry.changeReturned > 0.01 || entry.flowType == MoneyFlowType.NOTE_EXCHANGE
            }
        }
    }

    val groupedMoney = remember(filteredMoney) {
        filteredMoney
            .sortedByDescending { it.occurredAtMillis }
            .groupBy { dateBucketLabel(it.occurredAtMillis) }
    }

    pendingDeleteMoney?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMoney = null },
            title = { Text("Delete Cash/Bank Entry?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove \"${entry.title}\" (${BarcodeAndReceiptUtils.formatRupees(entry.amount)})? Your Drawer/Bank balance will recalculate automatically."
                )
            },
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Refined Top App Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 1.dp,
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
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = shopProfile.shopName.ifBlank { "Cashbook, Customer Ledger & Reports" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // AI Voice Entry pill (accessible anytime mid-day)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEEF2FF),
                    border = BorderStroke(1.dp, Color(0xFF4F46E5).copy(alpha = 0.28f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenVoiceAi(!balances.hasTodayOpeningSnapshot) }
                        .testTag("hisab_ai_voice_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "AI Voice Entry",
                            tint = Color(0xFF4F46E5),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Secondary quick action button
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (activeTab == 1) onOpenMoneyEntry(MoneyFlowType.SALE_EARNING)
                            else onOpenNewCustomer()
                        }
                        .testTag(if (activeTab == 1) "hisab_add_money_button" else "hisab_add_customer_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (activeTab == 1) Icons.Rounded.Add else Icons.Rounded.PersonAdd,
                            contentDescription = if (activeTab == 1) "Add Customer or Entry" else "Add Customer Profile",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                // Primary labeled pill action for clarity
                Button(
                    onClick = {
                        if (activeTab == 1) onOpenNewCustomer()
                        else onOpenMoneyEntry(MoneyFlowType.SALE_EARNING)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(if (activeTab == 1) "hisab_add_customer_button" else "hisab_add_money_button")
                ) {
                    Icon(
                        imageVector = if (activeTab == 1) Icons.Rounded.PersonAdd else Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (activeTab == 1) "Customer" else "Entry",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Premium Layered Hero Balance Card
            item {
                HisabHeroBalanceCard(
                    balances = balances,
                    onTapDrawer = { activeTab = 2; moneyFilter = MoneyFilter.DRAWER },
                    onTapBank = { activeTab = 2; moneyFilter = MoneyFilter.BANK },
                    onTapAeps = { activeTab = 2; moneyFilter = MoneyFilter.AEPS },
                    onTapUdhaar = { activeTab = 1; customerFilter = CustomerFilter.PENDING }
                )
            }

            // Due Reminders Banner (Sleek Action Strip)
            if (dueCustomers.isNotEmpty()) {
                item {
                    DueReminderBanner(
                        dueCustomers = dueCustomers,
                        onOpenDueList = { activeTab = 1; customerFilter = CustomerFilter.REMINDERS },
                        onCallNext = { phone -> KhataReminderScheduler.dialCustomer(context, phone) }
                    )
                }
            }

            // Clean, Non-Truncating 3-Tab Segmented Switcher
            item {
                HisabTabSwitcher(
                    activeTab = activeTab,
                    customersCount = customerSummaries.size,
                    dueCount = dueCustomers.size,
                    onSelectTab = { activeTab = it }
                )
            }

            // TAB 0: OVERVIEW (SMART ASK + VISUAL PERIOD REPORT + QUICK ACTIONS)
            // Daily Morning Start Check (Drawer + Online / AEPS opening balance)
            if (activeTab == 0) {
                item {
                    DailyOpeningCard(
                        balances = balances,
                        onOpenDailyOpening = onOpenDailyOpening,
                        onOpenAepsEntry = { onOpenMoneyEntry(MoneyFlowType.AEPS_WITHDRAWAL) },
                        onOpenVoiceOnboarding = { onOpenVoiceAi(!balances.hasTodayOpeningSnapshot) }
                    )
                }

                item {
                    SmartAskCard(
                        questionInput = questionInput,
                        onQuestionChange = { questionInput = it },
                        onSubmitQuestion = { q ->
                            keyboard?.hide()
                            onAskQuestion(q)
                        },
                        smartAnswer = smartAnswer,
                        answerPulse = answerPulse,
                        onAnswerAction = { action ->
                            when (action) {
                                SmartAnswerAction.OPEN_CUSTOMERS -> {
                                    activeTab = 1
                                    customerFilter = CustomerFilter.PENDING
                                }
                                SmartAnswerAction.OPEN_OVERDUE_REMINDERS -> {
                                    activeTab = 1
                                    customerFilter = CustomerFilter.REMINDERS
                                }
                                SmartAnswerAction.OPEN_DRAWER_BANK -> {
                                    activeTab = 2
                                }
                                SmartAnswerAction.NONE -> Unit
                            }
                        }
                    )
                }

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

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Quick Record",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        QuickMoneyActionGrid(
                            onOpenMoneyEntry = onOpenMoneyEntry,
                            onOpenDailyOpening = onOpenDailyOpening
                        )
                    }
                }
            }

            // TAB 1: LIFETIME CUSTOMER KHATA PROFILES
            if (activeTab == 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = customerSearch,
                            onValueChange = { customerSearch = it },
                            placeholder = {
                                Text(
                                    "Search name, phone or area...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary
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
                                val selected = customerFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { customerFilter = filter },
                                    label = {
                                        Text(
                                            text = "${filter.label} ($count)",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (filter == CustomerFilter.REMINDERS) CrimsonContainer else SaffronContainer,
                                        selectedLabelColor = if (filter == CustomerFilter.REMINDERS) ZomatoCrimson else OnSaffronContainer
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredCustomers.isEmpty()) {
                    item {
                        HisabEmptyStateCard(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            iconTint = MaterialTheme.colorScheme.primary,
                            iconBg = SaffronContainer,
                            title = if (customerSummaries.isEmpty()) "No Customer Profiles Yet"
                            else "No Customers Match",
                            subtitle = if (customerSummaries.isEmpty()) {
                                "Create customer profiles to track lifetime debts, old business records, payment recoveries & scheduled call reminders."
                            } else {
                                "Try switching filters or clearing your search query."
                            },
                            buttonLabel = "Add Customer Profile",
                            onAction = onOpenNewCustomer
                        )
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

            // TAB 2: CASH DRAWER & BANK CASHBOOK
            if (activeTab == 2) {
                item {
                    CashbookSummaryStrip(
                        balances = balances,
                        selectedFilter = moneyFilter,
                        onSelectFilter = { moneyFilter = it }
                    )
                }

                item {
                    QuickMoneyActionGrid(
                        onOpenMoneyEntry = onOpenMoneyEntry,
                        onOpenDailyOpening = onOpenDailyOpening
                    )
                }

                if (filteredMoney.isEmpty()) {
                    item {
                        HisabEmptyStateCard(
                            icon = Icons.Rounded.AccountBalance,
                            iconTint = EmeraldGreen,
                            iconBg = EmeraldContainer,
                            title = "No Cashbook Entries Yet",
                            subtitle = "Start your day by entering Shop Drawer, My Bank, AEPS Cash & AEPS Bank separately — then log sales, change, or AEPS withdrawals.",
                            buttonLabel = "Start My Day (Opening)",
                            onAction = onOpenDailyOpening
                        )
                    }
                } else {
                    groupedMoney.forEach { (dateLabel, entries) ->
                        item(key = "hdr_$dateLabel") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${entries.size} ${if (entries.size == 1) "entry" else "entries"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                )
                            }
                        }
                        items(entries, key = { it.id }) { entry ->
                            MoneyLedgerCard(
                                entry = entry,
                                onDelete = { pendingDeleteMoney = entry }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun HisabHeroBalanceCard(
    balances: AccountBalances,
    onTapDrawer: () -> Unit,
    onTapBank: () -> Unit,
    onTapAeps: () -> Unit,
    onTapUdhaar: () -> Unit
) {
    val fmt = BarcodeAndReceiptUtils::formatRupees
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroDeepNavy, UberCharcoal, HeroCardSlate)
                )
            )
    ) {
        // Subtle geometric fintech backdrop rings
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = SaffronOrange.copy(alpha = 0.11f),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.92f, size.height * 0.08f)
            )
            drawCircle(
                color = EmeraldGreen.copy(alpha = 0.08f),
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.08f, size.height * 0.95f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.04f),
                radius = size.minDimension * 0.95f,
                center = Offset(size.width * 0.85f, size.height * 0.0f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top balance line (Shop ONLY — excludes AEPS!) + Today Earned badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "SHOP MONEY (EXCL. AEPS)",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = PlusJakartaFontFamily,
                        letterSpacing = 0.8.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                    Text(
                        text = fmt(balances.totalCashAndBank),
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldGreen.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "Today Earned",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = PlusJakartaFontFamily,
                            color = HeroMintText,
                            maxLines = 1
                        )
                        Text(
                            text = fmt(balances.todayEarning),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Shop Money Row: Cash Drawer & My Bank / UPI (strictly NO AEPS!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroAccountTile(
                    icon = Icons.Rounded.Payments,
                    label = "Cash Drawer",
                    value = fmt(balances.drawerBalance),
                    accent = HeroGoldText,
                    modifier = Modifier.weight(1f),
                    onClick = onTapDrawer
                )
                HeroAccountTile(
                    icon = Icons.Rounded.AccountBalance,
                    label = "My Bank / UPI",
                    value = fmt(balances.bankBalance),
                    accent = HeroBlueText,
                    modifier = Modifier.weight(1f),
                    onClick = onTapBank
                )
            }

            // Dedicated Separate AEPS / EPS Pool Section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AepsTeal.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, HeroTealText.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onTapAeps)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = HeroTealText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "AEPS / EPS POOL (SEPARATE)",
                                fontSize = 10.sp,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                color = HeroTealText
                            )
                        }
                        Text(
                            text = "Pool ${fmt(balances.totalAepsPool)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AEPS Cash",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                            Text(
                                text = fmt(balances.aepsCashBalance),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HeroTealText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AEPS Bank",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                            Text(
                                text = fmt(balances.aepsBankBalance),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HeroIndigoText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Text(
                text = "All 4 accounts combined: ${fmt(balances.totalAllFunds)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.58f)
            )

            // Full-width Pending Udhaar clickable strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onTapUdhaar)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (balances.totalPendingDebt > 0.01) HeroRoseText else HeroMintText)
                        )
                        Text(
                            text = "Pending Udhaar to Collect",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = fmt(balances.totalPendingDebt),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (balances.totalPendingDebt > 0.01) HeroRoseText else HeroMintText
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (balances.todayAepsGiven > 0.01) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = HeroBlueText,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "AEPS today: ${fmt(balances.todayAepsGiven)} cash given (${balances.todayAepsCount}x) • Fee ${fmt(balances.todayAepsCommission)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = HeroBlueText.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (balances.todayChangeReturned > 0.01) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CurrencyExchange,
                        contentDescription = null,
                        tint = HeroMintText.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${fmt(balances.todayChangeReturned)} change returned today (adjusted in drawer)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyOpeningCard(
    balances: AccountBalances,
    onOpenDailyOpening: () -> Unit,
    onOpenAepsEntry: () -> Unit,
    onOpenVoiceOnboarding: () -> Unit = {}
) {
    val fmt = BarcodeAndReceiptUtils::formatRupees
    if (!balances.hasTodayOpeningSnapshot) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SaffronContainer.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, SaffronOrange.copy(alpha = 0.42f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("start_my_day_card")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SaffronOrange),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Start My Day",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = OnSaffronContainer
                        )
                        Text(
                            text = "Speak or enter Drawer, My Bank, AEPS Cash & AEPS Bank separately",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSaffronContainer.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenVoiceOnboarding,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("start_day_ai_voice_button")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Speak with AI",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenDailyOpening,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SaffronOrange.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            "Type Now",
                            color = OnSaffronContainer,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("daily_opening_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = SaffronOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Today's Opening & AEPS Flow",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onOpenDailyOpening) {
                        Text("Edit", fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniMetricTile(
                        label = "Open Drawer",
                        value = fmt(balances.todayOpeningDrawer ?: 0.0),
                        sub = "Now ${fmt(balances.drawerBalance)}",
                        accent = SaffronOrange,
                        modifier = Modifier.weight(1f)
                    )
                    MiniMetricTile(
                        label = "Open My Bank",
                        value = fmt(balances.todayOpeningBank ?: 0.0),
                        sub = "Now ${fmt(balances.bankBalance)}",
                        accent = BankBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniMetricTile(
                        label = "Open AEPS Cash",
                        value = fmt(balances.todayOpeningAepsCash ?: 0.0),
                        sub = "Now ${fmt(balances.aepsCashBalance)}",
                        accent = AepsTeal,
                        modifier = Modifier.weight(1f)
                    )
                    MiniMetricTile(
                        label = "Open AEPS Bank",
                        value = fmt(balances.todayOpeningAepsBank ?: 0.0),
                        sub = "Now ${fmt(balances.aepsBankBalance)}",
                        accent = AepsIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniMetricTile(
                        label = "AEPS Given Today",
                        value = fmt(balances.todayAepsGiven),
                        sub = "${balances.todayAepsCount}x • Fee ${fmt(balances.todayAepsCommission)}",
                        accent = AepsTeal,
                        modifier = Modifier.weight(1f)
                    )
                    MiniMetricTile(
                        label = "Spent (Drawer)",
                        value = fmt(balances.todayDrawerSpent),
                        sub = "Expenses / out",
                        accent = ZomatoCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenVoiceOnboarding,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("midday_ai_voice_button")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Speak Entry", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenAepsEntry,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp), tint = BankBlue)
                        Spacer(Modifier.width(6.dp))
                        Text("AEPS Cash", color = BankBlue, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroAccountTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = PlusJakartaFontFamily,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DueReminderBanner(
    dueCustomers: List<CustomerLedgerSummary>,
    onOpenDueList: () -> Unit,
    onCallNext: (String) -> Unit
) {
    val topDue = dueCustomers.first()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CrimsonContainer,
        border = BorderStroke(1.dp, ZomatoCrimson.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenDueList)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(ZomatoCrimson),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${dueCustomers.size} Call Reminder${if (dueCustomers.size == 1) "" else "s"} Due",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ZomatoCrimson
                )
                Text(
                    text = "${topDue.customer.name} • ${BarcodeAndReceiptUtils.formatRupees(topDue.currentBalance.coerceAtLeast(0.0))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (topDue.customer.phone.isNotBlank()) {
                Button(
                    onClick = { onCallNext(topDue.customer.phone) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZomatoCrimson,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Call", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = ZomatoCrimson
                )
            }
        }
    }
}

@Composable
private fun HisabTabSwitcher(
    activeTab: Int,
    customersCount: Int,
    dueCount: Int,
    onSelectTab: (Int) -> Unit
) {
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
                Triple(0, "Overview", Icons.Rounded.AutoAwesome),
                Triple(1, "Khata", Icons.Rounded.AccountBalanceWallet),
                Triple(2, "Cashbook", Icons.Rounded.AccountBalance)
            )
            tabs.forEach { (idx, label, icon) ->
                val selected = activeTab == idx
                val bgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "tabFg"
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    shadowElevation = if (selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTab(idx) }
                        .testTag("hisab_tab_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (idx == 1 && (dueCount > 0 || customersCount > 0)) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (dueCount > 0) ZomatoCrimson
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (dueCount > 0) "$dueCount" else "$customersCount",
                                    fontSize = 10.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dueCount > 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartAskCard(
    questionInput: String,
    onQuestionChange: (String) -> Unit,
    onSubmitQuestion: (String) -> Unit,
    smartAnswer: SmartQueryAnswer,
    answerPulse: Int,
    onAnswerAction: (SmartAnswerAction) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var showEmptyHint by remember { mutableStateOf(false) }
    var pulsing by remember { mutableStateOf(false) }

    LaunchedEffect(answerPulse) {
        if (answerPulse > 0) {
            pulsing = true
            kotlinx.coroutines.delay(220L)
            pulsing = false
        }
    }

    val answerScale by animateFloatAsState(
        targetValue = if (pulsing) 0.98f else 1f,
        animationSpec = tween(180),
        label = "answerScale"
    )

    fun submitCurrent() {
        val clean = questionInput.trim()
        if (clean.isBlank()) {
            showEmptyHint = true
            return
        }
        showEmptyHint = false
        focusManager.clearFocus()
        onSubmitQuestion(clean)
    }

    val quickPrompts = remember {
        listOf(
            "Today" to "Today income",
            "Yesterday" to "Yesterday income",
            "AEPS" to "AEPS today",
            "Opening" to "Today opening",
            "Drawer" to "Cash in drawer",
            "My Bank" to "Bank balance",
            "Total Money" to "Total money",
            "Who to Call" to "Who to call today"
        )
    }

    val accent = if (smartAnswer.isPositive) EmeraldGreen else ZomatoCrimson
    val accentBg = if (smartAnswer.isPositive) EmeraldContainer else CrimsonContainer
    val accentText = if (smartAnswer.isPositive) OnEmeraldContainer else ZomatoCrimson

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SaffronContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = SaffronOrange,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ask Your Hisab",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ask income, drawer, bank, expenses or any customer name",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Input + Send button right at the top so the answer updates directly below!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = {
                        onQuestionChange(it)
                        if (showEmptyHint && it.isNotBlank()) showEmptyHint = false
                    },
                    placeholder = {
                        Text(
                            "e.g. today income, drawer, my bank, AEPS...",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        if (questionInput.isNotEmpty()) {
                            IconButton(onClick = { onQuestionChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear question",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    isError = showEmptyHint,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitCurrent() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hisab_ask_input")
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (questionInput.isNotBlank()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { submitCurrent() }
                        .testTag("hisab_ask_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send question",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (showEmptyHint) {
                Text(
                    text = "Type a question like \"today income\", \"last month\", \"drawer\", or tap a quick button below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Quick tap pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickPrompts.forEach { (chipLabel, queryText) ->
                    val selected = smartAnswer.question.equals(queryText, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) SaffronContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        border = BorderStroke(
                            1.dp,
                            if (selected) SaffronOrange.copy(alpha = 0.65f) else Color.Transparent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                showEmptyHint = false
                                focusManager.clearFocus()
                                onQuestionChange(queryText)
                                onSubmitQuestion(queryText)
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) OnSaffronContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Live Answer Highlight Card directly below input (hidden until user asks!)
            if (smartAnswer.question.isBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ask anything or tap a quick button above to see live earnings, Drawer, My Bank, AEPS pool, or pending customer reminders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else Surface(
                shape = RoundedCornerShape(16.dp),
                color = accentBg.copy(alpha = if (pulsing) 0.95f else 0.62f),
                border = BorderStroke(
                    width = if (pulsing) 2.dp else 1.dp,
                    color = if (pulsing) accent else accent.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = answerScale
                        scaleY = answerScale
                    }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (smartAnswer.question.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = "You asked: \"${smartAnswer.question}\"",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = PlusJakartaFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = smartAnswer.headlineLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = accentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (smartAnswer.action != SmartAnswerAction.NONE && smartAnswer.actionLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = accent.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { onAnswerAction(smartAnswer.action) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = smartAnswer.actionLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accentText,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = smartAnswer.headlineValue,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = smartAnswer.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                        lineHeight = 17.sp
                    )

                    if (smartAnswer.metrics.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                smartAnswer.metrics.forEachIndexed { idx, m ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = m.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = PlusJakartaFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = m.value,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (idx < smartAnswer.metrics.lastIndex) {
                                        VerticalDivider(
                                            modifier = Modifier.fillMaxHeight(),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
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
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Earnings Report",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = selectedPeriod.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onShareDayEnd,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Share", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Compact full-width period selector (1D 1W 1M 3M 6M 1Y All — zero scrolling!)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    EarningsPeriod.entries.forEach { period ->
                        val selected = selectedPeriod == period
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (selected) 1.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPeriod(period) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = period.compactPillLabel(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Hero Earnings vs Net Profit split cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportHeroTile(
                    label = "Total Earnings",
                    value = fmt(report.totalEarnings),
                    subtitle = "${report.posBillsCount + report.directServiceCount} transactions",
                    valueColor = EmeraldGreenDeep,
                    bgColor = EmeraldContainer.copy(alpha = 0.75f),
                    borderColor = EmeraldGreen.copy(alpha = 0.28f),
                    modifier = Modifier.weight(1f)
                )
                val profitPositive = report.netProfitAfterExpenses >= 0
                ReportHeroTile(
                    label = "Net Profit",
                    value = fmt(report.netProfitAfterExpenses),
                    subtitle = "After ${fmt(report.totalExpenses)} exp",
                    valueColor = if (profitPositive) OnSaffronContainer else ZomatoCrimson,
                    bgColor = if (profitPositive) SaffronContainer.copy(alpha = 0.85f) else CrimsonContainer.copy(alpha = 0.8f),
                    borderColor = if (profitPositive) SaffronOrange.copy(alpha = 0.28f) else ZomatoCrimson.copy(alpha = 0.28f),
                    modifier = Modifier.weight(1f)
                )
            }

            // Visual proportional breakdown bar (POS vs Direct vs Expenses)
            EarningsDistributionBar(
                posSales = report.posSalesRevenue,
                directEarnings = report.directServiceEarnings,
                expenses = report.totalExpenses
            )

            // Clean 2×3 Ledger Summary Grid (replaces dull 8-row text wall!)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("POS Sales", fmt(report.posSalesRevenue), "${report.posBillsCount} bills", EmeraldGreen, Modifier.weight(1f))
                    MiniMetricTile("Direct / Service", fmt(report.directServiceEarnings), "${report.directServiceCount} entries", BankBlue, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("Debt Recovered", fmt(report.debtRecovered), "Collected", EmeraldGreen, Modifier.weight(1f))
                    MiniMetricTile("Debt Given", fmt(report.debtGiven), "New Udhaar", ZomatoCrimson, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("Expenses", fmt(report.totalExpenses), "Shop spend", ZomatoCrimson, Modifier.weight(1f))
                    MiniMetricTile("Change Returned", fmt(report.totalChangeReturned), "${report.changeTransactionsCount}x notes", WarmGold, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("AEPS Cash Given", fmt(report.aepsWithdrawalTotal), "${report.aepsCount}x withdrawals", BankBlue, Modifier.weight(1f))
                    MiniMetricTile("AEPS Fee Earned", fmt(report.aepsCommission), "In income", EmeraldGreen, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ReportHeroTile(
    label: String,
    value: String,
    subtitle: String,
    valueColor: Color,
    bgColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = PlusJakartaFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EarningsDistributionBar(
    posSales: Double,
    directEarnings: Double,
    expenses: Double
) {
    val total = (posSales + directEarnings + expenses).coerceAtLeast(0.0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            if (total <= 0.01) {
                drawRoundRect(
                    color = Color(0xFFE2E8F0),
                    size = size,
                    cornerRadius = radius
                )
            } else {
                var x = 0f
                val gap = 3.dp.toPx()
                val segments = listOf(
                    posSales to EmeraldGreen,
                    directEarnings to BankBlue,
                    expenses to ZomatoCrimson
                ).filter { it.first > 0.01 }
                val totalGaps = (segments.size - 1).coerceAtLeast(0) * gap
                val usableW = (size.width - totalGaps).coerceAtLeast(1f)
                segments.forEachIndexed { idx, (amt, color) ->
                    val segW = if (idx == segments.lastIndex) {
                        (size.width - x).coerceAtLeast(4f)
                    } else {
                        ((amt / total) * usableW).toFloat().coerceAtLeast(6f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, 0f),
                        size = Size(segW.coerceAtMost(size.width - x), size.height),
                        cornerRadius = radius
                    )
                    x += segW + gap
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LegendDot("POS Sales", EmeraldGreen)
            LegendDot("Direct", BankBlue)
            LegendDot("Expenses", ZomatoCrimson)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniMetricTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sub,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }
        }
    }
}

private data class QuickActionSpec(
    val type: MoneyFlowType,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val bg: Color
)

@Composable
private fun QuickMoneyActionGrid(
    onOpenMoneyEntry: (MoneyFlowType) -> Unit,
    onOpenDailyOpening: () -> Unit
) {
    val actions = remember {
        listOf(
            QuickActionSpec(MoneyFlowType.SALE_EARNING, "Sale / Earned", Icons.Rounded.PointOfSale, EmeraldGreenDeep, EmeraldContainer),
            QuickActionSpec(MoneyFlowType.AEPS_WITHDRAWAL, "AEPS Withdraw", Icons.Rounded.Fingerprint, BankBlue, BankBlueContainer),
            QuickActionSpec(MoneyFlowType.OPENING_BALANCE, "Start Day", Icons.Rounded.WbSunny, SaffronOrange, SaffronContainer),
            QuickActionSpec(MoneyFlowType.EXPENSE, "Expense", Icons.Rounded.Remove, ZomatoCrimson, CrimsonContainer),
            QuickActionSpec(MoneyFlowType.TRANSFER, "Transfer", Icons.Rounded.SwapHoriz, SaffronOrange, SaffronContainer),
            QuickActionSpec(MoneyFlowType.NOTE_EXCHANGE, "Break Note", Icons.Rounded.CurrencyExchange, WarmGold, SaffronContainer)
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { spec ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 78.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (spec.type == MoneyFlowType.OPENING_BALANCE) onOpenDailyOpening()
                                else onOpenMoneyEntry(spec.type)
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(spec.bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = null,
                                    tint = spec.tint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = spec.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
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

@Composable
private fun CashbookSummaryStrip(
    balances: AccountBalances,
    selectedFilter: MoneyFilter,
    onSelectFilter: (MoneyFilter) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selectedFilter == MoneyFilter.DRAWER) SaffronContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedFilter == MoneyFilter.DRAWER) SaffronOrange.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectFilter(if (selectedFilter == MoneyFilter.DRAWER) MoneyFilter.ALL else MoneyFilter.DRAWER)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Payments, contentDescription = null, tint = SaffronOrange, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Drawer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            BarcodeAndReceiptUtils.formatRupees(balances.drawerBalance),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selectedFilter == MoneyFilter.BANK) BankBlueContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedFilter == MoneyFilter.BANK) BankBlue.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectFilter(if (selectedFilter == MoneyFilter.BANK) MoneyFilter.ALL else MoneyFilter.BANK)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = BankBlue, modifier = Modifier.size(20.dp))
                    Column {
                        Text("My Bank (No AEPS)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            BarcodeAndReceiptUtils.formatRupees(balances.bankBalance),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selectedFilter == MoneyFilter.AEPS) AepsTealContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedFilter == MoneyFilter.AEPS) AepsTeal.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectFilter(if (selectedFilter == MoneyFilter.AEPS) MoneyFilter.ALL else MoneyFilter.AEPS)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = AepsTeal, modifier = Modifier.size(20.dp))
                    Column {
                        Text("AEPS Cash", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            BarcodeAndReceiptUtils.formatRupees(balances.aepsCashBalance),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AepsTeal
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selectedFilter == MoneyFilter.AEPS) AepsIndigoContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedFilter == MoneyFilter.AEPS) AepsIndigo.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectFilter(if (selectedFilter == MoneyFilter.AEPS) MoneyFilter.ALL else MoneyFilter.AEPS)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = AepsIndigo, modifier = Modifier.size(20.dp))
                    Column {
                        Text("AEPS Bank", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            BarcodeAndReceiptUtils.formatRupees(balances.aepsBankBalance),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AepsIndigo
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MoneyFilter.entries.forEach { filter ->
                val selected = selectedFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

@Composable
private fun HisabEmptyStateCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
            }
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
    val isAdvance = summary.currentBalance < -0.01
    val accentBarColor = when {
        summary.isReminderOverdue -> ZomatoCrimson
        summary.isReminderToday -> SaffronOrange
        summary.hasPendingBalance -> ZomatoCrimson.copy(alpha = 0.55f)
        else -> EmeraldGreen
    }
    val statusBg = when {
        summary.hasPendingBalance -> CrimsonContainer
        else -> EmeraldContainer
    }
    val statusColor = when {
        summary.hasPendingBalance -> ZomatoCrimson
        else -> EmeraldGreenDeep
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        border = BorderStroke(
            1.dp,
            when {
                summary.isReminderOverdue -> ZomatoCrimson.copy(alpha = 0.35f)
                summary.isReminderToday -> SaffronOrange.copy(alpha = 0.38f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenProfile)
            .testTag("hisab_customer_card")
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // Left color status bar for instant scannability
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accentBarColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(statusBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = summary.initials,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(if (customer.phone.isNotBlank()) customer.phone else "No phone added")
                                append(" • ${summary.transactions.size} rec")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (isAdvance) {
                                BarcodeAndReceiptUtils.formatRupees(abs(summary.currentBalance))
                            } else {
                                BarcodeAndReceiptUtils.formatRupees(summary.currentBalance.coerceAtLeast(0.0))
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.hasPendingBalance) ZomatoCrimson else EmeraldGreenDeep
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusBg
                        ) {
                            Text(
                                text = when {
                                    summary.hasPendingBalance -> "Pending"
                                    isAdvance -> "Advance"
                                    else -> "Settled"
                                },
                                fontSize = 10.sp,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                customer.nextReminderMillis?.let { remMillis ->
                    val badgeColor = when {
                        summary.isReminderOverdue -> ZomatoCrimson
                        summary.isReminderToday -> SaffronOrange
                        else -> BankBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeColor.copy(alpha = 0.1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${if (summary.isReminderOverdue) "Overdue • " else "Reminder • "}${HisabAnalyticsEngine.formatDayMonthTime(remMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = PlusJakartaFontFamily,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Refined tonal action bar (always >= 48.dp touch target!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onQuickDebt)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "+ Debt",
                                style = MaterialTheme.typography.labelLarge,
                                color = ZomatoCrimson,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldContainer,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onQuickCollect)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Recover",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldGreenDeep,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = onQuickReminder,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(
                            Icons.Rounded.Alarm,
                            contentDescription = "Set Reminder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onCall,
                        enabled = customer.phone.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (customer.phone.isNotBlank()) BankBlueContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                    ) {
                        Icon(
                            Icons.Rounded.Call,
                            contentDescription = "Call Customer",
                            tint = if (customer.phone.isNotBlank()) BankBlue else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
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
    val isAeps = entry.flowType == MoneyFlowType.AEPS_WITHDRAWAL
    val isNeutral = entry.flowType == MoneyFlowType.TRANSFER || entry.flowType == MoneyFlowType.NOTE_EXCHANGE
    val accent = when {
        isAeps -> BankBlue
        isNeutral -> SaffronOrange
        isInflow -> EmeraldGreenDeep
        else -> ZomatoCrimson
    }
    val container = when {
        isAeps -> BankBlueContainer
        isNeutral -> SaffronContainer
        isInflow -> EmeraldContainer
        else -> CrimsonContainer
    }
    val fmt = BarcodeAndReceiptUtils::formatRupees

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 0.5.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 11.dp, bottom = 11.dp, end = if (entry.billId.isNullOrBlank()) 4.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(container),
                contentAlignment = Alignment.Center
            ) {
                val icon = when (entry.flowType) {
                    MoneyFlowType.AEPS_WITHDRAWAL -> Icons.Rounded.Fingerprint
                    MoneyFlowType.TRANSFER -> Icons.Rounded.SwapHoriz
                    MoneyFlowType.NOTE_EXCHANGE -> Icons.Rounded.CurrencyExchange
                    MoneyFlowType.SALE_EARNING -> Icons.Rounded.PointOfSale
                    MoneyFlowType.DEBT_RECOVERED -> Icons.AutoMirrored.Rounded.CallReceived
                    MoneyFlowType.EXPENSE, MoneyFlowType.DRAWER_WITHDRAWAL, MoneyFlowType.BANK_WITHDRAWAL ->
                        Icons.AutoMirrored.Rounded.CallMade
                    else -> if (entry.account == LedgerAccount.BANK) Icons.Rounded.AccountBalance else Icons.Rounded.Payments
                }
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val acctLabel = when {
                    entry.flowType == MoneyFlowType.AEPS_WITHDRAWAL -> {
                        val src = if (entry.account == LedgerAccount.DRAWER) "Drawer" else "AEPS Cash"
                        "$src → AEPS Bank"
                    }
                    entry.flowType == MoneyFlowType.TRANSFER && entry.targetAccount != null ->
                        "${entry.account.shortLabel} → ${entry.targetAccount.shortLabel}"
                    else -> entry.account.shortLabel
                }
                val badgeBg = when (entry.account) {
                    LedgerAccount.BANK -> BankBlueContainer
                    LedgerAccount.AEPS_CASH -> AepsTealContainer
                    LedgerAccount.AEPS_BANK -> AepsIndigoContainer
                    LedgerAccount.DRAWER -> MaterialTheme.colorScheme.surfaceVariant
                }
                val badgeFg = when (entry.account) {
                    LedgerAccount.BANK -> BankBlue
                    LedgerAccount.AEPS_CASH -> AepsTeal
                    LedgerAccount.AEPS_BANK -> AepsIndigo
                    LedgerAccount.DRAWER -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = acctLabel,
                            fontSize = 10.sp,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = entry.flowType.shortLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (entry.hasChangeBreakdown) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldContainer.copy(alpha = 0.8f)
                    ) {
                        Text(
                            text = if (entry.flowType == MoneyFlowType.NOTE_EXCHANGE) {
                                "Note ${fmt(entry.cashTendered)} changed • ₹0 earning"
                            } else {
                                "Note ${fmt(entry.cashTendered)} − Change ${fmt(entry.changeReturned)} = +${fmt(entry.amount)}"
                            },
                            fontSize = 11.sp,
                            fontFamily = PlusJakartaFontFamily,
                            color = OnEmeraldContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                } else if (entry.notes.isNotBlank()) {
                    val displayNotes = entry.notes
                        .replace(Regex("\\s*\\[DAY_OPEN[^]]*]"), "")
                        .trim()
                    if (displayNotes.isNotBlank()) {
                        Text(
                            text = displayNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                val signText = when {
                    entry.flowType == MoneyFlowType.OPENING_BALANCE && entry.amount <= 0.01 -> "Checked"
                    entry.flowType == MoneyFlowType.NOTE_EXCHANGE -> fmt(entry.cashTendered)
                    entry.flowType == MoneyFlowType.TRANSFER || entry.flowType == MoneyFlowType.AEPS_WITHDRAWAL -> fmt(entry.amount)
                    isInflow -> "+${fmt(entry.amount)}"
                    else -> "−${fmt(entry.amount)}"
                }
                Text(
                    text = signText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                if (!entry.billId.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "POS Bill",
                            fontSize = 10.sp,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (entry.billId.isNullOrBlank()) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete entry",
                        modifier = Modifier.size(19.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}
