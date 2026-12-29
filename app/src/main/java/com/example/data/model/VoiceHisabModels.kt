package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class VoicePlanMode {
    MORNING_OPENING,
    TRANSACTIONS,
    MIXED;

    companion object {
        fun fromRaw(raw: String?): VoicePlanMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: TRANSACTIONS
    }
}

enum class VoiceEntryKind(
    val displayLabel: String,
    val shortHint: String
) {
    SALE_EARNING("Sale / Earned", "Counts as shop earning"),
    AEPS_WITHDRAWAL("AEPS Withdraw", "Cash out Drawer → Online / AEPS"),
    EXPENSE("Shop Expense", "Paid out from Drawer or Online"),
    DRAWER_DEPOSIT("Cash Put in Drawer", "Adds cash to Drawer (not earning)"),
    DRAWER_WITHDRAWAL("Cash Taken Out", "Removes cash from Drawer"),
    BANK_DEPOSIT("Online / Bank In", "Adds money to Online / AEPS"),
    BANK_WITHDRAWAL("Online / Bank Out", "Removes money from Online / AEPS"),
    TRANSFER("Move Drawer ↔ Bank", "Transfers between your accounts"),
    NOTE_EXCHANGE("Break Note / Change", "Total cash stays the same"),
    DEBT_GIVEN("Debt Given (Udhaar)", "Customer owes you this amount"),
    DEBT_RECOVERED("Debt Recovered", "Customer paid old due");

    fun toMoneyFlowType(): MoneyFlowType = when (this) {
        SALE_EARNING -> MoneyFlowType.SALE_EARNING
        AEPS_WITHDRAWAL -> MoneyFlowType.AEPS_WITHDRAWAL
        EXPENSE -> MoneyFlowType.EXPENSE
        DRAWER_DEPOSIT -> MoneyFlowType.DRAWER_DEPOSIT
        DRAWER_WITHDRAWAL -> MoneyFlowType.DRAWER_WITHDRAWAL
        BANK_DEPOSIT -> MoneyFlowType.BANK_DEPOSIT
        BANK_WITHDRAWAL -> MoneyFlowType.BANK_WITHDRAWAL
        TRANSFER -> MoneyFlowType.TRANSFER
        NOTE_EXCHANGE -> MoneyFlowType.NOTE_EXCHANGE
        DEBT_GIVEN -> MoneyFlowType.DEBT_GIVEN
        DEBT_RECOVERED -> MoneyFlowType.DEBT_RECOVERED
    }

    companion object {
        fun fromRaw(raw: String?): VoiceEntryKind =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SALE_EARNING
    }
}

data class VoiceOpeningDraft(
    val drawerAmount: Double = 0.0,
    val bankAmount: Double = 0.0,
    val addOnTop: Boolean = false,
    val note: String = "",
    val included: Boolean = true
)

data class VoiceEntryDraft(
    val id: String = UUID.randomUUID().toString(),
    val kind: VoiceEntryKind,
    val amount: Double,
    val account: LedgerAccount = LedgerAccount.DRAWER,
    val targetAccount: LedgerAccount? = null,
    val cashTendered: Double = 0.0,
    val changeReturned: Double = 0.0,
    val commission: Double = 0.0,
    val commissionAccount: LedgerAccount = LedgerAccount.DRAWER,
    val customerName: String = "",
    val title: String = "",
    val notes: String = "",
    val included: Boolean = true
)

data class VoiceHisabPlan(
    val id: String = UUID.randomUUID().toString(),
    val summary: String,
    val mode: VoicePlanMode,
    val opening: VoiceOpeningDraft?,
    val entries: List<VoiceEntryDraft>
) {
    val selectedCount: Int
        get() = (if (opening?.included == true) 1 else 0) + entries.count { it.included && it.amount > 0.0 }
}

data class VoicePlanImpact(
    val drawerBefore: Double,
    val drawerAfter: Double,
    val bankBefore: Double,
    val bankAfter: Double,
    val earningDelta: Double,
    val aepsDelta: Double,
    val debtDelta: Double
) {
    val drawerDelta: Double get() = drawerAfter - drawerBefore
    val bankDelta: Double get() = bankAfter - bankBefore
}

