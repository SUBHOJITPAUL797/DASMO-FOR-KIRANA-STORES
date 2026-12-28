package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CartItem
import com.example.data.model.CartSummary
import com.example.data.model.LooseEntryMode
import com.example.data.model.ParkedCartTicket
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.ShopProfile
import com.example.data.model.UiState
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronOrange
import com.example.ui.theme.SaffronOrangeDeep
import com.example.ui.theme.ZomatoCrimson
import com.example.util.AppUpdateCheckState
import com.example.util.BarcodeAndReceiptUtils

data class ProductVisualAccent(
    val icon: ImageVector,
    val badgeBg: Color,
    val badgeTint: Color
)

fun resolveProductVisualAccent(product: Product): ProductVisualAccent {
    val cat = product.category.lowercase()
    val name = product.name.lowercase()
    return when {
        cat.contains("veg") || name.contains("potato") || name.contains("onion") ->
            ProductVisualAccent(Icons.Rounded.Grass, Color(0xFFE7F6EA), Color(0xFF0C831F))
        cat.contains("dairy") || name.contains("butter") || name.contains("milk") ->
            ProductVisualAccent(Icons.Rounded.LocalDrink, Color(0xFFE0F2FE), Color(0xFF0284C7))
        cat.contains("snack") || cat.contains("instant") || name.contains("maggi") || name.contains("biscuit") ->
            ProductVisualAccent(Icons.Rounded.Restaurant, Color(0xFFFFF1E6), Color(0xFFE46300))
        product.parsedUnitType == ProductUnitType.LOOSE ->
            ProductVisualAccent(Icons.Rounded.Scale, Color(0xFFFEF3C7), Color(0xFFB45309))
        else ->
            ProductVisualAccent(Icons.Rounded.ShoppingBag, Color(0xFFF3E8FF), Color(0xFF7E22CE))
    }
}

