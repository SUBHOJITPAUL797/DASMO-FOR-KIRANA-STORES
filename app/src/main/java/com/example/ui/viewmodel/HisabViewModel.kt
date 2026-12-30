package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountBalances
import com.example.data.model.Bill
import com.example.data.model.CustomerLedgerSummary
import com.example.data.model.EarningsPeriod
import com.example.data.model.KhataCustomer
import com.example.data.model.KhataTransaction
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.data.model.MoneyLedgerEntry
import com.example.data.model.PeriodReport
import com.example.data.model.SmartQueryAnswer
import com.example.data.model.UiState
import com.example.data.model.VoiceEntryKind
import com.example.data.model.VoiceHisabPlan
import com.example.data.repository.HisabRepository
import com.example.util.HisabAnalyticsEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HisabViewModel(
    private val repository: HisabRepository,
    private val currentUserId: String,
    billsFlow: StateFlow<UiState<List<Bill>>>
) : ViewModel() {

    val customers: StateFlow<List<KhataCustomer>> = repository.observeCustomers(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val transactions: StateFlow<List<KhataTransaction>> = repository.observeTransactions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val moneyEntries: StateFlow<List<MoneyLedgerEntry>> = repository.observeMoneyEntries(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _bills = MutableStateFlow<List<Bill>>(emptyList())
    private val _dayTick = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            repository.rescheduleAllFutureReminders(currentUserId)
        }
        viewModelScope.launch {
            var backfillChecked = false
            billsFlow.collect { state ->
                if (state is UiState.Success) {
                    _bills.value = state.data
                    if (!backfillChecked && state.data.isNotEmpty()) {
                        backfillChecked = true
                        repository.backfillExistingPosBillsIfNeeded(currentUserId, state.data)
                    }
                }
            }
        }
    }

    private val _selectedPeriod = MutableStateFlow(EarningsPeriod.TODAY)
    val selectedPeriod: StateFlow<EarningsPeriod> = _selectedPeriod.asStateFlow()

    private val _lastQuestion = MutableStateFlow("")
    val lastQuestion: StateFlow<String> = _lastQuestion.asStateFlow()

    private val _answerPulse = MutableStateFlow(0)
    val answerPulse: StateFlow<Int> = _answerPulse.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val customerSummaries: StateFlow<List<CustomerLedgerSummary>> = combine(
        customers,
        transactions,
        _dayTick
    ) { custList, txList, _ ->
        HisabAnalyticsEngine.computeCustomerSummaries(custList, txList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val accountBalances: StateFlow<AccountBalances> = combine(
        moneyEntries,
        customerSummaries,
        _bills,
        _dayTick
    ) { entries, summaries, bills, _ ->
        HisabAnalyticsEngine.computeAccountBalances(entries, summaries, bills)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AccountBalances())

    val periodReport: StateFlow<PeriodReport> = combine(
        _selectedPeriod,
        _bills,
        moneyEntries,
        transactions,
        _dayTick
    ) { period, bills, entries, txs, _ ->
        HisabAnalyticsEngine.computePeriodReport(period, bills, entries, txs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PeriodReport(EarningsPeriod.TODAY))

    val todayReport: StateFlow<PeriodReport> = combine(
        _bills,
        moneyEntries,
        transactions,
        _dayTick
    ) { bills, entries, txs, _ ->
        HisabAnalyticsEngine.computePeriodReport(EarningsPeriod.TODAY, bills, entries, txs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PeriodReport(EarningsPeriod.TODAY))

    val monthReport: StateFlow<PeriodReport> = combine(
        _bills,
        moneyEntries,
        transactions,
        _dayTick
    ) { bills, entries, txs, _ ->
        HisabAnalyticsEngine.computePeriodReport(EarningsPeriod.MONTH, bills, entries, txs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PeriodReport(EarningsPeriod.MONTH))

    val smartAnswer: StateFlow<SmartQueryAnswer> = combine(
        _lastQuestion,
        _answerPulse,
        _bills,
        moneyEntries,
        transactions,
        customerSummaries
    ) { args ->
        val question = args[0] as String
        @Suppress("UNCHECKED_CAST")
        val bills = args[2] as List<Bill>
        @Suppress("UNCHECKED_CAST")
        val entries = args[3] as List<MoneyLedgerEntry>
        @Suppress("UNCHECKED_CAST")
        val txs = args[4] as List<KhataTransaction>
        @Suppress("UNCHECKED_CAST")
        val summaries = args[5] as List<CustomerLedgerSummary>
        val balances = HisabAnalyticsEngine.computeAccountBalances(entries, summaries, bills)
        HisabAnalyticsEngine.answerQuestion(
            rawQuery = question,
            bills = bills,
            moneyEntries = entries,
            khataTransactions = txs,
            customerSummaries = summaries,
            balances = balances
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        HisabAnalyticsEngine.answerQuestion(
            "",
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            AccountBalances()
        )
    )

    fun refreshNow() {
        _dayTick.value += 1
    }

    fun rescheduleReminders() {
        viewModelScope.launch {
            repository.rescheduleAllFutureReminders(currentUserId)
            _dayTick.value += 1
        }
    }

    fun selectPeriod(period: EarningsPeriod) {
        _selectedPeriod.value = period
    }

    fun askQuestion(query: String) {
        val clean = query.trim()
        if (clean.isNotBlank()) {
            _lastQuestion.value = clean
            _answerPulse.value += 1
        }
    }

    fun saveCustomer(
        existingId: String?,
        name: String,
        phone: String,
        address: String,
        notes: String,
        openingOldDebt: Double = 0.0,
        openingDebtReason: String = "",
        onSaved: (KhataCustomer) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveCustomer(
                userId = currentUserId,
                existingId = existingId,
                name = name,
                phone = phone,
                address = address,
                notes = notes,
                openingOldDebt = openingOldDebt,
                openingDebtReason = openingDebtReason
            )
            res.onSuccess { saved ->
                onSaved(saved)
                _events.emit(if (existingId == null) "Customer profile created: ${saved.name}" else "Updated ${saved.name}'s profile")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save customer")
            }
        }
    }

    fun deleteCustomer(customer: KhataCustomer, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteCustomer(currentUserId, customer.id)
            res.onSuccess {
                onDeleted()
                _events.emit("Deleted profile for ${customer.name}")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not delete customer")
            }
        }
    }

    fun setCustomerReminder(
        customer: KhataCustomer,
        reminderMillis: Long?,
        note: String,
        currentAmountDue: Double
    ) {
        viewModelScope.launch {
            val res = repository.setCustomerReminder(
                userId = currentUserId,
                customerId = customer.id,
                reminderMillis = reminderMillis,
                note = note,
                currentAmountDue = currentAmountDue
            )
            res.onSuccess {
                if (reminderMillis != null) {
                    _events.emit("Reminder set for ${customer.name} (${HisabAnalyticsEngine.formatDayMonthTime(reminderMillis)})")
                } else {
                    _events.emit("Reminder cleared for ${customer.name}")
                }
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not update reminder")
            }
        }
    }

    fun addCustomerDebt(
        customerId: String,
        amount: Double,
        isHistoricalRecord: Boolean,
        reason: String,
        serviceCategory: String,
        notes: String,
        occurredAtMillis: Long,
        deductFromAccount: LedgerAccount?,
        reminderMillis: Long?,
        currentBalanceBefore: Double,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.recordCustomerDebt(
                userId = currentUserId,
                customerId = customerId,
                amount = amount,
                isHistoricalRecord = isHistoricalRecord,
                reason = reason,
                serviceCategory = serviceCategory,
                notes = notes,
                occurredAtMillis = occurredAtMillis,
                deductFromAccount = deductFromAccount,
                reminderMillis = reminderMillis,
                currentBalanceBefore = currentBalanceBefore
            )
            res.onSuccess {
                onSaved()
                _events.emit(if (isHistoricalRecord) "Old debt record saved to profile!" else "Debt added to customer ledger!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not record debt")
            }
        }
    }

    fun collectCustomerPayment(
        customerId: String,
        amount: Double,
        account: LedgerAccount,
        notes: String,
        occurredAtMillis: Long,
        clearReminderIfSettled: Boolean,
        currentBalanceBefore: Double,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.recordCustomerPayment(
                userId = currentUserId,
                customerId = customerId,
                amount = amount,
                account = account,
                notes = notes,
                occurredAtMillis = occurredAtMillis,
                clearReminderIfSettled = clearReminderIfSettled,
                currentBalanceBefore = currentBalanceBefore
            )
            res.onSuccess {
                onSaved()
                _events.emit("Payment recovered into ${account.shortLabel}!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save payment")
            }
        }
    }

    fun deleteKhataTransaction(txId: String) {
        viewModelScope.launch {
            val res = repository.deleteKhataTransaction(currentUserId, txId)
            res.onSuccess {
                _events.emit("Ledger entry removed")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not remove entry")
            }
        }
    }

    fun recordMoneyEntry(
        flowType: MoneyFlowType,
        account: LedgerAccount,
        targetAccount: LedgerAccount? = null,
        amount: Double,
        cashTendered: Double = 0.0,
        changeReturned: Double = 0.0,
        title: String,
        notes: String,
        occurredAtMillis: Long = System.currentTimeMillis(),
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.recordMoneyEntry(
                userId = currentUserId,
                flowType = flowType,
                account = account,
                targetAccount = targetAccount,
                amount = amount,
                cashTendered = cashTendered,
                changeReturned = changeReturned,
                title = title,
                notes = notes,
                occurredAtMillis = occurredAtMillis
            )
            res.onSuccess {
                onSaved()
                _events.emit("${flowType.shortLabel} recorded!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save entry")
            }
        }
    }

    fun recordAepsWithdrawal(
        amount: Double,
        commission: Double,
        commissionAccount: LedgerAccount,
        customerName: String,
        notes: String,
        sourceCashAccount: LedgerAccount = LedgerAccount.AEPS_CASH,
        occurredAtMillis: Long = System.currentTimeMillis(),
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.recordAepsWithdrawal(
                userId = currentUserId,
                amount = amount,
                commission = commission,
                commissionAccount = commissionAccount,
                customerName = customerName,
                notes = notes,
                sourceCashAccount = sourceCashAccount,
                occurredAtMillis = occurredAtMillis
            )
            res.onSuccess {
                onSaved()
                _events.emit("AEPS cash withdrawal recorded!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save AEPS withdrawal")
            }
        }
    }

    fun saveDailyOpeningBalance(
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
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveDailyOpeningBalance(
                userId = currentUserId,
                targetDrawer = targetDrawer,
                targetBank = targetBank,
                currentDrawer = currentDrawer,
                currentBank = currentBank,
                addOnTop = addOnTop,
                note = note,
                targetAepsCash = targetAepsCash,
                targetAepsBank = targetAepsBank,
                currentAepsCash = currentAepsCash,
                currentAepsBank = currentAepsBank
            )
            res.onSuccess {
                onSaved()
                _events.emit(
                    if (addOnTop) "Morning balances added!" else "Today's opening balances updated!"
                )
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save opening balance")
            }
        }
    }

    fun deleteMoneyEntry(entryId: String) {
        viewModelScope.launch {
            val res = repository.deleteMoneyEntry(currentUserId, entryId)
            res.onSuccess {
                _events.emit("Cash/Bank entry removed")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not remove entry")
            }
        }
    }

    fun applyVerifiedVoicePlan(
        plan: VoiceHisabPlan,
        onCompleted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            var savedCount = 0
            var failedCount = 0
            val now = System.currentTimeMillis()
            var runningDrawer = accountBalances.value.drawerBalance
            var runningBank = accountBalances.value.bankBalance
            var runningAepsCash = accountBalances.value.aepsCashBalance
            var runningAepsBank = accountBalances.value.aepsBankBalance

            val opening = plan.opening
            if (opening != null && opening.included) {
                val res = repository.saveDailyOpeningBalance(
                    userId = currentUserId,
                    targetDrawer = opening.drawerAmount,
                    targetBank = opening.bankAmount,
                    currentDrawer = runningDrawer,
                    currentBank = runningBank,
                    addOnTop = opening.addOnTop,
                    note = opening.note.ifBlank { "Morning opening (Voice AI)" },
                    targetAepsCash = opening.aepsCashAmount,
                    targetAepsBank = opening.aepsBankAmount,
                    currentAepsCash = runningAepsCash,
                    currentAepsBank = runningAepsBank
                )
                if (res.isSuccess) {
                    savedCount++
                    if (opening.addOnTop) {
                        runningDrawer += opening.drawerAmount
                        runningBank += opening.bankAmount
                        runningAepsCash += opening.aepsCashAmount
                        runningAepsBank += opening.aepsBankAmount
                    } else {
                        runningDrawer = opening.drawerAmount
                        runningBank = opening.bankAmount
                        runningAepsCash = opening.aepsCashAmount
                        runningAepsBank = opening.aepsBankAmount
                    }
                } else {
                    failedCount++
                }
            }

            // Build mutable lookup map of known customers & balances so multiple entries for the same customer stay consistent
            val knownCustomersByLower = customers.value.associateBy { it.name.trim().lowercase() }.toMutableMap()
            val runningCustomerDue = customerSummaries.value.associate { it.customer.id to it.currentBalance }.toMutableMap()

            suspend fun resolveOrCreateCustomer(rawName: String): KhataCustomer? {
                val cleanName = rawName.trim()
                if (cleanName.isBlank()) return null
                val lower = cleanName.lowercase()
                knownCustomersByLower[lower]?.let { return it }
                val fuzzy = knownCustomersByLower.entries.firstOrNull { (key, _) ->
                    key.startsWith(lower) || lower.startsWith(key)
                }?.value
                if (fuzzy != null) return fuzzy
                val created = repository.saveCustomer(
                    userId = currentUserId,
                    existingId = null,
                    name = cleanName,
                    phone = "",
                    address = "",
                    notes = "Created via AI Voice Entry"
                ).getOrNull() ?: return null
                knownCustomersByLower[created.name.trim().lowercase()] = created
                runningCustomerDue[created.id] = 0.0
                return created
            }

            plan.entries.filter { it.included && it.amount > 0.0 }.forEachIndexed { idx, draft ->
                val ts = now + idx * 5L
                val result: Result<Any> = when (draft.kind) {
                    VoiceEntryKind.AEPS_WITHDRAWAL -> repository.recordAepsWithdrawal(
                        userId = currentUserId,
                        amount = draft.amount,
                        commission = draft.commission,
                        commissionAccount = draft.commissionAccount,
                        customerName = draft.customerName,
                        notes = draft.notes.ifBlank { "Added via AI Voice" },
                        sourceCashAccount = if (draft.account == LedgerAccount.DRAWER) LedgerAccount.DRAWER else LedgerAccount.AEPS_CASH,
                        occurredAtMillis = ts
                    )

                    VoiceEntryKind.DEBT_GIVEN -> {
                        val customer = resolveOrCreateCustomer(draft.customerName)
                        if (customer != null) {
                            val currentDue = runningCustomerDue[customer.id] ?: 0.0
                            val debtRes = repository.recordCustomerDebt(
                                userId = currentUserId,
                                customerId = customer.id,
                                amount = draft.amount,
                                isHistoricalRecord = false,
                                reason = draft.title.ifBlank { "Udhaar via Voice AI" },
                                serviceCategory = "Grocery / Goods",
                                notes = draft.notes,
                                occurredAtMillis = ts,
                                deductFromAccount = null,
                                reminderMillis = null,
                                currentBalanceBefore = currentDue
                            )
                            if (debtRes.isSuccess) {
                                runningCustomerDue[customer.id] = (currentDue + draft.amount).coerceAtLeast(0.0)
                            }
                            debtRes
                        } else {
                            repository.recordMoneyEntry(
                                userId = currentUserId,
                                flowType = MoneyFlowType.DEBT_GIVEN,
                                account = draft.account,
                                targetAccount = null,
                                amount = draft.amount,
                                title = draft.title.ifBlank { "Debt Given" },
                                notes = draft.notes.ifBlank { "Added via AI Voice" },
                                occurredAtMillis = ts
                            )
                        }
                    }

                    VoiceEntryKind.DEBT_RECOVERED -> {
                        val customer = resolveOrCreateCustomer(draft.customerName)
                        if (customer != null) {
                            val currentDue = runningCustomerDue[customer.id] ?: 0.0
                            val payRes = repository.recordCustomerPayment(
                                userId = currentUserId,
                                customerId = customer.id,
                                amount = draft.amount,
                                account = draft.account,
                                notes = draft.notes.ifBlank { draft.title.ifBlank { "Recovered via AI Voice" } },
                                occurredAtMillis = ts,
                                clearReminderIfSettled = true,
                                currentBalanceBefore = currentDue
                            )
                            if (payRes.isSuccess) {
                                runningCustomerDue[customer.id] = (currentDue - draft.amount).coerceAtLeast(0.0)
                            }
                            payRes
                        } else {
                            repository.recordMoneyEntry(
                                userId = currentUserId,
                                flowType = MoneyFlowType.DEBT_RECOVERED,
                                account = draft.account,
                                targetAccount = null,
                                amount = draft.amount,
                                title = draft.title.ifBlank { "Debt Recovered" },
                                notes = draft.notes.ifBlank { "Added via AI Voice" },
                                occurredAtMillis = ts
                            )
                        }
                    }

                    else -> {
                        val effectiveTendered = if (draft.kind == VoiceEntryKind.NOTE_EXCHANGE) {
                            maxOf(draft.cashTendered, draft.amount)
                        } else {
                            draft.cashTendered
                        }
                        repository.recordMoneyEntry(
                            userId = currentUserId,
                            flowType = draft.kind.toMoneyFlowType(),
                            account = draft.account,
                            targetAccount = draft.targetAccount,
                            amount = draft.amount,
                            cashTendered = effectiveTendered,
                            changeReturned = draft.changeReturned,
                            title = draft.title.ifBlank { draft.kind.displayLabel },
                            notes = draft.notes.ifBlank { "Added via AI Voice" },
                            occurredAtMillis = ts
                        )
                    }
                }

                if (result.isSuccess) savedCount++ else failedCount++
            }

            onCompleted()
            if (savedCount > 0 && failedCount == 0) {
                _events.emit("Saved $savedCount verified ${if (savedCount == 1) "entry" else "entries"}!")
            } else if (savedCount > 0) {
                _events.emit("Saved $savedCount entries ($failedCount failed — please check cashbook).")
            } else {
                _events.emit("Could not save voice entries. Please try again.")
            }
        }
    }
}
