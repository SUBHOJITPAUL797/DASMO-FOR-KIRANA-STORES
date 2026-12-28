package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditEventType
import com.example.data.model.AuditLog
import com.example.data.model.Bill
import com.example.data.model.Product
import com.example.data.model.ShopProfile
import com.example.data.model.UiState
import com.example.util.BarcodeAndReceiptUtils
import java.util.Date

private enum class LogFilterCategory(val label: String) {
    ALL("All"),
    BILLS("Bills"),
    INVENTORY("Catalog & Stickers"),
    DISCOUNTS("Discounts"),
    SYNC("Account & Profile")
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditLogsSheet(
    logsState: UiState<List<AuditLog>>,
    bills: List<Bill>,
    products: List<Product>,
    shopProfile: ShopProfile?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LogFilterCategory.ALL) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    Text("Local Ledger & Activity Logs", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Inspect bills, stickers printed, stock edits & discounts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close audit logs")
                }
            }

            // Local-First Architecture & Minimal Cloud Profile Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Stored Locally on This Device (Offline-Ready)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Only your Google account & shop UPI profile stay on Firebase. All inventory, bills, profits & logs stay fast in your phone's local database and clear on uninstall.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search bills, stickers, discounts...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedContainerColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audit_logs_search_input")
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LogFilterCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedFilter == cat,
                        onClick = { selectedFilter = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            when (logsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Text(
                        text = logsState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is UiState.Success -> {
                    val filtered = remember(logsState.data, selectedFilter, searchQuery) {
                        logsState.data.filter { log ->
                            val evt = log.parsedEventType
                            val matchesCat = when (selectedFilter) {
                                LogFilterCategory.ALL -> true
                                LogFilterCategory.BILLS -> evt == AuditEventType.BILL_CREATED ||
                                    evt == AuditEventType.UDHAAR_SETTLED
                                LogFilterCategory.INVENTORY -> evt in setOf(
                                    AuditEventType.PRODUCT_CREATED,
                                    AuditEventType.PRODUCT_UPDATED,
                                    AuditEventType.PRODUCT_DELETED,
                                    AuditEventType.STICKERS_PRINTED
                                )
                                LogFilterCategory.DISCOUNTS -> evt == AuditEventType.DISCOUNT_APPLIED
                                LogFilterCategory.SYNC -> evt in setOf(
                                    AuditEventType.PROFILE_UPDATED,
                                    AuditEventType.SESSION_SYNC
                                )
                            }
                            val matchesSearch = searchQuery.isBlank() ||
                                log.title.contains(searchQuery, ignoreCase = true) ||
                                log.details.contains(searchQuery, ignoreCase = true)
                            matchesCat && matchesSearch
                        }
                    }

                    if (filtered.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("No matching activity logs", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Every bill, discount, sticker batch, and catalog update is recorded locally on your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                        ) {
                            items(filtered, key = { it.id }) { log ->
                                AuditLogRow(log = log)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    BarcodeAndReceiptUtils.shareDayEndAuditReport(
                        context = context,
                        bills = bills,
                        products = products,
                        shop = shopProfile
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("export_audit_report_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Export Day-End Profit & Audit Report",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AuditLogRow(log: AuditLog) {
    val event = log.parsedEventType
    val (icon, tint, containerBg) = when (event) {
        AuditEventType.BILL_CREATED -> Triple(
            Icons.AutoMirrored.Rounded.ReceiptLong,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.secondaryContainer
        )
        AuditEventType.UDHAAR_SETTLED -> Triple(
            Icons.AutoMirrored.Rounded.ReceiptLong,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.secondaryContainer
        )
        AuditEventType.BILL_REFUNDED -> Triple(
            Icons.Rounded.DeleteOutline,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer
        )
        AuditEventType.DISCOUNT_APPLIED -> Triple(
            Icons.Rounded.LocalOffer,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer
        )
        AuditEventType.PRODUCT_CREATED -> Triple(
            Icons.Rounded.AddCircleOutline,
            Color(0xFF2563EB),
            Color(0xFFDBEAFE)
        )
        AuditEventType.PRODUCT_UPDATED -> Triple(
            Icons.Rounded.Edit,
            Color(0xFF7C3AED),
            Color(0xFFEDE9FE)
        )
        AuditEventType.PRODUCT_DELETED -> Triple(
            Icons.Rounded.DeleteOutline,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer
        )
        AuditEventType.PRODUCT_RESTORED -> Triple(
            Icons.Rounded.AddCircleOutline,
            Color(0xFF059669),
            Color(0xFFD1FAE5)
        )
        AuditEventType.STICKERS_PRINTED -> Triple(
            Icons.Rounded.Print,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer
        )
        AuditEventType.PROFILE_UPDATED -> Triple(
            Icons.Rounded.Storefront,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer
        )
        AuditEventType.SESSION_SYNC -> Triple(
            Icons.Rounded.PhoneAndroid,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.secondaryContainer
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(log.title, style = MaterialTheme.typography.titleSmall)
                if (log.details.isNotBlank()) {
                    Text(
                        text = log.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${event.label} • ${BarcodeAndReceiptUtils.formatDateTime(log.createdAt?.toDate() ?: Date())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }

            if (kotlin.math.abs(log.amount) > 0.01) {
                Text(
                    text = if (log.amount < 0.0) {
                        BarcodeAndReceiptUtils.formatSignedRupees(log.amount)
                    } else {
                        BarcodeAndReceiptUtils.formatRupees(log.amount)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
            }
        }
    }
}
