package com.example

import com.example.data.model.AccountBalances
import com.example.data.model.LedgerAccount
import com.example.data.model.VoiceEntryKind
import com.example.data.model.VoiceHisabParser
import com.example.data.model.VoicePlanMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceHisabParserTest {

    @Test
    fun parseMixedFourAccounts_keepsMyBankStrictlySeparateFromAeps() {
        val rawJson = """
            {
              "summary": "Set all 4 morning balances and added AEPS withdrawal with sale change.",
              "mode": "MIXED",
              "openingBalance": {
                "hasOpening": true,
                "drawerAmount": 8050,
                "bankAmount": 6000,
                "aepsCashAmount": 15500,
                "aepsBankAmount": 4000,
                "addOnTop": false,
                "note": "Morning shop opening"
              },
              "entries": [
                {
                  "type": "AEPS_WITHDRAWAL",
                  "amount": 2000,
                  "account": "AEPS_CASH",
                  "targetAccount": "BANK",
                  "commission": 20,
                  "commissionAccount": "DRAWER",
                  "customerName": "Test Customer",
                  "title": "AEPS cash withdrawal"
                },
                {
                  "type": "SALE_EARNING",
                  "amount": 300,
                  "account": "DRAWER",
                  "cashTendered": 500,
                  "changeReturned": 0,
                  "title": "Grocery sale with change"
                },
                {
                  "type": "EXPENSE",
                  "amount": 150,
                  "account": "DRAWER",
                  "title": "Shop tea"
                }
              ]
            }
        """.trimIndent()

        val plan = VoiceHisabParser.parsePlanJson(rawJson)
        assertEquals(VoicePlanMode.MIXED, plan.mode)
        val opening = plan.opening
        assertNotNull(opening)
        assertEquals(8050.0, opening!!.drawerAmount, 0.01)
        assertEquals(6000.0, opening.bankAmount, 0.01)
        assertEquals(15500.0, opening.aepsCashAmount, 0.01)
        assertEquals(4000.0, opening.aepsBankAmount, 0.01)
        assertEquals(3, plan.entries.size)
        // AEPS target is forced to AEPS_BANK even if model emitted BANK!
        assertEquals(LedgerAccount.AEPS_CASH, plan.entries[0].account)
        assertEquals(LedgerAccount.AEPS_BANK, plan.entries[0].targetAccount)
        // Auto-computed changeReturned = 500 - 300 = 200
        assertEquals(200.0, plan.entries[1].changeReturned, 0.01)
        assertEquals(4, plan.selectedCount)

        val current = AccountBalances(
            drawerBalance = 1000.0,
            bankBalance = 1000.0,
            aepsCashBalance = 500.0,
            aepsBankBalance = 500.0
        )
        val impact = VoiceHisabParser.computeImpact(plan, current)
        // Drawer: 8050 + 20 (fee) + 300 (sale) - 150 (expense) = 8220
        // My Bank: 6000 (UNTOUCHED by AEPS!)
        // AEPS Cash: 15500 - 2000 = 13500
        // AEPS Bank: 4000 + 2000 = 6000
        assertEquals(8220.0, impact.drawerAfter, 0.01)
        assertEquals(6000.0, impact.bankAfter, 0.01)
        assertEquals(13500.0, impact.aepsCashAfter, 0.01)
        assertEquals(6000.0, impact.aepsBankAfter, 0.01)
        assertEquals(14220.0, impact.shopTotalAfter, 0.01)
        assertEquals(19500.0, impact.aepsTotalAfter, 0.01)
        assertEquals(320.0, impact.earningDelta, 0.01)
        assertEquals(2000.0, impact.aepsDelta, 0.01)

        // Unchecking expense removes it from impact and selectedCount
        val toggled = plan.copy(
            entries = plan.entries.map {
                if (it.kind == VoiceEntryKind.EXPENSE) it.copy(included = false) else it
            }
        )
        assertEquals(3, toggled.selectedCount)
        val toggledImpact = VoiceHisabParser.computeImpact(toggled, current)
        assertEquals(8370.0, toggledImpact.drawerAfter, 0.01)
    }

    @Test
    fun parseTransferAepsBankToMyBank_movesCleanlyBetweenSeparateAccounts() {
        val rawJson = """
            {
              "summary": "Moved 1000 from AEPS bank to my bank.",
              "mode": "TRANSACTIONS",
              "entries": [
                {
                  "type": "TRANSFER",
                  "amount": 1000,
                  "account": "AEPS_BANK",
                  "targetAccount": "NONE",
                  "title": "Settle AEPS to My Bank"
                }
              ]
            }
        """.trimIndent()

        val plan = VoiceHisabParser.parsePlanJson(rawJson)
        assertEquals(1, plan.entries.size)
        assertEquals(LedgerAccount.AEPS_BANK, plan.entries[0].account)
        assertEquals(LedgerAccount.BANK, plan.entries[0].targetAccount)

        val impact = VoiceHisabParser.computeImpact(
            plan,
            AccountBalances(drawerBalance = 500.0, bankBalance = 3000.0, aepsCashBalance = 10000.0, aepsBankBalance = 4000.0)
        )
        assertEquals(500.0, impact.drawerAfter, 0.01)
        assertEquals(4000.0, impact.bankAfter, 0.01)
        assertEquals(10000.0, impact.aepsCashAfter, 0.01)
        assertEquals(3000.0, impact.aepsBankAfter, 0.01)
    }

    @Test
    fun parseNoteExchange_preservesCashTenderedForCashbookTitle() {
        val rawJson = """
            {
              "summary": "Changed a 500 note.",
              "mode": "TRANSACTIONS",
              "entries": [
                {
                  "type": "NOTE_EXCHANGE",
                  "amount": 500,
                  "account": "DRAWER",
                  "cashTendered": 0,
                  "title": "Broke 500 note"
                }
              ]
            }
        """.trimIndent()

        val plan = VoiceHisabParser.parsePlanJson(rawJson)
        assertEquals(1, plan.entries.size)
        assertEquals(500.0, plan.entries[0].cashTendered, 0.01)
        val impact = VoiceHisabParser.computeImpact(plan, AccountBalances(drawerBalance = 1000.0, bankBalance = 2000.0))
        assertEquals(1000.0, impact.drawerAfter, 0.01)
        assertEquals(2000.0, impact.bankAfter, 0.01)
    }

    @Test
    fun parseSingleDrawerDeposit_addsOnlyToDrawerWithoutEarning() {
        val rawJson = """
            {
              "summary": "Deposited 4,000 into Cash Drawer.",
              "mode": "TRANSACTIONS",
              "entries": [
                {
                  "type": "DRAWER_DEPOSIT",
                  "amount": 4000,
                  "account": "DRAWER",
                  "title": "Cash deposit to drawer"
                }
              ]
            }
        """.trimIndent()

        val plan = VoiceHisabParser.parsePlanJson(rawJson)
        assertEquals(1, plan.entries.size)
        assertEquals(VoiceEntryKind.DRAWER_DEPOSIT, plan.entries[0].kind)
        assertEquals(4000.0, plan.entries[0].amount, 0.01)
        assertEquals(LedgerAccount.DRAWER, plan.entries[0].account)

        val impact = VoiceHisabParser.computeImpact(
            plan,
            AccountBalances(
                drawerBalance = 2000.0,
                bankBalance = 5000.0,
                aepsCashBalance = 15500.0,
                aepsBankBalance = 3000.0
            )
        )
        assertEquals(6000.0, impact.drawerAfter, 0.01)
        assertEquals(5000.0, impact.bankAfter, 0.01)
        assertEquals(15500.0, impact.aepsCashAfter, 0.01)
        assertEquals(3000.0, impact.aepsBankAfter, 0.01)
        assertEquals(0.0, impact.earningDelta, 0.01)
    }
}
