package com.example.ui.sheets

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.LogoBadgeShape
import com.example.util.LogoBorderStyle
import com.example.util.LogoCenterMotif
import com.example.util.LogoColorPalette
import com.example.util.ShopLogoConfig
import com.example.util.ShopLogoGenerator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopLogoStudioSheet(
    userId: String,
    shopName: String,
    onLogoSaved: (Bitmap) -> Unit,
    onLogoReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember(userId) {
        mutableStateOf(ShopLogoGenerator.loadLogoConfig(context, userId))
    }
    var uploadedRawBitmap by remember(userId) {
        mutableStateOf<Bitmap?>(null)
    }
    var isProcessingLogo by remember { mutableStateOf(false) }

    LaunchedEffect(userId) {
        uploadedRawBitmap = withContext(Dispatchers.IO) {
            ShopLogoGenerator.loadUploadedRawLogo(context)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingLogo = true
                val savedRaw = withContext(Dispatchers.IO) {
                    ShopLogoGenerator.saveUploadedRawLogo(context, uri)
                }
                if (savedRaw != null) {
                    uploadedRawBitmap = savedRaw
                    config = config.copy(
                        motif = LogoCenterMotif.UPLOADED_PHOTO,
                        removePhotoBg = true
                    )
                }
                isProcessingLogo = false
            }
        }
    }

    var liveLogoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(shopName, config, uploadedRawBitmap) {
        isProcessingLogo = true
        // Tiny debounce keeps slider drags smooth without queuing redundant flood-fills
        delay(55)
        val rendered = withContext(Dispatchers.Default) {
            ShopLogoGenerator.renderCustomLogoBitmap(
                shopName = shopName,
                config = config,
                uploadedPhoto = uploadedRawBitmap,
                sizePx = 420
            )
        }
        liveLogoBitmap = rendered
        isProcessingLogo = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shop Logo Maker & BG Remover",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Design your store emblem or upload a photo with smart background removal for WhatsApp & printed bills",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Logo Studio")
                }
            }

            // Live Transparency Checkerboard + Bill Header Preview Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                    .testTag("logo_studio_preview_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE BILL & WHATSAPP LOGO PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (config.motif == LogoCenterMotif.UPLOADED_PHOTO && config.removePhotoBg) {
                                    "BG Removed • Transparent PNG"
                                } else {
                                    "${config.shape.label} • ${config.palette.label}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Checkerboard Transparency Stage
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        CheckerboardBackdrop(modifier = Modifier.fillMaxSize())
                        val previewBmp = liveLogoBitmap
                        if (previewBmp != null) {
                            Image(
                                bitmap = previewBmp.asImageBitmap(),
                                contentDescription = "Live custom shop logo preview",
                                modifier = Modifier
                                    .size(144.dp)
                                    .padding(4.dp)
                            )
                        }
                        if (isProcessingLogo) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    }

                    Text(
                        text = shopName.ifBlank { "My Kirana Store" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "DASMO KIRANAFLOW • OFFICIAL DIGITAL RECEIPT HEADER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Upload Photo & Smart Background Remover Section
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                            Icon(
                                Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text(
                                    text = "Custom Image & Smart BG Remover",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Upload any shop logo/photo & erase solid or white backgrounds automatically",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_logo_photo_button")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uploadedRawBitmap == null) "Pick Logo Image" else "Change Image",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (uploadedRawBitmap != null) {
                            OutlinedButton(
                                onClick = {
                                    config = if (config.motif == LogoCenterMotif.UPLOADED_PHOTO) {
                                        config.copy(motif = LogoCenterMotif.KIRANA_BASKET)
                                    } else {
                                        config.copy(motif = LogoCenterMotif.UPLOADED_PHOTO)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (config.motif == LogoCenterMotif.UPLOADED_PHOTO) "Use Vector Icon" else "Use Uploaded Photo",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = uploadedRawBitmap != null && config.motif == LogoCenterMotif.UPLOADED_PHOTO) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Auto Background Remover (AI Edge Flood-Fill)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Removes outer white/colored background cleanly",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = config.removePhotoBg,
                                    onCheckedChange = { config = config.copy(removePhotoBg = it) },
                                    modifier = Modifier.testTag("toggle_bg_remover_switch")
                                )
                            }

                            if (config.removePhotoBg) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "BG Eraser Strength / Tolerance",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${config.bgRemovalTolerance}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Slider(
                                        value = config.bgRemovalTolerance.toFloat(),
                                        onValueChange = {
                                            config = config.copy(bgRemovalTolerance = it.toInt().coerceIn(8, 120))
                                        },
                                        valueRange = 8f..120f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("bg_tolerance_slider")
                                    )
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = config.removeInnerWhiteHoles,
                                        onClick = {
                                            config = config.copy(removeInnerWhiteHoles = !config.removeInnerWhiteHoles)
                                        },
                                        label = { Text("Remove Inner BG Holes") }
                                    )
                                    FilterChip(
                                        selected = config.showBadgeBackgroundBehindPhoto,
                                        onClick = {
                                            config = config.copy(
                                                showBadgeBackgroundBehindPhoto = !config.showBadgeBackgroundBehindPhoto
                                            )
                                        },
                                        label = {
                                            Text(
                                                if (config.showBadgeBackgroundBehindPhoto) "Badge Frame: ON"
                                                else "Cutout Only (No Frame)"
                                            )
                                        }
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Logo Subject Zoom",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${(config.photoZoomScale * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = config.photoZoomScale,
                                    onValueChange = {
                                        config = config.copy(photoZoomScale = it.coerceIn(0.65f, 1.55f))
                                    },
                                    valueRange = 0.65f..1.55f,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // 1. Choose Badge Shape
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "1. LOGO BADGE SHAPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LogoBadgeShape.entries.forEach { shape ->
                        val active = config.shape == shape
                        FilterChip(
                            selected = active,
                            onClick = { config = config.copy(shape = shape) },
                            label = { Text(shape.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            // 2. Choose Color Palette
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "2. BRAND COLOR THEME",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LogoColorPalette.entries.forEach { pal ->
                        val active = config.palette == pal
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { config = config.copy(palette = pal) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(pal.primaryColor))
                                )
                                Text(
                                    text = pal.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. Center Emblem / Motif Designs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "3. CENTER EMBLEM DESIGN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LogoCenterMotif.entries.forEach { motif ->
                        if (motif != LogoCenterMotif.UPLOADED_PHOTO || uploadedRawBitmap != null) {
                            FilterChip(
                                selected = config.motif == motif,
                                onClick = { config = config.copy(motif = motif) },
                                label = { Text(motif.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            // 4. Border Frame Style
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "4. BORDER & STAMP FRAME",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LogoBorderStyle.entries.forEach { border ->
                        FilterChip(
                            selected = config.borderStyle == border,
                            onClick = { config = config.copy(borderStyle = border) },
                            label = { Text(border.label, maxLines = 1, softWrap = false) }
                        )
                    }
                    FilterChip(
                        selected = config.showShopBanner,
                        onClick = { config = config.copy(showShopBanner = !config.showShopBanner) },
                        label = { Text("Top Shop Name", maxLines = 1, softWrap = false) }
                    )
                }
            }

            // 5. Custom Monogram Initials & Ribbon Tagline
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = config.monogramText,
                    onValueChange = { config = config.copy(monogramText = it.take(4)) },
                    label = { Text("Initials") },
                    placeholder = { Text(ShopLogoGenerator.extractShopInitials(shopName)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.8f)
                )
                OutlinedTextField(
                    value = config.ribbonTagline,
                    onValueChange = { config = config.copy(ribbonTagline = it.take(20)) },
                    label = { Text("Bottom Ribbon Text") },
                    placeholder = { Text("PURE & TRUSTED") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.4f)
                )
            }

            // Save & Reset Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        ShopLogoGenerator.clearCustomLogo(context)
                        uploadedRawBitmap = null
                        config = ShopLogoConfig()
                        onLogoReset()
                    },
                    enabled = !isProcessingLogo,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 52.dp)
                        .testTag("reset_custom_logo_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Default Logo",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        scope.launch {
                            isProcessingLogo = true
                            val finalBmp = liveLogoBitmap ?: withContext(Dispatchers.Default) {
                                ShopLogoGenerator.renderCustomLogoBitmap(
                                    shopName = shopName,
                                    config = config,
                                    uploadedPhoto = uploadedRawBitmap,
                                    sizePx = 420
                                )
                            }
                            withContext(Dispatchers.IO) {
                                ShopLogoGenerator.saveLogoConfig(context, userId, config)
                                ShopLogoGenerator.saveFinalCustomLogoBitmap(context, finalBmp)
                            }
                            isProcessingLogo = false
                            onLogoSaved(finalBmp)
                            onDismiss()
                        }
                    },
                    enabled = !isProcessingLogo,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 52.dp)
                        .testTag("save_custom_logo_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Save Logo for Bills",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 12.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val light = Color(0xFFF8FAFC)
        val dark = Color(0xFFE2E8F0)
        for (r in 0..rows) {
            for (c in 0..cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}