@Composable
fun PosBillingScreen(
    profileState: UiState<ShopProfile?>,
    productsState: UiState<List<Product>>,
    cartItems: List<CartItem>,
    cartSummary: CartSummary,
    parkedCarts: List<ParkedCartTicket>,
    isExpandedWidth: Boolean,
    updateState: AppUpdateCheckState,
    customLogoBitmap: android.graphics.Bitmap? = null,
    onOpenLogoStudio: () -> Unit = {},
    onOpenScanner: () -> Unit,
    onIncrementPack: (Product) -> Unit,
    onDecrementPack: (String) -> Unit,
    onQuickAddLooseWeight: (Product, Double) -> Unit,
    onOpenLooseSheet: (Product) -> Unit,
    onOpenCustomItem: () -> Unit,
    onOpenMultiStickerPrinter: () -> Unit,
    onOpenUpdateCenter: () -> Unit,
    onOpenAuditLogs: () -> Unit,
    onOpenCheckout: () -> Unit,
    onParkCurrentCart: () -> Unit,
    onResumeParkedCart: (String) -> Unit,
    onDiscardParkedCart: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAddProduct: () -> Unit,
    onSeedStarterCatalog: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var unitFilter by remember { mutableStateOf<ProductUnitType?>(null) }

    val profileData = (profileState as? UiState.Success)?.data
    val effectiveShop = remember(profileData) {
        BarcodeAndReceiptUtils.resolveEffectiveShopProfile(context, profileData)
    }
    val shopName = effectiveShop.shopName.ifBlank { "My Kirana Store" }
    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val looseCount = remember(products) { products.count { it.parsedUnitType == ProductUnitType.LOOSE } }
    val packCount = remember(products) { products.count { it.parsedUnitType == ProductUnitType.PACK } }

    val filteredProducts = remember(products, searchQuery, unitFilter) {
        products.filter { prod ->
            val matchesQuery = searchQuery.isBlank() ||
                prod.name.contains(searchQuery, ignoreCase = true) ||
                prod.barcode.contains(searchQuery, ignoreCase = true) ||
                prod.category.contains(searchQuery, ignoreCase = true)
            val matchesUnit = unitFilter == null || prod.parsedUnitType == unitFilter
            matchesQuery && matchesUnit
        }
    }

    val cartQtyByProduct = remember(cartItems) {
        cartItems.associate { it.product.id to it }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Crisp Swiggy / Instamart Top Header Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Row 1: Clean Store Title + Custom Shop Logo Badge + Compact Action Icons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = if (customLogoBitmap != null) Color.White else SaffronOrange,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable(onClick = onOpenLogoStudio)
                                    .testTag("header_shop_logo_badge")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (customLogoBitmap != null) {
                                        androidx.compose.foundation.Image(
                                            bitmap = customLogoBitmap.asImageBitmap(),
                                            contentDescription = "Shop Logo — Tap to customize",
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(13.dp))
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Storefront,
                                            contentDescription = "Shop Logo — Tap to customize",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = shopName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = onOpenSettings)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeaderActionIcon(
                                icon = Icons.Rounded.Print,
                                contentDescription = "Sticker Size & Barcode Studio",
                                testTag = "header_sticker_studio_button",
                                tint = SaffronOrangeDeep,
                                bgColor = SaffronContainer,
                                onClick = onOpenMultiStickerPrinter
                            )

                            HeaderActionIcon(
                                icon = Icons.Rounded.History,
                                contentDescription = "Local Ledger & Activity Logs",
                                testTag = "open_audit_logs_button",
                                onClick = onOpenAuditLogs
                            )

                            HeaderActionIcon(
                                icon = Icons.Rounded.Settings,
                                contentDescription = "Shop & UPI Settings",
                                testTag = "open_settings_button",
                                onClick = onOpenSettings
                            )
                        }
                    }

                    // Row 2: Unified Swiggy Search Bar + Solid Vibrant Scan Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    "Search Potatoes, Onions, Dal...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = SaffronOrange
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = SaffronOrange
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pos_search_input")
                        )

                        // Solid Crisp Swiggy Orange Scan Pill (Zero transparent-surface artifact)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SaffronOrange,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .height(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenScanner)
                                .testTag("open_scanner_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Scan Barcode",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Scan & Sell",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Row 3: Clean Swiggy Category & Quick Tool Pills
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickCategoryPill(
                            selected = unitFilter == null,
                            label = "All (${products.size})",
                            icon = null,
                            onClick = { unitFilter = null }
                        )
                        QuickCategoryPill(
                            selected = unitFilter == ProductUnitType.LOOSE,
                            label = "Loose kg/g ($looseCount)",
                            icon = Icons.Rounded.Scale,
                            onClick = {
                                unitFilter = if (unitFilter == ProductUnitType.LOOSE) null else ProductUnitType.LOOSE
                            }
                        )
                        QuickCategoryPill(
                            selected = unitFilter == ProductUnitType.PACK,
                            label = "Packaged ($packCount)",
                            icon = Icons.Rounded.ShoppingBag,
                            onClick = {
                                unitFilter = if (unitFilter == ProductUnitType.PACK) null else ProductUnitType.PACK
                            }
                        )

                        QuickToolActionPill(
                            label = "+ Custom ₹",
                            icon = Icons.Rounded.AddCircleOutline,
                            accentColor = SaffronOrangeDeep,
                            bgColor = SaffronContainer,
                            testTag = "open_custom_item_chip",
                            onClick = onOpenCustomItem
                        )

                        QuickToolActionPill(
                            label = "Sticker Studio",
                            icon = Icons.Rounded.AspectRatio,
                            accentColor = EmeraldGreenDeep,
                            bgColor = EmeraldContainer,
                            testTag = "pos_print_stickers_chip",
                            onClick = onOpenMultiStickerPrinter
                        )

                        val availableUpdate = updateState as? AppUpdateCheckState.UpdateAvailable
                        val hasUpdate = availableUpdate != null
                        QuickToolActionPill(
                            label = if (availableUpdate != null) {
                                "Update ${availableUpdate.latestRelease.tagName}"
                            } else {
                                "Updates"
                            },
                            icon = Icons.Rounded.SystemUpdate,
                            accentColor = if (hasUpdate) Color.White else MaterialTheme.colorScheme.onSurface,
                            bgColor = if (hasUpdate) SaffronOrange else MaterialTheme.colorScheme.surfaceVariant,
                            testTag = "pos_update_center_chip",
                            onClick = onOpenUpdateCenter
                        )
                    }

                    // Animated In-App Update Available Banner
                    AnimatedVisibility(
                        visible = updateState is AppUpdateCheckState.UpdateAvailable,
                        enter = fadeIn(tween(240)) + slideInVertically { -it / 2 },
                        exit = fadeOut(tween(180))
                    ) {
                        val available = updateState as? AppUpdateCheckState.UpdateAvailable
                        if (available != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SaffronContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        SaffronOrange.copy(alpha = 0.45f),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable(onClick = onOpenUpdateCenter)
                                    .testTag("new_update_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.NewReleases,
                                            contentDescription = null,
                                            tint = SaffronOrangeDeep,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Update ${available.latestRelease.tagName} Ready • ${available.latestRelease.releaseTitle}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SaffronOrangeDeep,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SaffronOrange
                                    ) {
                                        Text(
                                            text = "Install →",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active Parked / Hold Bills Strip
                    AnimatedVisibility(visible = parkedCarts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "PARKED / ON-HOLD COUNTER BILLS (${parkedCarts.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SaffronOrangeDeep,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                parkedCarts.forEach { ticket ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SaffronContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, SaffronOrange.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                            .clickable { onResumeParkedCart(ticket.id) }
                                            .testTag("resume_parked_cart_${ticket.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = SaffronOrangeDeep,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = ticket.customerLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = SaffronOrangeDeep,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = "${ticket.items.size} items • ${BarcodeAndReceiptUtils.formatRupees(ticket.totalAmount)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDiscardParkedCart(ticket.id) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Discard hold bill",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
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

            when (productsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = productsState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                is UiState.Success -> {
                    if (products.isEmpty()) {
                        EmptyPosCatalogState(
                            onAddProduct = onOpenAddProduct,
                            onLoadStarter = onSeedStarterCatalog
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(if (isExpandedWidth) 4 else 2),
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 12.dp,
                                bottom = if (cartSummary.lines.isNotEmpty()) 112.dp else 24.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // Fast Scan & Sell Counter Hero Card + Starter Items helper
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                QuickActionBanner(
                                    totalProductsCount = products.size,
                                    activeCartCount = cartSummary.lines.size,
                                    onOpenScanner = onOpenScanner,
                                    onOpenMultiStickerPrinter = onOpenMultiStickerPrinter,
                                    onOpenAddProduct = onOpenAddProduct,
                                    onSeedStarterCatalog = onSeedStarterCatalog
                                )
                            }

                            items(filteredProducts, key = { it.id }) { product ->
                                QuickCommerceProductCard(
                                    product = product,
                                    inCart = cartQtyByProduct[product.id],
                                    onAddPack = { onIncrementPack(product) },
                                    onDecrementPack = { onDecrementPack(product.id) },
                                    onQuickAddLooseKg = { weightKg -> onQuickAddLooseWeight(product, weightKg) },
                                    onOpenLooseWeight = { onOpenLooseSheet(product) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Swiggy / Instamart Solid Green Floating Sticky Cart Bar (Zero double-rectangle artifact)
        AnimatedVisibility(
            visible = cartSummary.lines.isNotEmpty(),
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = EmeraldGreenDeep,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenCheckout)
                    .testTag("sticky_cart_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.ShoppingBag,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AnimatedContent(
                                    targetState = cartSummary.lines.size,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f))
                                            .togetherWith(fadeOut(tween(120)))
                                    },
                                    label = "cart_count_anim"
                                ) { itemCount ->
                                    Text(
                                        text = "$itemCount ${if (itemCount == 1) "ITEM" else "ITEMS"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = "• ${BarcodeAndReceiptUtils.formatSignedRupees(cartSummary.netProfit)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cartSummary.netProfit >= 0) Color(0xFFBBF7D0) else Color(0xFFFECACA),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AnimatedContent(
                                    targetState = cartSummary.finalTotal,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f))
                                            .togetherWith(fadeOut(tween(120)))
                                    },
                                    label = "cart_total_anim"
                                ) { totalAmt ->
                                    Text(
                                        text = BarcodeAndReceiptUtils.formatRupees(totalAmt),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                if (cartSummary.discountAmount > 0.01) {
                                    Text(
                                        text = BarcodeAndReceiptUtils.formatRupees(cartSummary.subtotal),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        textDecoration = TextDecoration.LineThrough,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onParkCurrentCart)
                                .testTag("hold_cart_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.PauseCircleOutline,
                                    contentDescription = "Hold bill",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Hold",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Checkout",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldGreenDeep,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open bill checkout",
                                    tint = EmeraldGreenDeep,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderActionIcon(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    bgColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = bgColor,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun QuickCategoryPill(
    selected: Boolean,
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) SaffronOrange else MaterialTheme.colorScheme.background,
        animationSpec = tween(180),
        label = "pill_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(180),
        label = "pill_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) SaffronOrange else MaterialTheme.colorScheme.outline,
        animationSpec = tween(180),
        label = "pill_border"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Color.White else SaffronOrangeDeep,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun QuickToolActionPill(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    bgColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun QuickActionBanner(
    totalProductsCount: Int,
    activeCartCount: Int,
    onOpenScanner: () -> Unit,
    onOpenMultiStickerPrinter: () -> Unit,
    onOpenAddProduct: () -> Unit,
    onSeedStarterCatalog: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF101828),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenScanner)
            .testTag("fast_scan_sell_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SaffronOrange,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeCartCount > 0) {
                            "Continue Scanning ($activeCartCount in bill)"
                        } else {
                            "Fast Scan & Sell Counter"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Scan barcodes continuously to sell • New items save & bill in 1 step",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldGreen,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenScanner)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Start",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open fast scan register",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (totalProductsCount <= 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = EmeraldContainer,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .border(1.dp, EmeraldGreen.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                            .clickable(onClick = onSeedStarterCatalog)
                            .testTag("banner_seed_starter_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                tint = EmeraldGreenDeep,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Load 8 Starter Items (Potatoes, Onions, Dal)",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreenDeep,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClick = onOpenAddProduct)
                    ) {
                        Text(
                            text = "+ Item",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCommerceProductCard(
    product: Product,
    inCart: CartItem?,
    onAddPack: () -> Unit,
    onDecrementPack: () -> Unit,
    onQuickAddLooseKg: (Double) -> Unit,
    onOpenLooseWeight: () -> Unit
) {
    val isLoose = product.parsedUnitType == ProductUnitType.LOOSE
    val isInCart = inCart != null
    val visualAccent = remember(product.category, product.name, product.unitType) {
        resolveProductVisualAccent(product)
    }

    val cardScale by animateFloatAsState(
        targetValue = if (isInCart) 1.01f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "product_card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isInCart) EmeraldGreen else MaterialTheme.colorScheme.outline,
        animationSpec = tween(200),
        label = "product_border_color"
    )

    val isPositiveMargin = product.marginPerUnit >= 0.0

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isInCart) 4.dp else 1.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .scale(cardScale)
            .border(
                width = if (isInCart) 1.8.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable {
                if (isLoose) onOpenLooseWeight() else onAddPack()
            }
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Icon Avatar + Unit & Stock Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(visualAccent.badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = visualAccent.icon,
                            contentDescription = null,
                            tint = visualAccent.badgeTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (isLoose) SaffronContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (isLoose) "LOOSE KG" else "PACK",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLoose) SaffronOrangeDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                val stockNumber = if (product.stockQty == product.stockQty.toLong().toDouble()) {
                    product.stockQty.toLong().toString()
                } else {
                    product.stockQty.toString()
                }
                Text(
                    text = if (product.isLowStock) "Low: $stockNumber" else "$stockNumber left",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (product.isLowStock) ZomatoCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (product.isLowStock) FontWeight.ExtraBold else FontWeight.SemiBold
                )
            }

            // Product Title, Category & Properly Formatted Signed Margin Pill
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${product.category} • ${product.barcode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isPositiveMargin) EmeraldContainer else CrimsonContainer
                ) {
                    Text(
                        text = if (isPositiveMargin) {
                            "Margin ${BarcodeAndReceiptUtils.formatSignedRupees(product.marginPerUnit)}"
                        } else {
                            "Loss ${BarcodeAndReceiptUtils.formatSignedRupees(product.marginPerUnit)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPositiveMargin) EmeraldGreenDeep else ZomatoCrimson,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                // 1-Tap Instant Weight Chips for Loose Items (+500g / +1kg) right on card
                if (isLoose) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .clickable { onQuickAddLooseKg(0.5) }
                                .testTag("quick_loose_500g_${product.id}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+500g",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaffronOrangeDeep,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .clickable { onQuickAddLooseKg(1.0) }
                                .testTag("quick_loose_1kg_${product.id}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+1 kg",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreenDeep,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Price & ADD / Stepper Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = BarcodeAndReceiptUtils.formatRupees(product.sellingPrice),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isLoose) "per kg" else "per pack",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (isLoose) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isInCart) EmeraldGreenDeep else Color.White,
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = 1.2.dp,
                                color = if (isInCart) EmeraldGreenDeep else SaffronOrange,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable(onClick = onOpenLooseWeight)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Scale,
                                contentDescription = null,
                                tint = if (isInCart) Color.White else SaffronOrangeDeep,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (inCart != null) inCart.quantityLabel.substringBefore(" ") else "WEIGH",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isInCart) Color.White else SaffronOrangeDeep,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    if (inCart == null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.2.dp,
                                    EmeraldGreen,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(onClick = onAddPack)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "ADD",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldGreenDeep,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = EmeraldGreenDeep,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldGreenDeep,
                            shadowElevation = 2.dp,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onDecrementPack,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Remove,
                                        contentDescription = "Remove one",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "${inCart.quantityUnits.toInt()}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                                IconButton(
                                    onClick = onAddPack,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Add one",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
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
private fun EmptyPosCatalogState(
    onAddProduct: () -> Unit,
    onLoadStarter: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text("Your shop shelf is empty", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Load starter items (Potatoes, Onions, Dal, Rice & packaged goods) or add your own items with printable shop barcodes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onLoadStarter,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("load_starter_catalog_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Load 8 Starter Items (Incl. Potatoes & Onions)")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAddProduct,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Custom Item Manually")
        }
    }
}
