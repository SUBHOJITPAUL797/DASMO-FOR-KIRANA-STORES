package com.example.ui.hisab

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AccountBalances
import com.example.data.model.LedgerAccount
import com.example.data.model.VoiceEntryDraft
import com.example.data.model.VoiceEntryKind
import com.example.data.model.VoiceHisabParser
import com.example.data.model.VoiceHisabPlan
import com.example.data.model.VoiceOpeningDraft
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnSaffronContainer
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.WarmGold
import com.example.ui.theme.ZomatoCrimson
import com.example.ui.viewmodel.VoiceAiUiState
import com.example.util.BarcodeAndReceiptUtils
import com.example.voice.ModelDownloadProgress
import com.example.voice.TinyAsrLanguagePack
import com.example.voice.TinyAsrModelManager
import com.example.voice.TinyAsrSpeechEngine
import com.example.voice.TinyAsrStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private val AiIndigo = Color(0xFF4F46E5)
private val AiIndigoContainer = Color(0xFFEEF2FF)
private val VoiceBankBlue = Color(0xFF2563EB)
private val VoiceBankBlueBg = Color(0xFFEFF6FF)
private val VoiceAepsTeal = Color(0xFF0F766E)
private val VoiceAepsTealBg = Color(0xFFCCFBF1)

private fun formatEditableNumber(value: Double): String {
    if (value <= 0.0) return ""
    return if (abs(value - value.toLong()) < 0.005) value.toLong().toString() else "%.2f".format(value)
}

private fun accountAccent(account: LedgerAccount): Color = when (account) {
    LedgerAccount.DRAWER -> SaffronOrange
    LedgerAccount.BANK -> VoiceBankBlue
    LedgerAccount.AEPS_CASH -> VoiceAepsTeal
    LedgerAccount.AEPS_BANK -> AiIndigo
}