object VoiceHisabParser {

    /**
     * Parses raw JSON guaranteed by Gemini responseSchema directly via org.json.JSONObject.
     * No markdown stripping is performed.
     */
    fun parsePlanJson(rawJson: String): VoiceHisabPlan {
        val root = JSONObject(rawJson)
        val summary = root.optString("summary", "").trim()
            .ifBlank { "I organized your spoken entries. Please check below before saving." }
        val mode = VoicePlanMode.fromRaw(root.optString("mode", "TRANSACTIONS"))

        val openingObj = root.optJSONObject("openingBalance")
        val opening = if (openingObj != null && openingObj.optBoolean("hasOpening", false)) {
            val drawer = openingObj.optDouble("drawerAmount", 0.0).coerceAtLeast(0.0).safeFinite()
            val bank = openingObj.optDouble("bankOrAepsAmount", 0.0).coerceAtLeast(0.0).safeFinite()
            val addOnTop = openingObj.optBoolean("addOnTop", false)
            val note = openingObj.optString("note", "").trim()
            VoiceOpeningDraft(
                drawerAmount = drawer,
                bankAmount = bank,
                addOnTop = addOnTop,
                note = note,
                included = true
            )
        } else {
            null
        }

        val entriesArray = root.optJSONArray("entries") ?: JSONArray()
        val parsedEntries = buildList {
            for (i in 0 until entriesArray.length()) {
                val obj = entriesArray.optJSONObject(i) ?: continue
                val kind = VoiceEntryKind.fromRaw(obj.optString("type", "SALE_EARNING"))
                val rawAmount = obj.optDouble("amount", 0.0).coerceAtLeast(0.0).safeFinite()
                if (rawAmount <= 0.0) continue

                val account = when (kind) {
                    VoiceEntryKind.AEPS_WITHDRAWAL,
                    VoiceEntryKind.DRAWER_DEPOSIT,
                    VoiceEntryKind.DRAWER_WITHDRAWAL -> LedgerAccount.DRAWER
                    VoiceEntryKind.BANK_DEPOSIT,
                    VoiceEntryKind.BANK_WITHDRAWAL -> LedgerAccount.BANK
                    else -> LedgerAccount.fromRaw(obj.optString("account", "DRAWER"))
                }

                val targetRaw = obj.optString("targetAccount", "NONE").trim().uppercase()
                val targetAccount = when (kind) {
                    VoiceEntryKind.AEPS_WITHDRAWAL -> LedgerAccount.BANK
                    VoiceEntryKind.TRANSFER -> {
                        if (targetRaw == "BANK" || targetRaw == "DRAWER") {
                            val parsedTarget = LedgerAccount.fromRaw(targetRaw)
                            if (parsedTarget == account) oppositeAccount(account) else parsedTarget
                        } else {
                            oppositeAccount(account)
                        }
                    }
                    else -> null
                }

                val tendered = obj.optDouble("cashTendered", 0.0).coerceAtLeast(0.0).safeFinite()
                val returned = obj.optDouble("changeReturned", 0.0).coerceAtLeast(0.0).safeFinite()
                val effectiveTendered = when (kind) {
                    VoiceEntryKind.SALE_EARNING -> if (tendered > 0.0) tendered else 0.0
                    VoiceEntryKind.NOTE_EXCHANGE -> if (tendered > 0.0) tendered else rawAmount
                    else -> 0.0
                }
                val computedReturned = if (kind == VoiceEntryKind.SALE_EARNING && effectiveTendered > rawAmount && returned == 0.0) {
                    effectiveTendered - rawAmount
                } else {
                    returned
                }

                val commission = obj.optDouble("commission", 0.0).coerceAtLeast(0.0).safeFinite()
                val commissionAccount = LedgerAccount.fromRaw(obj.optString("commissionAccount", "DRAWER"))
                val customerName = obj.optString("customerName", "").trim()
                val title = obj.optString("title", "").trim().ifBlank { kind.displayLabel }
                val notes = obj.optString("notes", "").trim()

                add(
                    VoiceEntryDraft(
                        kind = kind,
                        amount = rawAmount,
                        account = account,
                        targetAccount = targetAccount,
                        cashTendered = effectiveTendered,
                        changeReturned = if (kind == VoiceEntryKind.SALE_EARNING) computedReturned else 0.0,
                        commission = if (kind == VoiceEntryKind.AEPS_WITHDRAWAL) commission else 0.0,
                        commissionAccount = commissionAccount,
                        customerName = customerName,
                        title = title,
                        notes = notes,
                        included = true
                    )
                )
            }
        }

        return VoiceHisabPlan(
            summary = summary,
            mode = mode,
            opening = opening,
            entries = parsedEntries
        )
    }

