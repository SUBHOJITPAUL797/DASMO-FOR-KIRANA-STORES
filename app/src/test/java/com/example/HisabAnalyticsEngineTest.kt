package com.example

import com.example.data.model.EarningsPeriod
import com.example.data.model.KhataCustomer
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataTransaction
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.data.model.MoneyLedgerEntry
import com.example.util.HisabAnalyticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class HisabAnalyticsEngineTest {

    @Test
    fun drawerChangeMath_bankTransfer_and_lifetimeCustomerBalance_areExact() {
        val now = System.currentTimeMillis()
        val yesterday = now - 24L * 60L * 60L * 1000L

        val customer = KhataCustomer(
            id = "c1",
            userId = "u1",
            name = "Ramesh Bhai",
            phone = "9876543210",
            nextReminderMillis = yesterday
        )

        val txs = listOf(
            KhataTransaction(
                id = "t1",
                userId = "u1",
                customerId = "c1",
                type = KhataEntryType.HISTORICAL_DEBT,
                amount = 2000.0,
                reason = "Old 2025 balance",
                occurredAtMillis = now - 40L * 24L * 60L * 60L * 1000L
            ),
            KhataTransaction(
                id = "t2",
                userId = "u1",
                customerId = "c1",
                type = KhataEntryType.DEBT,
                amount = 500.0,
                reason = "Motor repair",
                occurredAtMillis = now
            ),
            KhataTransaction(
                id = "t3",
                userId = "u1",
                customerId = "c1",
                type = KhataEntryType.PAYMENT,
                amount = 800.0,
                reason = "UPI recovery",
                account = LedgerAccount.BANK,
                occurredAtMillis = now
            )
        )

        val moneyEntries = listOf(
            // Brought ₹1000 cash into shop drawer
            MoneyLedgerEntry(
                id = "m1",
                userId = "u1",
                flowType = MoneyFlowType.DRAWER_DEPOSIT,
                account = LedgerAccount.DRAWER,
                amount = 1000.0,
                countsAsEarning = false,
                title = "Opening cash",
                occurredAtMillis = now
            ),
            // User's exact example: ₹300 earning, customer gives ₹500 note, ₹200 change returned
            MoneyLedgerEntry(
                id = "m2",
                userId = "u1",
                flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.DRAWER,
                amount = 300.0,
                cashTendered = 500.0,
                changeReturned = 200.0,
                countsAsEarning = true,
                title = "Counter earning",
                occurredAtMillis = now
            ),
            // Transfer ₹400 from Drawer to Bank (NOT an earning)
            MoneyLedgerEntry(
                id = "m3",
                userId = "u1",
                flowType = MoneyFlowType.TRANSFER,
                account = LedgerAccount.DRAWER,
                targetAccount = LedgerAccount.BANK,
                amount = 400.0,
                countsAsEarning = false,
                title = "Drawer to bank",
                occurredAtMillis = now
            ),
            // Debt recovered into Bank ₹800
            MoneyLedgerEntry(
                id = "m4",
                userId = "u1",
                flowType = MoneyFlowType.DEBT_RECOVERED,
                account = LedgerAccount.BANK,
                amount = 800.0,
                countsAsEarning = false,
                title = "Debt recovered",
                occurredAtMillis = now
            ),
            // Note exchange ₹500 (no earning, no net drawer change)
            MoneyLedgerEntry(
                id = "m5",
                userId = "u1",
                flowType = MoneyFlowType.NOTE_EXCHANGE,
                account = LedgerAccount.DRAWER,
                amount = 0.0,
                cashTendered = 500.0,
                changeReturned = 500.0,
                countsAsEarning = false,
                title = "Note exchange",
                occurredAtMillis = now
            )
        )

        val summaries = HisabAnalyticsEngine.computeCustomerSummaries(listOf(customer), txs, now)
        assertEquals(1, summaries.size)
        assertEquals(2500.0, summaries[0].totalDebtGiven, 0.001)
        assertEquals(800.0, summaries[0].totalRecovered, 0.001)
        assertEquals(1700.0, summaries[0].currentBalance, 0.001)
        assertTrue(summaries[0].isReminderOverdue)

        val balances = HisabAnalyticsEngine.computeAccountBalances(moneyEntries, summaries, emptyList(), now)
        // Drawer: 1000 + (500 - 200) - 400 + 0 = 900
        assertEquals(900.0, balances.drawerBalance, 0.001)
        // Bank: 400 + 800 = 1200
        assertEquals(1200.0, balances.bankBalance, 0.001)
        // Today's earning: ONLY 300 (transfer, deposit, recovery, exchange excluded!)
        assertEquals(300.0, balances.todayEarning, 0.001)
        // Pending debt: 1700
        assertEquals(1700.0, balances.totalPendingDebt, 0.001)
        // Change returned today: 200 + 500 = 700
        assertEquals(700.0, balances.todayChangeReturned, 0.001)
        assertEquals(1, balances.overdueRemindersCount)

        val todayReport = HisabAnalyticsEngine.computePeriodReport(EarningsPeriod.TODAY, emptyList(), moneyEntries, txs, now)
        assertEquals(300.0, todayReport.totalEarnings, 0.001)
        assertEquals(800.0, todayReport.debtRecovered, 0.001)
        assertEquals(500.0, todayReport.debtGiven, 0.001)

        val halfYearReport = HisabAnalyticsEngine.computePeriodReport(EarningsPeriod.HALF_YEAR, emptyList(), moneyEntries, txs, now)
        assertEquals(2500.0, halfYearReport.debtGiven, 0.001)

        val drawerAns = HisabAnalyticsEngine.answerQuestion("Cash in drawer?", emptyList(), moneyEntries, txs, summaries, balances, now)
        assertEquals("CASH IN DRAWER (GALLA)", drawerAns.headlineLabel)
        assertTrue(drawerAns.headlineValue.contains("900"))

        val bankAns = HisabAnalyticsEngine.answerQuestion("Bank balance?", emptyList(), moneyEntries, txs, summaries, balances, now)
        assertEquals("BANK / UPI BALANCE", bankAns.headlineLabel)
        assertTrue(bankAns.headlineValue.contains("1,200") || bankAns.headlineValue.contains("1200"))

        val oweAns = HisabAnalyticsEngine.answerQuestion("Who owes me?", emptyList(), moneyEntries, txs, summaries, balances, now)
        assertTrue(oweAns.summary.contains("Ramesh Bhai"))

        val remindAns = HisabAnalyticsEngine.answerQuestion("Who to call today?", emptyList(), moneyEntries, txs, summaries, balances, now)
        assertEquals("1 customer", remindAns.headlineValue)
    }

    @Test
    fun periodStartMillis_ordersCorrectly() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 15, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val today = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.TODAY, now)
        val week = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.WEEK, now)
        val month = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.MONTH, now)
        val quarter = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.QUARTER, now)
        val halfYear = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.HALF_YEAR, now)
        val year = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.YEAR, now)
        val all = HisabAnalyticsEngine.periodStartMillis(EarningsPeriod.ALL_TIME, now)

        assertTrue(all == 0L)
        assertTrue(year <= halfYear)
        assertTrue(halfYear <= quarter)
        assertTrue(quarter <= month)
        assertTrue(month <= week)
        assertTrue(week <= today)
    }

    @Test
    fun corruptSmallCashTendered_neverUndercountsDrawer() {
        val now = System.currentTimeMillis()
        val entries = listOf(
            MoneyLedgerEntry(
                id = "m_bad",
                userId = "u1",
                flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.DRAWER,
                amount = 500.0,
                cashTendered = 100.0, // corrupt/partial legacy value < amount
                changeReturned = 0.0,
                countsAsEarning = true,
                title = "Counter sale",
                occurredAtMillis = now
            )
        )
        val balances = HisabAnalyticsEngine.computeAccountBalances(entries, emptyList(), emptyList(), now)
        assertEquals(500.0, balances.drawerBalance, 0.001)
        assertEquals(500.0, balances.todayEarning, 0.001)
    }

    @Test
    fun smartAsk_handlesTotalMoney_periodAwareChangeAndBank_andAdvanceCredit() {
        // Use a deterministic Wednesday timestamp so twoDaysAgo (Monday) stays in the same Mon-Sun week
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 30, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val twoDaysAgo = now - 2L * 24L * 60L * 60L * 1000L
        val customer = KhataCustomer(id = "c_adv", userId = "u1", name = "Meena Ji")
        val txs = listOf(
            KhataTransaction(
                id = "tx_d", userId = "u1", customerId = "c_adv",
                type = KhataEntryType.DEBT, amount = 300.0, reason = "Goods",
                occurredAtMillis = twoDaysAgo
            ),
            KhataTransaction(
                id = "tx_p", userId = "u1", customerId = "c_adv",
                type = KhataEntryType.PAYMENT, amount = 500.0, reason = "Advance UPI",
                account = LedgerAccount.BANK, occurredAtMillis = now
            )
        )
        val money = listOf(
            MoneyLedgerEntry(
                id = "m_change_old", userId = "u1", flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.DRAWER, amount = 300.0, cashTendered = 500.0,
                changeReturned = 200.0, countsAsEarning = true, title = "Sale",
                occurredAtMillis = twoDaysAgo
            ),
            MoneyLedgerEntry(
                id = "m_bank_in", userId = "u1", flowType = MoneyFlowType.BANK_DEPOSIT,
                account = LedgerAccount.BANK, amount = 1000.0, countsAsEarning = false,
                title = "Deposit", occurredAtMillis = now
            )
        )

        val summaries = HisabAnalyticsEngine.computeCustomerSummaries(listOf(customer), txs, now)
        assertEquals(-200.0, summaries[0].currentBalance, 0.001)
        val balances = HisabAnalyticsEngine.computeAccountBalances(money, summaries, emptyList(), now)
        assertEquals(0.0, balances.totalPendingDebt, 0.001)
        assertEquals(300.0, balances.drawerBalance, 0.001)
        assertEquals(1000.0, balances.bankBalance, 0.001)

        val totalAns = HisabAnalyticsEngine.answerQuestion("What is my total money?", emptyList(), money, txs, summaries, balances, now)
        assertEquals("TOTAL CASH + BANK IN HAND", totalAns.headlineLabel)
        assertTrue(totalAns.headlineValue.contains("1,300") || totalAns.headlineValue.contains("1300"))

        val changeWeekAns = HisabAnalyticsEngine.answerQuestion("Change given this week?", emptyList(), money, txs, summaries, balances, now)
        assertEquals("CHANGE RETURNED (WEEK)", changeWeekAns.headlineLabel)
        assertTrue(changeWeekAns.headlineValue.contains("200"))

        val bankWeekAns = HisabAnalyticsEngine.answerQuestion("Bank deposit this week?", emptyList(), money, txs, summaries, balances, now)
        assertEquals("BANK / UPI BALANCE", bankWeekAns.headlineLabel)
        assertTrue(bankWeekAns.summary.contains("This Week"))
    }

    @Test
    fun smartAsk_handlesYesterday_lastMonth_customerLookup_andFallback() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 30, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterday = now - 24L * 60L * 60L * 1000L
        val lastMonth = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val customer = KhataCustomer(id = "c_ram", userId = "u1", name = "Ramesh Sharma")
        val txs = listOf(
            KhataTransaction(
                id = "t_ram", userId = "u1", customerId = "c_ram",
                type = KhataEntryType.DEBT, amount = 450.0, reason = "Rice bag",
                occurredAtMillis = yesterday
            )
        )
        val money = listOf(
            MoneyLedgerEntry(
                id = "m_yest", userId = "u1", flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.DRAWER, amount = 750.0, countsAsEarning = true,
                title = "Yesterday sale", occurredAtMillis = yesterday
            ),
            MoneyLedgerEntry(
                id = "m_lm", userId = "u1", flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.BANK, amount = 2200.0, countsAsEarning = true,
                title = "Nov sale", occurredAtMillis = lastMonth
            )
        )
        val summaries = HisabAnalyticsEngine.computeCustomerSummaries(listOf(customer), txs, now)
        val balances = HisabAnalyticsEngine.computeAccountBalances(money, summaries, emptyList(), now)

        val yestAns = HisabAnalyticsEngine.answerQuestion("yesterday income", emptyList(), money, txs, summaries, balances, now)
        assertEquals("YESTERDAY TOTAL INCOME", yestAns.headlineLabel)
        assertTrue(yestAns.headlineValue.contains("750"))

        val lmAns = HisabAnalyticsEngine.answerQuestion("last month kamai", emptyList(), money, txs, summaries, balances, now)
        assertEquals("LAST MONTH TOTAL INCOME", lmAns.headlineLabel)
        assertTrue(lmAns.headlineValue.contains("2,200") || lmAns.headlineValue.contains("2200"))

        val custAns = HisabAnalyticsEngine.answerQuestion("Ramesh balance", emptyList(), money, txs, summaries, balances, now)
        assertTrue(custAns.headlineLabel.contains("RAMESH"))
        assertTrue(custAns.headlineValue.contains("450"))

        val fallbackAns = HisabAnalyticsEngine.answerQuestion("hello xyz", emptyList(), money, txs, summaries, balances, now)
        assertTrue(fallbackAns.summary.contains("Try asking:"))
    }

    @Test
    fun aeps_dailyOpening_andChangeScenario_balancedAndQueryable() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 30, 10, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val openTag = HisabAnalyticsEngine.formatDayOpenTag(15500.0, 5000.0)
        val money = listOf(
            // Morning opening: ₹15,500 cash in drawer + ₹5,000 in Online / AEPS
            MoneyLedgerEntry(
                id = "mled_open_d", userId = "u1", flowType = MoneyFlowType.OPENING_BALANCE,
                account = LedgerAccount.DRAWER, amount = 15500.0, countsAsEarning = false,
                title = "Morning Drawer Opening Cash", notes = "Morning opening check $openTag",
                occurredAtMillis = now
            ),
            MoneyLedgerEntry(
                id = "mled_open_b", userId = "u1", flowType = MoneyFlowType.OPENING_BALANCE,
                account = LedgerAccount.BANK, amount = 5000.0, countsAsEarning = false,
                title = "Morning Online / AEPS Opening", notes = "Morning opening check $openTag",
                occurredAtMillis = now + 1L
            ),
            // Customer AEPS withdrawal: ₹2,000 cash given from Drawer, credited to Online/AEPS + ₹20 fee in Drawer
            MoneyLedgerEntry(
                id = "${HisabAnalyticsEngine.AEPS_ID_PREFIX}abc", userId = "u1",
                flowType = MoneyFlowType.AEPS_WITHDRAWAL,
                account = LedgerAccount.DRAWER, targetAccount = LedgerAccount.BANK,
                amount = 2000.0, countsAsEarning = false,
                title = "AEPS Withdrawal • Suresh", occurredAtMillis = now + 60_000L
            ),
            MoneyLedgerEntry(
                id = "${HisabAnalyticsEngine.AEPS_FEE_ID_PREFIX}abc", userId = "u1",
                flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.DRAWER, amount = 20.0, countsAsEarning = true,
                title = "AEPS Fee • Suresh", occurredAtMillis = now + 60_001L
            ),
            // Customer gives ₹500 note, earns ₹300, returns ₹200 change
            MoneyLedgerEntry(
                id = "m_sale_chg", userId = "u1", flowType = MoneyFlowType.SALE_EARNING,
                account = LedgerAccount.DRAWER, amount = 300.0,
                cashTendered = 500.0, changeReturned = 200.0, countsAsEarning = true,
                title = "Counter sale", occurredAtMillis = now + 120_000L
            )
        )

        val balances = HisabAnalyticsEngine.computeAccountBalances(money, emptyList(), emptyList(), now)
        assertTrue(balances.hasTodayOpeningSnapshot)
        assertEquals(15500.0, balances.todayOpeningDrawer ?: -1.0, 0.001)
        assertEquals(5000.0, balances.todayOpeningBank ?: -1.0, 0.001)
        assertEquals(2000.0, balances.todayAepsGiven, 0.001)
        assertEquals(1, balances.todayAepsCount)
        assertEquals(20.0, balances.todayAepsCommission, 0.001)
        assertEquals(200.0, balances.todayChangeReturned, 0.001)
        // Drawer: 15,500 - 2,000 + 20 + (500 - 200) = 13,820
        assertEquals(13820.0, balances.drawerBalance, 0.001)
        // Online / AEPS: 5,000 + 2,000 = 7,000
        assertEquals(7000.0, balances.bankBalance, 0.001)
        // Today Earning: 20 (AEPS fee) + 300 (sale) = 320
        assertEquals(320.0, balances.todayEarning, 0.001)

        val report = HisabAnalyticsEngine.computePeriodReport(EarningsPeriod.TODAY, emptyList(), money, emptyList(), now)
        assertEquals(2000.0, report.aepsWithdrawalTotal, 0.001)
        assertEquals(1, report.aepsCount)
        assertEquals(20.0, report.aepsCommission, 0.001)
        assertEquals(320.0, report.totalEarnings, 0.001)

        val apsAns = HisabAnalyticsEngine.answerQuestion("aps today", emptyList(), money, emptyList(), emptyList(), balances, now)
        assertTrue(apsAns.headlineLabel.contains("AEPS CASH GIVEN"))
        assertTrue(apsAns.headlineValue.contains("2,000") || apsAns.headlineValue.contains("2000"))

        val openAns = HisabAnalyticsEngine.answerQuestion("morning opening", emptyList(), money, emptyList(), emptyList(), balances, now)
        assertEquals("TODAY MORNING OPENING", openAns.headlineLabel)
        assertTrue(openAns.headlineValue.contains("20,500") || openAns.headlineValue.contains("20500"))
    }
}