private fun accountBg(account: LedgerAccount): Color = when (account) {
    LedgerAccount.DRAWER -> SaffronContainer
    LedgerAccount.BANK -> VoiceBankBlueBg
    LedgerAccount.AEPS_CASH -> VoiceAepsTealBg
    LedgerAccount.AEPS_BANK -> AiIndigoContainer
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceHisabSheet(
    uiState: VoiceAiUiState,
    currentBalances: AccountBalances,
    isMorningOnboarding: Boolean,
    existingCustomerNames: List<String> = emptyList(),
    onParseTranscript: (String) -> Unit,
    onUpdateOpening: ((VoiceOpeningDraft) -> VoiceOpeningDraft) -> Unit,
    onUpdateEntry: (String, (VoiceEntryDraft) -> VoiceEntryDraft) -> Unit,
    onSwitchEntryAccount: (String, LedgerAccount) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onResetToInput: () -> Unit,
    onConfirmPlan: (VoiceHisabPlan) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val modelManager = remember(context) { TinyAsrModelManager(context) }
    val speechEngine = remember(context, modelManager) { TinyAsrSpeechEngine(context, modelManager) }
    val engineStatus by speechEngine.status.collectAsStateWithLifecycle()
    val audioLevel by speechEngine.audioLevel.collectAsStateWithLifecycle()

    var transcript by remember { mutableStateOf("") }
    var selectedPack by remember { mutableStateOf(modelManager.getSelectedPack()) }
    var readyPacks by remember { mutableStateOf(modelManager.readyPacks()) }
    var downloadProgress by remember { mutableStateOf<ModelDownloadProgress?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var showModelManager by remember { mutableStateOf(false) }
    var speechHint by remember { mutableStateOf<String?>(null) }

    val isListening = engineStatus is TinyAsrStatus.Listening ||
        engineStatus is TinyAsrStatus.LoadingModel ||
        engineStatus is TinyAsrStatus.Finalizing

    fun startDownload(pack: TinyAsrLanguagePack) {
        if (downloadJob?.isActive == true) return
        downloadError = null
        speechHint = null
        downloadProgress = ModelDownloadProgress(
            pack = pack,
            statusLabel = "Connecting to Telegram TinyASR…",
            downloadedBytes = 0L,
            totalBytes = pack.compressedBytes
        )
        downloadJob = scope.launch {
            try {
                val result = modelManager.downloadPack(pack) { progress ->
                    scope.launch { downloadProgress = progress }
                }
                result.onSuccess {
                    readyPacks = modelManager.readyPacks()
                    downloadError = null
                    speechHint = "${pack.displayName} pack ready! Tap the mic to speak offline."
                }.onFailure { err ->
                    downloadError = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Download failed. Check your internet and try again."
                }
            } catch (_: CancellationException) {
                downloadError = null
            } finally {
                downloadProgress = null
                downloadJob = null
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        downloadProgress = null
    }

    fun startListeningInternal() {
        if (!modelManager.isPackReady(selectedPack)) {
            startDownload(selectedPack)
            return
        }
        speechEngine.clearError()
        speechHint = null
        speechEngine.startListening(
            pack = selectedPack,
            existingTranscriptPrefix = transcript,
            customerNames = existingCustomerNames,
            onTranscriptUpdate = { updated ->
                scope.launch { transcript = updated }
            }
        )
    }

    fun stopListeningInternal() {
        speechEngine.stopListening()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListeningInternal()
        } else {
            speechHint = "Microphone permission was denied. You can type your entry below or allow Mic in Settings."
        }
    }

    DisposableEffect(speechEngine) {
        onDispose {
            downloadJob?.cancel()
            speechEngine.close()
        }
    }

    fun toggleMic() {
        if (isListening) {
            stopListeningInternal()
            return
        }
        if (selectedPack !in readyPacks) {
            startDownload(selectedPack)
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startListeningInternal()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (showModelManager) {
        TinyAsrModelManagerDialog(
            readyPacks = readyPacks,
            downloadingPack = downloadProgress?.pack,
            progress = downloadProgress,
            diskSizeMbProvider = { modelManager.diskSizeMb(it) },
            onDownloadPack = { startDownload(it) },
            onDeletePack = { pack ->
                if (pack == selectedPack && isListening) stopListeningInternal()
                speechEngine.unloadCachedModel()
                modelManager.deletePack(pack)
                readyPacks = modelManager.readyPacks()
            },
            onDismiss = { showModelManager = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopListeningInternal()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(AiIndigo, VoiceBankBlue))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column {
                        Text(
                            text = when (uiState) {
                                is VoiceAiUiState.Review -> "Verify Before Saving"
                                else -> if (isMorningOnboarding) "AI Morning Setup" else "AI Voice Entry"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (uiState) {
                                is VoiceAiUiState.Review -> "Check every number — edit anything if needed"
                                is VoiceAiUiState.Parsing -> "Organizing your words into entries…"
                                else -> "Telegram TinyASR on-device • EN, বাংলা & हिन्दी"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = {
                        stopListeningInternal()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close AI Voice Entry")
                }
            }

            when (uiState) {
                is VoiceAiUiState.Idle -> {
                    VoiceInputContent(
                        transcript = transcript,
                        onTranscriptChange = { transcript = it },
                        engineStatus = engineStatus,
                        audioLevel = audioLevel,
                        selectedPack = selectedPack,
                        readyPacks = readyPacks,
                        downloadProgress = downloadProgress,
                        downloadError = downloadError,
                        speechHint = speechHint,
                        isMorningOnboarding = isMorningOnboarding,
                        currentBalances = currentBalances,
                        onSelectPack = { pack ->
                            if (isListening) stopListeningInternal()
                            selectedPack = pack
                            modelManager.setSelectedPack(pack)
                            speechEngine.clearError()
                            downloadError = null
                            speechHint = null
                        },
                        onDownloadPack = { startDownload(selectedPack) },
                        onCancelDownload = { cancelDownload() },
                        onManageModelsClick = { showModelManager = true },
                        onToggleMic = { toggleMic() },
                        onOrganizeClick = {
                            stopListeningInternal()
                            onParseTranscript(transcript)
                        }
                    )
                }

                is VoiceAiUiState.Parsing -> {
                    VoiceParsingContent(transcript = uiState.transcript)
                }

                is VoiceAiUiState.Error -> {
                    VoiceErrorContent(
                        transcript = uiState.transcript,
                        errorMessage = uiState.message,
                        onEditTranscript = {
                            transcript = uiState.transcript
                            onResetToInput()
                        },
                        onRetry = {
                            onParseTranscript(uiState.transcript)
                        }
                    )
                }

                is VoiceAiUiState.Review -> {
                    VoiceReviewContent(
                        transcript = uiState.transcript,
                        plan = uiState.plan,
                        currentBalances = currentBalances,
                        onUpdateOpening = onUpdateOpening,
                        onUpdateEntry = onUpdateEntry,
                        onSwitchEntryAccount = onSwitchEntryAccount,
                        onRemoveEntry = onRemoveEntry,
                        onBackToSpeak = {
                            transcript = uiState.transcript
                            onResetToInput()
                        },
                        onConfirm = { onConfirmPlan(uiState.plan) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceInputContent(
    transcript: String,
    onTranscriptChange: (String) -> Unit,
    engineStatus: TinyAsrStatus,
    audioLevel: Float,
    selectedPack: TinyAsrLanguagePack,
    readyPacks: Set<TinyAsrLanguagePack>,
    downloadProgress: ModelDownloadProgress?,
    downloadError: String?,
    speechHint: String?,
    isMorningOnboarding: Boolean,
    currentBalances: AccountBalances,
    onSelectPack: (TinyAsrLanguagePack) -> Unit,
    onDownloadPack: () -> Unit,
    onCancelDownload: () -> Unit,
    onManageModelsClick: () -> Unit,
    onToggleMic: () -> Unit,
    onOrganizeClick: () -> Unit
) {
    val isListening = engineStatus is TinyAsrStatus.Listening
    val isModelLoading = engineStatus is TinyAsrStatus.LoadingModel
    val isFinalizing = engineStatus is TinyAsrStatus.Finalizing
    val isMicActive = isListening || isModelLoading || isFinalizing
    val isPackReady = selectedPack in readyPacks

    val scrollState = rememberScrollState()
    val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val dynamicScale = (pulseScale + (audioLevel * 0.25f)).coerceAtMost(1.42f)
    val micBg by animateColorAsState(
        targetValue = when {
            isListening -> ZomatoCrimson
            isModelLoading || isFinalizing -> SaffronOrange
            !isPackReady -> Color(0xFF64748B)
            else -> AiIndigo
        },
        animationSpec = tween(220),
        label = "micColor"
    )

    val tipPrompts = remember(isMorningOnboarding) {
        if (isMorningOnboarding) {
            listOf(
                "Opening balances: Drawer, My Bank, AEPS Cash & AEPS Bank",
                "Brought fresh cash today for Drawer and AEPS Cash",
                "Speak in English, বাংলা, or हिन्दी"
            )
        } else {
            listOf(
                "Say cash deposited or withdrawn from Drawer / AEPS",
                "Say AEPS cash given and commission fee",
                "Say customer note, earned amount, and change returned",
                "Say shop expense or customer debt paid"
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 4-account balance strip (Shop vs AEPS strictly separate)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BalanceMiniCell(
                        label = "Cash Drawer",
                        value = BarcodeAndReceiptUtils.formatRupees(currentBalances.drawerBalance),
                        accent = SaffronOrange,
                        modifier = Modifier.weight(1f)
                    )
                    BalanceMiniCell(
                        label = "My Bank (No AEPS)",
                        value = BarcodeAndReceiptUtils.formatRupees(currentBalances.bankBalance),
                        accent = VoiceBankBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BalanceMiniCell(
                        label = "AEPS Cash",
                        value = BarcodeAndReceiptUtils.formatRupees(currentBalances.aepsCashBalance),
                        accent = VoiceAepsTeal,
                        modifier = Modifier.weight(1f)
                    )
                    BalanceMiniCell(
                        label = "AEPS Bank",
                        value = BarcodeAndReceiptUtils.formatRupees(currentBalances.aepsBankBalance),
                        accent = AiIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Telegram TinyASR offline language switcher
        TinyAsrLanguageStrip(
            selectedPack = selectedPack,
            readyPacks = readyPacks,
            downloadingPack = downloadProgress?.pack,
            onSelectPack = onSelectPack,
            onManageModelsClick = onManageModelsClick
        )

        if (!isPackReady) {
            TinyAsrDownloadCard(
                pack = selectedPack,
                progress = downloadProgress,
                errorMessage = downloadError,
                onDownloadClick = onDownloadPack,
                onCancelClick = onCancelDownload
            )
        } else {
            // Big Pulsing Mic Control reacting to live audio level
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 2.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(104.dp)
                ) {
                    if (isListening) {
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .scale(dynamicScale)
                                .clip(CircleShape)
                                .background(ZomatoCrimson.copy(alpha = 0.18f))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(AiIndigoContainer)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = micBg,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isFinalizing, onClick = onToggleMic)
                            .testTag("voice_ai_mic_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isModelLoading || isFinalizing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = if (isListening) "Stop listening" else "Tap to speak offline",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = when (engineStatus) {
                        is TinyAsrStatus.LoadingModel -> "Loading ${engineStatus.pack.displayName} model…"
                        is TinyAsrStatus.Listening -> "Listening (${engineStatus.pack.nativeLabel}) • Tap to finish"
                        is TinyAsrStatus.Finalizing -> "Finalizing words…"
                        is TinyAsrStatus.Error -> "Couldn't listen — tap mic to retry"
                        TinyAsrStatus.Idle -> "Tap mic & speak offline (${selectedPack.nativeLabel})"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isListening -> ZomatoCrimson
                        engineStatus is TinyAsrStatus.Error -> ZomatoCrimson
                        isMicActive -> SaffronOrange
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )

                val displayHint = when {
                    engineStatus is TinyAsrStatus.Error -> engineStatus.message
                    engineStatus is TinyAsrStatus.Listening && engineStatus.sawPause ->
                        "Pause heard — keep speaking or tap Stop when done"
                    else -> speechHint
                }
                displayHint?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (engineStatus is TinyAsrStatus.Error || isListening) ZomatoCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Editable Transcript Field (Speak or Edit/Type)
        OutlinedTextField(
            value = transcript,
            onValueChange = onTranscriptChange,
            label = { Text("What you said (you can also edit or type)") },
            placeholder = {
                Text(
                    if (isMorningOnboarding)
                        "Speak your Drawer, My Bank, AEPS Cash & AEPS Bank amounts..."
                    else
                        "Speak your sale, expense, debt, or AEPS entry..."
                )
            },
            minLines = 3,
            maxLines = 5,
            trailingIcon = {
                if (transcript.isNotBlank()) {
                    IconButton(onClick = { onTranscriptChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear text")
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_ai_transcript_input")
        )

        // Neutral speaking guidance (no hardcoded fake amounts or names)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "What you can speak:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tipPrompts.forEach { tip ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AiIndigoContainer,
                        border = BorderStroke(1.dp, AiIndigo.copy(alpha = 0.2f)),
                        modifier = Modifier.heightIn(min = 38.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = tip,
                                style = MaterialTheme.typography.bodySmall,
                                color = AiIndigo,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Reassurance note
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = EmeraldGreenDeep,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Nothing saves automatically. You will review & confirm every number first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Button(
            onClick = onOrganizeClick,
            enabled = transcript.trim().isNotEmpty(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AiIndigo),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("voice_ai_organize_button")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text("Organize with AI", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun VoiceParsingContent(transcript: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CircularProgressIndicator(
            color = AiIndigo,
            strokeWidth = 3.dp,
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = "Organizing your spoken note…",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "\"$transcript\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(14.dp)
            )
        }
        Text(
            text = "You will check and confirm before anything is saved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VoiceErrorContent(
    transcript: String,
    errorMessage: String,
    onEditTranscript: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CrimsonContainer,
            border = BorderStroke(1.dp, ZomatoCrimson.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = ZomatoCrimson,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Couldn't organize right now",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ZomatoCrimson
                    )
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        if (transcript.isNotBlank()) {
            Text(
                text = "Your words: \"$transcript\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onEditTranscript,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text("Edit / Speak Again")
            }
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AiIndigo),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text("Try Again", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VoiceReviewContent(
    transcript: String,
    plan: VoiceHisabPlan,
    currentBalances: AccountBalances,
    onUpdateOpening: ((VoiceOpeningDraft) -> VoiceOpeningDraft) -> Unit,
    onUpdateEntry: (String, (VoiceEntryDraft) -> VoiceEntryDraft) -> Unit,
    onSwitchEntryAccount: (String, LedgerAccount) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onBackToSpeak: () -> Unit,
    onConfirm: () -> Unit
) {
    val fmt = BarcodeAndReceiptUtils::formatRupees
    val impact = remember(plan, currentBalances) {
        VoiceHisabParser.computeImpact(plan, currentBalances)
    }
    val selectedCount = plan.selectedCount
    var isSaving by remember(plan.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Verification Banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = EmeraldContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = EmeraldGreenDeep,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = plan.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = OnEmeraldContainer
                    )
                    Text(
                        text = "You said: \"$transcript\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnEmeraldContainer.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Live Before → After Impact Preview
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Balance after saving (Shop & AEPS kept separate):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ImpactPill(
                        label = "Cash Drawer",
                        before = fmt(impact.drawerBefore),
                        after = fmt(impact.drawerAfter),
                        accent = SaffronOrange,
                        modifier = Modifier.weight(1f)
                    )
                    ImpactPill(
                        label = "My Bank (No AEPS)",
                        before = fmt(impact.bankBefore),
                        after = fmt(impact.bankAfter),
                        accent = VoiceBankBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ImpactPill(
                        label = "AEPS Cash",
                        before = fmt(impact.aepsCashBefore),
                        after = fmt(impact.aepsCashAfter),
                        accent = VoiceAepsTeal,
                        modifier = Modifier.weight(1f)
                    )
                    ImpactPill(
                        label = "AEPS Bank",
                        before = fmt(impact.aepsBankBefore),
                        after = fmt(impact.aepsBankAfter),
                        accent = AiIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Shop Total: ${fmt(impact.shopTotalAfter)}  •  AEPS Pool: ${fmt(impact.aepsTotalAfter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                if (impact.earningDelta > 0.0 || impact.aepsDelta > 0.0 || abs(impact.debtDelta) > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (impact.earningDelta > 0.0) {
                            Text(
                                text = "Earning +${fmt(impact.earningDelta)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldGreenDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (impact.aepsDelta > 0.0) {
                            Text(
                                text = "AEPS ${fmt(impact.aepsDelta)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = VoiceBankBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (abs(impact.debtDelta) > 0.0) {
                            Text(
                                text = if (impact.debtDelta > 0) "Debt +${fmt(impact.debtDelta)}" else "Recovered ${fmt(abs(impact.debtDelta))}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (impact.debtDelta > 0) ZomatoCrimson else EmeraldGreenDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Opening Balance Review Card
        plan.opening?.let { opening ->
            OpeningReviewCard(
                planId = plan.id,
                opening = opening,
                onUpdate = onUpdateOpening
            )
        }

        // Individual Entry Review Cards
        if (plan.entries.isNotEmpty()) {
            Text(
                text = "Entries to Save (${plan.entries.count { it.included && it.amount > 0.0 }}/${plan.entries.size} checked)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            plan.entries.forEach { draft ->
                EntryReviewCard(
                    draft = draft,
                    onUpdate = { transform -> onUpdateEntry(draft.id, transform) },
                    onSwitchAccount = { acc -> onSwitchEntryAccount(draft.id, acc) },
                    onRemove = { onRemoveEntry(draft.id) }
                )
            }
        }

        // Warning if Drawer or AEPS Cash would go negative
        if (impact.drawerAfter < -0.01 || impact.aepsCashAfter < -0.01) {
            val alertText = buildString {
                append("Heads up: ")
                if (impact.drawerAfter < -0.01) append("Drawer becomes ${fmt(impact.drawerAfter)}. ")
                if (impact.aepsCashAfter < -0.01) append("AEPS Cash becomes ${fmt(impact.aepsCashAfter)}. ")
                append("Double-check your opening balance or payout source.")
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SaffronContainer,
                border = BorderStroke(1.dp, SaffronOrange.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = alertText,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSaffronContainer,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

        // Mandatory Confirm / Edit Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBackToSpeak,
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit / Speak")
            }
            Button(
                onClick = {
                    if (!isSaving) {
                        isSaving = true
                        onConfirm()
                    }
                },
                enabled = selectedCount > 0 && !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenDeep),
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 52.dp)
                    .testTag("voice_ai_confirm_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving…", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Confirm & Save ($selectedCount)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ImpactPill(
    label: String,
    before: String,
    after: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = after,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = before,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Now",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BalanceMiniCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OpeningReviewCard(
    planId: String,
    opening: VoiceOpeningDraft,
    onUpdate: ((VoiceOpeningDraft) -> VoiceOpeningDraft) -> Unit
) {
    var drawerText by remember(planId, opening.included) { mutableStateOf(formatEditableNumber(opening.drawerAmount)) }
    var bankText by remember(planId, opening.included) { mutableStateOf(formatEditableNumber(opening.bankAmount)) }
    var aepsCashText by remember(planId, opening.included) { mutableStateOf(formatEditableNumber(opening.aepsCashAmount)) }
    var aepsBankText by remember(planId, opening.included) { mutableStateOf(formatEditableNumber(opening.aepsBankAmount)) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (opening.included) SaffronContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            1.dp,
            if (opening.included) SaffronOrange.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = opening.included,
                    onCheckedChange = { checked -> onUpdate { it.copy(included = checked) } }
                )
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = SaffronOrange, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Morning Opening Balances",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (opening.addOnTop) "Adds fresh money on top" else "Sets exact balance right now",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (opening.included) {
                Text(
                    text = "Shop Money (Excl. AEPS)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = drawerText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            drawerText = clean
                            onUpdate { it.copy(drawerAmount = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) }
                        },
                        label = { Text("Drawer (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bankText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            bankText = clean
                            onUpdate { it.copy(bankAmount = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) }
                        },
                        label = { Text("My Bank (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "AEPS Money (Separate)",
                    style = MaterialTheme.typography.labelSmall,
                    color = VoiceAepsTeal,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = aepsCashText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            aepsCashText = clean
                            onUpdate { it.copy(aepsCashAmount = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) }
                        },
                        label = { Text("AEPS Cash (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = aepsBankText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            aepsBankText = clean
                            onUpdate { it.copy(aepsBankAmount = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) }
                        },
                        label = { Text("AEPS Bank (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallTogglePill(
                        label = "Exact Balance Now",
                        selected = !opening.addOnTop,
                        onClick = { onUpdate { it.copy(addOnTop = false) } },
                        modifier = Modifier.weight(1f)
                    )
                    SmallTogglePill(
                        label = "Add Fresh Cash",
                        selected = opening.addOnTop,
                        onClick = { onUpdate { it.copy(addOnTop = true) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryReviewCard(
    draft: VoiceEntryDraft,
    onUpdate: ((VoiceEntryDraft) -> VoiceEntryDraft) -> Unit,
    onSwitchAccount: (LedgerAccount) -> Unit,
    onRemove: () -> Unit
) {
    val (icon, tint, bg) = entryVisualStyle(draft.kind)
    var amountText by remember(draft.id) { mutableStateOf(formatEditableNumber(draft.amount)) }
    var feeText by remember(draft.id) { mutableStateOf(formatEditableNumber(draft.commission)) }
    var customerText by remember(draft.id) { mutableStateOf(draft.customerName) }
    var givenText by remember(draft.id) { mutableStateOf(formatEditableNumber(draft.cashTendered)) }
    var returnText by remember(draft.id) { mutableStateOf(formatEditableNumber(draft.changeReturned)) }

    val fmt = BarcodeAndReceiptUtils::formatRupees
    val canSwitchAccount = draft.kind != VoiceEntryKind.NOTE_EXCHANGE

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (draft.included) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, if (draft.included) tint.copy(alpha = 0.38f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Checkbox(
                    checked = draft.included,
                    onCheckedChange = { checked -> onUpdate { it.copy(included = checked) } }
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = draft.kind.displayLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = draft.title.ifBlank { draft.kind.shortHint },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove entry",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (draft.included) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            amountText = clean
                            val parsed = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            onUpdate { it.copy(amount = parsed) }
                        },
                        label = {
                            Text(
                                when (draft.kind) {
                                    VoiceEntryKind.AEPS_WITHDRAWAL -> "Cash Given (₹)"
                                    VoiceEntryKind.SALE_EARNING -> "Earned (₹)"
                                    VoiceEntryKind.NOTE_EXCHANGE -> "Note Size (₹)"
                                    else -> "Amount (₹)"
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )

                    if (draft.kind == VoiceEntryKind.AEPS_WITHDRAWAL) {
                        OutlinedTextField(
                            value = feeText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() || it == '.' }
                                feeText = clean
                                onUpdate { it.copy(commission = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) }
                            },
                            label = { Text("Fee (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }

                if (draft.kind == VoiceEntryKind.SALE_EARNING && (draft.cashTendered > 0.0 || draft.changeReturned > 0.0)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = givenText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() || it == '.' }
                                givenText = clean
                                val g = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                onUpdate { it.copy(cashTendered = g) }
                            },
                            label = { Text("Customer Gave (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = returnText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() || it == '.' }
                                returnText = clean
                                val r = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                onUpdate { it.copy(changeReturned = r) }
                            },
                            label = { Text("Returned (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (draft.kind in setOf(VoiceEntryKind.AEPS_WITHDRAWAL, VoiceEntryKind.DEBT_GIVEN, VoiceEntryKind.DEBT_RECOVERED)) {
                    OutlinedTextField(
                        value = customerText,
                        onValueChange = { raw ->
                            customerText = raw
                            onUpdate { it.copy(customerName = raw) }
                        },
                        label = { Text("Customer Name (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (canSwitchAccount) {
                    when (draft.kind) {
                        VoiceEntryKind.AEPS_WITHDRAWAL -> {
                            Text(
                                text = "Cash paid out from (credits AEPS Bank):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SmallTogglePill(
                                    label = "AEPS Cash",
                                    selected = draft.account != LedgerAccount.DRAWER,
                                    onClick = { onSwitchAccount(LedgerAccount.AEPS_CASH) },
                                    modifier = Modifier.weight(1f)
                                )
                                SmallTogglePill(
                                    label = "Cash Drawer",
                                    selected = draft.account == LedgerAccount.DRAWER,
                                    onClick = { onSwitchAccount(LedgerAccount.DRAWER) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (draft.commission > 0.0) {
                                Text(
                                    text = "Fee received into:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    LedgerAccount.entries.forEach { acc ->
                                        SmallTogglePill(
                                            label = acc.shortLabel,
                                            selected = draft.commissionAccount == acc,
                                            onClick = { onUpdate { it.copy(commissionAccount = acc) } }
                                        )
                                    }
                                }
                            }
                        }
                        VoiceEntryKind.TRANSFER -> {
                            val currentTarget = draft.targetAccount?.takeIf { it != draft.account }
                                ?: VoiceHisabParser.defaultOppositeAccount(draft.account)
                            Text(
                                text = "From:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LedgerAccount.entries.forEach { acc ->
                                    SmallTogglePill(
                                        label = acc.shortLabel,
                                        selected = draft.account == acc,
                                        onClick = { onSwitchAccount(acc) }
                                    )
                                }
                            }
                            Text(
                                text = "To:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LedgerAccount.entries.filterNot { it == draft.account }.forEach { acc ->
                                    SmallTogglePill(
                                        label = acc.shortLabel,
                                        selected = currentTarget == acc,
                                        onClick = { onUpdate { it.copy(targetAccount = acc) } }
                                    )
                                }
                            }
                        }
                        VoiceEntryKind.DRAWER_DEPOSIT,
                        VoiceEntryKind.DRAWER_WITHDRAWAL -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SmallTogglePill(
                                    label = "Cash Drawer",
                                    selected = draft.account != LedgerAccount.AEPS_CASH,
                                    onClick = { onSwitchAccount(LedgerAccount.DRAWER) },
                                    modifier = Modifier.weight(1f)
                                )
                                SmallTogglePill(
                                    label = "AEPS Cash",
                                    selected = draft.account == LedgerAccount.AEPS_CASH,
                                    onClick = { onSwitchAccount(LedgerAccount.AEPS_CASH) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        VoiceEntryKind.BANK_DEPOSIT,
                        VoiceEntryKind.BANK_WITHDRAWAL -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(LedgerAccount.BANK, LedgerAccount.AEPS_CASH, LedgerAccount.AEPS_BANK).forEach { acc ->
                                    SmallTogglePill(
                                        label = acc.shortLabel,
                                        selected = draft.account == acc,
                                        onClick = { onSwitchAccount(acc) }
                                    )
                                }
                            }
                        }
                        else -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LedgerAccount.entries.forEach { acc ->
                                    SmallTogglePill(
                                        label = acc.shortLabel,
                                        selected = draft.account == acc,
                                        onClick = { onSwitchAccount(acc) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline validation for zero amount or inconsistent change math
                if (draft.amount <= 0.0) {
                    Text(
                        text = "Enter an amount greater than ₹0 or uncheck this entry.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ZomatoCrimson,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (draft.kind == VoiceEntryKind.SALE_EARNING && draft.cashTendered > 0.0) {
                    val expectedChange = (draft.cashTendered - draft.amount).coerceAtLeast(0.0)
                    if (abs(expectedChange - draft.changeReturned) > 0.5) {
                        Text(
                            text = "Check change: ${fmt(draft.cashTendered)} − ${fmt(draft.amount)} = ${fmt(expectedChange)} return",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaffronOrange,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Clear 1-line effect summary
                val sourceLabel = if (draft.kind == VoiceEntryKind.AEPS_WITHDRAWAL) {
                    if (draft.account == LedgerAccount.DRAWER) LedgerAccount.DRAWER.shortLabel else LedgerAccount.AEPS_CASH.shortLabel
                } else draft.account.shortLabel
                Text(
                    text = when (draft.kind) {
                        VoiceEntryKind.AEPS_WITHDRAWAL ->
                            "$sourceLabel -${fmt(draft.amount)}  →  AEPS Bank +${fmt(draft.amount)}" +
                                if (draft.commission > 0.0) "  •  Fee +${fmt(draft.commission)} (${draft.commissionAccount.shortLabel})" else ""
                        VoiceEntryKind.SALE_EARNING ->
                            "${draft.account.shortLabel} +${fmt(draft.amount)} earning" +
                                if (draft.cashTendered > 0.0 && draft.changeReturned > 0.0)
                                    " (${fmt(draft.cashTendered)} note → ${fmt(draft.changeReturned)} change)"
                                else ""
                        VoiceEntryKind.EXPENSE -> "${draft.account.shortLabel} -${fmt(draft.amount)}"
                        VoiceEntryKind.DRAWER_DEPOSIT -> "$sourceLabel +${fmt(draft.amount)}"
                        VoiceEntryKind.DRAWER_WITHDRAWAL -> "$sourceLabel -${fmt(draft.amount)}"
                        VoiceEntryKind.BANK_DEPOSIT -> "${draft.account.shortLabel} +${fmt(draft.amount)}"
                        VoiceEntryKind.BANK_WITHDRAWAL -> "${draft.account.shortLabel} -${fmt(draft.amount)}"
                        VoiceEntryKind.TRANSFER -> {
                            val toAcc = draft.targetAccount?.takeIf { it != draft.account }
                                ?: VoiceHisabParser.defaultOppositeAccount(draft.account)
                            "${draft.account.shortLabel} -${fmt(draft.amount)}  →  ${toAcc.shortLabel} +${fmt(draft.amount)}"
                        }
                        VoiceEntryKind.NOTE_EXCHANGE -> "Breaks ${fmt(draft.amount)} note into smaller change"
                        VoiceEntryKind.DEBT_GIVEN ->
                            if (draft.customerName.isNotBlank()) "Adds ${fmt(draft.amount)} udhaar to ${draft.customerName}"
                            else "${draft.account.shortLabel} -${fmt(draft.amount)} debt out"
                        VoiceEntryKind.DEBT_RECOVERED ->
                            if (draft.customerName.isNotBlank()) "Recovers ${fmt(draft.amount)} from ${draft.customerName} → ${draft.account.shortLabel}"
                            else "${draft.account.shortLabel} +${fmt(draft.amount)} recovered"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = PlusJakartaFontFamily
                )
            }
        }
    }
}

@Composable
private fun SmallTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AiIndigoContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (selected) AiIndigo.copy(alpha = 0.55f) else Color.Transparent
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) AiIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun entryVisualStyle(kind: VoiceEntryKind): Triple<ImageVector, Color, Color> = when (kind) {
    VoiceEntryKind.SALE_EARNING -> Triple(Icons.Rounded.PointOfSale, EmeraldGreenDeep, EmeraldContainer)
    VoiceEntryKind.AEPS_WITHDRAWAL -> Triple(Icons.Rounded.Fingerprint, VoiceBankBlue, VoiceBankBlueBg)
    VoiceEntryKind.EXPENSE -> Triple(Icons.Rounded.Remove, ZomatoCrimson, CrimsonContainer)
    VoiceEntryKind.DRAWER_DEPOSIT -> Triple(Icons.Rounded.Payments, SaffronOrange, SaffronContainer)
    VoiceEntryKind.DRAWER_WITHDRAWAL -> Triple(Icons.AutoMirrored.Rounded.CallMade, ZomatoCrimson, CrimsonContainer)
    VoiceEntryKind.BANK_DEPOSIT -> Triple(Icons.Rounded.AccountBalance, VoiceBankBlue, VoiceBankBlueBg)
    VoiceEntryKind.BANK_WITHDRAWAL -> Triple(Icons.AutoMirrored.Rounded.CallMade, ZomatoCrimson, CrimsonContainer)
    VoiceEntryKind.TRANSFER -> Triple(Icons.Rounded.SwapHoriz, SaffronOrange, SaffronContainer)
    VoiceEntryKind.NOTE_EXCHANGE -> Triple(Icons.Rounded.CurrencyExchange, WarmGold, SaffronContainer)
    VoiceEntryKind.DEBT_GIVEN -> Triple(Icons.AutoMirrored.Rounded.CallMade, ZomatoCrimson, CrimsonContainer)
    VoiceEntryKind.DEBT_RECOVERED -> Triple(Icons.AutoMirrored.Rounded.CallReceived, EmeraldGreenDeep, EmeraldContainer)
}