    fun computeImpact(plan: VoiceHisabPlan, currentBalances: AccountBalances): VoicePlanImpact {
        var drawer = currentBalances.drawerBalance
        var bank = currentBalances.bankBalance
        var earning = 0.0
        var aeps = 0.0
        var debt = 0.0

        val opening = plan.opening
        if (opening != null && opening.included) {
            if (opening.addOnTop) {
                drawer += opening.drawerAmount
                bank += opening.bankAmount
            } else {
                drawer = opening.drawerAmount
                bank = opening.bankAmount
            }
        }

        plan.entries.filter { it.included && it.amount > 0.0 }.forEach { entry ->
            when (entry.kind) {
                VoiceEntryKind.SALE_EARNING -> {
                    if (entry.account == LedgerAccount.DRAWER) drawer += entry.amount else bank += entry.amount
                    earning += entry.amount
                }
                VoiceEntryKind.AEPS_WITHDRAWAL -> {
                    drawer -= entry.amount
                    bank += entry.amount
                    aeps += entry.amount
                    if (entry.commission > 0.0) {
                        if (entry.commissionAccount == LedgerAccount.DRAWER) drawer += entry.commission else bank += entry.commission
                        earning += entry.commission
                    }
                }
                VoiceEntryKind.EXPENSE -> {
                    if (entry.account == LedgerAccount.DRAWER) drawer -= entry.amount else bank -= entry.amount
                }
                VoiceEntryKind.DRAWER_DEPOSIT -> drawer += entry.amount
                VoiceEntryKind.DRAWER_WITHDRAWAL -> drawer -= entry.amount
                VoiceEntryKind.BANK_DEPOSIT -> bank += entry.amount
                VoiceEntryKind.BANK_WITHDRAWAL -> bank -= entry.amount
                VoiceEntryKind.TRANSFER -> {
                    val dest = entry.targetAccount ?: oppositeAccount(entry.account)
                    if (entry.account == LedgerAccount.DRAWER) {
                        drawer -= entry.amount
                        if (dest == LedgerAccount.BANK) bank += entry.amount
                    } else {
                        bank -= entry.amount
                        if (dest == LedgerAccount.DRAWER) drawer += entry.amount
                    }
                }
                VoiceEntryKind.NOTE_EXCHANGE -> Unit
                VoiceEntryKind.DEBT_GIVEN -> {
                    debt += entry.amount
                    if (entry.customerName.isBlank()) {
                        if (entry.account == LedgerAccount.DRAWER) drawer -= entry.amount else bank -= entry.amount
                    }
                }
                VoiceEntryKind.DEBT_RECOVERED -> {
                    debt -= entry.amount
                    if (entry.account == LedgerAccount.DRAWER) drawer += entry.amount else bank += entry.amount
                }
            }
        }

        return VoicePlanImpact(
            drawerBefore = currentBalances.drawerBalance,
            drawerAfter = drawer,
            bankBefore = currentBalances.bankBalance,
            bankAfter = bank,
            earningDelta = earning,
            aepsDelta = aeps,
            debtDelta = debt
        )
    }

    private fun oppositeAccount(account: LedgerAccount): LedgerAccount =
        if (account == LedgerAccount.DRAWER) LedgerAccount.BANK else LedgerAccount.DRAWER

    private fun Double.safeFinite(): Double = if (this.isFinite()) this else 0.0
}
