package com.example.data.model

import java.util.Locale

enum class LedgerAccount(val label: String, val shortLabel: String) {
    DRAWER("Cash Drawer (Galla)", "Drawer"),
    BANK("My Bank / UPI", "My Bank"),
    AEPS_CASH("AEPS Cash", "AEPS Cash"),
    AEPS_BANK("AEPS Bank / Wallet", "AEPS Bank");

    val isAeps: Boolean
        get() = this == AEPS_CASH || this == AEPS_BANK

    companion object {
        fun fromRaw(raw: String?): LedgerAccount =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: DRAWER
    }
}

enum class MoneyFlowType(
    val label: String,
    val shortLabel: String,
    val defaultCountsAsEarning: Boolean = false
) {
    SALE_EARNING("Sale / Service Earning", "Earning", true),
    DRAWER_DEPOSIT("Cash Put in Drawer", "Cash In", false),
    DRAWER_WITHDRAWAL("Cash Taken Out", "Cash Out", false),
    BANK_DEPOSIT("Bank Deposit / In", "Bank In", false),
    BANK_WITHDRAWAL("Bank Withdrawal / Out", "Bank Out", false),
    TRANSFER("Drawer ↔ Bank Transfer", "Transfer", false),
    NOTE_EXCHANGE("Change / Note Exchange", "Change", false),
    DEBT_GIVEN("Cash Loan Given", "Debt Out", false),
    DEBT_RECOVERED("Debt Recovered", "Recovered", false),
    EXPENSE("Shop Expense", "Expense", false),
    OPENING_BALANCE("Opening Balance", "Opening", false),
    AEPS_WITHDRAWAL("AEPS Cash Withdrawal", "AEPS", false);

    companion object {
        fun fromRaw(raw: String?): MoneyFlowType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAWER_DEPOSIT
    }
}

enum class KhataEntryType(val label: String) {
    DEBT("Debt Given"),
    HISTORICAL_DEBT("Old Record / Previous Debt"),
    PAYMENT("Debt Recovered");

    val isDebt: Boolean
        get() = this == DEBT || this == HISTORICAL_DEBT

    companion object {
        fun fromRaw(raw: String?): KhataEntryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEBT
    }
}

enum class EarningsPeriod(val label: String, val shortLabel: String) {
    TODAY("Today", "Today"),
    WEEK("This Week", "Week"),
    MONTH("This Month", "Month"),
    QUARTER("Quarter (3M)", "3M"),
    HALF_YEAR("6 Months", "6M"),
    YEAR("This Year", "Year"),
    ALL_TIME("All Time", "All")
}

data class KhataCustomer(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val notes: String = "",
    val nextReminderMillis: Long? = null,
    val reminderNote: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class KhataTransaction(
    val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val type: KhataEntryType = KhataEntryType.DEBT,
    val amount: Double = 0.0,
    val reason: String = "",
    val serviceCategory: String = "General",
    val account: LedgerAccount? = null,
    val cashReceived: Double = 0.0,
    val changeReturned: Double = 0.0,
    val billId: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val reminderMillis: Long? = null,
    val reminderDone: Boolean = false,
    val notes: String = ""
)

data class MoneyLedgerEntry(
    val id: String = "",
    val userId: String = "",
    val flowType: MoneyFlowType = MoneyFlowType.DRAWER_DEPOSIT,
    val account: LedgerAccount = LedgerAccount.DRAWER,
    val targetAccount: LedgerAccount? = null,
    val amount: Double = 0.0,
    val cashTendered: Double = 0.0,
    val changeReturned: Double = 0.0,
    val countsAsEarning: Boolean = false,
    val title: String = "",
    val notes: String = "",
    val customerId: String? = null,
    val customerName: String = "",
    val billId: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis()
) {
    val netAccountDelta: Double
        get() = when (flowType) {
            MoneyFlowType.SALE_EARNING,
            MoneyFlowType.DRAWER_DEPOSIT,
            MoneyFlowType.BANK_DEPOSIT,
            MoneyFlowType.DEBT_RECOVERED,
            MoneyFlowType.OPENING_BALANCE -> amount

            MoneyFlowType.DRAWER_WITHDRAWAL,
            MoneyFlowType.BANK_WITHDRAWAL,
            MoneyFlowType.DEBT_GIVEN,
            MoneyFlowType.EXPENSE -> -amount

            MoneyFlowType.TRANSFER,
            MoneyFlowType.AEPS_WITHDRAWAL -> -amount
            MoneyFlowType.NOTE_EXCHANGE -> 0.0
        }

    val hasChangeBreakdown: Boolean
        get() = cashTendered > 0.0 && changeReturned > 0.0
}

data class CustomerLedgerSummary(
    val customer: KhataCustomer,
    val totalDebtGiven: Double,
    val totalRecovered: Double,
    val currentBalance: Double,
    val transactions: List<KhataTransaction>,
    val lastActivityMillis: Long,
    val isReminderOverdue: Boolean,
    val isReminderToday: Boolean
) {
    val hasPendingBalance: Boolean get() = currentBalance > 0.01
    val hasActiveReminder: Boolean get() = customer.nextReminderMillis != null
    val initials: String
        get() = customer.name
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase(Locale.ROOT) }
            .ifBlank { "C" }
}

