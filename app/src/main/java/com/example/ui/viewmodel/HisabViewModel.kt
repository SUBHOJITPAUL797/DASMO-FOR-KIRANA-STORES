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

    private val _lastQuestion = MutableStateFlow("How much did I earn today?")
    val lastQuestion: StateFlow<String> = _lastQuestion.asStateFlow()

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
        _bills,
        moneyEntries,
        transactions,
        customerSummaries
    ) { question, bills, entries, txs, summaries ->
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
            "How much did I earn today?",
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
}
