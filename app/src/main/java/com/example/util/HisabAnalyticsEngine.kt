package com.example.util

import com.example.data.model.AccountBalances
import com.example.data.model.Bill
import com.example.data.model.CustomerLedgerSummary
import com.example.data.model.EarningsPeriod
import com.example.data.model.KhataCustomer
import com.example.data.model.KhataTransaction
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.data.model.MoneyLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.PeriodReport
import com.example.data.model.SmartAnswerAction
import com.example.data.model.SmartAnswerMetric
import com.example.data.model.SmartQueryAnswer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object HisabAnalyticsEngine {

    private fun roundTwo(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return kotlin.math.round(value * 100.0) / 100.0
    }

    fun startOfDayMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfDayMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun periodStartMillis(period: EarningsPeriod, nowMillis: Long = System.currentTimeMillis()): Long {
        if (period == EarningsPeriod.ALL_TIME) return 0L
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (period) {
            EarningsPeriod.TODAY -> Unit
            EarningsPeriod.WEEK -> {
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                val diff = if (dow == Calendar.SUNDAY) 6 else (dow - Calendar.MONDAY)
                cal.add(Calendar.DAY_OF_YEAR, -diff)
            }
            EarningsPeriod.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
            EarningsPeriod.QUARTER -> {
                val month = cal.get(Calendar.MONTH)
                cal.set(Calendar.MONTH, (month / 3) * 3)
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
            EarningsPeriod.HALF_YEAR -> {
                cal.add(Calendar.MONTH, -5)
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
            EarningsPeriod.YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
            }
            EarningsPeriod.ALL_TIME -> return 0L
        }
        return cal.timeInMillis
    }

    fun computeCustomerSummaries(
        customers: List<KhataCustomer>,
        transactions: List<KhataTransaction>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CustomerLedgerSummary> {
        val txByCustomer = transactions.groupBy { it.customerId }
        val todayStart = startOfDayMillis(nowMillis)
        val todayEnd = endOfDayMillis(nowMillis)

        return customers.map { customer ->
            val customerTxs = txByCustomer[customer.id].orEmpty()
                .sortedByDescending { it.occurredAtMillis }
            val totalDebt = roundTwo(customerTxs.filter { it.type.isDebt }.sumOf { it.amount })
            val totalPaid = roundTwo(customerTxs.filter { !it.type.isDebt }.sumOf { it.amount })
            val balance = roundTwo(totalDebt - totalPaid)
            val lastActivity = maxOf(
                customer.updatedAtMillis,
                customerTxs.firstOrNull()?.occurredAtMillis ?: customer.createdAtMillis
            )
            val rem = customer.nextReminderMillis
            val isOverdue = rem != null && rem < todayStart
            val isToday = rem != null && rem in todayStart..todayEnd

            CustomerLedgerSummary(
                customer = customer,
                totalDebtGiven = totalDebt,
                totalRecovered = totalPaid,
                currentBalance = balance,
                transactions = customerTxs,
                lastActivityMillis = lastActivity,
                isReminderOverdue = isOverdue,
                isReminderToday = isToday
            )
        }.sortedWith(
            compareByDescending<CustomerLedgerSummary> { it.isReminderOverdue }
                .thenByDescending { it.isReminderToday }
                .thenByDescending { it.currentBalance > 0.01 }
                .thenByDescending { it.currentBalance }
                .thenBy { it.customer.name.lowercase(Locale.ROOT) }
        )
    }

    fun computeAccountBalances(
        moneyEntries: List<MoneyLedgerEntry>,
        customerSummaries: List<CustomerLedgerSummary>,
        bills: List<Bill>,
        nowMillis: Long = System.currentTimeMillis()
    ): AccountBalances {
        var drawer = 0.0
        var bank = 0.0
        var aepsCash = 0.0
        var aepsBank = 0.0
        val todayStart = startOfDayMillis(nowMillis)
        val todayEnd = endOfDayMillis(nowMillis)
        var todayChange = 0.0
        var todayManualEarning = 0.0
        var todayAepsGiven = 0.0
        var todayAepsCount = 0
        var todayAepsCommission = 0.0
        var todayDrawerSpent = 0.0
        var latestOpeningEntry: MoneyLedgerEntry? = null

        fun addToAccount(account: LedgerAccount, delta: Double) {
            when (account) {
                LedgerAccount.DRAWER -> drawer += delta
                LedgerAccount.BANK -> bank += delta
                LedgerAccount.AEPS_CASH -> aepsCash += delta
                LedgerAccount.AEPS_BANK -> aepsBank += delta
            }
        }

        for (entry in moneyEntries) {
            val isToday = entry.occurredAtMillis in todayStart..todayEnd
            if (isToday && entry.notes.contains(DAY_OPEN_TAG_PREFIX)) {
                if (latestOpeningEntry == null || entry.occurredAtMillis >= latestOpeningEntry.occurredAtMillis) {
                    latestOpeningEntry = entry
                }
            }
            when (entry.flowType) {
                MoneyFlowType.SALE_EARNING -> {
                    val netIn = if (entry.cashTendered >= entry.amount && entry.cashTendered > 0.0) {
                        (entry.cashTendered - entry.changeReturned).coerceAtLeast(0.0)
                    } else {
                        entry.amount
                    }
                    addToAccount(entry.account, netIn)
                    if (entry.occurredAtMillis >= todayStart) {
                        todayChange += entry.changeReturned
                        if (entry.billId.isNullOrBlank() && entry.countsAsEarning) {
                            todayManualEarning += entry.amount
                            if (entry.id.startsWith(AEPS_FEE_ID_PREFIX)) {
                                todayAepsCommission += entry.amount
                            }
                        }
                    }
                }
                MoneyFlowType.DRAWER_DEPOSIT,
                MoneyFlowType.BANK_DEPOSIT,
                MoneyFlowType.OPENING_BALANCE,
                MoneyFlowType.DEBT_RECOVERED -> {
                    addToAccount(entry.account, entry.amount)
                }
                MoneyFlowType.DRAWER_WITHDRAWAL,
                MoneyFlowType.BANK_WITHDRAWAL,
                MoneyFlowType.DEBT_GIVEN,
                MoneyFlowType.EXPENSE -> {
                    addToAccount(entry.account, -entry.amount)
                    if (entry.account == LedgerAccount.DRAWER && isToday && !entry.notes.contains(DAY_OPEN_TAG_PREFIX)) {
                        todayDrawerSpent += entry.amount
                    }
                }
                MoneyFlowType.TRANSFER -> {
                    addToAccount(entry.account, -entry.amount)
                    val dest = entry.targetAccount ?: defaultOppositeAccount(entry.account)
                    addToAccount(dest, entry.amount)
                }
                MoneyFlowType.AEPS_WITHDRAWAL -> {
                    // AEPS cash payout comes from AEPS Cash (default) or Shop Drawer if explicitly chosen,
                    // and ALWAYS credits AEPS Bank/Wallet — NEVER mixes into personal My Bank/UPI!
                    val sourceCash = if (entry.account == LedgerAccount.DRAWER) {
                        LedgerAccount.DRAWER
                    } else {
                        LedgerAccount.AEPS_CASH
                    }
                    addToAccount(sourceCash, -entry.amount)
                    addToAccount(LedgerAccount.AEPS_BANK, entry.amount)
                    if (isToday) {
                        todayAepsGiven += entry.amount
                        todayAepsCount += 1
                    }
                }
                MoneyFlowType.NOTE_EXCHANGE -> {
                    if (entry.occurredAtMillis >= todayStart) {
                        todayChange += entry.changeReturned
                    }
                }
            }
        }

        val parsedOpening = latestOpeningEntry?.let { parseDayOpenSnapshot(it.notes) }

        val todayPosEarning = bills
            .filter { (it.createdAt?.toDate()?.time ?: 0L) >= todayStart }
            .sumOf { it.finalTotal }

        val pendingDebt = roundTwo(customerSummaries.sumOf { it.currentBalance.coerceAtLeast(0.0) })
        val totalRecovered = roundTwo(customerSummaries.sumOf { it.totalRecovered })
        val overdueCount = customerSummaries.count { it.isReminderOverdue }
        val dueTodayCount = customerSummaries.count { it.isReminderToday }

        return AccountBalances(
            drawerBalance = roundTwo(drawer),
            bankBalance = roundTwo(bank),
            aepsCashBalance = roundTwo(aepsCash),
            aepsBankBalance = roundTwo(aepsBank),
            totalPendingDebt = pendingDebt,
            totalRecoveredAllTime = totalRecovered,
            todayEarning = roundTwo(todayPosEarning + todayManualEarning),
            todayChangeReturned = roundTwo(todayChange),
            todayAepsGiven = roundTwo(todayAepsGiven),
            todayAepsCount = todayAepsCount,
            todayAepsCommission = roundTwo(todayAepsCommission),
            todayDrawerSpent = roundTwo(todayDrawerSpent),
            todayOpeningDrawer = parsedOpening?.drawer?.let { roundTwo(it) },
            todayOpeningBank = parsedOpening?.bank?.let { roundTwo(it) },
            todayOpeningAepsCash = parsedOpening?.aepsCash?.let { roundTwo(it) },
            todayOpeningAepsBank = parsedOpening?.aepsBank?.let { roundTwo(it) },
            hasTodayOpeningSnapshot = parsedOpening != null,
            overdueRemindersCount = overdueCount,
            dueTodayRemindersCount = dueTodayCount
        )
    }

    fun defaultOppositeAccount(account: LedgerAccount): LedgerAccount = when (account) {
        LedgerAccount.DRAWER -> LedgerAccount.BANK
        LedgerAccount.BANK -> LedgerAccount.DRAWER
        LedgerAccount.AEPS_CASH -> LedgerAccount.DRAWER
        LedgerAccount.AEPS_BANK -> LedgerAccount.BANK
    }

    fun computePeriodReport(
        period: EarningsPeriod,
        bills: List<Bill>,
        moneyEntries: List<MoneyLedgerEntry>,
        khataTransactions: List<KhataTransaction>,
        nowMillis: Long = System.currentTimeMillis()
    ): PeriodReport {
        val start = periodStartMillis(period, nowMillis)
        val periodBills = bills.filter { (it.createdAt?.toDate()?.time ?: 0L) >= start }
        val periodMoney = moneyEntries.filter { it.occurredAtMillis >= start }
        val periodTx = khataTransactions.filter { it.occurredAtMillis >= start }

        val posSales = roundTwo(periodBills.sumOf { it.finalTotal })
        val posProfit = roundTwo(periodBills.sumOf { it.netProfit })

        val directServiceEntries = periodMoney.filter {
            it.flowType == MoneyFlowType.SALE_EARNING && it.billId.isNullOrBlank() && it.countsAsEarning
        }
        val directEarnings = roundTwo(directServiceEntries.sumOf { it.amount })

        val expenses = roundTwo(
            periodMoney.filter { it.flowType == MoneyFlowType.EXPENSE }.sumOf { it.amount }
        )
        val cashIn = roundTwo(
            periodMoney.filter {
                it.account == LedgerAccount.DRAWER &&
                    (it.flowType == MoneyFlowType.DRAWER_DEPOSIT || it.flowType == MoneyFlowType.OPENING_BALANCE)
            }.sumOf { it.amount }
        )
        val cashOut = roundTwo(
            periodMoney.filter {
                it.account == LedgerAccount.DRAWER && it.flowType == MoneyFlowType.DRAWER_WITHDRAWAL
            }.sumOf { it.amount }
        )
        val bankIn = roundTwo(
            periodMoney.filter {
                (it.account == LedgerAccount.BANK &&
                    (it.flowType == MoneyFlowType.BANK_DEPOSIT || it.flowType == MoneyFlowType.OPENING_BALANCE)) ||
                    (it.flowType == MoneyFlowType.TRANSFER && it.targetAccount == LedgerAccount.BANK)
            }.sumOf { it.amount }
        )
        val bankOut = roundTwo(
            periodMoney.filter {
                (it.account == LedgerAccount.BANK && it.flowType == MoneyFlowType.BANK_WITHDRAWAL) ||
                    (it.flowType == MoneyFlowType.TRANSFER && it.account == LedgerAccount.BANK)
            }.sumOf { it.amount }
        )

        val aepsEntries = periodMoney.filter { it.flowType == MoneyFlowType.AEPS_WITHDRAWAL }
        val aepsTotal = roundTwo(aepsEntries.sumOf { it.amount })
        val aepsCommission = roundTwo(
            periodMoney.filter {
                it.id.startsWith(AEPS_FEE_ID_PREFIX) && it.flowType == MoneyFlowType.SALE_EARNING
            }.sumOf { it.amount }
        )

        val changeEntries = periodMoney.filter { it.changeReturned > 0.01 }
        val totalChange = roundTwo(changeEntries.sumOf { it.changeReturned })

        val debtGiven = roundTwo(periodTx.filter { it.type.isDebt }.sumOf { it.amount })
        val debtRecovered = roundTwo(periodTx.filter { !it.type.isDebt }.sumOf { it.amount })

        val totalEarnings = roundTwo(posSales + directEarnings)
        val netProfitAfterExpenses = roundTwo(posProfit + directEarnings - expenses)

        return PeriodReport(
            period = period,
            totalEarnings = totalEarnings,
            posSalesRevenue = posSales,
            posBillsCount = periodBills.size,
            posNetProfit = posProfit,
            directServiceEarnings = directEarnings,
            directServiceCount = directServiceEntries.size,
            debtGiven = debtGiven,
            debtRecovered = debtRecovered,
            totalExpenses = expenses,
            cashPutInDrawer = cashIn,
            cashTakenOut = cashOut,
            bankDeposits = bankIn,
            bankWithdrawals = bankOut,
            changeTransactionsCount = changeEntries.size,
            totalChangeReturned = totalChange,
            aepsWithdrawalTotal = aepsTotal,
            aepsCount = aepsEntries.size,
            aepsCommission = aepsCommission,
            netProfitAfterExpenses = netProfitAfterExpenses
        )
    }

    private fun computeRangeReport(
        label: String,
        shortLabel: String,
        startMillis: Long,
        endMillis: Long,
        bills: List<Bill>,
        moneyEntries: List<MoneyLedgerEntry>,
        khataTransactions: List<KhataTransaction>
    ): PeriodReport {
        val periodBills = bills.filter {
            val t = it.createdAt?.toDate()?.time ?: 0L
            t in startMillis..endMillis
        }
        val periodMoney = moneyEntries.filter { it.occurredAtMillis in startMillis..endMillis }
        val periodTx = khataTransactions.filter { it.occurredAtMillis in startMillis..endMillis }

        val posSales = roundTwo(periodBills.sumOf { it.finalTotal })
        val posProfit = roundTwo(periodBills.sumOf { it.netProfit })
        val directServiceEntries = periodMoney.filter {
            it.flowType == MoneyFlowType.SALE_EARNING && it.billId.isNullOrBlank() && it.countsAsEarning
        }
        val directEarnings = roundTwo(directServiceEntries.sumOf { it.amount })
        val expenses = roundTwo(periodMoney.filter { it.flowType == MoneyFlowType.EXPENSE }.sumOf { it.amount })
        val cashIn = roundTwo(
            periodMoney.filter {
                it.account == LedgerAccount.DRAWER &&
                    (it.flowType == MoneyFlowType.DRAWER_DEPOSIT || it.flowType == MoneyFlowType.OPENING_BALANCE)
            }.sumOf { it.amount }
        )
        val cashOut = roundTwo(
            periodMoney.filter {
                it.account == LedgerAccount.DRAWER && it.flowType == MoneyFlowType.DRAWER_WITHDRAWAL
            }.sumOf { it.amount }
        )
        val bankIn = roundTwo(
            periodMoney.filter {
                (it.account == LedgerAccount.BANK &&
                    (it.flowType == MoneyFlowType.BANK_DEPOSIT || it.flowType == MoneyFlowType.OPENING_BALANCE)) ||
                    (it.flowType == MoneyFlowType.TRANSFER && it.targetAccount == LedgerAccount.BANK)
            }.sumOf { it.amount }
        )
        val bankOut = roundTwo(
            periodMoney.filter {
                (it.account == LedgerAccount.BANK && it.flowType == MoneyFlowType.BANK_WITHDRAWAL) ||
                    (it.flowType == MoneyFlowType.TRANSFER && it.account == LedgerAccount.BANK)
            }.sumOf { it.amount }
        )
        val aepsEntries = periodMoney.filter { it.flowType == MoneyFlowType.AEPS_WITHDRAWAL }
        val aepsTotal = roundTwo(aepsEntries.sumOf { it.amount })
        val aepsCommission = roundTwo(
            periodMoney.filter {
                it.id.startsWith(AEPS_FEE_ID_PREFIX) && it.flowType == MoneyFlowType.SALE_EARNING
            }.sumOf { it.amount }
        )
        val changeEntries = periodMoney.filter { it.changeReturned > 0.01 }
        val totalChange = roundTwo(changeEntries.sumOf { it.changeReturned })
        val debtGiven = roundTwo(periodTx.filter { it.type.isDebt }.sumOf { it.amount })
        val debtRecovered = roundTwo(periodTx.filter { !it.type.isDebt }.sumOf { it.amount })

        return PeriodReport(
            period = EarningsPeriod.TODAY,
            totalEarnings = roundTwo(posSales + directEarnings),
            posSalesRevenue = posSales,
            posBillsCount = periodBills.size,
            posNetProfit = posProfit,
            directServiceEarnings = directEarnings,
            directServiceCount = directServiceEntries.size,
            debtGiven = debtGiven,
            debtRecovered = debtRecovered,
            totalExpenses = expenses,
            cashPutInDrawer = cashIn,
            cashTakenOut = cashOut,
            bankDeposits = bankIn,
            bankWithdrawals = bankOut,
            changeTransactionsCount = changeEntries.size,
            totalChangeReturned = totalChange,
            aepsWithdrawalTotal = aepsTotal,
            aepsCount = aepsEntries.size,
            aepsCommission = aepsCommission,
            netProfitAfterExpenses = roundTwo(posProfit + directEarnings - expenses)
        )
    }

    private fun detectRelativeRange(
        q: String,
        nowMillis: Long
    ): Triple<String, String, Pair<Long, Long>>? {
        if (q.contains("yesterday") || q.contains("kal ") || q == "kal") {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -1)
            }
            return Triple("Yesterday", "Yesterday", startOfDayMillis(cal.timeInMillis) to endOfDayMillis(cal.timeInMillis))
        }
        if (q.contains("last week") || q.contains("previous week") || q.contains("pichle haft")) {
            val thisWeekStart = periodStartMillis(EarningsPeriod.WEEK, nowMillis)
            val start = Calendar.getInstance().apply {
                timeInMillis = thisWeekStart
                add(Calendar.DAY_OF_YEAR, -7)
            }.timeInMillis
            val end = thisWeekStart - 1L
            return Triple("Last Week", "Last Wk", start to end)
        }
        if (q.contains("last month") || q.contains("previous month") || q.contains("pichle mahin")) {
            val thisMonthStart = periodStartMillis(EarningsPeriod.MONTH, nowMillis)
            val start = Calendar.getInstance().apply {
                timeInMillis = thisMonthStart
                add(Calendar.MONTH, -1)
            }.timeInMillis
            val end = thisMonthStart - 1L
            return Triple("Last Month", "Last Mo", start to end)
        }
        return null
    }

    fun answerQuestion(
        rawQuery: String,
        bills: List<Bill>,
        moneyEntries: List<MoneyLedgerEntry>,
        khataTransactions: List<KhataTransaction>,
        customerSummaries: List<CustomerLedgerSummary>,
        balances: AccountBalances,
        nowMillis: Long = System.currentTimeMillis()
    ): SmartQueryAnswer {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        val fmt = BarcodeAndReceiptUtils::formatRupees

        // 0A. Exact Full Customer Name Lookup first (prevents short names like "Aps" shadowing AEPS!)
        val exactCustomerMatch = if (q.length >= 3) {
            customerSummaries.firstOrNull { summary ->
                val full = summary.customer.name.trim().lowercase(Locale.ROOT)
                full.length >= 3 && q.contains(full)
            }
        } else null
        if (exactCustomerMatch != null) {
            return buildCustomerAnswer(rawQuery, exactCustomerMatch, fmt)
        }

        // 0B. AEPS / EPS / APS / Aadhaar Cash Withdrawal query
        if (q.contains("aeps") || q.contains("eps") || q.contains("aps") || q.contains("aadhaar") || q.contains("aadhar") ||
            q.contains("mini atm") || q.contains("micro atm") || q.contains("csp") ||
            q.contains("thumb") || q.contains("fingerprint") || q.contains("cash given")
        ) {
            val relative = detectRelativeRange(q, nowMillis)
            val period = detectPeriod(q) ?: EarningsPeriod.TODAY
            val (label, report) = if (relative != null) {
                val (rLabel, _, bounds) = relative
                rLabel to computeRangeReport(rLabel, rLabel, bounds.first, bounds.second, bills, moneyEntries, khataTransactions)
            } else {
                period.label to computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
            }
            return SmartQueryAnswer(
                question = rawQuery.ifBlank { "AEPS cash & bank status?" },
                headlineLabel = "AEPS POOL • ${fmt(balances.totalAepsPool)} (${label.uppercase(Locale.ROOT)})",
                headlineValue = fmt(report.aepsWithdrawalTotal),
                summary = "${report.aepsCount} AEPS payout(s) today. AEPS Cash: ${fmt(balances.aepsCashBalance)}, AEPS Bank: ${fmt(balances.aepsBankBalance)}. Separate from My Bank (${fmt(balances.bankBalance)}). Fee earned: ${fmt(report.aepsCommission)}.",
                metrics = listOf(
                    SmartAnswerMetric("AEPS Cash", fmt(balances.aepsCashBalance)),
                    SmartAnswerMetric("AEPS Bank", fmt(balances.aepsBankBalance)),
                    SmartAnswerMetric("AEPS Fee", fmt(report.aepsCommission))
                ),
                action = SmartAnswerAction.OPEN_DRAWER_BANK,
                actionLabel = "View AEPS Ledger",
                isPositive = true
            )
        }

        // 0C. Morning / Daily Opening Balance query
        if (q.contains("opening") || q.contains("morning") || q.contains("start day") ||
            q.contains("started") || q.contains("begin")
        ) {
            return if (balances.hasTodayOpeningSnapshot) {
                val openDrawer = balances.todayOpeningDrawer ?: 0.0
                val openBank = balances.todayOpeningBank ?: 0.0
                val openAepsCash = balances.todayOpeningAepsCash ?: 0.0
                val openAepsBank = balances.todayOpeningAepsBank ?: 0.0
                SmartQueryAnswer(
                    question = rawQuery.ifBlank { "Today opening balance?" },
                    headlineLabel = "TODAY MORNING OPENING",
                    headlineValue = fmt(roundTwo(openDrawer + openBank + openAepsCash + openAepsBank)),
                    summary = "Shop: Drawer ${fmt(openDrawer)} + My Bank ${fmt(openBank)}. AEPS: Cash ${fmt(openAepsCash)} + AEPS Bank ${fmt(openAepsBank)}.",
                    metrics = listOf(
                        SmartAnswerMetric("Open Drawer", fmt(openDrawer)),
                        SmartAnswerMetric("Open My Bank", fmt(openBank)),
                        SmartAnswerMetric("Open AEPS", fmt(roundTwo(openAepsCash + openAepsBank)))
                    ),
                    action = SmartAnswerAction.OPEN_DRAWER_BANK,
                    actionLabel = "Open Cashbook",
                    isPositive = true
                )
            } else {
                SmartQueryAnswer(
                    question = rawQuery.ifBlank { "Today opening balance?" },
                    headlineLabel = "OPENING NOT SET TODAY",
                    headlineValue = fmt(balances.totalAllFunds),
                    summary = "Shop: Drawer ${fmt(balances.drawerBalance)} + My Bank ${fmt(balances.bankBalance)}. AEPS: Cash ${fmt(balances.aepsCashBalance)} + AEPS Bank ${fmt(balances.aepsBankBalance)}. Tap 'Start My Day' to confirm.",
                    metrics = listOf(
                        SmartAnswerMetric("Drawer Now", fmt(balances.drawerBalance)),
                        SmartAnswerMetric("My Bank Now", fmt(balances.bankBalance)),
                        SmartAnswerMetric("AEPS Pool", fmt(balances.totalAepsPool))
                    ),
                    action = SmartAnswerAction.OPEN_DRAWER_BANK,
                    actionLabel = "Open Cashbook",
                    isPositive = true
                )
            }
        }

        // 0. Total Money / Net Worth / Combined Position query
        if (q.contains("total money") || q.contains("total balance") || q.contains("net worth") ||
            q.contains("kitna paisa") || q.contains("sab mila") || q.contains("all money") ||
            q.contains("total funds") || (q.contains("cash") && q.contains("bank"))
        ) {
            val shopTotal = balances.totalCashAndBank
            val aepsTotal = balances.totalAepsPool
            val allLiquid = balances.totalAllFunds
            return SmartQueryAnswer(
                question = rawQuery.ifBlank { "What is my total money?" },
                headlineLabel = "ALL MONEY (SHOP + AEPS)",
                headlineValue = fmt(allLiquid),
                summary = "Shop: Drawer ${fmt(balances.drawerBalance)} + My Bank ${fmt(balances.bankBalance)} = ${fmt(shopTotal)}. AEPS (separate): Cash ${fmt(balances.aepsCashBalance)} + AEPS Bank ${fmt(balances.aepsBankBalance)} = ${fmt(aepsTotal)}. Pending Udhaar: ${fmt(balances.totalPendingDebt)}.",
                metrics = listOf(
                    SmartAnswerMetric("Shop Total", fmt(shopTotal)),
                    SmartAnswerMetric("AEPS Pool", fmt(aepsTotal)),
                    SmartAnswerMetric("Pending Udhaar", fmt(balances.totalPendingDebt))
                ),
                action = SmartAnswerAction.OPEN_DRAWER_BANK,
                actionLabel = "Open Cashbook",
                isPositive = allLiquid >= 0.0
            )
        }

        // 1. Drawer / Cash / Galla / Change query
        if (q.contains("drawer") || q.contains("galla") || q.contains("khulla") ||
            q.contains("change") || (q.contains("cash") && !q.contains("bank") && !q.contains("earn"))
        ) {
            val isChangeFocus = q.contains("change") || q.contains("khulla")
            val period = detectPeriod(q) ?: EarningsPeriod.TODAY
            val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
            val periodHeading = if (period == EarningsPeriod.TODAY) "TODAY" else period.shortLabel.uppercase(Locale.ROOT)
            return if (isChangeFocus) {
                SmartQueryAnswer(
                    question = rawQuery.ifBlank { "Change given ${period.label.lowercase(Locale.ROOT)}?" },
                    headlineLabel = "CHANGE RETURNED ($periodHeading)",
                    headlineValue = fmt(report.totalChangeReturned),
                    summary = "${report.changeTransactionsCount} change transaction(s) recorded (${period.label}). Your current cash drawer balance reflects every note taken and change returned.",
                    metrics = listOf(
                        SmartAnswerMetric("Drawer Cash", fmt(balances.drawerBalance)),
                        SmartAnswerMetric("${period.shortLabel} Earning", fmt(report.totalEarnings)),
                        SmartAnswerMetric("Cash Put In", fmt(report.cashPutInDrawer))
                    ),
                    action = SmartAnswerAction.OPEN_DRAWER_BANK,
                    actionLabel = "Open Drawer & Bank"
                )
            } else {
                SmartQueryAnswer(
                    question = rawQuery.ifBlank { "How much cash is in my drawer?" },
                    headlineLabel = "CASH IN DRAWER (GALLA)",
                    headlineValue = fmt(balances.drawerBalance),
                    summary = "Calculated live from cash put into shop, cash sales (after change returned), debt recovered in cash, bank transfers, and expenses.",
                    metrics = listOf(
                        SmartAnswerMetric("Bank / UPI", fmt(balances.bankBalance)),
                        SmartAnswerMetric("Change ($periodHeading)", fmt(report.totalChangeReturned)),
                        SmartAnswerMetric("Cash In (${period.shortLabel})", fmt(report.cashPutInDrawer))
                    ),
                    action = SmartAnswerAction.OPEN_DRAWER_BANK,
                    actionLabel = "View Drawer Ledger"
                )
            }
        }

        // 2. Personal Bank / UPI balance query (NEVER includes AEPS!)
        if (q.contains("bank") || q.contains("upi") || q.contains("online")) {
            val period = detectPeriod(q) ?: EarningsPeriod.MONTH
            val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
            return SmartQueryAnswer(
                question = rawQuery.ifBlank { "How much money is in my bank?" },
                headlineLabel = "MY BANK / UPI (EXCL. AEPS)",
                headlineValue = fmt(balances.bankBalance),
                summary = "Only your personal/shop Bank & UPI (${period.label}: In ${fmt(report.bankDeposits)}, Out ${fmt(report.bankWithdrawals)}). AEPS Bank is separate: ${fmt(balances.aepsBankBalance)}.",
                metrics = listOf(
                    SmartAnswerMetric("Cash Drawer", fmt(balances.drawerBalance)),
                    SmartAnswerMetric("Shop Total", fmt(balances.totalCashAndBank)),
                    SmartAnswerMetric("AEPS Separate", fmt(balances.totalAepsPool))
                ),
                action = SmartAnswerAction.OPEN_DRAWER_BANK,
                actionLabel = "Open Bank Ledger"
            )
        }

        // 3. Overdue / Reminders / Who to call query
        if (q.contains("remind") || q.contains("overdue") || q.contains("call") || q.contains("follow")) {
            val dueCustomers = customerSummaries.filter { it.isReminderOverdue || it.isReminderToday }
            val dueSum = dueCustomers.sumOf { it.currentBalance.coerceAtLeast(0.0) }
            val topNames = dueCustomers.take(3).joinToString(", ") { it.customer.name }
            return SmartQueryAnswer(
                question = rawQuery.ifBlank { "Who should I call today?" },
                headlineLabel = "DUE REMINDERS TO CALL",
                headlineValue = "${dueCustomers.size} customer${if (dueCustomers.size == 1) "" else "s"}",
                summary = if (dueCustomers.isEmpty()) {
                    "No overdue or today's call reminders right now. You are all caught up!"
                } else {
                    "Pending from them: ${fmt(dueSum)}. Priority: $topNames"
                },
                metrics = listOf(
                    SmartAnswerMetric("Overdue", "${balances.overdueRemindersCount}"),
                    SmartAnswerMetric("Due Today", "${balances.dueTodayRemindersCount}"),
                    SmartAnswerMetric("Total Receivable", fmt(balances.totalPendingDebt))
                ),
                action = SmartAnswerAction.OPEN_OVERDUE_REMINDERS,
                actionLabel = "See Reminders",
                isPositive = dueCustomers.isEmpty()
            )
        }

        // 4. Debt / Udhaar / Recovered query
        if (q.contains("debt") || q.contains("udhaar") || q.contains("udhar") ||
            q.contains("owe") || q.contains("recover") || q.contains("vasool") ||
            q.contains("baki") || q.contains("due")
        ) {
            val period = detectPeriod(q) ?: EarningsPeriod.TODAY
            val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
            val owingCustomers = customerSummaries.filter { it.currentBalance > 0.01 }
            val topOwer = owingCustomers.maxByOrNull { it.currentBalance }
            val isRecoveryFocus = q.contains("recover") || q.contains("vasool") || q.contains("collect")
            return if (isRecoveryFocus) {
                SmartQueryAnswer(
                    question = rawQuery,
                    headlineLabel = "DEBT RECOVERED (${period.shortLabel.uppercase(Locale.ROOT)})",
                    headlineValue = fmt(report.debtRecovered),
                    summary = "${period.label}: Collected ${fmt(report.debtRecovered)} from customers, while ${fmt(report.debtGiven)} new debt was given.",
                    metrics = listOf(
                        SmartAnswerMetric("Debt Given", fmt(report.debtGiven)),
                        SmartAnswerMetric("Still Pending", fmt(balances.totalPendingDebt)),
                        SmartAnswerMetric("Owing Customers", "${owingCustomers.size}")
                    ),
                    action = SmartAnswerAction.OPEN_CUSTOMERS,
                    actionLabel = "Open Customers"
                )
            } else {
                SmartQueryAnswer(
                    question = rawQuery,
                    headlineLabel = "TOTAL PENDING UDHAAR",
                    headlineValue = fmt(balances.totalPendingDebt),
                    summary = if (topOwer != null) {
                        "${owingCustomers.size} customer(s) owe you money. Highest: ${topOwer.customer.name} (${fmt(topOwer.currentBalance)})."
                    } else {
                        "Zero pending debt right now! Every customer balance is settled."
                    },
                    metrics = listOf(
                        SmartAnswerMetric("${period.shortLabel} Given", fmt(report.debtGiven)),
                        SmartAnswerMetric("${period.shortLabel} Recovered", fmt(report.debtRecovered)),
                        SmartAnswerMetric("Overdue Calls", "${balances.overdueRemindersCount}")
                    ),
                    action = SmartAnswerAction.OPEN_CUSTOMERS,
                    actionLabel = "View Profiles",
                    isPositive = balances.totalPendingDebt <= 0.01
                )
            }
        }

        // 5. Expenses query
        if (q.contains("expense") || q.contains("kharcha") || q.contains("spend") || q.contains("spent")) {
            val period = detectPeriod(q) ?: EarningsPeriod.MONTH
            val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
            return SmartQueryAnswer(
                question = rawQuery,
                headlineLabel = "EXPENSES (${period.shortLabel.uppercase(Locale.ROOT)})",
                headlineValue = fmt(report.totalExpenses),
                summary = "${period.label}: Earnings were ${fmt(report.totalEarnings)} and net profit after expenses is ${fmt(report.netProfitAfterExpenses)}.",
                metrics = listOf(
                    SmartAnswerMetric("Earnings", fmt(report.totalEarnings)),
                    SmartAnswerMetric("Net After Exp", fmt(report.netProfitAfterExpenses)),
                    SmartAnswerMetric("Drawer Cash", fmt(balances.drawerBalance))
                ),
                action = SmartAnswerAction.OPEN_DRAWER_BANK,
                actionLabel = "See Expenses",
                isPositive = report.netProfitAfterExpenses >= 0
            )
        }

        // 5B. First-name customer lookup fallback (checked after core financial intents)
        val firstNameCustomer = if (q.length >= 3) {
            customerSummaries.firstOrNull { summary ->
                val first = summary.customer.name.trim().lowercase(Locale.ROOT).split(" ").firstOrNull().orEmpty()
                first.length >= 3 && Regex("\\b${Regex.escape(first)}\\b").containsMatchIn(q)
            }
        } else null
        if (firstNameCustomer != null) {
            return buildCustomerAnswer(rawQuery, firstNameCustomer, fmt)
        }

        // 6. Period Income / Earnings / Profit / Sales query (Yesterday / Last Week / Last Month / Today / Week / Month / Quarter / 6M / Year / All)
        val relative = detectRelativeRange(q, nowMillis)
        val detectedPeriod = detectPeriod(q)
        val isProfitFocus = q.contains("profit") || q.contains("munafa") || q.contains("net") || q.contains("loss") || q.contains("nuksan")
        val hasIncomeWord = q.contains("earn") || q.contains("income") || q.contains("kamai") || q.contains("kamaya") ||
            q.contains("sale") || q.contains("revenue") || q.contains("profit") || q.contains("munafa") ||
            q.contains("how much") || q.contains("kitna") || q.contains("total") || q.contains("money") ||
            q.contains("report") || q.contains("summary")

        if (relative != null) {
            val (rLabel, _, bounds) = relative
            val report = computeRangeReport(rLabel, rLabel, bounds.first, bounds.second, bills, moneyEntries, khataTransactions)
            return if (isProfitFocus) {
                SmartQueryAnswer(
                    question = rawQuery,
                    headlineLabel = "${rLabel.uppercase(Locale.ROOT)} NET PROFIT",
                    headlineValue = fmt(report.netProfitAfterExpenses),
                    summary = "POS profit (${fmt(report.posNetProfit)}) + direct income (${fmt(report.directServiceEarnings)}) − expenses (${fmt(report.totalExpenses)}).",
                    metrics = listOf(
                        SmartAnswerMetric("Total Income", fmt(report.totalEarnings)),
                        SmartAnswerMetric("Bills", "${report.posBillsCount}"),
                        SmartAnswerMetric("Recovered", fmt(report.debtRecovered))
                    ),
                    isPositive = report.netProfitAfterExpenses >= 0
                )
            } else {
                SmartQueryAnswer(
                    question = rawQuery,
                    headlineLabel = "${rLabel.uppercase(Locale.ROOT)} TOTAL INCOME",
                    headlineValue = fmt(report.totalEarnings),
                    summary = "${report.posBillsCount} bill(s) worth ${fmt(report.posSalesRevenue)} + ${report.directServiceCount} direct entry worth ${fmt(report.directServiceEarnings)}. Change returned: ${fmt(report.totalChangeReturned)}.",
                    metrics = listOf(
                        SmartAnswerMetric("Net Profit", fmt(report.netProfitAfterExpenses)),
                        SmartAnswerMetric("Recovered", fmt(report.debtRecovered)),
                        SmartAnswerMetric("Expenses", fmt(report.totalExpenses))
                    ),
                    isPositive = report.totalEarnings >= 0.0
                )
            }
        }

        val period = detectedPeriod ?: EarningsPeriod.TODAY
        val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
        val isUnknownFallback = rawQuery.isNotBlank() && detectedPeriod == null && !hasIncomeWord
        return if (isProfitFocus) {
            SmartQueryAnswer(
                question = rawQuery.ifBlank { "${period.label} profit?" },
                headlineLabel = "${period.label.uppercase(Locale.ROOT)} NET PROFIT",
                headlineValue = fmt(report.netProfitAfterExpenses),
                summary = "POS profit (${fmt(report.posNetProfit)}) + direct earnings (${fmt(report.directServiceEarnings)}) − expenses (${fmt(report.totalExpenses)}).",
                metrics = listOf(
                    SmartAnswerMetric("Total Income", fmt(report.totalEarnings)),
                    SmartAnswerMetric("Bills", "${report.posBillsCount}"),
                    SmartAnswerMetric("Recovered", fmt(report.debtRecovered))
                ),
                isPositive = report.netProfitAfterExpenses >= 0
            )
        } else {
            SmartQueryAnswer(
                question = rawQuery.ifBlank { "How much did I earn ${period.label.lowercase(Locale.ROOT)}?" },
                headlineLabel = "${period.label.uppercase(Locale.ROOT)} TOTAL INCOME",
                headlineValue = fmt(report.totalEarnings),
                summary = if (isUnknownFallback) {
                    "Showing today's income (${report.posBillsCount} bills + ${report.directServiceCount} direct). Try asking: 'AEPS today', 'opening balance', 'yesterday income', 'last month', 'drawer', 'bank', or a customer name."
                } else {
                    "${report.posBillsCount} bill(s) worth ${fmt(report.posSalesRevenue)} + ${report.directServiceCount} direct earning(s) worth ${fmt(report.directServiceEarnings)}. Change returned: ${fmt(report.totalChangeReturned)}."
                },
                metrics = listOf(
                    SmartAnswerMetric("Net Profit", fmt(report.netProfitAfterExpenses)),
                    SmartAnswerMetric("Recovered", fmt(report.debtRecovered)),
                    SmartAnswerMetric("Drawer Cash", fmt(balances.drawerBalance))
                ),
                isPositive = true
            )
        }
    }

    private fun buildCustomerAnswer(
        rawQuery: String,
        matchedCustomer: CustomerLedgerSummary,
        fmt: (Double) -> String
    ): SmartQueryAnswer {
        val c = matchedCustomer.customer
        val isAdvance = matchedCustomer.currentBalance < -0.01
        val remText = c.nextReminderMillis?.let { " Call reminder: ${formatDayMonthTime(it)}." }.orEmpty()
        return SmartQueryAnswer(
            question = rawQuery,
            headlineLabel = if (isAdvance) "${c.name.uppercase(Locale.ROOT)} • ADVANCE CREDIT" else "${c.name.uppercase(Locale.ROOT)} • BALANCE DUE",
            headlineValue = if (isAdvance) fmt(kotlin.math.abs(matchedCustomer.currentBalance)) else fmt(matchedCustomer.currentBalance.coerceAtLeast(0.0)),
            summary = if (matchedCustomer.hasPendingBalance) {
                "${c.name} owes you ${fmt(matchedCustomer.currentBalance)} across ${matchedCustomer.transactions.size} record(s).$remText"
            } else if (isAdvance) {
                "${c.name} has ${fmt(kotlin.math.abs(matchedCustomer.currentBalance))} advance credit with your shop.$remText"
            } else {
                "${c.name} is fully settled with zero pending balance.$remText"
            },
            metrics = listOf(
                SmartAnswerMetric("Total Debt", fmt(matchedCustomer.totalDebtGiven)),
                SmartAnswerMetric("Recovered", fmt(matchedCustomer.totalRecovered)),
                SmartAnswerMetric("Records", "${matchedCustomer.transactions.size}")
            ),
            action = SmartAnswerAction.OPEN_CUSTOMERS,
            actionLabel = "Open Khata",
            isPositive = !matchedCustomer.hasPendingBalance
        )
    }

    const val AEPS_ID_PREFIX = "mled_aeps_"
    const val AEPS_FEE_ID_PREFIX = "mled_aeps_fee_"
    const val DAY_OPEN_TAG_PREFIX = "[DAY_OPEN"

    data class DayOpenSnapshot(
        val drawer: Double,
        val bank: Double,
        val aepsCash: Double = 0.0,
        val aepsBank: Double = 0.0
    )

    fun formatDayOpenTag(
        drawerOpening: Double,
        bankOpening: Double,
        aepsCashOpening: Double = 0.0,
        aepsBankOpening: Double = 0.0
    ): String {
        val d = roundTwo(drawerOpening)
        val b = roundTwo(bankOpening)
        val ac = roundTwo(aepsCashOpening)
        val ab = roundTwo(aepsBankOpening)
        return String.format(
            Locale.US,
            "[DAY_OPEN drawer=%.2f bank=%.2f aepsCash=%.2f aepsBank=%.2f]",
            d, b, ac, ab
        )
    }

    fun parseDayOpenSnapshot(notes: String): DayOpenSnapshot? {
        val match4 = Regex(
            "\\[DAY_OPEN drawer=(-?\\d+(?:\\.\\d+)?) bank=(-?\\d+(?:\\.\\d+)?) aepsCash=(-?\\d+(?:\\.\\d+)?) aepsBank=(-?\\d+(?:\\.\\d+)?)\\]"
        ).find(notes)
        if (match4 != null) {
            val d = match4.groupValues[1].toDoubleOrNull() ?: return null
            val b = match4.groupValues[2].toDoubleOrNull() ?: return null
            val ac = match4.groupValues[3].toDoubleOrNull() ?: return null
            val ab = match4.groupValues[4].toDoubleOrNull() ?: return null
            if (!d.isFinite() || !b.isFinite() || !ac.isFinite() || !ab.isFinite()) return null
            return DayOpenSnapshot(d, b, ac, ab)
        }
        // Backwards compatible with earlier 2-account snapshots
        val match2 = Regex("\\[DAY_OPEN drawer=(-?\\d+(?:\\.\\d+)?) bank=(-?\\d+(?:\\.\\d+)?)\\]").find(notes)
            ?: return null
        val d = match2.groupValues[1].toDoubleOrNull() ?: return null
        val b = match2.groupValues[2].toDoubleOrNull() ?: return null
        if (!d.isFinite() || !b.isFinite()) return null
        return DayOpenSnapshot(d, b, 0.0, 0.0)
    }

    private fun detectPeriod(q: String): EarningsPeriod? = when {
        q.contains("all time") || q.contains("lifetime") || q.contains("total ever") || q.contains("overall") || q.contains("ever") -> EarningsPeriod.ALL_TIME
        q.contains("6 month") || q.contains("six month") || q.contains("half year") || q.contains("6m") || q.contains("6 mahin") -> EarningsPeriod.HALF_YEAR
        q.contains("quarter") || q.contains("3 month") || q.contains("three month") || q.contains("3m") || q.contains("3 mahin") -> EarningsPeriod.QUARTER
        q.contains("year") || q.contains("saal") || q.contains("annual") || q.contains("12 month") || q.contains("12m") -> EarningsPeriod.YEAR
        q.contains("month") || q.contains("mahin") || q.contains("monthly") -> EarningsPeriod.MONTH
        q.contains("week") || q.contains("7 day") || q.contains("haft") || q.contains("weekly") -> EarningsPeriod.WEEK
        q.contains("today") || q.contains("aaj") || q.contains("day end") || q.contains("daily") -> EarningsPeriod.TODAY
        else -> null
    }

    fun formatShortDate(millis: Long): String {
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return formatter.format(Date(millis))
    }

    fun formatShortDateTime(millis: Long): String {
        val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        return formatter.format(Date(millis))
    }

    fun formatDayMonthTime(millis: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val isSameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        if (isSameDay) return "Today, ${timeFmt.format(Date(millis))}"

        now.add(Calendar.DAY_OF_YEAR, 1)
        val isTomorrow = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        if (isTomorrow) return "Tomorrow, ${timeFmt.format(Date(millis))}"

        return formatShortDateTime(millis)
    }

    fun buildDayEndShareText(
        shopName: String,
        balances: AccountBalances,
        todayReport: PeriodReport,
        monthReport: PeriodReport
    ): String = buildString {
        val fmt = BarcodeAndReceiptUtils::formatRupees
        append("📊 *$shopName — Day-End Hisab Summary*\n")
        append("Date: ${formatShortDate(System.currentTimeMillis())}\n\n")
        append("💰 *Today's Earnings:* ${fmt(todayReport.totalEarnings)}\n")
        append("• POS Sales (${todayReport.posBillsCount} bills): ${fmt(todayReport.posSalesRevenue)}\n")
        append("• Direct / Service Earnings: ${fmt(todayReport.directServiceEarnings)}\n")
        append("• AEPS Cash Given (${todayReport.aepsCount}x): ${fmt(todayReport.aepsWithdrawalTotal)} (Fee ${fmt(todayReport.aepsCommission)})\n")
        append("• Change Returned: ${fmt(todayReport.totalChangeReturned)} (${todayReport.changeTransactionsCount}x)\n")
        append("• Expenses: ${fmt(todayReport.totalExpenses)}\n")
        append("• Net Profit Today: ${fmt(todayReport.netProfitAfterExpenses)}\n\n")
        if (balances.hasTodayOpeningSnapshot) {
            append("🌅 *Morning Opening Balance:*\n")
            append("• Shop Drawer: ${fmt(balances.todayOpeningDrawer ?: 0.0)} | My Bank: ${fmt(balances.todayOpeningBank ?: 0.0)}\n")
            append("• AEPS Cash: ${fmt(balances.todayOpeningAepsCash ?: 0.0)} | AEPS Bank: ${fmt(balances.todayOpeningAepsBank ?: 0.0)}\n\n")
        }
        append("🏪 *Shop Money (Excl. AEPS):*\n")
        append("• Cash Drawer (Galla): ${fmt(balances.drawerBalance)}\n")
        append("• My Bank / UPI: ${fmt(balances.bankBalance)}\n")
        append("• Shop Total: ${fmt(balances.totalCashAndBank)}\n\n")
        append("💳 *AEPS / EPS Money (Separate):*\n")
        append("• AEPS Cash in Hand: ${fmt(balances.aepsCashBalance)}\n")
        append("• AEPS Bank / Wallet: ${fmt(balances.aepsBankBalance)}\n")
        append("• AEPS Pool Total: ${fmt(balances.totalAepsPool)}\n\n")
        append("📒 *Udhaar / Debt Status:*\n")
        append("• Debt Given Today: ${fmt(todayReport.debtGiven)}\n")
        append("• Debt Recovered Today: ${fmt(todayReport.debtRecovered)}\n")
        append("• Total Pending Receivable: ${fmt(balances.totalPendingDebt)}\n")
        append("• Overdue Call Reminders: ${balances.overdueRemindersCount}\n\n")
        append("📅 *This Month Earning:* ${fmt(monthReport.totalEarnings)} (Profit ${fmt(monthReport.netProfitAfterExpenses)})\n")
    }
}
