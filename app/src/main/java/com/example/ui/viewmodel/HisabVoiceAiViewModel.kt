package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountBalances
import com.example.data.model.LedgerAccount
import com.example.data.model.VoiceEntryDraft
import com.example.data.model.VoiceEntryKind
import com.example.data.model.VoiceHisabParser
import com.example.data.model.VoiceHisabPlan
import com.example.data.model.VoiceOpeningDraft
import com.example.util.BarcodeAndReceiptUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "HisabVoiceAiVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface VoiceAiUiState {
    data object Idle : VoiceAiUiState
    data class Parsing(val transcript: String) : VoiceAiUiState
    data class Review(val transcript: String, val plan: VoiceHisabPlan) : VoiceAiUiState
    data class Error(val transcript: String, val message: String) : VoiceAiUiState
}

class HisabVoiceAiViewModel : ViewModel() {

    private val voicePlanSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(
                description = "Short friendly 1-sentence plain-English confirmation of what the shopkeeper said."
            ),
            "mode" to Schema.enumeration(
                values = listOf("MORNING_OPENING", "TRANSACTIONS", "MIXED"),
                description = "MORNING_OPENING if setting/bringing starting drawer/bank cash; TRANSACTIONS if logging mid-day sales/AEPS/expenses/debts; MIXED if both."
            ),
            "openingBalance" to Schema.obj(
                properties = mapOf(
                    "hasOpening" to Schema.boolean(
                        description = "True only if the speaker mentioned starting/current opening cash in drawer and/or bank/AEPS."
                    ),
                    "drawerAmount" to Schema.double(
                        description = "Cash in drawer (galla) in rupees. Use 0 if not mentioned."
                    ),
                    "bankOrAepsAmount" to Schema.double(
                        description = "Balance in bank/UPI/AEPS/EPS/APS account in rupees. Use 0 if not mentioned."
                    ),
                    "addOnTop" to Schema.boolean(
                        description = "True if speaker says 'brought fresh/extra cash today to add'. False if speaker says 'today I have X in drawer / starting balance is X'."
                    ),
                    "note" to Schema.string(
                        description = "Optional short note such as 'Morning shop opening'."
                    )
                ),
                optionalProperties = listOf("note")
            ),
            "entries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = VoiceEntryKind.entries.map { it.name },
                            description = "Type of transaction. Map AEPS/APS/EPS/Aadhaar/thumb cash withdrawal to AEPS_WITHDRAWAL."
                        ),
                        "amount" to Schema.double(
                            description = "Primary rupee amount. For SALE_EARNING with change, use the net EARNED amount (not the big note). For AEPS_WITHDRAWAL, use cash given to customer. For NOTE_EXCHANGE, use note size."
                        ),
                        "account" to Schema.enumeration(
                            values = listOf("DRAWER", "BANK"),
                            description = "Primary account affected. Use DRAWER for physical cash, BANK for UPI/online/bank."
                        ),
                        "targetAccount" to Schema.enumeration(
                            values = listOf("DRAWER", "BANK", "NONE"),
                            description = "Destination account for TRANSFER or AEPS_WITHDRAWAL (use BANK for AEPS_WITHDRAWAL). Otherwise NONE."
                        ),
                        "cashTendered" to Schema.double(
                            description = "Note given by customer when paying for SALE_EARNING (e.g., 500 when customer gave 500 note for 300 earning). 0 otherwise."
                        ),
                        "changeReturned" to Schema.double(
                            description = "Change returned to customer for SALE_EARNING (e.g., 200). 0 otherwise."
                        ),
                        "commission" to Schema.double(
                            description = "Extra fee/commission earned on AEPS_WITHDRAWAL. 0 if none mentioned."
                        ),
                        "commissionAccount" to Schema.enumeration(
                            values = listOf("DRAWER", "BANK"),
                            description = "Account where AEPS commission was received. Default DRAWER."
                        ),
                        "customerName" to Schema.string(
                            description = "Customer name if mentioned, empty string otherwise."
                        ),
                        "title" to Schema.string(
                            description = "Short 2-5 word plain-English label for the cashbook."
                        ),
                        "notes" to Schema.string(
                            description = "Optional extra details from speech."
                        )
                    ),
                    optionalProperties = listOf(
                        "targetAccount",
                        "cashTendered",
                        "changeReturned",
                        "commission",
                        "commissionAccount",
                        "customerName",
                        "notes"
                    )
                ),
                description = "List of individual mid-day transactions extracted from speech. Empty array if speaker only gave opening balance."
            )
        ),
        optionalProperties = listOf("openingBalance")
    )

    private val sharedSystemInstruction = content {
        text(
            """
            You are a smart voice bookkeeping assistant for an Indian Kirana / AEPS shopkeeper.
            The user speaks casually in English, Hinglish, or Hindi-transliterated phrases about their shop money.
            Speech recognition often transcribes:
            - "AEPS" as "APS", "EPS", "A.E.P.S", "Aadhar withdrawal", "thumb cash", or "bank withdrawal for customer".
            - "Drawer" as "galla", "cash box", "counter cash", "drawer cash".
            - "Bank / Online / AEPS wallet" as "online", "bank", "UPI", "EPS", "APS", "PhonePe", "GPay", "Paytm".
            - "Expenses" as "kharcha", "spent", "paid for tea/electricity/rent/transport".
            - "Udhaar / Debt" as "debt", "credit", "udhar", "baki", "due".
            - "Debt recovered" as "vasool", "paid back", "returned old money", "gave back udhaar".
            - "Change / Note" as "khulla", "change", "note diya", "wapas diya".

            Rules:
            1. Morning Opening vs Mid-Day:
               - If speaker says "today I have 15,500 in drawer and 5,000 in bank/AEPS" or "opening balance is...", set openingBalance.hasOpening = true and addOnTop = false.
               - If speaker says "I brought 15,500 fresh cash today to add", set openingBalance.hasOpening = true and addOnTop = true.
               - Do NOT duplicate opening balance amounts into entries[].
            2. AEPS Withdrawal:
               - When a customer withdraws money from their bank via AEPS and the shopkeeper hands them cash from the drawer, create type = AEPS_WITHDRAWAL, amount = cash given, account = DRAWER, targetAccount = BANK.
               - If a fee/commission is mentioned (e.g., "fee 20" or "commission 15"), set commission = that fee and commissionAccount = DRAWER (or BANK if explicitly online).
            3. Sale with Note & Change:
               - If speaker says "customer gave 500 note, earned 300, returned 200", create type = SALE_EARNING, amount = 300, cashTendered = 500, changeReturned = 200, account = DRAWER.
            4. Note Breaking (no earning):
               - If speaker just gave change for a 500 note without selling anything, use type = NOTE_EXCHANGE, amount = 500, account = DRAWER.
            5. Customer Debt / Payment:
               - Match exact existing customer names provided in the prompt context whenever close.
               - For "Ramesh took 400 udhaar", use DEBT_GIVEN with customerName = "Ramesh".
               - For "Ramesh paid 500 back", use DEBT_RECOVERED with customerName = "Ramesh".
            6. Multi-entry speech:
               - Split multiple spoken actions into separate entries[] items cleanly.
            7. Never invent amounts not implied by the speaker. Keep summary warm, concise, and easy to verify.
            """.trimIndent()
        )
    }

    private fun createStructuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voicePlanSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        createStructuredModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createStructuredModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<VoiceAiUiState>(VoiceAiUiState.Idle)
    val uiState: StateFlow<VoiceAiUiState> = _uiState.asStateFlow()
    private var parseJob: Job? = null

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun reset() {
        parseJob?.cancel()
        parseJob = null
        _uiState.value = VoiceAiUiState.Idle
    }

    fun parseTranscript(
        transcript: String,
        currentBalances: AccountBalances,
        existingCustomerNames: List<String>,
        isMorningOnboardingHint: Boolean
    ) {
        val clean = transcript.trim()
        if (clean.isBlank()) {
            _uiState.value = VoiceAiUiState.Error(
                transcript = "",
                message = "Please speak or type what you want to record first."
            )
            return
        }

        parseJob?.cancel()
        parseJob = viewModelScope.launch {
            _uiState.value = VoiceAiUiState.Parsing(clean)
            try {
                val contextPrompt = buildString {
                    appendLine("Shop context:")
                    appendLine("- Current Drawer balance in app: ${BarcodeAndReceiptUtils.formatRupees(currentBalances.drawerBalance)}")
                    appendLine("- Current Online / Bank / AEPS balance in app: ${BarcodeAndReceiptUtils.formatRupees(currentBalances.bankBalance)}")
                    appendLine("- Today's opening balance already set: ${currentBalances.hasTodayOpeningSnapshot}")
                    appendLine("- Entry mode hint: ${if (isMorningOnboardingHint) "Morning start of day onboarding" else "Mid-day cash/AEPS/sale/debt entry"}")
                    if (existingCustomerNames.isNotEmpty()) {
                        appendLine("- Known customer names: ${existingCustomerNames.take(40).joinToString(", ")}")
                    }
                    appendLine()
                    appendLine("Spoken message from shopkeeper:")
                    appendLine("\"$clean\"")
                }

                val jsonString = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(contextPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    _uiState.value = VoiceAiUiState.Error(
                        transcript = clean,
                        message = "AI returned an empty response. Please try again."
                    )
                    return@launch
                }

                val plan = VoiceHisabParser.parsePlanJson(jsonString)
                if (plan.opening == null && plan.entries.isEmpty()) {
                    _uiState.value = VoiceAiUiState.Error(
                        transcript = clean,
                        message = "I couldn't find a clear rupee amount to record. Please mention the amount (for example: \"15500 in drawer, 5000 in bank\" or \"Gave 2000 AEPS cash fee 20\")."
                    )
                    return@launch
                }

                _uiState.value = VoiceAiUiState.Review(transcript = clean, plan = plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice AI parsing timed out after fallback attempt", e)
                _uiState.value = VoiceAiUiState.Error(
                    transcript = clean,
                    message = "AI request timed out. Please check your internet and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse voice Hisab transcript", e)
                _uiState.value = VoiceAiUiState.Error(
                    transcript = clean,
                    message = e.localizedMessage ?: "Could not organize your voice note right now."
                )
            }
        }
    }

    fun updateOpening(transform: (VoiceOpeningDraft) -> VoiceOpeningDraft) {
        val current = _uiState.value as? VoiceAiUiState.Review ?: return
        val existing = current.plan.opening ?: return
        _uiState.value = current.copy(plan = current.plan.copy(opening = transform(existing)))
    }

    fun updateEntry(entryId: String, transform: (VoiceEntryDraft) -> VoiceEntryDraft) {
        val current = _uiState.value as? VoiceAiUiState.Review ?: return
        val updated = current.plan.entries.map { if (it.id == entryId) transform(it) else it }
        _uiState.value = current.copy(plan = current.plan.copy(entries = updated))
    }

    fun removeEntry(entryId: String) {
        val current = _uiState.value as? VoiceAiUiState.Review ?: return
        val updated = current.plan.entries.filterNot { it.id == entryId }
        _uiState.value = current.copy(plan = current.plan.copy(entries = updated))
    }

    fun switchAccount(entryId: String, newAccount: LedgerAccount) {
        updateEntry(entryId) { draft ->
            if (draft.kind == VoiceEntryKind.TRANSFER) {
                val newTarget = if (newAccount == LedgerAccount.DRAWER) LedgerAccount.BANK else LedgerAccount.DRAWER
                draft.copy(account = newAccount, targetAccount = newTarget)
            } else {
                draft.copy(account = newAccount)
            }
        }
    }
}
