package com.example.ui.scanner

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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProductUnitType
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.SaffronOrangeDeep
import com.example.ui.viewmodel.PosViewModel
import com.example.util.BarcodeAndReceiptUtils

/**
 * Instant bottom sheet triggered during live Scan-to-Sell when a scanned barcode
 * is not yet in the shop's catalog. Lets the shopkeeper enter minimal product details
 * and simultaneously save to catalog + add directly to the running bill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddAndBillBarcodeSheet(
    scannedBarcode: String,
    isBusy: Boolean,
    onSaveAndScanNext: (
        name: String,
        category: String,
        barcode: String,
        unitType: ProductUnitType,
        sellingPrice: Double,
        costPrice: Double?,
        stockQty: Double,
        initialSellQuantity: Double
    ) -> Unit,
    onSaveAndCheckoutNow: (
        name: String,
        category: String,
        barcode: String,
        unitType: ProductUnitType,
        sellingPrice: Double,
        costPrice: Double?,
        stockQty: Double,
        initialSellQuantity: Double
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(scannedBarcode) { mutableStateOf("") }
    var unitType by remember(scannedBarcode) { mutableStateOf(ProductUnitType.PACK) }
    var sellingPriceText by remember(scannedBarcode) { mutableStateOf("") }
    var costPriceText by remember(scannedBarcode) { mutableStateOf("") }
    var stockQtyText by remember(scannedBarcode) { mutableStateOf("20") }
    var category by remember(scannedBarcode) { mutableStateOf("Essentials") }
    var packSellQty by remember(scannedBarcode) { mutableIntStateOf(1) }
    var looseSellKg by remember(scannedBarcode) { mutableDoubleStateOf(0.5) }
    var looseCustomKgText by remember(scannedBarcode) { mutableStateOf("0.5") }
    var attemptedSubmit by remember(scannedBarcode) { mutableStateOf(false) }

    val sellingPrice = sellingPriceText.toDoubleOrNull() ?: -1.0
    val parsedOptionalCost = costPriceText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val costTextInvalid = costPriceText.trim().isNotEmpty() && (parsedOptionalCost == null || parsedOptionalCost < 0.0 || !parsedOptionalCost.isFinite())
    val sellingAtLoss = sellingPrice > 0.0 && parsedOptionalCost != null && parsedOptionalCost > sellingPrice
    val autoEstimatedCost = if (sellingPrice > 0.0) {
        PosViewModel.resolveQuickAddCostPrice(sellingPrice, null)
    } else 0.0
    val parsedStockQty = stockQtyText.trim().toDoubleOrNull()
    val stockInvalid = parsedStockQty == null || !parsedStockQty.isFinite() || parsedStockQty < 0.0
    val stockQty = parsedStockQty?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val parsedLooseKg = looseCustomKgText.trim().toDoubleOrNull()
    val looseWeightInvalid = unitType == ProductUnitType.LOOSE &&
        (parsedLooseKg == null || !parsedLooseKg.isFinite() || parsedLooseKg <= 0.0)
    val sellQtyForBill = if (unitType == ProductUnitType.PACK) {
        packSellQty.toDouble()
    } else {
        parsedLooseKg?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    }
    val lineTotal = if (sellingPrice > 0.0 && sellQtyForBill > 0.0) sellingPrice * sellQtyForBill else 0.0
    val isValid = name.trim().isNotEmpty() &&
        sellingPrice > 0.0 &&
        sellingPrice.isFinite() &&
        !costTextInvalid &&
        !stockInvalid &&
        !looseWeightInvalid &&
        sellQtyForBill > 0.0

    val quickCategories = listOf(
        "Essentials",
        "Snacks",
        "Beverages",
        "Dairy",
        "Personal Care",
        "Vegetables & Loose"
    )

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "New Barcode • Add & Bill",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Saves to catalog & bills customer right away",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("quick_add_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel and resume scanner")
                }
            }

            // Scanned barcode chip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SaffronContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SaffronOrange.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = SaffronOrangeDeep,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "UNLISTED BARCODE DETECTED",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaffronOrangeDeep,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = scannedBarcode,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Unit type toggle (Pack default for scanned retail items, Loose kg supported too)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProductUnitType.entries.forEach { type ->
                    val selected = unitType == type
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) SaffronContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) SaffronOrange else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { unitType = type }
                            .padding(vertical = 12.dp, horizontal = 10.dp)
                            .testTag("quick_add_unit_${type.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) SaffronOrangeDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Product Name
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Product Name *") },
                placeholder = { Text("e.g. Maggi 70g, Parle-G, Colgate") },
                isError = attemptedSubmit && name.trim().isEmpty(),
                supportingText = if (attemptedSubmit && name.trim().isEmpty()) {
                    { Text("Enter item name") }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_add_name_input")
            )

            // Selling Price + Optional Cost Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = sellingPriceText,
                    onValueChange = { sellingPriceText = it },
                    label = {
                        Text(if (unitType == ProductUnitType.LOOSE) "Sell ₹ / kg *" else "Sell Price ₹ *")
                    },
                    placeholder = { Text("e.g. 20") },
                    isError = attemptedSubmit && (!sellingPrice.isFinite() || sellingPrice <= 0.0),
                    supportingText = if (attemptedSubmit && (!sellingPrice.isFinite() || sellingPrice <= 0.0)) {
                        { Text("Enter valid price") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_sell_price_input")
                )

                OutlinedTextField(
                    value = costPriceText,
                    onValueChange = { costPriceText = it },
                    label = { Text("Cost ₹ (Optional)") },
                    placeholder = {
                        Text(
                            if (autoEstimatedCost > 0.0) {
                                "Auto ${BarcodeAndReceiptUtils.formatRupees(autoEstimatedCost)}"
                            } else "Auto 15%"
                        )
                    },
                    isError = costTextInvalid,
                    supportingText = when {
                        costTextInvalid -> { { Text("Enter valid cost") } }
                        sellingAtLoss -> { { Text("Higher than sell price", color = MaterialTheme.colorScheme.error) } }
                        else -> null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_cost_price_input")
                )
            }
            if (sellingAtLoss) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Warning: Cost price (${BarcodeAndReceiptUtils.formatRupees(parsedOptionalCost ?: 0.0)}) is higher than selling price (${BarcodeAndReceiptUtils.formatRupees(sellingPrice)}). This item will bill at a loss.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Quantity / Weight for THIS current bill + Initial Stock
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (unitType == ProductUnitType.PACK) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Qty for THIS Bill",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "How many packs customer is buying now",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                        .clickable { if (packSellQty > 1) packSellQty-- }
                                        .testTag("quick_add_qty_minus")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                                    }
                                }
                                Text(
                                    text = "$packSellQty",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SaffronOrange,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { packSellQty++ }
                                        .testTag("quick_add_qty_plus")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = "Increase quantity",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Weight for THIS Bill (kg)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(0.25 to "250g", 0.5 to "500g", 1.0 to "1 kg").forEach { (kg, label) ->
                                val active = looseSellKg == kg && looseCustomKgText == kg.toString()
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) EmeraldGreenDeep else MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            1.dp,
                                            if (active) EmeraldGreenDeep else MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            looseSellKg = kg
                                            looseCustomKgText = kg.toString()
                                        }
                                        .padding(vertical = 10.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = looseCustomKgText,
                                onValueChange = { looseCustomKgText = it },
                                label = { Text("kg") },
                                isError = attemptedSubmit && looseWeightInvalid,
                                supportingText = if (attemptedSubmit && looseWeightInvalid) {
                                    { Text("> 0") }
                                } else null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.width(84.dp)
                            )
                        }
                    }

                    // Compact Stock + Quick Category Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = stockQtyText,
                            onValueChange = { stockQtyText = it },
                            label = { Text("Opening Stock") },
                            isError = attemptedSubmit && stockInvalid,
                            supportingText = if (attemptedSubmit && stockInvalid) {
                                { Text("Enter ≥ 0") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.width(126.dp)
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickCategories.forEach { cat ->
                                val selected = category == cat
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) SaffronOrange else MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            1.dp,
                                            if (selected) SaffronOrange else MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { category = cat }
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live confirmation strip
            if (isValid) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saves item + bills ${
                                if (unitType == ProductUnitType.PACK) "$packSellQty pack${if (packSellQty > 1) "s" else ""}"
                                else "${String.format(java.util.Locale.US, "%.2f", sellQtyForBill)} kg"
                            }",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldGreenDeep,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = BarcodeAndReceiptUtils.formatRupees(lineTotal),
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldGreenDeep,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Primary CTA: Save, Add to Bill & Resume Scanner
            Button(
                onClick = {
                    if (isValid && !isBusy) {
                        onSaveAndScanNext(
                            name.trim(),
                            category,
                            scannedBarcode.trim(),
                            unitType,
                            sellingPrice,
                            parsedOptionalCost,
                            stockQty,
                            sellQtyForBill
                        )
                    } else {
                        attemptedSubmit = true
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldGreenDeep,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("quick_add_save_and_scan_next_button")
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isValid) {
                        "Save, Add (${BarcodeAndReceiptUtils.formatRupees(lineTotal)}) & Scan Next"
                    } else {
                        "Save, Add to Bill & Scan Next"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Secondary CTA: Save, Add to Bill & Go Straight to Checkout
            OutlinedButton(
                onClick = {
                    if (isValid && !isBusy) {
                        onSaveAndCheckoutNow(
                            name.trim(),
                            category,
                            scannedBarcode.trim(),
                            unitType,
                            sellingPrice,
                            parsedOptionalCost,
                            stockQty,
                            sellQtyForBill
                        )
                    } else {
                        attemptedSubmit = true
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quick_add_save_and_checkout_button")
            ) {
                Text(
                    text = "Save & Go to Checkout Now",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SaffronOrangeDeep
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = SaffronOrangeDeep,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
