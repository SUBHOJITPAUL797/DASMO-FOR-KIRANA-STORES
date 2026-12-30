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
    AEPS_WITHDRAWAL("AEPS Withdraw", "AEPS Cash → AEPS Bank (separate from My Bank)"),
    EXPENSE("Shop Expense", "Paid out from chosen account"),
    DRAWER_DEPOSIT("Put Cash In", "Adds cash (Drawer or AEPS Cash)"),
    DRAWER_WITHDRAWAL("Take Cash Out", "Removes cash (Drawer or AEPS Cash)"),
    BANK_DEPOSIT("Bank / AEPS In", "Adds money to My Bank or AEPS Bank"),
    BANK_WITHDRAWAL("Bank / AEPS Out", "Removes money from My Bank or AEPS Bank"),
    TRANSFER("Move Between Accounts", "e.g., AEPS Bank → My Bank or Drawer ↔ AEPS Cash"),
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
    val aepsCashAmount: Double = 0.0,
    val aepsBankAmount: Double = 0.0,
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
    val aepsCashBefore: Double,
    val aepsCashAfter: Double,
    val aepsBankBefore: Double,
    val aepsBankAfter: Double,
    val earningDelta: Double,
    val aepsDelta: Double,
    val debtDelta: Double
) {
    val drawerDelta: Double get() = drawerAfter - drawerBefore
    val bankDelta: Double get() = bankAfter - bankBefore
    val aepsCashDelta: Double get() = aepsCashAfter - aepsCashBefore
    val aepsBankDelta: Double get() = aepsBankAfter - aepsBankBefore
    val shopTotalBefore: Double get() = drawerBefore + bankBefore
    val shopTotalAfter: Double get() = drawerAfter + bankAfter
    val aepsTotalBefore: Double get() = aepsCashBefore + aepsBankBefore
    val aepsTotalAfter: Double get() = aepsCashAfter + aepsBankAfter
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
            val bank = when {
                openingObj.has("bankAmount") -> openingObj.optDouble("bankAmount", 0.0)
                openingObj.has("bankOrAepsAmount") -> openingObj.optDouble("bankOrAepsAmount", 0.0)
                else -> 0.0
            }.coerceAtLeast(0.0).safeFinite()
            val aepsCash = openingObj.optDouble("aepsCashAmount", 0.0).coerceAtLeast(0.0).safeFinite()
            val aepsBank = openingObj.optDouble("aepsBankAmount", 0.0).coerceAtLeast(0.0).safeFinite()
            val addOnTop = openingObj.optBoolean("addOnTop", false)
            val note = openingObj.optString("note", "").trim()
            VoiceOpeningDraft(
                drawerAmount = drawer,
                bankAmount = bank,
                aepsCashAmount = aepsCash,
                aepsBankAmount = aepsBank,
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

                val parsedAccount = parseAccountOrNull(obj.optString("account", ""))
                val account = when (kind) {
                    VoiceEntryKind.AEPS_WITHDRAWAL -> {
                        if (parsedAccount == LedgerAccount.DRAWER) LedgerAccount.DRAWER else LedgerAccount.AEPS_CASH
                    }
                    VoiceEntryKind.DRAWER_DEPOSIT,
                    VoiceEntryKind.DRAWER_WITHDRAWAL -> {
                        if (parsedAccount == LedgerAccount.AEPS_CASH) LedgerAccount.AEPS_CASH else LedgerAccount.DRAWER
                    }
                    VoiceEntryKind.BANK_DEPOSIT,
                    VoiceEntryKind.BANK_WITHDRAWAL -> {
                        when (parsedAccount) {
                            LedgerAccount.AEPS_BANK -> LedgerAccount.AEPS_BANK
                            LedgerAccount.AEPS_CASH -> LedgerAccount.AEPS_CASH
                            else -> LedgerAccount.BANK
                        }
                    }
                    else -> parsedAccount ?: LedgerAccount.DRAWER
                }

                val parsedTarget = parseAccountOrNull(obj.optString("targetAccount", ""))
                val targetAccount = when (kind) {
                    VoiceEntryKind.AEPS_WITHDRAWAL -> LedgerAccount.AEPS_BANK
                    VoiceEntryKind.TRANSFER -> {
                        if (parsedTarget != null && parsedTarget != account) {
                            parsedTarget
                        } else {
                            defaultOppositeAccount(account)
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
                val commissionAccount = parseAccountOrNull(obj.optString("commissionAccount", "DRAWER"))
                    ?: LedgerAccount.DRAWER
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
        var aepsCash = currentBalances.aepsCashBalance
        var aepsBank = currentBalances.aepsBankBalance
        var earning = 0.0
        var aeps = 0.0
        var debt = 0.0

        fun addTo(account: LedgerAccount, delta: Double) {
            when (account) {
                LedgerAccount.DRAWER -> drawer += delta
                LedgerAccount.BANK -> bank += delta
                LedgerAccount.AEPS_CASH -> aepsCash += delta
                LedgerAccount.AEPS_BANK -> aepsBank += delta
            }
        }

        val opening = plan.opening
        if (opening != null && opening.included) {
            if (opening.addOnTop) {
                drawer += opening.drawerAmount
                bank += opening.bankAmount
                aepsCash += opening.aepsCashAmount
                aepsBank += opening.aepsBankAmount
            } else {
                drawer = opening.drawerAmount
                bank = opening.bankAmount
                aepsCash = opening.aepsCashAmount
                aepsBank = opening.aepsBankAmount
            }
        }

        plan.entries.filter { it.included && it.amount > 0.0 }.forEach { entry ->
            when (entry.kind) {
                VoiceEntryKind.SALE_EARNING -> {
                    addTo(entry.account, entry.amount)
                    earning += entry.amount
                }
                VoiceEntryKind.AEPS_WITHDRAWAL -> {
                    val sourceCash = if (entry.account == LedgerAccount.DRAWER) LedgerAccount.DRAWER else LedgerAccount.AEPS_CASH
                    addTo(sourceCash, -entry.amount)
                    addTo(LedgerAccount.AEPS_BANK, entry.amount)
                    aeps += entry.amount
                    if (entry.commission > 0.0) {
                        addTo(entry.commissionAccount, entry.commission)
                        earning += entry.commission
                    }
                }
                VoiceEntryKind.EXPENSE -> addTo(entry.account, -entry.amount)
                VoiceEntryKind.DRAWER_DEPOSIT -> {
                    val acct = if (entry.account == LedgerAccount.AEPS_CASH) LedgerAccount.AEPS_CASH else LedgerAccount.DRAWER
                    addTo(acct, entry.amount)
                }
                VoiceEntryKind.DRAWER_WITHDRAWAL -> {
                    val acct = if (entry.account == LedgerAccount.AEPS_CASH) LedgerAccount.AEPS_CASH else LedgerAccount.DRAWER
                    addTo(acct, -entry.amount)
                }
                VoiceEntryKind.BANK_DEPOSIT -> {
                    val acct = when (entry.account) {
                        LedgerAccount.AEPS_BANK -> LedgerAccount.AEPS_BANK
                        LedgerAccount.AEPS_CASH -> LedgerAccount.AEPS_CASH
                        else -> LedgerAccount.BANK
                    }
                    addTo(acct, entry.amount)
                }
                VoiceEntryKind.BANK_WITHDRAWAL -> {
                    val acct = when (entry.account) {
                        LedgerAccount.AEPS_BANK -> LedgerAccount.AEPS_BANK
                        LedgerAccount.AEPS_CASH -> LedgerAccount.AEPS_CASH
                        else -> LedgerAccount.BANK
                    }
                    addTo(acct, -entry.amount)
                }
                VoiceEntryKind.TRANSFER -> {
                    val dest = entry.targetAccount?.takeIf { it != entry.account } ?: defaultOppositeAccount(entry.account)
                    addTo(entry.account, -entry.amount)
                    addTo(dest, entry.amount)
                }
                VoiceEntryKind.NOTE_EXCHANGE -> Unit
                VoiceEntryKind.DEBT_GIVEN -> {
                    debt += entry.amount
                    if (entry.customerName.isBlank()) {
                        addTo(entry.account, -entry.amount)
                    }
                }
                VoiceEntryKind.DEBT_RECOVERED -> {
                    debt -= entry.amount
                    addTo(entry.account, entry.amount)
                }
            }
        }

        return VoicePlanImpact(
            drawerBefore = currentBalances.drawerBalance,
            drawerAfter = drawer,
            bankBefore = currentBalances.bankBalance,
            bankAfter = bank,
            aepsCashBefore = currentBalances.aepsCashBalance,
            aepsCashAfter = aepsCash,
            aepsBankBefore = currentBalances.aepsBankBalance,
            aepsBankAfter = aepsBank,
            earningDelta = earning,
            aepsDelta = aeps,
            debtDelta = debt
        )
    }

    fun defaultOppositeAccount(account: LedgerAccount): LedgerAccount = when (account) {
        LedgerAccount.DRAWER -> LedgerAccount.BANK
        LedgerAccount.BANK -> LedgerAccount.DRAWER
        LedgerAccount.AEPS_CASH -> LedgerAccount.DRAWER
        LedgerAccount.AEPS_BANK -> LedgerAccount.BANK
    }

    private fun parseAccountOrNull(raw: String?): LedgerAccount? {
        val clean = raw?.trim()?.uppercase().orEmpty()
        return if (clean.isBlank() || clean == "NONE") null
        else LedgerAccount.entries.firstOrNull { it.name == clean }
    }

    private fun Double.safeFinite(): Double = if (this.isFinite()) this else 0.0
}
