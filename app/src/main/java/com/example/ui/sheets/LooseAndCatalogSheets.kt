package com.example.ui.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CartItem
import com.example.data.model.LooseEntryMode
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.StickerPrintSelection
import com.example.data.model.StickerWeightPreset
import com.example.util.BarcodeAndReceiptUtils
import java.util.Locale

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LooseItemWeightSheet(
    product: Product,
    existingCartItem: CartItem? = null,
    onAddLooseItem: (mode: LooseEntryMode, rawValue: Double, replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(LooseEntryMode.GRAM) }
    var rawInput by remember(existingCartItem) {
        mutableStateOf(
            if (existingCartItem != null) {
                (existingCartItem.quantityUnits * 1000.0).toInt().coerceAtLeast(100).toString()
            } else {
                "500"
            }
        )
    }
    var replaceExisting by remember(existingCartItem) {
        mutableStateOf(existingCartItem != null)
    }

    val numericVal = rawInput.toDoubleOrNull() ?: 0.0
    val weightKg = when (selectedMode) {
        LooseEntryMode.KILOGRAM -> numericVal
        LooseEntryMode.GRAM -> numericVal / 1000.0
        LooseEntryMode.RUPEES -> if (product.sellingPrice > 0.0) numericVal / product.sellingPrice else 0.0
    }
    val totalPrice = weightKg * product.sellingPrice
    val totalCost = weightKg * product.costPrice
    val estProfit = totalPrice - totalCost

    val presets = when (selectedMode) {
        LooseEntryMode.KILOGRAM -> listOf("0.5", "1", "1.5", "2", "5")
        LooseEntryMode.GRAM -> listOf("250", "500", "750", "1000", "1200")
        LooseEntryMode.RUPEES -> listOf("20", "50", "100", "150", "200")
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Scale,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column {
                        Text(product.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Rate: ${BarcodeAndReceiptUtils.formatRupees(product.sellingPrice)} / kg",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (existingCartItem != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = replaceExisting,
                        onClick = { replaceExisting = true },
                        label = { Text("Update Weight (${existingCartItem.quantityLabel})") }
                    )
                    FilterChip(
                        selected = !replaceExisting,
                        onClick = { replaceExisting = false },
                        label = { Text("+ Add More") }
                    )
                }
            }

            // 3-Option Segmented Pill: Kilogram | Gram | Rupees
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LooseEntryMode.entries.forEach { mode ->
                        val active = mode == selectedMode
                        val bg by animateColorAsState(
                            if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                            label = "modeBg"
                        )
                        val fg by animateColorAsState(
                            if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "modeFg"
                        )
                        val pillLabel = when (mode) {
                            LooseEntryMode.KILOGRAM -> "Kg"
                            LooseEntryMode.GRAM -> "Gram (g)"
                            LooseEntryMode.RUPEES -> "Rupees (₹)"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .clickable {
                                    selectedMode = mode
                                    rawInput = when (mode) {
                                        LooseEntryMode.KILOGRAM -> "1"
                                        LooseEntryMode.GRAM -> "500"
                                        LooseEntryMode.RUPEES -> "100"
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 12.dp)
                                .testTag("loose_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = pillLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = fg,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = rawInput,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,3}$"))) {
                        rawInput = input
                    }
                },
                label = {
                    Text("Enter ${selectedMode.shortLabel} (${selectedMode.unitSuffix})")
                },
                suffix = {
                    Text(selectedMode.unitSuffix, style = MaterialTheme.typography.titleMedium)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loose_value_input")
            )

            // Quick Tap Preset Pill Buttons
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = rawInput == preset
                    val label = if (selectedMode == LooseEntryMode.RUPEES) {
                        "₹$preset"
                    } else {
                        "$preset ${selectedMode.unitSuffix}"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { rawInput = preset }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Live Summary Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.3f kg (%dg)",
                                weightKg,
                                (weightKg * 1000).toInt()
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Est. profit: ${BarcodeAndReceiptUtils.formatRupees(estProfit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Text(
                        text = BarcodeAndReceiptUtils.formatRupees(totalPrice),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Button(
                onClick = {
                    if (numericVal > 0.0 && weightKg > 0.0) {
                        onAddLooseItem(selectedMode, numericVal, replaceExisting)
                    }
                },
                enabled = numericVal > 0.0 && weightKg > 0.0,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("add_loose_item_button")
            ) {
                val actionWord = if (existingCartItem != null && replaceExisting) "Update Bill" else "Add to Bill"
                Text(
                    text = "$actionWord • ${BarcodeAndReceiptUtils.formatRupees(totalPrice)}",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomQuickItemSheet(
    onAddCustomItem: (name: String, sellingPrice: Double, costPrice: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var sellingPriceText by remember { mutableStateOf("") }
    var costPriceText by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    val sellingPrice = sellingPriceText.toDoubleOrNull() ?: 0.0
    val costPrice = costPriceText.toDoubleOrNull() ?: (sellingPrice * 0.82)
    val isValid = sellingPrice > 0.0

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
                    Text("Custom Counter Item", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Bill any unlisted or open-price item immediately",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Item Description") },
                placeholder = { Text("e.g. Coriander Bunch, Polybag, Fresh Bread") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_item_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = sellingPriceText,
                    onValueChange = {
                        if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            sellingPriceText = it
                            showError = false
                        }
                    },
                    label = { Text("Sell Amount (₹)") },
                    prefix = { Text("₹ ") },
                    isError = showError && sellingPrice <= 0.0,
                    supportingText = if (showError && sellingPrice <= 0.0) {
                        { Text("Enter price > ₹0") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_item_sell_input")
                )

                OutlinedTextField(
                    value = costPriceText,
                    onValueChange = {
                        if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            costPriceText = it
                        }
                    },
                    label = { Text("Cost ₹ (Optional)") },
                    prefix = { Text("₹ ") },
                    placeholder = { Text("~18% margin") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_item_cost_input")
                )
            }

            Button(
                onClick = {
                    if (isValid) {
                        onAddCustomItem(name, sellingPrice, costPrice)
                        onDismiss()
                    } else {
                        showError = true
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("add_custom_item_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isValid) "Add to Bill • ${BarcodeAndReceiptUtils.formatRupees(sellingPrice)}"
                    else "Add Custom Item to Bill",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditorSheet(
    existingProduct: Product?,
    prefilledBarcode: String = "",
    onSave: (
        name: String,
        category: String,
        barcode: String,
        unitType: ProductUnitType,
        sellingPrice: Double,
        costPrice: Double,
        stockQty: Double
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existingProduct?.name ?: "") }
    var category by remember {
        mutableStateOf(
            existingProduct?.category ?: if (prefilledBarcode.isBlank()) "Vegetables & Loose" else "Essentials"
        )
    }
    var unitType by remember {
        mutableStateOf(
            existingProduct?.parsedUnitType ?: if (prefilledBarcode.isBlank()) ProductUnitType.LOOSE else ProductUnitType.PACK
        )
    }
    var barcode by remember {
        mutableStateOf(
            existingProduct?.barcode?.ifBlank { prefilledBarcode } ?: prefilledBarcode
        )
    }
    var barcodeManuallyEdited by remember { mutableStateOf(existingProduct != null || prefilledBarcode.isNotBlank()) }
    var sellingPrice by remember {
        mutableStateOf(existingProduct?.sellingPrice?.let { if (it == 0.0) "" else it.toString() } ?: "")
    }
    var costPrice by remember {
        mutableStateOf(existingProduct?.costPrice?.let { if (it == 0.0) "" else it.toString() } ?: "")
    }
    var stockQty by remember {
        mutableStateOf(existingProduct?.stockQty?.let { if (it == 0.0) "" else it.toString() } ?: "20")
    }
    var attemptedSubmit by remember { mutableStateOf(false) }
    var showBarcodeCapture by remember { mutableStateOf(false) }

    val sp = sellingPrice.toDoubleOrNull() ?: -1.0
    val cp = costPrice.toDoubleOrNull() ?: -1.0
    val stk = stockQty.toDoubleOrNull() ?: -1.0
    val effectiveBarcode = barcode.ifBlank {
        if (name.isNotBlank()) BarcodeAndReceiptUtils.generateInternalBarcode(name) else ""
    }
    val isValid = name.isNotBlank() && effectiveBarcode.isNotBlank() && sp >= 0.0 && cp >= 0.0 && stk >= 0.0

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
                Text(
                    text = if (existingProduct == null) "Add Shop Item" else "Edit Product",
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // Unit type switch: PACK vs LOOSE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProductUnitType.entries.forEach { type ->
                    val selected = type == unitType
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                unitType = type
                                if (type == ProductUnitType.LOOSE && !barcodeManuallyEdited && name.isNotBlank()) {
                                    barcode = BarcodeAndReceiptUtils.generateInternalBarcode(name)
                                }
                            }
                            .padding(vertical = 14.dp, horizontal = 10.dp)
                            .testTag("unit_type_${type.name.lowercase()}")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (unitType == ProductUnitType.LOOSE) {
                Text(
                    text = "For Potatoes, Onions, Dal & Rice without factory barcodes — we auto-generate a printable sticker barcode for you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { nextName ->
                    name = nextName
                    if (!barcodeManuallyEdited && nextName.trim().length >= 2) {
                        barcode = BarcodeAndReceiptUtils.generateInternalBarcode(nextName)
                    }
                },
                label = { Text("Product Name") },
                placeholder = { Text("e.g. Potatoes, Onions, Toor Dal or Parle-G") },
                isError = attemptedSubmit && name.isBlank(),
                supportingText = if (attemptedSubmit && name.isBlank()) {
                    { Text("Please enter a product name") }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_name_input")
            )

            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("Category") },
                placeholder = { Text("Vegetables & Loose, Pulses & Dal, Dairy") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Quick Category Option Pills
            val commonCategories = listOf(
                "Vegetables & Loose",
                "Pulses & Dal",
                "Rice & Grains",
                "Essentials",
                "Dairy",
                "Snacks"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                commonCategories.forEach { catOption ->
                    val isCatSelected = category.equals(catOption, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCatSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { category = catOption }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = catOption,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCatSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = barcode,
                    onValueChange = {
                        barcode = it
                        barcodeManuallyEdited = it.isNotBlank()
                    },
                    label = { Text("Shop / EAN Barcode") },
                    placeholder = { Text("Scan or tap Auto") },
                    isError = attemptedSubmit && effectiveBarcode.isBlank(),
                    supportingText = if (attemptedSubmit && effectiveBarcode.isBlank()) {
                        { Text("Enter barcode or tap Auto") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_barcode_input")
                )
                OutlinedButton(
                    onClick = { showBarcodeCapture = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 54.dp)
                        .testTag("editor_scan_barcode_button")
                ) {
                    Icon(
                        Icons.Rounded.QrCodeScanner,
                        contentDescription = "Scan product barcode",
                        modifier = Modifier.size(20.dp)
                    )
                }
                OutlinedButton(
                    onClick = {
                        barcode = BarcodeAndReceiptUtils.generateInternalBarcode(name)
                        barcodeManuallyEdited = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 54.dp)
                        .testTag("generate_barcode_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Auto", maxLines = 1, softWrap = false)
                }
            }

            if (showBarcodeCapture) {
                com.example.ui.scanner.SingleBarcodeCaptureDialog(
                    onBarcodeCaptured = { captured ->
                        barcode = captured.trim()
                        barcodeManuallyEdited = true
                        showBarcodeCapture = false
                    },
                    onDismiss = { showBarcodeCapture = false }
                )
            }

            val unitPriceHint = if (unitType == ProductUnitType.LOOSE) "per kg" else "per pack"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = sellingPrice,
                    onValueChange = { sellingPrice = it },
                    label = { Text("Sell ₹ ($unitPriceHint)") },
                    isError = attemptedSubmit && sp < 0.0,
                    supportingText = if (attemptedSubmit && sp < 0.0) {
                        { Text("Valid price required") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_selling_price_input")
                )
                OutlinedTextField(
                    value = costPrice,
                    onValueChange = { costPrice = it },
                    label = { Text("Cost ₹ ($unitPriceHint)") },
                    isError = attemptedSubmit && cp < 0.0,
                    supportingText = if (attemptedSubmit && cp < 0.0) {
                        { Text("Valid cost required") }
                    } else if (sp >= 0.0 && cp > sp) {
                        { Text("Cost exceeds sell price") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_cost_price_input")
                )
            }

            OutlinedTextField(
                value = stockQty,
                onValueChange = { stockQty = it },
                label = {
                    Text(
                        if (unitType == ProductUnitType.LOOSE) "Available Stock (kg)"
                        else "Available Stock (packs)"
                    )
                },
                isError = attemptedSubmit && stk < 0.0,
                supportingText = if (attemptedSubmit && stk < 0.0) {
                    { Text("Enter 0 or positive stock") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (isValid) {
                        onSave(name, category, effectiveBarcode, unitType, sp, cp, stk)
                    } else {
                        attemptedSubmit = true
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_product_button")
            ) {
                Text(
                    text = if (existingProduct == null) "Save Item & Generate Barcode" else "Update Product",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarcodeLabelSheet(
    product: Product,
    shopName: String,
    onOpenMultiPrint: () -> Unit,
    onPrinted: (List<StickerPrintSelection>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSharingLabel by remember { mutableStateOf(false) }
    val isLoose = product.parsedUnitType == ProductUnitType.LOOSE
    var selectedPreset by remember(product.id) { mutableStateOf(StickerWeightPreset.OPEN_SHELF) }
    var copies by remember(product.id) { mutableIntStateOf(8) }
    var sizeConfig by remember(product.id) { mutableStateOf(com.example.data.model.StickerSizeConfig()) }

    val selection = remember(product, selectedPreset, copies) {
        StickerPrintSelection(product = product, copies = copies, preset = selectedPreset)
    }
    val barcodeBitmap = remember(selection.encodedBarcode) {
        BarcodeAndReceiptUtils.generateCode128Bitmap(selection.encodedBarcode, 700, 200)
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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sticker Size & Barcode Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (isLoose) "Adjust exact sticker size (mm) & encode weight right into barcode"
                        else "Adjust exact sticker size (mm) & print shelf labels",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // 1. Loose Weight Preset Row (Shelf vs 250g / 500g / 1kg / 2kg Bag)
            if (isLoose) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "1. CHOOSE WEIGHT ENCODED IN BARCODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StickerWeightPreset.entries.forEach { preset ->
                            val active = selectedPreset == preset
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedPreset = preset }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = preset.chipLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Live Proportional Sticker Preview with Physical mm Rulers
            LiveProportionalStickerPreview(
                product = product,
                shopName = shopName,
                selection = selection,
                sizeConfig = sizeConfig,
                barcodeBitmap = barcodeBitmap
            )

            // 3. Interactive Manual Sticker Size Controls (Width mm, Height mm, Columns, Options)
            InteractiveStickerSizeStudio(
                sizeConfig = sizeConfig,
                onSizeConfigChange = { sizeConfig = it }
            )

            // 4. Copy count row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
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
                            text = "Stickers to Print",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${sizeConfig.stickersPerPage} stickers fit per page (${sizeConfig.safeColumns} col × ${sizeConfig.rowsPerPage} rows)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                    ) {
                        IconButton(
                            onClick = { copies = (copies - 1).coerceAtLeast(1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Fewer copies")
                        }
                        Text(
                            text = "$copies",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(
                            onClick = { copies = (copies + 1).coerceAtMost(48) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "More copies")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (!isSharingLabel) {
                            scope.launch {
                                isSharingLabel = true
                                try {
                                    BarcodeAndReceiptUtils.shareBarcodeLabelAsync(
                                        context = context,
                                        product = product,
                                        shopName = shopName,
                                        preset = selectedPreset,
                                        sizeConfig = sizeConfig
                                    )
                                } finally {
                                    isSharingLabel = false
                                }
                            }
                        }
                    },
                    enabled = !isSharingLabel,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("share_barcode_label_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSharingLabel) "Preparing..." else "Share PNG",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        BarcodeAndReceiptUtils.printBarcodeLabelSheet(
                            context = context,
                            product = product,
                            shopName = shopName,
                            copies = copies,
                            preset = selectedPreset,
                            sizeConfig = sizeConfig
                        )
                        onPrinted(listOf(selection))
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 52.dp)
                        .testTag("print_barcode_label_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Print $copies (${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm}mm)",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            TextButton(
                onClick = onOpenMultiPrint,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Print Multiple Items Together (Batch Sticker Sheet) →")
            }
        }
    }
}

@Composable
fun LiveProportionalStickerPreview(
    product: Product,
    shopName: String,
    selection: StickerPrintSelection,
    sizeConfig: com.example.data.model.StickerSizeConfig,
    barcodeBitmap: android.graphics.Bitmap?
) {
    val isLoose = product.parsedUnitType == ProductUnitType.LOOSE
    val barcodeHeightDp = (38.dp * sizeConfig.barcodeHeightScale).coerceIn(26.dp, 68.dp)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF1F4F9),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .testTag("live_sticker_size_preview_box")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE STICKER PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${sizeConfig.safeWidthMm}×${sizeConfig.safeHeightMm} mm • ${sizeConfig.safeColumns}/row",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val maxCardWidth = (maxWidth - 58.dp).coerceAtLeast(150.dp)
                val minCardWidth = 120.dp.coerceAtMost(maxCardWidth)
                val widthFraction = ((sizeConfig.safeWidthMm - 25) / 75f).coerceIn(0f, 1f)
                val targetWidthDp = minCardWidth + (maxCardWidth - minCardWidth) * widthFraction
                val targetHeightDp = (96 + ((sizeConfig.safeHeightMm - 18) / 57f) * 124f).dp

                val animatedWidth by androidx.compose.animation.core.animateDpAsState(
                    targetValue = targetWidthDp,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    ),
                    label = "sticker_w"
                )
                val animatedHeight by androidx.compose.animation.core.animateDpAsState(
                    targetValue = targetHeightDp,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    ),
                    label = "sticker_h"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top Horizontal Width Ruler Indicator
                    Row(
                        modifier = Modifier.width(animatedWidth),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("◄─", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "${sizeConfig.safeWidthMm} mm",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text("─►", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }

                    // Proportional Sticker Card + Vertical Height Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .width(animatedWidth)
                                .height(animatedHeight)
                                .border(1.5.dp, Color(0xFF1F2937), RoundedCornerShape(12.dp))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (sizeConfig.showShopName) {
                                            Text(
                                                text = shopName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF6B7280),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = product.name,
                                            style = if (sizeConfig.fontScale >= 1.1f) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                                            color = Color(0xFF111827),
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = selection.stickerSubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF0C831F),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (sizeConfig.showPrice) {
                                        val priceTag = if (isLoose && selection.effectivePreset.weightKg == null) {
                                            "${BarcodeAndReceiptUtils.formatRupees(selection.stickerPrice)}/kg"
                                        } else {
                                            BarcodeAndReceiptUtils.formatRupees(selection.stickerPrice)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFFFF1E6)
                                        ) {
                                            Text(
                                                text = priceTag,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color(0xFFE46300),
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                if (barcodeBitmap != null) {
                                    Image(
                                        bitmap = barcodeBitmap.asImageBitmap(),
                                        contentDescription = "Scannable barcode for ${product.name}",
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(barcodeHeightDp)
                                    )
                                }

                                Text(
                                    text = selection.encodedBarcode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF111827),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Vertical Height Indicator Pill
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("▲", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                Text(
                                    text = "${sizeConfig.safeHeightMm}\nmm",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text("▼", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveStickerSizeStudio(
    sizeConfig: com.example.data.model.StickerSizeConfig,
    onSizeConfigChange: (com.example.data.model.StickerSizeConfig) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ADJUST STICKER SIZE (PRESETS & MANUAL MM)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${sizeConfig.stickersPerPage}/page",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
            }

            // Preset Size Pills
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.example.data.model.StickerSizePreset.entries.forEach { preset ->
                    val selected = sizeConfig.preset == preset
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                if (preset == com.example.data.model.StickerSizePreset.CUSTOM) {
                                    onSizeConfigChange(sizeConfig.copy(preset = preset))
                                } else {
                                    onSizeConfigChange(
                                        sizeConfig.copy(
                                            preset = preset,
                                            widthMm = preset.defaultWidthMm,
                                            heightMm = preset.defaultHeightMm,
                                            columnsPerRow = preset.defaultColumns
                                        )
                                    )
                                }
                            }
                            .testTag("sticker_size_preset_${preset.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = preset.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = preset.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Manual Width (mm) Slider + Stepper
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sticker Width: ${sizeConfig.safeWidthMm} mm",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallMmStepButton("-2mm") {
                            onSizeConfigChange(
                                sizeConfig.copy(
                                    preset = com.example.data.model.StickerSizePreset.CUSTOM,
                                    widthMm = (sizeConfig.safeWidthMm - 2).coerceIn(25, 100)
                                )
                            )
                        }
                        SmallMmStepButton("+2mm") {
                            onSizeConfigChange(
                                sizeConfig.copy(
                                    preset = com.example.data.model.StickerSizePreset.CUSTOM,
                                    widthMm = (sizeConfig.safeWidthMm + 2).coerceIn(25, 100)
                                )
                            )
                        }
                    }
                }
                androidx.compose.material3.Slider(
                    value = sizeConfig.safeWidthMm.toFloat(),
                    onValueChange = { nextW ->
                        onSizeConfigChange(
                            sizeConfig.copy(
                                preset = com.example.data.model.StickerSizePreset.CUSTOM,
                                widthMm = nextW.toInt().coerceIn(25, 100)
                            )
                        )
                    },
                    valueRange = 25f..100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sticker_width_slider")
                )
            }

            // Manual Height (mm) Slider + Stepper
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sticker Height: ${sizeConfig.safeHeightMm} mm",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallMmStepButton("-2mm") {
                            onSizeConfigChange(
                                sizeConfig.copy(
                                    preset = com.example.data.model.StickerSizePreset.CUSTOM,
                                    heightMm = (sizeConfig.safeHeightMm - 2).coerceIn(18, 75)
                                )
                            )
                        }
                        SmallMmStepButton("+2mm") {
                            onSizeConfigChange(
                                sizeConfig.copy(
                                    preset = com.example.data.model.StickerSizePreset.CUSTOM,
                                    heightMm = (sizeConfig.safeHeightMm + 2).coerceIn(18, 75)
                                )
                            )
                        }
                    }
                }
                androidx.compose.material3.Slider(
                    value = sizeConfig.safeHeightMm.toFloat(),
                    onValueChange = { nextH ->
                        onSizeConfigChange(
                            sizeConfig.copy(
                                preset = com.example.data.model.StickerSizePreset.CUSTOM,
                                heightMm = nextH.toInt().coerceIn(18, 75)
                            )
                        )
                    },
                    valueRange = 18f..75f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sticker_height_slider")
                )
            }

            // Columns Per Row & Content Options
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1, 2, 3, 4).forEach { colCount ->
                    val activeCol = sizeConfig.safeColumns == colCount
                    FilterChip(
                        selected = activeCol,
                        onClick = {
                            onSizeConfigChange(sizeConfig.copy(columnsPerRow = colCount))
                        },
                        label = { Text("$colCount Col/Row") }
                    )
                }

                FilterChip(
                    selected = sizeConfig.showPrice,
                    onClick = { onSizeConfigChange(sizeConfig.copy(showPrice = !sizeConfig.showPrice)) },
                    label = { Text("Show Price") }
                )

                FilterChip(
                    selected = sizeConfig.showShopName,
                    onClick = { onSizeConfigChange(sizeConfig.copy(showShopName = !sizeConfig.showShopName)) },
                    label = { Text("Shop Header") }
                )

                val tallBars = sizeConfig.barcodeHeightScale > 1.05f
                FilterChip(
                    selected = tallBars,
                    onClick = {
                        onSizeConfigChange(
                            sizeConfig.copy(barcodeHeightScale = if (tallBars) 1.0f else 1.25f)
                        )
                    },
                    label = { Text("Tall Barcode") }
                )
            }
        }
    }
}

@Composable
private fun SmallMmStepButton(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

