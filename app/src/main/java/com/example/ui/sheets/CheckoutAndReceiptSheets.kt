package com.example.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Bill
import com.example.data.model.CartSummary
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.ShopProfile
import com.example.util.AppUpdateCheckState
import com.example.util.BarcodeAndReceiptUtils
import java.util.Date
import kotlin.math.floor

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartCheckoutSheet(
    summary: CartSummary,
    shopProfile: ShopProfile?,
    negotiatedTotal: Double?,
    isBusy: Boolean,
    onIncrementPack: (Product) -> Unit,
    onDecrementPack: (String) -> Unit,
    onRemoveLine: (String) -> Unit,
    onClearCart: () -> Unit,
    onParkCart: (String) -> Unit,
    onApplyNegotiatedTotal: (Double?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenScanner: () -> Unit = {},
    onCompleteBill: (customerName: String, paymentMethod: PaymentMethod, cashReceived: Double, negotiatedTotalOverride: Double?) -> Unit,
    onDismiss: () -> Unit
) {
    var negotiateText by remember(negotiatedTotal) {
        mutableStateOf(negotiatedTotal?.let {
            if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
        } ?: "")
    }
    var customerName by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.UPI) }
    var cashReceivedText by remember { mutableStateOf("") }

    val roundOffOptions = remember(summary.subtotal) {
        val base = summary.subtotal
        if (base <= 5.0) emptyList()
        else {
            listOf(
                floor(base / 5.0) * 5.0,
                floor(base / 10.0) * 10.0,
                (floor(base / 10.0) * 10.0) - 10.0
            ).filter { it > 0.0 && it < base - 0.01 }
                .distinct()
        }
    }

    val upiId = shopProfile?.upiId.orEmpty()
    val shopName = shopProfile?.shopName ?: "KiranaFlow Store"
    val upiUri = remember(upiId, shopName, summary.finalTotal) {
        BarcodeAndReceiptUtils.buildUpiUri(
            upiId = upiId,
            shopName = shopName,
            amount = summary.finalTotal,
            billNumber = "LIVE"
        )
    }
    val qrBitmap = remember(upiUri, paymentMethod) {
        if (paymentMethod == PaymentMethod.UPI) {
            BarcodeAndReceiptUtils.generateQrBitmap(upiUri, 460)
        } else null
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
                .padding(bottom = 24.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Bill & Checkout",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${summary.lines.size} items • Est. profit ${BarcodeAndReceiptUtils.formatSignedRupees(summary.netProfit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onParkCart(customerName) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("checkout_park_cart_button")
                    ) {
                        Icon(
                            Icons.Rounded.PauseCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "Hold",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    TextButton(
                        onClick = onClearCart,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("clear_cart_button")
                    ) {
                        Text(
                            text = "Clear",
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close bill")
                    }
                }
            }

            // Itemized Cart List
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Items in Bill",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenScanner)
                                .testTag("checkout_scan_more_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Scan another item",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "+ Scan More",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    summary.lines.forEachIndexed { idx, line ->
                        val item = line.cartItem
                        val isPackProduct = item.product.parsedUnitType == ProductUnitType.PACK &&
                            !item.product.id.startsWith("custom_")

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.product.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = item.quantityLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isPackProduct) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                ) {
                                    IconButton(
                                        onClick = { onDecrementPack(item.product.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Remove,
                                            contentDescription = "Decrease quantity",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = "${item.quantityUnits.toInt()}",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    IconButton(
                                        onClick = { onIncrementPack(item.product) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = "Increase quantity",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = { onRemoveLine(item.cartKey) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove item",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                if (summary.discountAmount > 0.01) {
                                    Text(
                                        text = BarcodeAndReceiptUtils.formatRupees(line.originalTotal),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = TextDecoration.LineThrough
                                    )
                                }
                                Text(
                                    text = BarcodeAndReceiptUtils.formatRupees(line.discountedTotal),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (idx < summary.lines.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }

            // Smart Bargaining / Final Total Round-Off Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Bargain / Round-off Final Total",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = negotiateText,
                            onValueChange = { negotiateText = it },
                            label = { Text("Settled ₹ (Subtotal ${BarcodeAndReceiptUtils.formatRupees(summary.subtotal)})") },
                            prefix = { Text("₹ ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("negotiate_total_input")
                        )
                        Button(
                            onClick = {
                                val parsed = negotiateText.toDoubleOrNull()
                                onApplyNegotiatedTotal(parsed)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("apply_negotiated_total_button")
                        ) {
                            Text("Apply")
                        }
                    }

                    if (roundOffOptions.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            roundOffOptions.forEach { amount ->
                                FilterChip(
                                    selected = negotiatedTotal == amount,
                                    onClick = {
                                        negotiateText = amount.toLong().toString()
                                        onApplyNegotiatedTotal(amount)
                                    },
                                    label = { Text("Round ${BarcodeAndReceiptUtils.formatRupees(amount)}") }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = summary.discountAmount > 0.01) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Discount ${BarcodeAndReceiptUtils.formatRupees(summary.discountAmount)} split proportionally across items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    negotiateText = ""
                                    onApplyNegotiatedTotal(null)
                                }
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = it },
                label = {
                    Text(
                        if (paymentMethod == PaymentMethod.UDHAAR) {
                            "Customer Name / Mobile (For Khata Ledger)"
                        } else {
                            "Customer Name (Optional)"
                        }
                    )
                },
                placeholder = {
                    Text(
                        if (paymentMethod == PaymentMethod.UDHAAR) "Customer name & mobile number"
                        else "Walk-in Customer"
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkout_customer_name_input")
            )

            // Payment Method Selector: UPI QR vs Cash vs Udhaar (Khata Due)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentModeChip(
                    selected = paymentMethod == PaymentMethod.UPI,
                    icon = Icons.Rounded.QrCode2,
                    label = "UPI QR",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("payment_mode_upi"),
                    onClick = { paymentMethod = PaymentMethod.UPI }
                )
                PaymentModeChip(
                    selected = paymentMethod == PaymentMethod.CASH,
                    icon = Icons.Rounded.Payments,
                    label = "Cash",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("payment_mode_cash"),
                    onClick = { paymentMethod = PaymentMethod.CASH }
                )
                PaymentModeChip(
                    selected = paymentMethod == PaymentMethod.UDHAAR,
                    icon = Icons.Rounded.AccountBalanceWallet,
                    label = "Udhaar",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("payment_mode_udhaar"),
                    onClick = { paymentMethod = PaymentMethod.UDHAAR }
                )
            }

            // Cash Tendered & Change Return Calculator Card
            AnimatedVisibility(visible = paymentMethod == PaymentMethod.CASH) {
                val cashReceived = cashReceivedText.toDoubleOrNull() ?: 0.0
                val changeToReturn = (cashReceived - summary.finalTotal).coerceAtLeast(0.0)
                val quickNotes = remember(summary.finalTotal) {
                    listOf(50, 100, 200, 500, 1000).filter { it >= summary.finalTotal }
                        .ifEmpty { listOf(100, 200, 500, 1000) }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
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
                            Text(
                                text = "Cash Change Calculator",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (cashReceived >= summary.finalTotal && summary.finalTotal > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondary
                                ) {
                                    Text(
                                        text = "Return Change: ${BarcodeAndReceiptUtils.formatRupees(changeToReturn)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = cashReceivedText == summary.finalTotal.toInt().toString(),
                                onClick = { cashReceivedText = summary.finalTotal.toInt().toString() },
                                label = { Text("Exact ${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)}") }
                            )
                            quickNotes.forEach { note ->
                                FilterChip(
                                    selected = cashReceivedText == note.toString(),
                                    onClick = { cashReceivedText = note.toString() },
                                    label = { Text("₹$note Note") }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = cashReceivedText,
                            onValueChange = {
                                if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                    cashReceivedText = it
                                }
                            },
                            label = { Text("Cash Received from Customer (₹)") },
                            prefix = { Text("₹ ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cash_tendered_input")
                        )
                    }
                }
            }

            // Udhaar / Khata Credit Notice Card
            AnimatedVisibility(visible = paymentMethod == PaymentMethod.UDHAAR) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Recording as Udhaar / Khata Due (${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "This bill will appear under 'Udhaar Due' in Bills & Receipts so you can send a WhatsApp payment reminder or mark it settled in 1 tap when the customer pays.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Live Dynamic UPI QR Code Card
            AnimatedVisibility(visible = paymentMethod == PaymentMethod.UPI) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Scan & Pay ${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF111827),
                            fontWeight = FontWeight.Bold
                        )
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "UPI QR code for ${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)}",
                                modifier = Modifier.size(196.dp)
                            )
                        }
                        if (upiId.isBlank()) {
                            TextButton(onClick = onOpenSettings) {
                                Text("Set your shop UPI ID in Settings for live payouts →")
                            }
                        } else {
                            Text(
                                text = "UPI ID: $upiId",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4B5563)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val typedNegotiated = negotiateText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                    val effectiveNegotiated = typedNegotiated ?: negotiatedTotal
                    if (typedNegotiated != null && typedNegotiated != negotiatedTotal) {
                        onApplyNegotiatedTotal(typedNegotiated)
                    }
                    val effectiveCustomer = if (paymentMethod == PaymentMethod.UDHAAR && customerName.isBlank()) {
                        "Regular Khata Customer"
                    } else {
                        customerName
                    }
                    val tendered = if (paymentMethod == PaymentMethod.CASH) {
                        cashReceivedText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                    } else 0.0
                    onCompleteBill(effectiveCustomer, paymentMethod, tendered, effectiveNegotiated)
                },
                enabled = !isBusy && summary.lines.isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (paymentMethod == PaymentMethod.UDHAAR) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("complete_bill_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (paymentMethod) {
                        PaymentMethod.UPI -> "Paid via UPI • Save Bill (${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)})"
                        PaymentMethod.CASH -> "Cash Collected • Save Bill (${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)})"
                        PaymentMethod.UDHAAR -> "Save Udhaar Due (${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)})"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PaymentModeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillReceiptSheet(
    bill: Bill,
    shopProfile: ShopProfile?,
    customLogoBitmap: android.graphics.Bitmap? = null,
    onSettleUdhaar: (PaymentMethod) -> Unit = {},
    onRefundBill: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val effectiveShop = remember(shopProfile, bill.userId) {
        BarcodeAndReceiptUtils.resolveEffectiveShopProfile(context, shopProfile, bill.userId)
    }
    val activeLogo = remember(customLogoBitmap, effectiveShop) {
        customLogoBitmap ?: com.example.util.ShopLogoGenerator.loadActiveShopOrAppLogoBitmap(context, effectiveShop)
    }
    val items = remember(bill) { bill.parsedItems() }
    val isUdhaar = bill.parsedPaymentMethod == PaymentMethod.UDHAAR
    var showRefundConfirm by remember { mutableStateOf(false) }
    var isSharingReceipt by remember { mutableStateOf(false) }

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isUdhaar) Icons.Rounded.AccountBalanceWallet else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (isUdhaar) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = if (isUdhaar) "Udhaar / Khata Due Bill" else "Bill Generated",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close receipt")
                }
            }

            // 1-Tap Udhaar / Khata Settlement Card
            if (isUdhaar) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Customer Due: ${BarcodeAndReceiptUtils.formatRupees(bill.finalTotal)} (${bill.customerName})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSettleUdhaar(PaymentMethod.CASH)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settle_udhaar_cash_button")
                            ) {
                                Text(
                                    text = "Paid (Cash)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    onSettleUdhaar(PaymentMethod.UPI)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settle_udhaar_upi_button")
                            ) {
                                Text(
                                    text = "Paid (UPI)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Thermal-style Receipt Card with Shop Logo + Dasmo KiranaFlow Branding
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeLogo != null) {
                            Image(
                                bitmap = activeLogo.asImageBitmap(),
                                contentDescription = "${effectiveShop.shopName} logo",
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = effectiveShop.shopName.ifBlank { "My Kirana Store" },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(0xFF111827),
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (effectiveShop.ownerName.isNotBlank() && !effectiveShop.ownerName.equals("Shopkeeper", ignoreCase = true)) {
                                Text(
                                    text = "Prop: ${effectiveShop.ownerName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF4B5563)
                                )
                            }
                            if (effectiveShop.phone.isNotBlank()) {
                                Text(
                                    text = "Ph: ${effectiveShop.phone}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF4B5563)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Bill #${bill.billNumber} • ${BarcodeAndReceiptUtils.formatDateTime(bill.createdAt?.toDate() ?: Date())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6B7280)
                    )
                    Text(
                        text = "Customer: ${bill.customerName} • Status: ${bill.parsedPaymentMethod.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF374151)
                    )

                    HorizontalDivider(color = Color(0xFFE5E7EB))

                    items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color(0xFF111827)
                                )
                                Text(
                                    text = item.quantityLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF6B7280)
                                )
                            }
                            Text(
                                text = BarcodeAndReceiptUtils.formatRupees(item.discountedLineTotal),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF111827)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE5E7EB))

                    if (bill.discountAmount > 0.01) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtotal", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF4B5563))
                            Text(BarcodeAndReceiptUtils.formatRupees(bill.subtotal), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF4B5563))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Negotiated Discount", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF0C831F))
                            Text("-${BarcodeAndReceiptUtils.formatRupees(bill.discountAmount)}", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF0C831F))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isUdhaar) "TOTAL DUE (UDHAAR)" else "TOTAL PAID",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF111827),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = BarcodeAndReceiptUtils.formatRupees(bill.finalTotal),
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (isUdhaar) Color(0xFFE23744) else Color(0xFF0C831F),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Official Company Branding Banner on Receipt Card
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFF5ED),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .border(1.dp, Color(0xFFFF5200).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "★ Bill Generated with Dasmo KiranaFlow App ★",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE44600),
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Smart Kirana POS • Instant Barcode Stickers & UPI Billing",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4B5563),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Shopkeeper-only Profit Badge
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Net Profit on this Bill (Private)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = BarcodeAndReceiptUtils.formatSignedRupees(bill.netProfit),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (bill.netProfit >= 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (!isSharingReceipt) {
                            scope.launch {
                                isSharingReceipt = true
                                BarcodeAndReceiptUtils.shareBillReceiptAsync(context, bill, effectiveShop, preferWhatsApp = true)
                                isSharingReceipt = false
                            }
                        }
                    },
                    enabled = !isSharingReceipt,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF25D366),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 50.dp)
                        .testTag("share_whatsapp_bill_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSharingReceipt) "Preparing..." else if (isUdhaar) "Send Reminder" else "WhatsApp",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        BarcodeAndReceiptUtils.printThermalReceipt(context, bill, effectiveShop)
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 50.dp)
                        .testTag("print_thermal_bill_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Print",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (!isSharingReceipt) {
                        scope.launch {
                            isSharingReceipt = true
                            BarcodeAndReceiptUtils.shareBillReceiptAsync(context, bill, effectiveShop, preferWhatsApp = false)
                            isSharingReceipt = false
                        }
                    }
                },
                enabled = !isSharingReceipt,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isSharingReceipt) "Preparing Receipt..." else "Share via Other Apps", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            if (onRefundBill != null) {
                OutlinedButton(
                    onClick = { showRefundConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("refund_bill_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel & Refund Bill", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    if (showRefundConfirm && onRefundBill != null) {
        ConfirmRefundBillDialog(
            bill = bill,
            onConfirm = {
                showRefundConfirm = false
                onRefundBill()
            },
            onDismiss = { showRefundConfirm = false }
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopSettingsSheet(
    profile: ShopProfile?,
    customLogoBitmap: android.graphics.Bitmap? = null,
    updateState: AppUpdateCheckState,
    installedVersion: String,
    onSave: (shopName: String, ownerName: String, upiId: String, phone: String) -> Unit,
    onOpenLogoStudio: () -> Unit = {},
    onOpenUpdateCenter: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSignOut: () -> Unit,
    onWipeLocalAndSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolvedProfile = remember(profile) {
        BarcodeAndReceiptUtils.resolveEffectiveShopProfile(context, profile)
    }
    val logoPreview = remember(customLogoBitmap, resolvedProfile) {
        customLogoBitmap ?: com.example.util.ShopLogoGenerator.loadActiveShopOrAppLogoBitmap(context, resolvedProfile)
    }

    var shopName by remember(resolvedProfile.shopName) { mutableStateOf(resolvedProfile.shopName) }
    var ownerName by remember(resolvedProfile.ownerName) { mutableStateOf(resolvedProfile.ownerName) }
    var upiId by remember(resolvedProfile.upiId) { mutableStateOf(resolvedProfile.upiId) }
    var phone by remember(resolvedProfile.phone) { mutableStateOf(resolvedProfile.phone) }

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
                        text = "Shop & Branding Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Dasmo KiranaFlow POS • Instant WhatsApp Bill Branding",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // Custom Shop Logo Maker & Smart BG Remover Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (logoPreview != null) {
                        Image(
                            bitmap = logoPreview.asImageBitmap(),
                            contentDescription = "Active shop logo preview",
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Shop Logo Studio & BG Remover",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Upload your logo photo with Smart Background Remover or design a custom emblem for WhatsApp bills.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenLogoStudio,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .heightIn(min = 48.dp)
                                .testTag("open_logo_studio_button")
                        ) {
                            Text(
                                text = "Design / Upload Logo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = shopName,
                onValueChange = { shopName = it },
                label = { Text("Shop Name (Shown on WhatsApp Bills & Stickers)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_shop_name_input")
            )

            OutlinedTextField(
                value = ownerName,
                onValueChange = { ownerName = it },
                label = { Text("Owner Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_owner_name_input")
            )

            OutlinedTextField(
                value = upiId,
                onValueChange = { upiId = it },
                label = { Text("Merchant UPI ID (for QR Checkout)") },
                placeholder = { Text("e.g. myshop@okicici") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_upi_id_input")
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Shop Phone Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_phone_input")
            )

            Button(
                onClick = {
                    if (shopName.isNotBlank() && ownerName.isNotBlank()) {
                        onSave(shopName.trim(), ownerName.trim(), upiId.trim(), phone.trim())
                        onDismiss()
                    }
                },
                enabled = shopName.isNotBlank() && ownerName.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_shop_settings_button")
            ) {
                Text("Save Settings", fontWeight = FontWeight.ExtraBold)
            }

            // In-App Update System Entry Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable(onClick = onOpenUpdateCenter)
                    .testTag("settings_open_update_center_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val available = updateState as? AppUpdateCheckState.UpdateAvailable
                            Text(
                                text = if (available != null) {
                                    "Update Available (${available.latestRelease.tagName})"
                                } else {
                                    "App Updates (v$installedVersion)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (available != null) {
                                    "Tap to download and install the latest version"
                                } else {
                                    "Check for latest features & improvements"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = "Check →",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Local Device Backup & Restore (JSON File) Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Local Shop Backup & Restore (Offline File)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Export your entire local catalog, custom barcodes, bills & profit logs to a portable JSON file on your phone, or restore from a previous backup anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportBackup,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_local_backup_button")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Export File",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("import_local_backup_button")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Restore File",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Your Google account & UPI ID sync to Firebase. Catalog items, custom barcodes, bills & profit logs stay locally on your device and erase on uninstall.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("sign_out_button")
            ) {
                Text("Sign Out (Keep Local Items)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onWipeLocalAndSignOut,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("wipe_local_sign_out_button")
            ) {
                Text("Erase Local Device Data & Sign Out", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
