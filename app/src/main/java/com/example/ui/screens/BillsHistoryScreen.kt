package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Bill
import com.example.data.model.PaymentMethod
import com.example.data.model.UiState
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.SaffronOrangeDeep
import com.example.ui.theme.UberCharcoal
import com.example.util.BarcodeAndReceiptUtils
import java.util.Date

@Composable
fun BillsHistoryScreen(
    billsState: UiState<List<Bill>>,
    onSelectBill: (Bill) -> Unit,
    onOpenKhataLedger: () -> Unit = {}
) {
    var search by remember { mutableStateOf("") }
    var methodFilter by remember { mutableStateOf<PaymentMethod?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val allBills = (billsState as? UiState.Success)?.data.orEmpty()
                val totalRevenue = remember(allBills) { allBills.sumOf { it.finalTotal } }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Bills & Receipts", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "${allBills.size} completed orders • Total ${BarcodeAndReceiptUtils.formatRupees(totalRevenue)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search bill # or customer name...") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                val upiCount = allBills.count { it.parsedPaymentMethod == PaymentMethod.UPI }
                val cashCount = allBills.count { it.parsedPaymentMethod == PaymentMethod.CASH }
                val udhaarBills = remember(allBills) { allBills.filter { it.parsedPaymentMethod == PaymentMethod.UDHAAR } }
                val udhaarTotal = remember(udhaarBills) { udhaarBills.sumOf { it.finalTotal } }

                if (udhaarBills.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFFF4E5),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SaffronOrange.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        methodFilter = if (methodFilter == PaymentMethod.UDHAAR) null else PaymentMethod.UDHAAR
                                    },
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Pending Udhaar / Khata Collection",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SaffronOrangeDeep,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "${udhaarBills.size} unpaid bill(s) • Tap to filter or open ledger",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = BarcodeAndReceiptUtils.formatRupees(udhaarTotal),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SaffronOrangeDeep,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SaffronOrangeDeep,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClick = onOpenKhataLedger)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Open Khata Ledger",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, SaffronOrange.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            methodFilter = if (methodFilter == PaymentMethod.UDHAAR) null else PaymentMethod.UDHAAR
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = if (methodFilter == PaymentMethod.UDHAAR) "Show All" else "Filter Due",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SaffronOrangeDeep,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BillFilterPill(
                        selected = methodFilter == null,
                        label = "All Bills (${allBills.size})",
                        icon = null,
                        onClick = { methodFilter = null }
                    )
                    BillFilterPill(
                        selected = methodFilter == PaymentMethod.UPI,
                        label = "UPI QR ($upiCount)",
                        icon = Icons.Rounded.QrCode2,
                        onClick = {
                            methodFilter = if (methodFilter == PaymentMethod.UPI) null else PaymentMethod.UPI
                        }
                    )
                    BillFilterPill(
                        selected = methodFilter == PaymentMethod.CASH,
                        label = "Cash ($cashCount)",
                        icon = Icons.Rounded.Payments,
                        onClick = {
                            methodFilter = if (methodFilter == PaymentMethod.CASH) null else PaymentMethod.CASH
                        }
                    )
                    BillFilterPill(
                        selected = methodFilter == PaymentMethod.UDHAAR,
                        label = "Udhaar Due (${udhaarBills.size})",
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        onClick = {
                            methodFilter = if (methodFilter == PaymentMethod.UDHAAR) null else PaymentMethod.UDHAAR
                        }
                    )
                }
            }
        }

        when (billsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(billsState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val filtered = billsState.data.filter { bill ->
                    val matchesSearch = search.isBlank() ||
                        bill.billNumber.contains(search, ignoreCase = true) ||
                        bill.customerName.contains(search, ignoreCase = true)
                    val matchesMethod = methodFilter == null || bill.parsedPaymentMethod == methodFilter
                    matchesSearch && matchesMethod
                }

                if (filtered.isEmpty()) {
                    val hasActiveFilters = search.isNotBlank() || methodFilter != null
                    val hasBillsAtAll = billsState.data.isNotEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (hasActiveFilters && hasBillsAtAll) Icons.Rounded.Search else Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (hasActiveFilters && hasBillsAtAll) "No matching bills" else "No completed bills yet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (hasActiveFilters && hasBillsAtAll) {
                                "No bills match your current search or payment filter."
                            } else {
                                "Completed checkouts appear here for 1-tap WhatsApp receipt sharing and thermal printing."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasActiveFilters && hasBillsAtAll) {
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = {
                                    search = ""
                                    methodFilter = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Clear Filters")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { bill ->
                            BillHistoryCard(bill = bill, onClick = { onSelectBill(bill) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillFilterPill(
    selected: Boolean,
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) UberCharcoal else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        animationSpec = tween(200),
        label = "bill_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(200),
        label = "bill_pill_fg"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) SaffronOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BillHistoryCard(bill: Bill, onClick: () -> Unit) {
    val parsedItems = remember(bill) { bill.parsedItems() }
    val method = bill.parsedPaymentMethod
    val isUpi = method == PaymentMethod.UPI
    val isUdhaar = method == PaymentMethod.UDHAAR

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isUdhaar) 1.5.dp else 1.dp,
                color = if (isUdhaar) SaffronOrange.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isUdhaar -> Color(0xFFFFF4E5)
                                    isUpi -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isUdhaar -> Icons.AutoMirrored.Rounded.ReceiptLong
                                isUpi -> Icons.Rounded.QrCode2
                                else -> Icons.Rounded.Payments
                            },
                            contentDescription = null,
                            tint = if (isUpi || isUdhaar) SaffronOrangeDeep else EmeraldGreen,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Bill #${bill.billNumber} • ${bill.customerName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = BarcodeAndReceiptUtils.formatDateTime(bill.createdAt?.toDate() ?: Date()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isUdhaar -> Color(0xFFFFE5CC)
                        isUpi -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = if (isUdhaar) "UDHAAR DUE" else method.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUpi || isUdhaar) SaffronOrangeDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            // Item Pills Preview
            if (parsedItems.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    parsedItems.take(4).forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "${item.name} (${item.quantityLabel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (parsedItems.size > 4) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "+${parsedItems.size - 4} more",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (bill.netProfit >= 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "Profit ${BarcodeAndReceiptUtils.formatSignedRupees(bill.netProfit)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (bill.netProfit >= 0) EmeraldGreen else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (bill.discountAmount > 0.01) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Saved -${BarcodeAndReceiptUtils.formatRupees(bill.discountAmount)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SaffronOrangeDeep,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = BarcodeAndReceiptUtils.formatRupees(bill.finalTotal),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open Receipt",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
