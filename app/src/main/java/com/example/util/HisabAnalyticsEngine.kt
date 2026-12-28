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
        val todayStart = startOfDayMillis(nowMillis)
        var todayChange = 0.0
        var todayManualEarning = 0.0

        for (entry in moneyEntries) {
            when (entry.flowType) {
                MoneyFlowType.SALE_EARNING -> {
                    // For cash sales with change (e.g. customer gives ₹500 for ₹300 bill and gets ₹200 back),
                    // net drawer increase is (cashTendered - changeReturned) == amount.
                    // Guard cashTendered >= amount so legacy/corrupt partial values never undercount drawer.
                    val netIn = if (entry.cashTendered >= entry.amount && entry.cashTendered > 0.0) {
                        (entry.cashTendered - entry.changeReturned).coerceAtLeast(0.0)
                    } else {
                        entry.amount
                    }
                    if (entry.account == LedgerAccount.DRAWER) drawer += netIn else bank += netIn
                    if (entry.occurredAtMillis >= todayStart) {
                        todayChange += entry.changeReturned
                        if (entry.billId.isNullOrBlank() && entry.countsAsEarning) {
                            todayManualEarning += entry.amount
                        }
                    }
                }
                MoneyFlowType.DRAWER_DEPOSIT,
                MoneyFlowType.BANK_DEPOSIT,
                MoneyFlowType.OPENING_BALANCE,
                MoneyFlowType.DEBT_RECOVERED -> {
                    if (entry.account == LedgerAccount.DRAWER) drawer += entry.amount else bank += entry.amount
                }
                MoneyFlowType.DRAWER_WITHDRAWAL,
                MoneyFlowType.BANK_WITHDRAWAL,
                MoneyFlowType.DEBT_GIVEN,
                MoneyFlowType.EXPENSE -> {
                    if (entry.account == LedgerAccount.DRAWER) drawer -= entry.amount else bank -= entry.amount
                }
                MoneyFlowType.TRANSFER -> {
                    if (entry.account == LedgerAccount.DRAWER) drawer -= entry.amount else bank -= entry.amount
                    val dest = entry.targetAccount ?: if (entry.account == LedgerAccount.DRAWER) {
                        LedgerAccount.BANK
                    } else {
                        LedgerAccount.DRAWER
                    }
                    if (dest == LedgerAccount.DRAWER) drawer += entry.amount else bank += entry.amount
                }
                MoneyFlowType.NOTE_EXCHANGE -> {
                    if (entry.occurredAtMillis >= todayStart) {
                        todayChange += entry.changeReturned
                    }
                }
            }
        }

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
            totalPendingDebt = pendingDebt,
            totalRecoveredAllTime = totalRecovered,
            todayEarning = roundTwo(todayPosEarning + todayManualEarning),
            todayChangeReturned = roundTwo(todayChange),
            overdueRemindersCount = overdueCount,
            dueTodayRemindersCount = dueTodayCount
        )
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
            netProfitAfterExpenses = netProfitAfterExpenses
        )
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

        // 0. Total Money / Net Worth / Combined Position query
        if (q.contains("total money") || q.contains("total balance") || q.contains("net worth") ||
            q.contains("kitna paisa") || q.contains("sab mila") || q.contains("all money") ||
            q.contains("total funds") || (q.contains("cash") && q.contains("bank"))
        ) {
            val totalLiquid = balances.totalCashAndBank
            val totalWithReceivables = roundTwo(totalLiquid + balances.totalPendingDebt)
            return SmartQueryAnswer(
                question = rawQuery.ifBlank { "What is my total money?" },
                headlineLabel = "TOTAL CASH + BANK IN HAND",
                headlineValue = fmt(totalLiquid),
                summary = "Drawer (${fmt(balances.drawerBalance)}) + Bank/UPI (${fmt(balances.bankBalance)}). Including pending Udhaar (${fmt(balances.totalPendingDebt)}), total worth is ${fmt(totalWithReceivables)}.",
                metrics = listOf(
                    SmartAnswerMetric("Drawer Cash", fmt(balances.drawerBalance)),
                    SmartAnswerMetric("Bank / UPI", fmt(balances.bankBalance)),
                    SmartAnswerMetric("Pending Udhaar", fmt(balances.totalPendingDebt))
                ),
                action = SmartAnswerAction.OPEN_DRAWER_BANK,
                actionLabel = "Open Drawer & Bank",
                isPositive = totalLiquid >= 0.0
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

        // 2. Bank / UPI balance query
        if (q.contains("bank") || q.contains("upi") || q.contains("online")) {
            val period = detectPeriod(q) ?: EarningsPeriod.MONTH
            val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
            return SmartQueryAnswer(
                question = rawQuery.ifBlank { "How much money is in my bank?" },
                headlineLabel = "BANK / UPI BALANCE",
                headlineValue = fmt(balances.bankBalance),
                summary = "${period.label}: Deposits/In ${fmt(report.bankDeposits)} and Withdrawals/Out ${fmt(report.bankWithdrawals)}. Includes UPI sales and bank debt recoveries.",
                metrics = listOf(
                    SmartAnswerMetric("Cash Drawer", fmt(balances.drawerBalance)),
                    SmartAnswerMetric("Total Funds", fmt(balances.totalCashAndBank)),
                    SmartAnswerMetric("${period.shortLabel} Bank In", fmt(report.bankDeposits))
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

        // 6. Default: Period Earnings / Profit / Sales query (Today / Week / Month / Quarter / 6M / Year / All)
        val period = detectPeriod(q) ?: EarningsPeriod.TODAY
        val report = computePeriodReport(period, bills, moneyEntries, khataTransactions, nowMillis)
        val isProfitFocus = q.contains("profit") || q.contains("munafa") || q.contains("net")
        return if (isProfitFocus) {
            SmartQueryAnswer(
                question = rawQuery.ifBlank { "${period.label} profit?" },
                headlineLabel = "${period.label.uppercase(Locale.ROOT)} NET PROFIT",
                headlineValue = fmt(report.netProfitAfterExpenses),
                summary = "POS profit (${fmt(report.posNetProfit)}) + direct service earnings (${fmt(report.directServiceEarnings)}) minus expenses (${fmt(report.totalExpenses)}).",
                metrics = listOf(
                    SmartAnswerMetric("Total Earnings", fmt(report.totalEarnings)),
                    SmartAnswerMetric("Bills", "${report.posBillsCount}"),
                    SmartAnswerMetric("Recovered", fmt(report.debtRecovered))
                ),
                isPositive = report.netProfitAfterExpenses >= 0
            )
        } else {
            SmartQueryAnswer(
                question = rawQuery.ifBlank { "How much did I earn ${period.label.lowercase(Locale.ROOT)}?" },
                headlineLabel = "${period.label.uppercase(Locale.ROOT)} TOTAL EARNINGS",
                headlineValue = fmt(report.totalEarnings),
                summary = "${report.posBillsCount} bill(s) worth ${fmt(report.posSalesRevenue)} + ${report.directServiceCount} direct earning(s) worth ${fmt(report.directServiceEarnings)}. Change returned: ${fmt(report.totalChangeReturned)}.",
                metrics = listOf(
                    SmartAnswerMetric("Net Profit", fmt(report.netProfitAfterExpenses)),
                    SmartAnswerMetric("Recovered", fmt(report.debtRecovered)),
                    SmartAnswerMetric("Drawer Cash", fmt(balances.drawerBalance))
                ),
                isPositive = true
            )
        }
    }

    private fun detectPeriod(q: String): EarningsPeriod? = when {
        q.contains("all time") || q.contains("lifetime") || q.contains("total ever") || q.contains("overall") -> EarningsPeriod.ALL_TIME
        q.contains("6 month") || q.contains("six month") || q.contains("half year") || q.contains("6m") -> EarningsPeriod.HALF_YEAR
        q.contains("quarter") || q.contains("3 month") || q.contains("three month") || q.contains("3m") -> EarningsPeriod.QUARTER
        q.contains("year") || q.contains("saal") || q.contains("annual") || q.contains("12 month") -> EarningsPeriod.YEAR
        q.contains("month") || q.contains("mahin") -> EarningsPeriod.MONTH
        q.contains("week") || q.contains("7 day") || q.contains("haft") -> EarningsPeriod.WEEK
        q.contains("today") || q.contains("aaj") || q.contains("day end") -> EarningsPeriod.TODAY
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
        append("• Change Returned: ${fmt(todayReport.totalChangeReturned)} (${todayReport.changeTransactionsCount}x)\n")
        append("• Expenses: ${fmt(todayReport.totalExpenses)}\n")
        append("• Net Profit Today: ${fmt(todayReport.netProfitAfterExpenses)}\n\n")
        append("🏦 *Current Balances:*\n")
        append("• Cash Drawer (Galla): ${fmt(balances.drawerBalance)}\n")
        append("• Bank / UPI: ${fmt(balances.bankBalance)}\n")
        append("• Total Cash + Bank: ${fmt(balances.totalCashAndBank)}\n\n")
        append("📒 *Udhaar / Debt Status:*\n")
        append("• Debt Given Today: ${fmt(todayReport.debtGiven)}\n")
        append("• Debt Recovered Today: ${fmt(todayReport.debtRecovered)}\n")
        append("• Total Pending Receivable: ${fmt(balances.totalPendingDebt)}\n")
        append("• Overdue Call Reminders: ${balances.overdueRemindersCount}\n\n")
        append("📅 *This Month Earning:* ${fmt(monthReport.totalEarnings)} (Profit ${fmt(monthReport.netProfitAfterExpenses)})\n")
    }
}