data class AccountBalances(
    val drawerBalance: Double = 0.0,
    val bankBalance: Double = 0.0,
    val aepsCashBalance: Double = 0.0,
    val aepsBankBalance: Double = 0.0,
    val totalPendingDebt: Double = 0.0,
    val totalRecoveredAllTime: Double = 0.0,
    val todayEarning: Double = 0.0,
    val todayChangeReturned: Double = 0.0,
    val todayAepsGiven: Double = 0.0,
    val todayAepsCount: Int = 0,
    val todayAepsCommission: Double = 0.0,
    val todayDrawerSpent: Double = 0.0,
    val todayOpeningDrawer: Double? = null,
    val todayOpeningBank: Double? = null,
    val todayOpeningAepsCash: Double? = null,
    val todayOpeningAepsBank: Double? = null,
    val hasTodayOpeningSnapshot: Boolean = false,
    val overdueRemindersCount: Int = 0,
    val dueTodayRemindersCount: Int = 0
) {
    /** Shop money ONLY (Cash Drawer + My Bank/UPI). Never mixes in AEPS money. */
    val totalCashAndBank: Double get() = drawerBalance + bankBalance

    /** Dedicated AEPS / EPS pool ONLY (AEPS Cash + AEPS Bank/Wallet). */
    val totalAepsPool: Double get() = aepsCashBalance + aepsBankBalance

    /** Combined cash across all 4 accounts (Shop + AEPS). */
    val totalAllFunds: Double get() = drawerBalance + bankBalance + aepsCashBalance + aepsBankBalance

    val totalNetWorthWithReceivables: Double get() = totalAllFunds + totalPendingDebt

    fun balanceOf(account: LedgerAccount): Double = when (account) {
        LedgerAccount.DRAWER -> drawerBalance
        LedgerAccount.BANK -> bankBalance
        LedgerAccount.AEPS_CASH -> aepsCashBalance
        LedgerAccount.AEPS_BANK -> aepsBankBalance
    }
}

data class PeriodReport(
    val period: EarningsPeriod,
    val totalEarnings: Double = 0.0,
    val posSalesRevenue: Double = 0.0,
    val posBillsCount: Int = 0,
    val posNetProfit: Double = 0.0,
    val directServiceEarnings: Double = 0.0,
    val directServiceCount: Int = 0,
    val debtGiven: Double = 0.0,
    val debtRecovered: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val cashPutInDrawer: Double = 0.0,
    val cashTakenOut: Double = 0.0,
    val bankDeposits: Double = 0.0,
    val bankWithdrawals: Double = 0.0,
    val changeTransactionsCount: Int = 0,
    val totalChangeReturned: Double = 0.0,
    val aepsWithdrawalTotal: Double = 0.0,
    val aepsCount: Int = 0,
    val aepsCommission: Double = 0.0,
    val netProfitAfterExpenses: Double = 0.0
)

data class SmartAnswerMetric(
    val label: String,
    val value: String
)

enum class SmartAnswerAction {
    NONE,
    OPEN_CUSTOMERS,
    OPEN_DRAWER_BANK,
    OPEN_OVERDUE_REMINDERS
}

data class SmartQueryAnswer(
    val question: String,
    val headlineLabel: String,
    val headlineValue: String,
    val summary: String,
    val metrics: List<SmartAnswerMetric> = emptyList(),
    val action: SmartAnswerAction = SmartAnswerAction.NONE,
    val actionLabel: String = "",
    val isPositive: Boolean = true
)

val KHATA_SERVICE_CATEGORIES = listOf(
    "Grocery / Goods",
    "Service / Work",
    "Cash Loan",
    "Old Balance",
    "Delivery",
    "Repair / Parts",
    "Other"
)
