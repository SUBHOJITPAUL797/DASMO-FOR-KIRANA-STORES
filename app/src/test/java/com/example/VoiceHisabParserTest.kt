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
    fun parseMixedMorningAndMidDay_computesAccurateImpactAndRespectsUncheck() {
        val rawJson = """
            {
              "summary": "Set morning balance and added AEPS withdrawal with sale change.",
              "mode": "MIXED",
              "openingBalance": {
                "hasOpening": true,
                "drawerAmount": 15500,
                "bankOrAepsAmount": 5000,
                "addOnTop": false,
                "note": "Morning shop opening"
              },
              "entries": [
                {
                  "type": "AEPS_WITHDRAWAL",
                  "amount": 2000,
                  "account": "DRAWER",
                  "targetAccount": "BANK",
                  "commission": 20,
                  "commissionAccount": "DRAWER",
                  "customerName": "Ramesh",
                  "title": "AEPS cash to Ramesh"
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
        assertNotNull(plan.opening)
        assertEquals(15500.0, plan.opening!!.drawerAmount, 0.01)
        assertEquals(5000.0, plan.opening!!.bankAmount, 0.01)
        assertEquals(3, plan.entries.size)
        // Auto-computed changeReturned = 500 - 300 = 200
        assertEquals(200.0, plan.entries[1].changeReturned, 0.01)
        assertEquals(4, plan.selectedCount)

        val current = AccountBalances(drawerBalance = 1000.0, bankBalance = 1000.0)
        val impact = VoiceHisabParser.computeImpact(plan, current)
        // Exact opening sets Drawer=15500, Bank=5000
        // AEPS: Drawer -2000 +20 fee = 13520, Bank +2000 = 7000
        // Sale: Drawer +300 = 13820
        // Expense: Drawer -150 = 13670
        assertEquals(13670.0, impact.drawerAfter, 0.01)
        assertEquals(7000.0, impact.bankAfter, 0.01)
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
        assertEquals(13820.0, toggledImpact.drawerAfter, 0.01)
    }

    @Test
    fun parseTransferWithoutTarget_defaultsToOppositeAccount() {
        val rawJson = """
            {
              "summary": "Moved 1000 from bank to drawer.",
              "mode": "TRANSACTIONS",
              "entries": [
                {
                  "type": "TRANSFER",
                  "amount": 1000,
                  "account": "BANK",
                  "targetAccount": "NONE",
                  "title": "Bank to drawer"
                }
              ]
            }
        """.trimIndent()

        val plan = VoiceHisabParser.parsePlanJson(rawJson)
        assertEquals(1, plan.entries.size)
        assertEquals(LedgerAccount.BANK, plan.entries[0].account)
        assertEquals(LedgerAccount.DRAWER, plan.entries[0].targetAccount)

        val impact = VoiceHisabParser.computeImpact(plan, AccountBalances(drawerBalance = 500.0, bankBalance = 3000.0))
        assertEquals(1500.0, impact.drawerAfter, 0.01)
        assertEquals(2000.0, impact.bankAfter, 0.01)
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
}
