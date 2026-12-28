package com.example.ui.scanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CartItem
import com.example.data.model.CartSummary
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.SaffronOrangeDeep
import com.example.util.BarcodeAndReceiptUtils
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen Fast Scan-to-Sell POS Register.
 *
 * Shopkeepers point the camera at items continuously to add them straight to the active bill,
 * adjust quantities inline, instantly add & bill any unlisted barcode, or finish with 1-tap Cash
 * or full UPI/Checkout without ever returning to the catalog grid.
 */
@Composable
fun BarcodeScannerSheet(
    multiScanEnabled: Boolean,
    cartItems: List<CartItem>,
    cartSummary: CartSummary,
    lastScanFeedback: String?,
    lastScannedProductId: String?,
    isPaused: Boolean,
    isBusy: Boolean,
    onToggleMultiScan: (Boolean) -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onIncrementPack: (Product) -> Unit,
    onDecrementPack: (String) -> Unit,
    onEditLooseWeight: (Product) -> Unit,
    onRemoveCartLine: (String) -> Unit,
    onQuickCashBill: () -> Unit,
    onViewBill: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var beepEnabled by remember { mutableStateOf(true) }
    var showManualInput by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }
    var scanFlashActive by remember { mutableStateOf(false) }
    var lastScanPulseStamp by remember { mutableLongStateOf(0L) }

    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 85) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { toneGenerator?.release() }
        }
    }

    LaunchedEffect(lastScanPulseStamp) {
        if (lastScanPulseStamp > 0L) {
            scanFlashActive = true
            delay(320L)
            scanFlashActive = false
        }
    }

    var permissionDeniedOnce by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permissionDeniedOnce = true
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun triggerScanFeedbackAndDispatch(rawCode: String) {
        val clean = rawCode.trim()
        if (clean.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (beepEnabled) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 95) }
        }
        lastScanPulseStamp = System.currentTimeMillis()
        onBarcodeScanned(clean)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Top Dark Pro Scanner Section (Camera + Controls)
            Surface(
                color = Color(0xFF0E141B),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SaffronOrange,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Fast Scan & Sell",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (multiScanEnabled) "Continuous register mode" else "Single item scan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Continuous vs Single pill
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (multiScanEnabled) EmeraldGreenDeep else Color(0xFF1E293B),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onToggleMultiScan(!multiScanEnabled) }
                                    .testTag("toggle_multi_scan_chip")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (multiScanEnabled) "Multi ON" else "Single",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { beepEnabled = !beepEnabled },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("scanner_beep_toggle")
                            ) {
                                Icon(
                                    imageVector = if (beepEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = if (beepEnabled) "Mute scan beep" else "Enable scan beep",
                                    tint = if (beepEnabled) Color(0xFF4ADE80) else Color(0xFF94A3B8)
                                )
                            }

                            IconButton(
                                onClick = { torchEnabled = !torchEnabled },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("scanner_torch_toggle")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                    contentDescription = "Toggle flashlight",
                                    tint = if (torchEnabled) SaffronOrange else Color(0xFF94A3B8)
                                )
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("scanner_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close scanner",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Live Camera Viewfinder Box
                    val frameBorderColor by animateColorAsState(
                        targetValue = when {
                            isPaused -> Color(0xFFF59E0B)
                            scanFlashActive -> Color(0xFF22C55E)
                            else -> Color(0xFF334155)
                        },
                        animationSpec = tween(160),
                        label = "scanner_border"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(216.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF090D12))
                            .border(
                                width = if (scanFlashActive || isPaused) 2.5.dp else 1.dp,
                                color = frameBorderColor,
                                shape = RoundedCornerShape(18.dp)
                            )
                    ) {
                        if (hasCameraPermission) {
                            CameraBarcodePreview(
                                torchEnabled = torchEnabled,
                                isPaused = isPaused,
                                onBarcodeDetected = { raw ->
                                    triggerScanFeedbackAndDispatch(raw)
                                }
                            )
                            ScannerAimOverlay(
                                isPaused = isPaused,
                                isFlashing = scanFlashActive
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    tint = SaffronOrange,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Camera permission needed for live barcode billing",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SaffronOrange,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("grant_camera_permission_button")
                                    ) {
                                        Text("Allow Camera")
                                    }
                                    if (permissionDeniedOnce) {
                                        Button(
                                            onClick = {
                                                val intent = Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.fromParts("package", context.packageName, null)
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                runCatching { context.startActivity(intent) }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF334155),
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("open_camera_settings_button")
                                        ) {
                                            Text("Open Settings")
                                        }
                                    }
                                }
                            }
                        }

                        // Paused indicator badge when QuickAdd or Loose Weight sheet is open
                        if (isPaused) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xDD111827),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "Scanner paused while entering item...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Compact "Type Code" pill inside bottom-right of viewfinder
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xCC0F172A),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                                .clickable { showManualInput = !showManualInput }
                                .testTag("toggle_manual_barcode_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Keyboard,
                                    contentDescription = "Type barcode manually",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (showManualInput) "Hide Keypad" else "Type Code",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Optional manual barcode entry bar (for scratched/unreadable barcodes)
                    AnimatedVisibility(visible = showManualInput) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .imePadding(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualCode,
                                onValueChange = { manualCode = it },
                                placeholder = {
                                    Text(
                                        "Enter barcode (e.g. 890149... or KF-DAL-101)",
                                        color = Color(0xFF94A3B8)
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (manualCode.isNotBlank()) {
                                            val submitted = manualCode.trim()
                                            manualCode = ""
                                            triggerScanFeedbackAndDispatch(submitted)
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedContainerColor = Color(0xFF1E293B),
                                    unfocusedContainerColor = Color(0xFF1E293B),
                                    focusedBorderColor = SaffronOrange,
                                    unfocusedBorderColor = Color(0xFF334155)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manual_barcode_input")
                            )
                            Button(
                                onClick = {
                                    if (manualCode.isNotBlank()) {
                                        val submitted = manualCode.trim()
                                        manualCode = ""
                                        triggerScanFeedbackAndDispatch(submitted)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SaffronOrange,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("manual_barcode_submit")
                            ) {
                                Text("Add", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }

            // Live Feedback Toast Banner right under the camera
            AnimatedVisibility(
                visible = !lastScanFeedback.isNullOrBlank(),
                enter = fadeIn(tween(150)) + slideInVertically { -it / 2 },
                exit = fadeOut(tween(150))
            ) {
                Surface(
                    color = EmeraldContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldGreenDeep,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = lastScanFeedback.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldGreenDeep,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Live Scanned Bill Tray (Middle Scrollable List)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (cartItems.isEmpty()) "Ready to Scan Items" else "Live Bill (${cartItems.size} ${if (cartItems.size == 1) "item" else "items"})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (cartItems.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer
                        ) {
                            Text(
                                text = "Profit ${BarcodeAndReceiptUtils.formatSignedRupees(cartSummary.netProfit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreenDeep,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (cartItems.isEmpty()) {
                    // Clean empty-counter quick guide
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = SaffronContainer,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.QrCodeScanner,
                                            contentDescription = null,
                                            tint = SaffronOrangeDeep,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Point at any product barcode",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Text(
                                text = "• Listed products beep & add to the live bill automatically.\n• Unlisted barcode? Enter name & price once — it saves to your shop catalog AND adds to this bill at the same time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // Show newest scanned items at the top for instant visual verification
                    val displayItems = remember(cartItems) { cartItems.asReversed() }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(displayItems, key = { it.cartKey }) { item ->
                            val isHighlighted = item.product.id == lastScannedProductId
                            ScannerLiveBillItemRow(
                                item = item,
                                isHighlighted = isHighlighted,
                                onIncrementPack = { onIncrementPack(item.product) },
                                onDecrementPack = { onDecrementPack(item.product.id) },
                                onEditLooseWeight = { onEditLooseWeight(item.product) },
                                onRemoveLine = { onRemoveCartLine(item.cartKey) }
                            )
                        }
                    }
                }
            }

            // Sticky Bottom Cashier Checkout Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (cartSummary.lines.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${cartSummary.lines.size} ${if (cartSummary.lines.size == 1) "ITEM" else "ITEMS"} IN BILL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = BarcodeAndReceiptUtils.formatRupees(cartSummary.finalTotal),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Ultra-fast 1-tap Cash Sale button
                                Button(
                                    onClick = onQuickCashBill,
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldGreenDeep,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("scanner_quick_cash_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Payments,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Cash Bill",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                // Full Checkout (UPI QR / Bargain / Udhaar / Customer Name)
                                Button(
                                    onClick = onViewBill,
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SaffronOrange,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("scanner_view_bill_button")
                                ) {
                                    Text(
                                        text = "UPI / Checkout",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ShoppingBag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Scan first item to start billing",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onDismiss)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Catalog Grid",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerLiveBillItemRow(
    item: CartItem,
    isHighlighted: Boolean,
    onIncrementPack: () -> Unit,
    onDecrementPack: () -> Unit,
    onEditLooseWeight: () -> Unit,
    onRemoveLine: () -> Unit
) {
    val borderColor = if (isHighlighted) EmeraldGreen else MaterialTheme.colorScheme.outline
    val bgColor = if (isHighlighted) EmeraldContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val unitSuffix = if (item.product.parsedUnitType == ProductUnitType.LOOSE) "kg" else "pack"
                Text(
                    text = "${item.quantityLabel} • ${BarcodeAndReceiptUtils.formatRupees(item.product.sellingPrice)}/$unitSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.product.parsedUnitType == ProductUnitType.PACK) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDecrementPack)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Remove,
                                contentDescription = "Decrease quantity",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "${item.quantityUnits.toInt().coerceAtLeast(1)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SaffronOrange,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onIncrementPack)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Increase quantity",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SaffronContainer,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onEditLooseWeight)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Scale,
                                contentDescription = "Edit weight",
                                tint = SaffronOrangeDeep,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Wt",
                                style = MaterialTheme.typography.labelMedium,
                                color = SaffronOrangeDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onRemoveLine,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove item",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = BarcodeAndReceiptUtils.formatRupees(item.lineSubtotal),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Lightweight single-barcode capture dialog used when adding or editing a product
 * in the Catalog screen so shopkeepers can scan factory EAN/UPC barcodes directly into the form.
 */
@Composable
fun SingleBarcodeCaptureDialog(
    onBarcodeCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permissionDeniedOnce = true
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0E141B),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Scan Product Barcode",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row {
                        IconButton(onClick = { torchEnabled = !torchEnabled }) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = "Toggle flashlight",
                                tint = if (torchEnabled) SaffronOrange else Color.White
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black)
                ) {
                    if (hasCameraPermission) {
                        CameraBarcodePreview(
                            torchEnabled = torchEnabled,
                            isPaused = false,
                            onBarcodeDetected = { raw ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onBarcodeCaptured(raw)
                            }
                        )
                        ScannerAimOverlay(isPaused = false, isFlashing = false)
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Allow camera access to scan barcode",
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Allow Camera")
                                }
                                if (permissionDeniedOnce) {
                                    Button(
                                        onClick = {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            runCatching { context.startActivity(intent) }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF334155),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Open Settings")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerAimOverlay(
    isPaused: Boolean,
    isFlashing: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "laser_scan")
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cornerLen = 28.dp.toPx()
        val stroke = 3.5.dp.toPx()
        val insetX = size.width * 0.14f
        val insetY = size.height * 0.18f
        val left = insetX
        val right = size.width - insetX
        val top = insetY
        val bottom = size.height - insetY
        val reticleColor = when {
            isPaused -> Color(0xFFFBBF24)
            isFlashing -> Color(0xFF4ADE80)
            else -> Color(0xFFFC8019)
        }

        // Top-left
        drawLine(reticleColor, Offset(left, top), Offset(left + cornerLen, top), strokeWidth = stroke)
        drawLine(reticleColor, Offset(left, top), Offset(left, top + cornerLen), strokeWidth = stroke)
        // Top-right
        drawLine(reticleColor, Offset(right, top), Offset(right - cornerLen, top), strokeWidth = stroke)
        drawLine(reticleColor, Offset(right, top), Offset(right, top + cornerLen), strokeWidth = stroke)
        // Bottom-left
        drawLine(reticleColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeWidth = stroke)
        drawLine(reticleColor, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeWidth = stroke)
        // Bottom-right
        drawLine(reticleColor, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeWidth = stroke)
        drawLine(reticleColor, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeWidth = stroke)

        if (!isPaused) {
            val y = size.height * laserProgress
            drawLine(
                color = if (isFlashing) Color(0xFF22C55E) else Color(0xCCFC8019),
                start = Offset(left + 8.dp.toPx(), y),
                end = Offset(right - 8.dp.toPx(), y),
                strokeWidth = 2.5.dp.toPx()
            )
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraBarcodePreview(
    torchEnabled: Boolean,
    isPaused: Boolean,
    onBarcodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestIsPaused by rememberUpdatedState(isPaused)
    val latestOnBarcodeDetected by rememberUpdatedState(onBarcodeDetected)
    var wasPaused by remember { mutableStateOf(isPaused) }
    var resumeGraceUntilMs by remember { mutableLongStateOf(0L) }
    val latestResumeGraceUntilMs by rememberUpdatedState(resumeGraceUntilMs)

    LaunchedEffect(isPaused) {
        if (wasPaused && !isPaused) {
            // Brief grace period after closing Quick-Add or Loose-Weight sheet so the item
            // still sitting in front of the lens is not immediately scanned a second time.
            resumeGraceUntilMs = System.currentTimeMillis() + 1800L
        }
        wasPaused = isPaused
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    val isDisposed = remember { AtomicBoolean(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraErrorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(torchEnabled, boundCamera) {
        runCatching {
            boundCamera?.cameraControl?.enableTorch(torchEnabled)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            runCatching { boundCameraProvider?.unbindAll() }
            runCatching { analysisExecutor.shutdown() }
            runCatching { barcodeScanner.close() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }

                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                    {
                        if (isDisposed.get()) return@addListener
                        val cameraProvider = runCatching { cameraProviderFuture.get() }
                            .onFailure { err ->
                                Log.e("BarcodeScanner", "Failed to get CameraProvider", err)
                                cameraErrorMessage = "Camera unavailable right now. Use 'Type Code' below or retry."
                            }
                            .getOrNull() ?: return@addListener

                        boundCameraProvider = cameraProvider
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                        var lastScannedCode = ""
                        var lastScannedAt = 0L

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            val nowBeforeProcess = System.currentTimeMillis()
                            if (isDisposed.get() || latestIsPaused || nowBeforeProcess < latestResumeGraceUntilMs) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val mediaImage = imageProxy.image
                            if (mediaImage != null) {
                                val inputImage = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                runCatching {
                                    barcodeScanner.process(inputImage)
                                        .addOnSuccessListener { barcodes ->
                                            val now = System.currentTimeMillis()
                                            if (isDisposed.get() || latestIsPaused || now < latestResumeGraceUntilMs) {
                                                return@addOnSuccessListener
                                            }
                                            val firstRaw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                            if (!firstRaw.isNullOrBlank()) {
                                                // Ultra-fast dual cooldown:
                                                // - 380ms for a DIFFERENT barcode (rapid multi-item counter scanning)
                                                // - 1350ms for the SAME barcode (prevents accidental double-beeps)
                                                val cooldownMs = if (firstRaw == lastScannedCode) 1350L else 380L
                                                if (now - lastScannedAt >= cooldownMs) {
                                                    lastScannedCode = firstRaw
                                                    lastScannedAt = now
                                                    ContextCompat.getMainExecutor(ctx).execute {
                                                        if (!isDisposed.get() && !latestIsPaused && System.currentTimeMillis() >= latestResumeGraceUntilMs) {
                                                            latestOnBarcodeDetected(firstRaw)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        .addOnFailureListener { err ->
                                            Log.w("BarcodeScanner", "Scan frame failed", err)
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                }.onFailure { err ->
                                    Log.w("BarcodeScanner", "Skipped frame after scanner shutdown", err)
                                    imageProxy.close()
                                }
                            } else {
                                imageProxy.close()
                            }
                        }

                        runCatching {
                            cameraProvider.unbindAll()
                            boundCamera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                            cameraErrorMessage = null
                        }.onFailure { err ->
                            Log.e("BarcodeScanner", "Failed to bind CameraX", err)
                            cameraErrorMessage = "Could not start camera. Close other camera apps or use 'Type Code'."
                        }
                    },
                    ContextCompat.getMainExecutor(ctx)
                )

                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        cameraErrorMessage?.let { msg ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE090D12))
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(34.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
