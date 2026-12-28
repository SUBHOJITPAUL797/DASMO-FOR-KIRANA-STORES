package com.example.ui.sheets

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.StickerPrintSelection
import com.example.data.model.StickerSizeConfig
import com.example.data.model.StickerWeightPreset
import com.example.util.BarcodeAndReceiptUtils
import kotlin.math.ceil

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiBarcodePrintSheet(
    products: List<Product>,
    shopName: String,
    initialProductId: String? = null,
    onPrinted: (List<StickerPrintSelection>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSharingSheet by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var showOnlyLoose by remember { mutableStateOf(initialProductId == null) }
    var sizeConfig by remember { mutableStateOf(StickerSizeConfig()) }
    var showSizeStudio by remember { mutableStateOf(true) }

    val copyCounts = remember(products, initialProductId) {
        mutableStateMapOf<String, Int>().apply {
            products.forEach { prod ->
                put(
                    prod.id,
                    when {
                        initialProductId != null && prod.id == initialProductId -> 4
                        initialProductId == null && prod.parsedUnitType == ProductUnitType.LOOSE -> 2
                        else -> 0
                    }
                )
            }
        }
    }

    val presetsByProduct = remember(products) {
        mutableStateMapOf<String, StickerWeightPreset>().apply {
            products.forEach { prod ->
                put(prod.id, StickerWeightPreset.OPEN_SHELF)
            }
        }
    }

    val visibleProducts = remember(products, search, showOnlyLoose) {
        products
            .sortedWith(
                compareByDescending<Product> { it.parsedUnitType == ProductUnitType.LOOSE }
                    .thenBy { it.name.lowercase() }
            )
            .filter { prod ->
                val matchesFilter = !showOnlyLoose || prod.parsedUnitType == ProductUnitType.LOOSE
                val matchesSearch = search.isBlank() ||
                    prod.name.contains(search, ignoreCase = true) ||
                    prod.barcode.contains(search, ignoreCase = true)
                matchesFilter && matchesSearch
            }
    }

    val activeSelections = products.mapNotNull { prod ->
        val qty = copyCounts[prod.id] ?: 0
        if (qty > 0) {
            StickerPrintSelection(
                product = prod,
                copies = qty,
                preset = presetsByProduct[prod.id] ?: StickerWeightPreset.OPEN_SHELF
            )
        } else null
    }

    val previewSelection = remember(activeSelections, visibleProducts, products) {
        activeSelections.firstOrNull()
            ?: visibleProducts.firstOrNull()?.let { StickerPrintSelection(it, 1, StickerWeightPreset.PACK_500G) }
            ?: products.firstOrNull()?.let { StickerPrintSelection(it, 1, StickerWeightPreset.OPEN_SHELF) }
            ?: StickerPrintSelection(
                product = Product(
                    id = "preview",
                    name = "Fresh Potatoes",
                    category = "Vegetables & Loose",
                    barcode = "KF-POTA-104",
                    unitType = ProductUnitType.LOOSE.name,
                    sellingPrice = 36.0,
                    costPrice = 26.0,
                    stockQty = 50.0
                ),
                copies = 4,
                preset = StickerWeightPreset.PACK_500G
            )
    }

    val previewBarcodeBitmap = remember(previewSelection.encodedBarcode) {
        BarcodeAndReceiptUtils.generateCode128Bitmap(previewSelection.encodedBarcode, 700, 200)
    }

    val perPage = sizeConfig.stickersPerPage
    val totalStickers = activeSelections.sumOf { it.copies }
    val totalPages = if (totalStickers == 0) 0 else ceil(totalStickers / perPage.toDouble()).toInt()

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sticker Size & Batch Printer",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Customize sticker size (mm), preview live & print Potatoes/Onions labels",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close sticker printer")
                }
            }

            // Collapsible Live Sticker Size Studio Header
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showSizeStudio = !showSizeStudio }
                    .testTag("toggle_size_studio_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.AspectRatio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Sticker Size: ${sizeConfig.safeWidthMm} mm × ${sizeConfig.safeHeightMm} mm (${sizeConfig.preset.shortLabel})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${sizeConfig.safeColumns} columns per row • $perPage stickers per page • Tap to ${if (showSizeStudio) "hide" else "adjust size"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showSizeStudio) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = showSizeStudio) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiveProportionalStickerPreview(
                        product = previewSelection.product,
                        shopName = shopName,
                        selection = previewSelection,
                        sizeConfig = sizeConfig,
                        barcodeBitmap = previewBarcodeBitmap
                    )

                    InteractiveStickerSizeStudio(
                        sizeConfig = sizeConfig,
                        onSizeConfigChange = { sizeConfig = it }
                    )
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search Potatoes, Onions, Dal...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = showOnlyLoose,
                    onClick = { showOnlyLoose = true },
                    label = { Text("Unbarcoded / Loose") }
                )
                FilterChip(
                    selected = !showOnlyLoose,
                    onClick = { showOnlyLoose = false },
                    label = { Text("All Items (${products.size})") }
                )
                AssistChip(
                    onClick = {
                        products.forEach { prod ->
                            if (prod.parsedUnitType == ProductUnitType.LOOSE) {
                                copyCounts[prod.id] = 4
                            }
                        }
                    },
                    label = { Text("4x All Loose") }
                )
                AssistChip(
                    onClick = {
                        products.forEach { copyCounts[it.id] = 0 }
                    },
                    label = { Text("Clear Counts") }
                )
            }

            if (visibleProducts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No matching items found. Switch to 'All Items' or add Potatoes & Onions in Catalog.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(visibleProducts, key = { it.id }) { product ->
                        val qty = copyCounts[product.id] ?: 0
                        val preset = presetsByProduct[product.id] ?: StickerWeightPreset.OPEN_SHELF
                        val previewSel = StickerPrintSelection(product, qty.coerceAtLeast(1), preset)

                        MultiStickerItemRow(
                            product = product,
                            copies = qty,
                            selectedPreset = preset,
                            encodedPreview = previewSel.encodedBarcode,
                            pricePreview = BarcodeAndReceiptUtils.formatRupees(previewSel.stickerPrice),
                            onCopiesChange = { next -> copyCounts[product.id] = next.coerceIn(0, 48) },
                            onPresetChange = { nextPreset ->
                                presetsByProduct[product.id] = nextPreset
                                if ((copyCounts[product.id] ?: 0) == 0) {
                                    copyCounts[product.id] = 2
                                }
                            }
                        )
                    }
                }
            }

            // Summary & Print Buttons
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "$totalStickers stickers • ${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (totalPages == 0) "Select 1 or more items above"
                            else "$totalPages page(s) • $perPage labels per page (${sizeConfig.safeColumns} col)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Text(
                        text = "${activeSelections.size} items",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (activeSelections.isNotEmpty() && !isSharingSheet) {
                            scope.launch {
                                isSharingSheet = true
                                try {
                                    BarcodeAndReceiptUtils.shareMultiBarcodeSheetPreviewAsync(
                                        context = context,
                                        selections = activeSelections,
                                        shopName = shopName,
                                        sizeConfig = sizeConfig
                                    )
                                    onPrinted(activeSelections)
                                } finally {
                                    isSharingSheet = false
                                }
                            }
                        }
                    },
                    enabled = totalStickers > 0 && !isSharingSheet,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("share_multi_stickers_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSharingSheet) "Preparing..." else "Share Sheet",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        if (activeSelections.isNotEmpty()) {
                            BarcodeAndReceiptUtils.printMultiBarcodeSheet(
                                context = context,
                                selections = activeSelections,
                                shopName = shopName,
                                sizeConfig = sizeConfig
                            )
                            onPrinted(activeSelections)
                        }
                    },
                    enabled = totalStickers > 0,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 52.dp)
                        .testTag("print_multi_stickers_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Print $totalStickers (${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm)",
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
private fun MultiStickerItemRow(
    product: Product,
    copies: Int,
    selectedPreset: StickerWeightPreset,
    encodedPreview: String,
    pricePreview: String,
    onCopiesChange: (Int) -> Unit,
    onPresetChange: (StickerWeightPreset) -> Unit
) {
    val isLoose = product.parsedUnitType == ProductUnitType.LOOSE

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (copies > 0) 1.5.dp else 1.dp,
                color = if (copies > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Encoded: $encodedPreview • $pricePreview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Accessible Copy Stepper
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                ) {
                    IconButton(
                        onClick = { onCopiesChange(copies - 1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Fewer stickers", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "$copies",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(
                        onClick = { onCopiesChange(copies + 1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "More stickers", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (isLoose) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StickerWeightPreset.entries.forEach { preset ->
                        val active = selectedPreset == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onPresetChange(preset) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = preset.chipLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
