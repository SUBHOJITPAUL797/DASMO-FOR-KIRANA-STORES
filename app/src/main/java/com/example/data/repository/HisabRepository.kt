package com.example.data.repository

import android.content.Context
import com.example.data.local.HisabDao
import com.example.data.local.KhataCustomerEntity
import com.example.data.local.KhataTransactionEntity
import com.example.data.local.MoneyLedgerEntryEntity
import com.example.data.model.Bill
import com.example.data.model.KhataCustomer
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataTransaction
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.data.model.MoneyLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.KhataReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class HisabRepository(
    private val hisabDao: HisabDao,
    private val context: Context? = null
) {
    private fun roundTwo(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return kotlin.math.round(value * 100.0) / 100.0
    }

    fun observeCustomers(userId: String): Flow<List<KhataCustomer>> =
        hisabDao.observeCustomers(userId).map { list -> list.map { it.toDomain() } }

    fun observeTransactions(userId: String): Flow<List<KhataTransaction>> =
        hisabDao.observeTransactions(userId).map { list -> list.map { it.toDomain() } }

    fun observeMoneyEntries(userId: String): Flow<List<MoneyLedgerEntry>> =
        hisabDao.observeMoneyEntries(userId).map { list -> list.map { it.toDomain() } }

    suspend fun saveCustomer(
        userId: String,
        existingId: String?,
        name: String,
        phone: String,
        address: String,
        notes: String,
        openingOldDebt: Double = 0.0,
        openingDebtReason: String = ""
    ): Result<KhataCustomer> {
        return try {
            val cleanName = name.trim().take(80)
            require(cleanName.isNotBlank()) { "Customer name cannot be empty." }
            val now = System.currentTimeMillis()
            val existing = existingId?.let { hisabDao.getCustomerById(userId, it) }
            val customerId = existing?.id ?: "cust_${UUID.randomUUID()}"

            val entity = KhataCustomerEntity(
                id = customerId,
                userId = userId,
                name = cleanName,
                phone = phone.trim().take(24),
                address = address.trim().take(160),
                notes = notes.trim().take(300),
                nextReminderMillis = existing?.nextReminderMillis,
                reminderNote = existing?.reminderNote.orEmpty(),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
            hisabDao.upsertCustomer(entity)

            if (existing == null && openingOldDebt > 0.01 && openingOldDebt.isFinite()) {
                val tx = KhataTransactionEntity(
                    id = "ktx_${UUID.randomUUID()}",
                    userId = userId,
                    customerId = customerId,
                    type = KhataEntryType.HISTORICAL_DEBT.name,
                    amount = roundTwo(openingOldDebt),
                    reason = openingDebtReason.trim().ifBlank { "Previous pending balance" }.take(180),
                    serviceCategory = "Old Balance",
                    account = null,
                    cashReceived = 0.0,
                    changeReturned = 0.0,
                    billId = null,
                    occurredAtMillis = now,
                    reminderMillis = null,
                    reminderDone = false,
                    notes = "Opening balance added with profile"
                )
                hisabDao.upsertTransaction(tx)
            }
            Result.success(entity.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(userId: String, customerId: String): Result<Unit> {
        return try {
            context?.let { KhataReminderScheduler.cancelReminder(it, customerId) }
            hisabDao.deleteCustomerCascade(userId, customerId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setCustomerReminder(
        userId: String,
        customerId: String,
        reminderMillis: Long?,
        note: String,
        currentAmountDue: Double
    ): Result<Unit> {
        return try {
            val customer = hisabDao.getCustomerById(userId, customerId)
                ?: return Result.failure(IllegalArgumentException("Customer not found."))
            val cleanNote = note.trim().take(180)
            hisabDao.updateCustomerReminder(
                userId = userId,
                customerId = customerId,
                reminderMillis = reminderMillis,
                note = if (reminderMillis != null) cleanNote else "",
                updatedAt = System.currentTimeMillis()
            )
            context?.let { ctx ->
                if (reminderMillis != null) {
                    KhataReminderScheduler.scheduleReminder(
                        context = ctx,
                        customerId = customer.id,
                        customerName = customer.name,
                        phone = customer.phone,
                        amountDue = currentAmountDue,
                        note = cleanNote,
                        triggerAtMillis = reminderMillis
                    )
                } else {
                    KhataReminderScheduler.cancelReminder(ctx, customer.id)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordCustomerDebt(
        userId: String,
        customerId: String,
        amount: Double,
        isHistoricalRecord: Boolean,
        reason: String,
        serviceCategory: String,
        notes: String,
        occurredAtMillis: Long,
        deductFromAccount: LedgerAccount?,
        reminderMillis: Long?,
        currentBalanceBefore: Double
    ): Result<KhataTransaction> {
        return try {
            require(amount.isFinite() && amount > 0.0) { "Enter a valid amount greater than ₹0." }
            val customer = hisabDao.getCustomerById(userId, customerId)
                ?: return Result.failure(IllegalArgumentException("Customer not found."))
            val roundedAmount = roundTwo(amount)
            val cleanReason = reason.trim().ifBlank { serviceCategory.ifBlank { "Credit / Debt" } }.take(180)
            val txType = if (isHistoricalRecord) KhataEntryType.HISTORICAL_DEBT else KhataEntryType.DEBT
            val txId = "ktx_${UUID.randomUUID()}"

            val tx = KhataTransactionEntity(
                id = txId,
                userId = userId,
                customerId = customerId,
                type = txType.name,
                amount = roundedAmount,
                reason = cleanReason,
                serviceCategory = serviceCategory.ifBlank { "General" }.take(60),
                account = deductFromAccount?.name,
                cashReceived = 0.0,
                changeReturned = 0.0,
                billId = null,
                occurredAtMillis = occurredAtMillis,
                reminderMillis = reminderMillis,
                reminderDone = false,
                notes = notes.trim().take(300)
            )

            val moneyEntry = deductFromAccount?.let { account ->
                MoneyLedgerEntryEntity(
                    id = "mled_ktx_$txId",
                    userId = userId,
                    flowType = MoneyFlowType.DEBT_GIVEN.name,
                    account = account.name,
                    targetAccount = null,
                    amount = roundedAmount,
                    cashTendered = 0.0,
                    changeReturned = 0.0,
                    countsAsEarning = false,
                    title = "Debt given to ${customer.name}",
                    notes = cleanReason,
                    customerId = customer.id,
                    customerName = customer.name,
                    billId = null,
                    occurredAtMillis = occurredAtMillis
                )
            }

            hisabDao.recordDebtWithOptionalCashOut(
                tx = tx,
                moneyEntry = moneyEntry,
                reminderMillis = reminderMillis,
                reminderNote = cleanReason,
                updatedAt = System.currentTimeMillis()
            )

            val newBalance = (currentBalanceBefore + roundedAmount).coerceAtLeast(0.0)
            val effectiveReminder = reminderMillis ?: customer.nextReminderMillis?.takeIf { it > System.currentTimeMillis() }
            val effectiveNote = if (reminderMillis != null) cleanReason else customer.reminderNote
            if (effectiveReminder != null) {
                context?.let { ctx ->
                    KhataReminderScheduler.scheduleReminder(
                        context = ctx,
                        customerId = customer.id,
                        customerName = customer.name,
                        phone = customer.phone,
                        amountDue = newBalance,
                        note = effectiveNote,
                        triggerAtMillis = effectiveReminder
                    )
                }
            }
            Result.success(tx.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordCustomerPayment(
        userId: String,
        customerId: String,
        amount: Double,
        account: LedgerAccount,
        notes: String,
        occurredAtMillis: Long,
        clearReminderIfSettled: Boolean,
        currentBalanceBefore: Double
    ): Result<KhataTransaction> {
        return try {
            require(amount.isFinite() && amount > 0.0) { "Enter a valid recovery amount greater than ₹0." }
            val customer = hisabDao.getCustomerById(userId, customerId)
                ?: return Result.failure(IllegalArgumentException("Customer not found."))
            val roundedAmount = roundTwo(amount)
            val txId = "ktx_${UUID.randomUUID()}"
            val cleanNote = notes.trim().ifBlank { "Debt recovered via ${account.shortLabel}" }.take(240)

            val tx = KhataTransactionEntity(
                id = txId,
                userId = userId,
                customerId = customerId,
                type = KhataEntryType.PAYMENT.name,
                amount = roundedAmount,
                reason = cleanNote,
                serviceCategory = "Recovery",
                account = account.name,
                cashReceived = roundedAmount,
                changeReturned = 0.0,
                billId = null,
                occurredAtMillis = occurredAtMillis,
                reminderMillis = null,
                reminderDone = true,
                notes = notes.trim().take(300)
            )
            val moneyEntry = MoneyLedgerEntryEntity(
                id = "mled_ktx_$txId",
                userId = userId,
                flowType = MoneyFlowType.DEBT_RECOVERED.name,
                account = account.name,
                targetAccount = null,
                amount = roundedAmount,
                cashTendered = roundedAmount,
                changeReturned = 0.0,
                countsAsEarning = false,
                title = "Debt recovered • ${customer.name}",
                notes = cleanNote,
                customerId = customer.id,
                customerName = customer.name,
                billId = null,
                occurredAtMillis = occurredAtMillis
            )

            val remainingBalance = (currentBalanceBefore - roundedAmount).coerceAtLeast(0.0)
            val shouldClearReminder = clearReminderIfSettled && remainingBalance <= 0.01
            hisabDao.recordPaymentWithMoneyIn(
                tx = tx,
                moneyEntry = moneyEntry,
                clearReminder = shouldClearReminder,
                updatedAt = System.currentTimeMillis()
            )
            context?.let { ctx ->
                if (shouldClearReminder) {
                    KhataReminderScheduler.cancelReminder(ctx, customer.id)
                } else {
                    val existingRem = customer.nextReminderMillis?.takeIf { it > System.currentTimeMillis() }
                    if (existingRem != null) {
                        KhataReminderScheduler.scheduleReminder(
                            context = ctx,
                            customerId = customer.id,
                            customerName = customer.name,
                            phone = customer.phone,
                            amountDue = remainingBalance,
                            note = customer.reminderNote,
                            triggerAtMillis = existingRem
                        )
                    }
                }
            }
            Result.success(tx.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteKhataTransaction(userId: String, txId: String): Result<Unit> {
        return try {
            val existing = hisabDao.getTransactionById(userId, txId)
            val linkedMoneyIds = buildList {
                add("mled_ktx_$txId")
                if (txId.startsWith("ktx_settle_")) {
                    add("mled_settle_${txId.removePrefix("ktx_settle_")}")
                }
            }
            hisabDao.deleteTransactionWithLinkedMoney(userId, txId, linkedMoneyIds)
            if (existing != null) {
                refreshCustomerReminderAmount(userId, existing.customerId)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun refreshCustomerReminderAmount(userId: String, customerId: String) {
        val ctx = context ?: return
        val customer = hisabDao.getCustomerById(userId, customerId) ?: return
        val rem = customer.nextReminderMillis?.takeIf { it > System.currentTimeMillis() } ?: return
        val txs = hisabDao.getTransactionsForCustomer(userId, customerId)
        val debt = txs.filter { KhataEntryType.fromRaw(it.type).isDebt }.sumOf { it.amount }
        val paid = txs.filter { !KhataEntryType.fromRaw(it.type).isDebt }.sumOf { it.amount }
        KhataReminderScheduler.scheduleReminder(
            context = ctx,
            customerId = customer.id,
            customerName = customer.name,
            phone = customer.phone,
            amountDue = (debt - paid).coerceAtLeast(0.0),
            note = customer.reminderNote,
            triggerAtMillis = rem
        )
    }

    suspend fun recordMoneyEntry(
        userId: String,
        flowType: MoneyFlowType,
        account: LedgerAccount,
        targetAccount: LedgerAccount?,
        amount: Double,
        cashTendered: Double = 0.0,
        changeReturned: Double = 0.0,
        title: String,
        notes: String,
        occurredAtMillis: Long = System.currentTimeMillis()
    ): Result<MoneyLedgerEntry> {
        return try {
            require(amount.isFinite() && (amount > 0.0 || flowType == MoneyFlowType.NOTE_EXCHANGE)) {
                "Enter a valid amount greater than ₹0."
            }
            val safeAmount = roundTwo(amount.coerceAtLeast(0.0))
            val safeTendered = roundTwo(cashTendered.coerceAtLeast(0.0))
            val safeChange = roundTwo(changeReturned.coerceAtLeast(0.0))
            val defaultTitle = when (flowType) {
                MoneyFlowType.SALE_EARNING -> if (safeChange > 0.01) {
                    "Cash sale (note ${BarcodeAndReceiptUtils.formatRupees(safeTendered)}, change ${BarcodeAndReceiptUtils.formatRupees(safeChange)})"
                } else "Direct sale / service earning"
                MoneyFlowType.DRAWER_DEPOSIT -> "Cash brought to drawer"
                MoneyFlowType.DRAWER_WITHDRAWAL -> "Cash taken out of drawer"
                MoneyFlowType.BANK_DEPOSIT -> "Added to bank / UPI"
                MoneyFlowType.BANK_WITHDRAWAL -> "Withdrawn from bank"
                MoneyFlowType.TRANSFER -> {
                    val dest = targetAccount ?: com.example.util.HisabAnalyticsEngine.defaultOppositeAccount(account)
                    "Transfer ${account.shortLabel} → ${dest.shortLabel}"
                }
                MoneyFlowType.NOTE_EXCHANGE -> "Changed ${BarcodeAndReceiptUtils.formatRupees(safeTendered)} note"
                MoneyFlowType.DEBT_GIVEN -> "Cash loan given"
                MoneyFlowType.DEBT_RECOVERED -> "Debt recovered"
                MoneyFlowType.EXPENSE -> "Shop expense"
                MoneyFlowType.OPENING_BALANCE -> "Opening ${account.shortLabel} balance"
                MoneyFlowType.AEPS_WITHDRAWAL -> "AEPS Cash Withdrawal"
            }
            val entry = MoneyLedgerEntryEntity(
                id = "mled_${UUID.randomUUID()}",
                userId = userId,
                flowType = flowType.name,
                account = account.name,
                targetAccount = when (flowType) {
                    MoneyFlowType.TRANSFER -> (targetAccount ?: com.example.util.HisabAnalyticsEngine.defaultOppositeAccount(account)).name
                    MoneyFlowType.AEPS_WITHDRAWAL -> LedgerAccount.AEPS_BANK.name
                    else -> null
                },
                amount = safeAmount,
                cashTendered = safeTendered,
                changeReturned = safeChange,
                countsAsEarning = flowType.defaultCountsAsEarning,
                title = title.trim().ifBlank { defaultTitle }.take(120),
                notes = notes.trim().take(280),
                customerId = null,
                customerName = "",
                billId = null,
                occurredAtMillis = occurredAtMillis
            )
            hisabDao.upsertMoneyEntry(entry)
            Result.success(entry.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Records an AEPS (Aadhaar Enabled Payment System) cash withdrawal atomically:
     * - Cash Drawer gives cash out to customer (-amount)
     * - Online / Bank / AEPS account receives the credit (+amount)
     * - Optional commission/fee is saved as a linked SALE_EARNING in the chosen account.
     */
    suspend fun recordAepsWithdrawal(
        userId: String,
        amount: Double,
        commission: Double,
        commissionAccount: LedgerAccount,
        customerName: String,
        notes: String,
        sourceCashAccount: LedgerAccount = LedgerAccount.AEPS_CASH,
        occurredAtMillis: Long = System.currentTimeMillis()
    ): Result<MoneyLedgerEntry> {
        return try {
            require(amount.isFinite() && amount > 0.0) { "Enter a valid AEPS withdrawal amount greater than ₹0." }
            val safeAmount = roundTwo(amount)
            val safeFee = if (commission.isFinite() && commission > 0.0) roundTwo(commission) else 0.0
            val cleanCustomer = customerName.trim().take(80)
            val key = UUID.randomUUID().toString()
            val fmt = BarcodeAndReceiptUtils::formatRupees
            val cashSource = if (sourceCashAccount == LedgerAccount.DRAWER) {
                LedgerAccount.DRAWER
            } else {
                LedgerAccount.AEPS_CASH
            }

            val displayTitle = if (cleanCustomer.isNotBlank()) {
                "AEPS Withdrawal • $cleanCustomer"
            } else {
                "AEPS Cash Withdrawal"
            }
            val displayNotes = buildString {
                append("${cashSource.shortLabel} out → AEPS Bank in")
                if (safeFee > 0.0) append(" • Fee ${fmt(safeFee)} in ${commissionAccount.shortLabel}")
                val extra = notes.trim()
                if (extra.isNotBlank()) append(" • $extra")
            }.take(280)

            val mainEntry = MoneyLedgerEntryEntity(
                id = "${com.example.util.HisabAnalyticsEngine.AEPS_ID_PREFIX}$key",
                userId = userId,
                flowType = MoneyFlowType.AEPS_WITHDRAWAL.name,
                account = cashSource.name,
                targetAccount = LedgerAccount.AEPS_BANK.name,
                amount = safeAmount,
                cashTendered = 0.0,
                changeReturned = 0.0,
                countsAsEarning = false,
                title = displayTitle.take(120),
                notes = displayNotes,
                customerId = null,
                customerName = cleanCustomer,
                billId = null,
                occurredAtMillis = occurredAtMillis
            )

            val toSave = buildList {
                add(mainEntry)
                if (safeFee > 0.0) {
                    add(
                        MoneyLedgerEntryEntity(
                            id = "${com.example.util.HisabAnalyticsEngine.AEPS_FEE_ID_PREFIX}$key",
                            userId = userId,
                            flowType = MoneyFlowType.SALE_EARNING.name,
                            account = commissionAccount.name,
                            targetAccount = null,
                            amount = safeFee,
                            cashTendered = 0.0,
                            changeReturned = 0.0,
                            countsAsEarning = true,
                            title = if (cleanCustomer.isNotBlank()) {
                                "AEPS Fee • $cleanCustomer"
                            } else {
                                "AEPS Commission Fee"
                            },
                            notes = "Commission on ${fmt(safeAmount)} AEPS cash withdrawal",
                            customerId = null,
                            customerName = cleanCustomer,
                            billId = null,
                            occurredAtMillis = occurredAtMillis + 1L
                        )
                    )
                }
            }

            hisabDao.upsertMoneyEntries(toSave)
            Result.success(mainEntry.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Records the shop's daily morning cash & online/AEPS opening balance.
     * - When [addOnTop] is false (default "Exact Balance"), computes exact adjustment delta
     *   against current balances so repeating this every morning NEVER doubles your money!
     * - When [addOnTop] is true ("Brought Fresh Cash"), adds the entered values on top of
     *   carried-over balances.
     */
    suspend fun saveDailyOpeningBalance(
        userId: String,
        targetDrawer: Double,
        targetBank: Double,
        currentDrawer: Double,
        currentBank: Double,
        addOnTop: Boolean,
        note: String,
        targetAepsCash: Double = 0.0,
        targetAepsBank: Double = 0.0,
        currentAepsCash: Double = 0.0,
        currentAepsBank: Double = 0.0,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        return try {
            require(targetDrawer.isFinite() && targetDrawer >= 0.0) { "Enter a valid Drawer cash amount (₹0 or more)." }
            require(targetBank.isFinite() && targetBank >= 0.0) { "Enter a valid My Bank amount (₹0 or more)." }
            require(targetAepsCash.isFinite() && targetAepsCash >= 0.0) { "Enter a valid AEPS Cash amount (₹0 or more)." }
            require(targetAepsBank.isFinite() && targetAepsBank >= 0.0) { "Enter a valid AEPS Bank amount (₹0 or more)." }

            val safeTargetDrawer = roundTwo(targetDrawer)
            val safeTargetBank = roundTwo(targetBank)
            val safeTargetAepsCash = roundTwo(targetAepsCash)
            val safeTargetAepsBank = roundTwo(targetAepsBank)

            val finalOpeningDrawer = if (addOnTop) roundTwo(currentDrawer + safeTargetDrawer) else safeTargetDrawer
            val finalOpeningBank = if (addOnTop) roundTwo(currentBank + safeTargetBank) else safeTargetBank
            val finalOpeningAepsCash = if (addOnTop) roundTwo(currentAepsCash + safeTargetAepsCash) else safeTargetAepsCash
            val finalOpeningAepsBank = if (addOnTop) roundTwo(currentAepsBank + safeTargetAepsBank) else safeTargetAepsBank

            val deltaDrawer = if (addOnTop) safeTargetDrawer else roundTwo(safeTargetDrawer - currentDrawer)
            val deltaBank = if (addOnTop) safeTargetBank else roundTwo(safeTargetBank - currentBank)
            val deltaAepsCash = if (addOnTop) safeTargetAepsCash else roundTwo(safeTargetAepsCash - currentAepsCash)
            val deltaAepsBank = if (addOnTop) safeTargetAepsBank else roundTwo(safeTargetAepsBank - currentAepsBank)

            val tag = com.example.util.HisabAnalyticsEngine.formatDayOpenTag(
                drawerOpening = finalOpeningDrawer,
                bankOpening = finalOpeningBank,
                aepsCashOpening = finalOpeningAepsCash,
                aepsBankOpening = finalOpeningAepsBank
            )
            val cleanNote = note.trim().take(160)
            val taggedNote = if (cleanNote.isNotBlank()) "$cleanNote $tag" else "Morning opening check $tag"
            val fmt = BarcodeAndReceiptUtils::formatRupees
            val dayKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(nowMillis))
            val entries = mutableListOf<MoneyLedgerEntryEntity>()

            fun addAccountDelta(
                account: LedgerAccount,
                delta: Double,
                finalTarget: Double,
                addTitle: String,
                openTitle: String,
                adjTitle: String,
                suffix: String,
                tsOffset: Long,
                depositType: MoneyFlowType,
                withdrawType: MoneyFlowType
            ) {
                if (delta > 0.01) {
                    entries.add(
                        MoneyLedgerEntryEntity(
                            id = if (addOnTop) "mled_open_add_${suffix}_${UUID.randomUUID()}"
                            else "mled_open_${dayKey}_${suffix}_${UUID.randomUUID().toString().take(6)}",
                            userId = userId,
                            flowType = if (addOnTop) depositType.name else MoneyFlowType.OPENING_BALANCE.name,
                            account = account.name,
                            targetAccount = null,
                            amount = delta,
                            cashTendered = 0.0,
                            changeReturned = 0.0,
                            countsAsEarning = false,
                            title = if (addOnTop) addTitle else openTitle,
                            notes = taggedNote,
                            customerId = null,
                            customerName = "",
                            billId = null,
                            occurredAtMillis = nowMillis + tsOffset
                        )
                    )
                } else if (delta < -0.01) {
                    entries.add(
                        MoneyLedgerEntryEntity(
                            id = "mled_open_${dayKey}_${suffix}_${UUID.randomUUID().toString().take(6)}",
                            userId = userId,
                            flowType = withdrawType.name,
                            account = account.name,
                            targetAccount = null,
                            amount = roundTwo(kotlin.math.abs(delta)),
                            cashTendered = 0.0,
                            changeReturned = 0.0,
                            countsAsEarning = false,
                            title = "$adjTitle (to ${fmt(finalTarget)})",
                            notes = taggedNote,
                            customerId = null,
                            customerName = "",
                            billId = null,
                            occurredAtMillis = nowMillis + tsOffset
                        )
                    )
                }
            }

            addAccountDelta(
                LedgerAccount.DRAWER, deltaDrawer, finalOpeningDrawer,
                "Morning Cash Brought to Drawer", "Morning Drawer Opening", "Morning Drawer Adjustment",
                "drawer", 0L, MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.DRAWER_WITHDRAWAL
            )
            addAccountDelta(
                LedgerAccount.BANK, deltaBank, finalOpeningBank,
                "Morning Added to My Bank", "Morning My Bank Opening", "Morning My Bank Adjustment",
                "bank", 1L, MoneyFlowType.BANK_DEPOSIT, MoneyFlowType.BANK_WITHDRAWAL
            )
            addAccountDelta(
                LedgerAccount.AEPS_CASH, deltaAepsCash, finalOpeningAepsCash,
                "Morning AEPS Cash Brought", "Morning AEPS Cash Opening", "Morning AEPS Cash Adjustment",
                "aeps_cash", 2L, MoneyFlowType.DRAWER_DEPOSIT, MoneyFlowType.DRAWER_WITHDRAWAL
            )
            addAccountDelta(
                LedgerAccount.AEPS_BANK, deltaAepsBank, finalOpeningAepsBank,
                "Morning AEPS Bank Added", "Morning AEPS Bank Opening", "Morning AEPS Bank Adjustment",
                "aeps_bank", 3L, MoneyFlowType.BANK_DEPOSIT, MoneyFlowType.BANK_WITHDRAWAL
            )

            // If balances already matched exactly, record a clean ₹0 morning confirmation marker
            // so the dashboard knows today's opening check is complete without altering balances!
            if (entries.isEmpty()) {
                entries.add(
                    MoneyLedgerEntryEntity(
                        id = "mled_open_${dayKey}_snap",
                        userId = userId,
                        flowType = MoneyFlowType.OPENING_BALANCE.name,
                        account = LedgerAccount.DRAWER.name,
                        targetAccount = null,
                        amount = 0.0,
                        cashTendered = 0.0,
                        changeReturned = 0.0,
                        countsAsEarning = false,
                        title = "Morning Balance Confirmed",
                        notes = "Drawer ${fmt(finalOpeningDrawer)} • My Bank ${fmt(finalOpeningBank)} • AEPS Cash ${fmt(finalOpeningAepsCash)} • AEPS Bank ${fmt(finalOpeningAepsBank)} $tag",
                        customerId = null,
                        customerName = "",
                        billId = null,
                        occurredAtMillis = nowMillis
                    )
                )
            }

            hisabDao.upsertMoneyEntries(entries)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMoneyEntry(userId: String, entryId: String): Result<Unit> {
        return try {
            val linkedTxId = when {
                entryId.startsWith("mled_ktx_") -> entryId.removePrefix("mled_ktx_")
                entryId.startsWith("mled_settle_") -> "ktx_settle_${entryId.removePrefix("mled_settle_")}"
                else -> null
            }
            val linkedTx = linkedTxId?.let { hisabDao.getTransactionById(userId, it) }
            val aepsIdsToDelete = when {
                entryId.startsWith(com.example.util.HisabAnalyticsEngine.AEPS_FEE_ID_PREFIX) -> {
                    val key = entryId.removePrefix(com.example.util.HisabAnalyticsEngine.AEPS_FEE_ID_PREFIX)
                    listOf(entryId, "${com.example.util.HisabAnalyticsEngine.AEPS_ID_PREFIX}$key")
                }
                entryId.startsWith(com.example.util.HisabAnalyticsEngine.AEPS_ID_PREFIX) -> {
                    val key = entryId.removePrefix(com.example.util.HisabAnalyticsEngine.AEPS_ID_PREFIX)
                    listOf(entryId, "${com.example.util.HisabAnalyticsEngine.AEPS_FEE_ID_PREFIX}$key")
                }
                else -> listOf(entryId)
            }
            hisabDao.deleteMoneyEntriesByIds(userId, aepsIdsToDelete)
            if (linkedTx != null) {
                hisabDao.deleteTransactionById(userId, linkedTx.id)
                refreshCustomerReminderAmount(userId, linkedTx.customerId)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Automatically syncs a completed POS bill into Drawer/Bank cashbook (including exact note & change!)
     * or creates/links a Customer Lifetime Profile when billed as Udhaar.
     */
    suspend fun recordPosBillSync(
        userId: String,
        bill: Bill,
        cashReceived: Double = 0.0
    ) {
        val now = bill.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        when (bill.parsedPaymentMethod) {
            PaymentMethod.CASH -> {
                val tendered = if (cashReceived.isFinite() && cashReceived >= bill.finalTotal) {
                    roundTwo(cashReceived)
                } else {
                    roundTwo(bill.finalTotal)
                }
                val change = roundTwo((tendered - bill.finalTotal).coerceAtLeast(0.0))
                val notes = if (change > 0.01) {
                    "Bill #${bill.billNumber} • Received ${BarcodeAndReceiptUtils.formatRupees(tendered)}, returned ${BarcodeAndReceiptUtils.formatRupees(change)} change"
                } else {
                    "Bill #${bill.billNumber} • Exact cash collected"
                }
                hisabDao.upsertMoneyEntry(
                    MoneyLedgerEntryEntity(
                        id = "mled_bill_${bill.id}",
                        userId = userId,
                        flowType = MoneyFlowType.SALE_EARNING.name,
                        account = LedgerAccount.DRAWER.name,
                        targetAccount = null,
                        amount = roundTwo(bill.finalTotal),
                        cashTendered = tendered,
                        changeReturned = change,
                        countsAsEarning = true,
                        title = "POS Bill #${bill.billNumber} (Cash)",
                        notes = notes,
                        customerId = null,
                        customerName = bill.customerName,
                        billId = bill.id,
                        occurredAtMillis = now
                    )
                )
            }
            PaymentMethod.UPI -> {
                hisabDao.upsertMoneyEntry(
                    MoneyLedgerEntryEntity(
                        id = "mled_bill_${bill.id}",
                        userId = userId,
                        flowType = MoneyFlowType.SALE_EARNING.name,
                        account = LedgerAccount.BANK.name,
                        targetAccount = null,
                        amount = roundTwo(bill.finalTotal),
                        cashTendered = 0.0,
                        changeReturned = 0.0,
                        countsAsEarning = true,
                        title = "POS Bill #${bill.billNumber} (UPI)",
                        notes = "Received directly into Bank / UPI • ${bill.customerName}",
                        customerId = null,
                        customerName = bill.customerName,
                        billId = bill.id,
                        occurredAtMillis = now
                    )
                )
            }
            PaymentMethod.UDHAAR -> {
                val cust = ensureCustomerByName(userId, bill.customerName, now)
                val itemSummary = bill.parsedItems().take(3).joinToString(", ") { it.name }
                val reason = if (itemSummary.isNotBlank()) {
                    "Bill #${bill.billNumber}: $itemSummary"
                } else {
                    "Bill #${bill.billNumber} (Udhaar)"
                }
                hisabDao.upsertTransaction(
                    KhataTransactionEntity(
                        id = "ktx_bill_${bill.id}",
                        userId = userId,
                        customerId = cust.id,
                        type = KhataEntryType.DEBT.name,
                        amount = roundTwo(bill.finalTotal),
                        reason = reason.take(180),
                        serviceCategory = "Grocery / Goods",
                        account = null,
                        cashReceived = 0.0,
                        changeReturned = 0.0,
                        billId = bill.id,
                        occurredAtMillis = now,
                        reminderMillis = null,
                        reminderDone = false,
                        notes = "Auto-linked from POS Bill #${bill.billNumber}"
                    )
                )
                refreshCustomerReminderAmount(userId, cust.id)
            }
        }
    }

    suspend fun recordUdhaarBillSettledSync(
        userId: String,
        bill: Bill,
        settledVia: PaymentMethod
    ) {
        if (settledVia == PaymentMethod.UDHAAR) return
        val now = System.currentTimeMillis()
        val account = if (settledVia == PaymentMethod.UPI) LedgerAccount.BANK else LedgerAccount.DRAWER
        val cust = ensureCustomerByName(userId, bill.customerName, now)
        hisabDao.upsertTransaction(
            KhataTransactionEntity(
                id = "ktx_settle_${bill.id}",
                userId = userId,
                customerId = cust.id,
                type = KhataEntryType.PAYMENT.name,
                amount = roundTwo(bill.finalTotal),
                reason = "Settled Bill #${bill.billNumber} via ${settledVia.label}",
                serviceCategory = "Recovery",
                account = account.name,
                cashReceived = roundTwo(bill.finalTotal),
                changeReturned = 0.0,
                billId = bill.id,
                occurredAtMillis = now,
                reminderMillis = null,
                reminderDone = true,
                notes = "Auto-synced from Bills Khata settlement"
            )
        )
        hisabDao.upsertMoneyEntry(
            MoneyLedgerEntryEntity(
                id = "mled_settle_${bill.id}",
                userId = userId,
                flowType = MoneyFlowType.DEBT_RECOVERED.name,
                account = account.name,
                targetAccount = null,
                amount = roundTwo(bill.finalTotal),
                cashTendered = roundTwo(bill.finalTotal),
                changeReturned = 0.0,
                countsAsEarning = false,
                title = "Khata recovered • ${cust.name}",
                notes = "Settled Bill #${bill.billNumber} via ${settledVia.label}",
                customerId = cust.id,
                customerName = cust.name,
                billId = bill.id,
                occurredAtMillis = now
            )
        )
        refreshCustomerReminderAmount(userId, cust.id)
    }

    suspend fun removeSyncedBillRecords(userId: String, billId: String) {
        runCatching {
            val affectedCustomerIds = hisabDao.getAllTransactionsForUser(userId)
                .filter { it.billId == billId }
                .map { it.customerId }
                .distinct()
            hisabDao.deleteMoneyEntriesForBill(userId, billId)
            hisabDao.deleteTransactionsForBill(userId, billId)
            affectedCustomerIds.forEach { customerId ->
                refreshCustomerReminderAmount(userId, customerId)
            }
        }
    }

    private suspend fun ensureCustomerByName(
        userId: String,
        rawName: String,
        nowMillis: Long
    ): KhataCustomerEntity {
        val cleanName = rawName.trim().ifBlank { "Regular Khata Customer" }.take(80)
        val existing = hisabDao.findCustomerByName(userId, cleanName)
        if (existing != null) return existing
        val created = KhataCustomerEntity(
            id = "cust_${UUID.randomUUID()}",
            userId = userId,
            name = cleanName,
            phone = "",
            address = "",
            notes = "Auto-created from POS Udhaar bill",
            nextReminderMillis = null,
            reminderNote = "",
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        hisabDao.upsertCustomer(created)
        return created
    }

    suspend fun rescheduleAllFutureReminders(userId: String) {
        val ctx = context ?: return
        runCatching {
            val futureCustomers = hisabDao.getUserCustomersWithFutureReminders(userId, System.currentTimeMillis())
            futureCustomers.forEach { customer ->
                val rem = customer.nextReminderMillis ?: return@forEach
                val txs = hisabDao.getTransactionsForCustomer(userId, customer.id)
                val debt = txs.filter { KhataEntryType.fromRaw(it.type).isDebt }.sumOf { it.amount }
                val paid = txs.filter { !KhataEntryType.fromRaw(it.type).isDebt }.sumOf { it.amount }
                KhataReminderScheduler.scheduleReminder(
                    context = ctx,
                    customerId = customer.id,
                    customerName = customer.name,
                    phone = customer.phone,
                    amountDue = (debt - paid).coerceAtLeast(0.0),
                    note = customer.reminderNote,
                    triggerAtMillis = rem
                )
            }
        }
    }

    suspend fun backfillExistingPosBillsIfNeeded(userId: String, bills: List<Bill>) {
        val ctx = context ?: return
        if (bills.isEmpty()) return
        val prefs = ctx.applicationContext.getSharedPreferences("kiranaflow_hisab_prefs", Context.MODE_PRIVATE)
        val flagKey = "hisab_backfilled_v1_$userId"
        if (prefs.getBoolean(flagKey, false)) return
        runCatching {
            val existingMoneyIds = hisabDao.getAllMoneyEntriesForUser(userId).map { it.id }.toSet()
            val existingTxIds = hisabDao.getAllTransactionsForUser(userId).map { it.id }.toSet()
            for (bill in bills) {
                val expectedMoneyId = "mled_bill_${bill.id}"
                val expectedTxId = "ktx_bill_${bill.id}"
                if (expectedMoneyId !in existingMoneyIds && expectedTxId !in existingTxIds) {
                    recordPosBillSync(userId, bill, cashReceived = 0.0)
                }
            }
            prefs.edit().putBoolean(flagKey, true).apply()
        }
    }

    suspend fun migrateOfflineToUser(fromUserId: String, toUserId: String) {
        runCatching {
            hisabDao.migrateUserHisabData(fromUserId, toUserId)
            rescheduleAllFutureReminders(toUserId)
        }
    }

    suspend fun clearAllForUser(userId: String) {
        runCatching {
            context?.let { ctx ->
                hisabDao.getAllCustomersForUser(userId).forEach { customer ->
                    KhataReminderScheduler.cancelReminder(ctx, customer.id)
                }
                ctx.applicationContext.getSharedPreferences("kiranaflow_hisab_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .remove("hisab_backfilled_v1_$userId")
                    .apply()
            }
            hisabDao.clearAllUserHisabData(userId)
        }
    }
}

object HisabBackupCodec {
    private fun safeFinite(raw: Double): Double = if (raw.isFinite()) kotlin.math.round(raw * 100.0) / 100.0 else 0.0
    private fun safeNonNegative(raw: Double): Double = if (raw.isFinite() && raw >= 0.0) kotlin.math.round(raw * 100.0) / 100.0 else 0.0

    suspend fun appendHisabToBackupJson(
        hisabDao: HisabDao,
        userId: String,
        root: org.json.JSONObject
    ) {
        val customers = hisabDao.getAllCustomersForUser(userId)
        val txs = hisabDao.getAllTransactionsForUser(userId)
        val money = hisabDao.getAllMoneyEntriesForUser(userId)

        root.put(
            "khataCustomers",
            org.json.JSONArray().apply {
                customers.forEach { c ->
                    put(
                        org.json.JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("phone", c.phone)
                            put("address", c.address)
                            put("notes", c.notes)
                            if (c.nextReminderMillis != null) put("nextReminderMillis", c.nextReminderMillis)
                            put("reminderNote", c.reminderNote)
                            put("createdAtMillis", c.createdAtMillis)
                            put("updatedAtMillis", c.updatedAtMillis)
                        }
                    )
                }
            }
        )
        root.put(
            "khataTransactions",
            org.json.JSONArray().apply {
                txs.forEach { t ->
                    put(
                        org.json.JSONObject().apply {
                            put("id", t.id)
                            put("customerId", t.customerId)
                            put("type", t.type)
                            put("amount", t.amount)
                            put("reason", t.reason)
                            put("serviceCategory", t.serviceCategory)
                            if (t.account != null) put("account", t.account)
                            put("cashReceived", t.cashReceived)
                            put("changeReturned", t.changeReturned)
                            if (t.billId != null) put("billId", t.billId)
                            put("occurredAtMillis", t.occurredAtMillis)
                            if (t.reminderMillis != null) put("reminderMillis", t.reminderMillis)
                            put("reminderDone", t.reminderDone)
                            put("notes", t.notes)
                        }
                    )
                }
            }
        )
        root.put(
            "moneyLedgerEntries",
            org.json.JSONArray().apply {
                money.forEach { m ->
                    put(
                        org.json.JSONObject().apply {
                            put("id", m.id)
                            put("flowType", m.flowType)
                            put("account", m.account)
                            if (m.targetAccount != null) put("targetAccount", m.targetAccount)
                            put("amount", m.amount)
                            put("cashTendered", m.cashTendered)
                            put("changeReturned", m.changeReturned)
                            put("countsAsEarning", m.countsAsEarning)
                            put("title", m.title)
                            put("notes", m.notes)
                            if (m.customerId != null) put("customerId", m.customerId)
                            put("customerName", m.customerName)
                            if (m.billId != null) put("billId", m.billId)
                            put("occurredAtMillis", m.occurredAtMillis)
                        }
                    )
                }
            }
        )
    }

    suspend fun restoreHisabFromBackupJson(
        hisabDao: HisabDao,
        userId: String,
        root: org.json.JSONObject,
        nowMillis: Long = System.currentTimeMillis()
    ): Triple<Int, Int, Int> {
        val custArr = root.optJSONArray("khataCustomers") ?: org.json.JSONArray()
        val customers = buildList {
            for (i in 0 until custArr.length()) {
                val o = custArr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim().take(80)
                if (name.isBlank()) continue
                add(
                    KhataCustomerEntity(
                        id = o.optString("id", "").ifBlank { "cust_${UUID.randomUUID()}" },
                        userId = userId,
                        name = name,
                        phone = o.optString("phone", "").trim().take(24),
                        address = o.optString("address", "").trim().take(160),
                        notes = o.optString("notes", "").trim().take(300),
                        nextReminderMillis = if (o.has("nextReminderMillis") && !o.isNull("nextReminderMillis")) {
                            o.optLong("nextReminderMillis", 0L).takeIf { it > 0L }
                        } else null,
                        reminderNote = o.optString("reminderNote", "").take(180),
                        createdAtMillis = o.optLong("createdAtMillis", nowMillis).takeIf { it > 0L } ?: nowMillis,
                        updatedAtMillis = o.optLong("updatedAtMillis", nowMillis).takeIf { it > 0L } ?: nowMillis
                    )
                )
            }
        }

        val txArr = root.optJSONArray("khataTransactions") ?: org.json.JSONArray()
        val txs = buildList {
            for (i in 0 until txArr.length()) {
                val o = txArr.optJSONObject(i) ?: continue
                val customerId = o.optString("customerId", "").trim()
                if (customerId.isBlank()) continue
                add(
                    KhataTransactionEntity(
                        id = o.optString("id", "").ifBlank { "ktx_${UUID.randomUUID()}" },
                        userId = userId,
                        customerId = customerId,
                        type = KhataEntryType.fromRaw(o.optString("type", KhataEntryType.DEBT.name)).name,
                        amount = safeNonNegative(o.optDouble("amount", 0.0)),
                        reason = o.optString("reason", "").take(180),
                        serviceCategory = o.optString("serviceCategory", "General").take(60),
                        account = if (o.has("account") && !o.isNull("account")) {
                            LedgerAccount.fromRaw(o.optString("account")).name
                        } else null,
                        cashReceived = safeNonNegative(o.optDouble("cashReceived", 0.0)),
                        changeReturned = safeNonNegative(o.optDouble("changeReturned", 0.0)),
                        billId = if (o.has("billId") && !o.isNull("billId")) o.optString("billId").takeIf { it.isNotBlank() } else null,
                        occurredAtMillis = o.optLong("occurredAtMillis", nowMillis).takeIf { it > 0L } ?: nowMillis,
                        reminderMillis = if (o.has("reminderMillis") && !o.isNull("reminderMillis")) {
                            o.optLong("reminderMillis", 0L).takeIf { it > 0L }
                        } else null,
                        reminderDone = o.optBoolean("reminderDone", false),
                        notes = o.optString("notes", "").take(300)
                    )
                )
            }
        }

        val moneyArr = root.optJSONArray("moneyLedgerEntries") ?: org.json.JSONArray()
        val money = buildList {
            for (i in 0 until moneyArr.length()) {
                val o = moneyArr.optJSONObject(i) ?: continue
                add(
                    MoneyLedgerEntryEntity(
                        id = o.optString("id", "").ifBlank { "mled_${UUID.randomUUID()}" },
                        userId = userId,
                        flowType = MoneyFlowType.fromRaw(o.optString("flowType", MoneyFlowType.DRAWER_DEPOSIT.name)).name,
                        account = LedgerAccount.fromRaw(o.optString("account", LedgerAccount.DRAWER.name)).name,
                        targetAccount = if (o.has("targetAccount") && !o.isNull("targetAccount")) {
                            LedgerAccount.fromRaw(o.optString("targetAccount")).name
                        } else null,
                        amount = safeFinite(o.optDouble("amount", 0.0)).coerceAtLeast(0.0),
                        cashTendered = safeNonNegative(o.optDouble("cashTendered", 0.0)),
                        changeReturned = safeNonNegative(o.optDouble("changeReturned", 0.0)),
                        countsAsEarning = o.optBoolean("countsAsEarning", false),
                        title = o.optString("title", "").take(120),
                        notes = o.optString("notes", "").take(280),
                        customerId = if (o.has("customerId") && !o.isNull("customerId")) o.optString("customerId").takeIf { it.isNotBlank() } else null,
                        customerName = o.optString("customerName", "").take(80),
                        billId = if (o.has("billId") && !o.isNull("billId")) o.optString("billId").takeIf { it.isNotBlank() } else null,
                        occurredAtMillis = o.optLong("occurredAtMillis", nowMillis).takeIf { it > 0L } ?: nowMillis
                    )
                )
            }
        }

        if (customers.isNotEmpty() || txs.isNotEmpty() || money.isNotEmpty()) {
            hisabDao.restoreAllHisabSnapshot(customers, txs, money)
        }
        return Triple(customers.size, txs.size, money.size)
    }
}
