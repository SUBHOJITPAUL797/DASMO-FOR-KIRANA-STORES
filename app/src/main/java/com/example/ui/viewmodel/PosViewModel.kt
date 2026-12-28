package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AuditLog
import com.example.data.model.Bill
import com.example.data.model.CartItem
import com.example.data.model.CartSummary
import com.example.data.model.CustomerKhataSummary
import com.example.data.model.LooseEntryMode
import com.example.data.model.ParkedCartTicket
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.ShopProfile
import com.example.data.model.StickerPrintSelection
import com.example.data.model.UiState
import com.example.data.repository.HisabRepository
import com.example.data.repository.KiranaRepository
import com.example.util.BarcodeAndReceiptUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface ScanResolution {
    data class AddedPack(val product: Product) : ScanResolution
    data class AddedPrePackedLoose(
        val product: Product,
        val weightKg: Double,
        val weightLabel: String
    ) : ScanResolution
    data class NeedsLooseWeight(val product: Product) : ScanResolution
    data class UnknownBarcode(val barcode: String) : ScanResolution
}

class PosViewModel(
    private val repository: KiranaRepository,
    private val currentUserId: String,
    private val initialDisplayName: String?,
    private val appContext: android.content.Context? = null,
    private val hisabRepository: HisabRepository? = null
) : ViewModel() {

    private val _localProfileOverride = MutableStateFlow<ShopProfile?>(null)

    val profileState: StateFlow<UiState<ShopProfile?>> = combine(
        repository.observeProfile(currentUserId),
        _localProfileOverride
    ) { observed, overrideProfile ->
        UiState.Success(overrideProfile ?: observed) as UiState<ShopProfile?>
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing profile", rootError)
            emit(UiState.Success(_localProfileOverride.value))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val productsState: StateFlow<UiState<List<Product>>> = repository.observeProducts(currentUserId)
        .map<List<Product>, UiState<List<Product>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing local products", error)
            emit(UiState.Error(error.message ?: "Failed to load catalog"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val billsState: StateFlow<UiState<List<Bill>>> = repository.observeBills(currentUserId)
        .map<List<Bill>, UiState<List<Bill>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing local bills", error)
            emit(UiState.Error(error.message ?: "Failed to load bills"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val logsState: StateFlow<UiState<List<AuditLog>>> = repository.observeLogs(currentUserId)
        .map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing local logs", error)
            emit(UiState.Error(error.message ?: "Failed to load audit logs"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _negotiatedTotal = MutableStateFlow<Double?>(null)
    val negotiatedTotal: StateFlow<Double?> = _negotiatedTotal.asStateFlow()

    private val _parkedCarts = MutableStateFlow<List<ParkedCartTicket>>(emptyList())
    val parkedCarts: StateFlow<List<ParkedCartTicket>> = _parkedCarts.asStateFlow()

    val cartSummary: StateFlow<CartSummary> = combine(_cartItems, _negotiatedTotal) { items, negotiated ->
        KiranaRepository.computeCartSummary(items, negotiated)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = KiranaRepository.computeCartSummary(emptyList(), null)
    )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastCompletedBill = MutableStateFlow<Bill?>(null)
    val lastCompletedBill: StateFlow<Bill?> = _lastCompletedBill.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    private val _showOfflineMigrationPrompt = MutableStateFlow(false)
    val showOfflineMigrationPrompt: StateFlow<Boolean> = _showOfflineMigrationPrompt.asStateFlow()

    init {
        _parkedCarts.value = KiranaRepository.loadParkedCartsLocal(appContext, currentUserId)
        viewModelScope.launch {
            repository.ensureProfileInitialized(currentUserId, initialDisplayName)
            if (!KiranaRepository.isOfflineMigrationDismissed(appContext, currentUserId) &&
                repository.hasOfflineDataToMigrate(currentUserId)
            ) {
                _showOfflineMigrationPrompt.value = true
            }
        }
    }

    fun dismissOfflineMigrationPrompt() {
        _showOfflineMigrationPrompt.value = false
        KiranaRepository.setOfflineMigrationDismissed(appContext, currentUserId, true)
    }

    fun migrateOfflineDataToCurrentAccount(onMigrated: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.migrateOfflineDataToUser(currentUserId, appContext)
            _isBusy.value = false
            _showOfflineMigrationPrompt.value = false
            res.onSuccess { msg ->
                hisabRepository?.migrateOfflineToUser(KiranaRepository.OFFLINE_LOCAL_USER_ID, currentUserId)
                _parkedCarts.value = KiranaRepository.loadParkedCartsLocal(appContext, currentUserId)
                _localProfileOverride.value = KiranaRepository.loadLocalProfile(
                    appContext,
                    currentUserId,
                    initialDisplayName
                )
                onMigrated()
                _events.emit(msg)
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not migrate offline data")
            }
        }
    }

    fun resolveBarcode(rawBarcode: String): ScanResolution {
        val parsed = BarcodeAndReceiptUtils.parseEncodedBarcode(rawBarcode)
        val products = (productsState.value as? UiState.Success)?.data.orEmpty()
        val matched = products.firstOrNull { it.barcode.equals(parsed.baseBarcode, ignoreCase = true) }
            ?: products.firstOrNull { it.barcode.equals(rawBarcode.trim(), ignoreCase = true) }

        return when {
            matched == null -> ScanResolution.UnknownBarcode(parsed.baseBarcode)
            matched.parsedUnitType == ProductUnitType.PACK -> {
                incrementPackInCart(matched)
                ScanResolution.AddedPack(matched)
            }
            parsed.encodedWeightKg != null && parsed.encodedWeightKg > 0.0 -> {
                addLooseItemToCart(
                    product = matched,
                    mode = LooseEntryMode.KILOGRAM,
                    rawValue = parsed.encodedWeightKg,
                    replaceExisting = false
                )
                ScanResolution.AddedPrePackedLoose(
                    product = matched,
                    weightKg = parsed.encodedWeightKg,
                    weightLabel = formatWeightLabel(parsed.encodedWeightKg)
                )
            }
            else -> ScanResolution.NeedsLooseWeight(matched)
        }
    }

    fun incrementPackInCart(product: Product) {
        _cartItems.update { current ->
            val existingIdx = current.indexOfFirst {
                it.product.id == product.id && it.product.parsedUnitType == ProductUnitType.PACK
            }
            if (existingIdx >= 0) {
                current.mapIndexed { idx, item ->
                    if (idx == existingIdx) {
                        val nextQty = item.quantityUnits + 1.0
                        val countInt = nextQty.toInt()
                        item.copy(
                            quantityUnits = nextQty,
                            quantityLabel = "$countInt ${if (countInt == 1) "pack" else "packs"}"
                        )
                    } else item
                }
            } else {
                current + CartItem(
                    cartKey = "pack_${product.id}",
                    product = product,
                    quantityUnits = 1.0,
                    quantityLabel = "1 pack"
                )
            }
        }
    }

    fun decrementPackInCart(productId: String) {
        _cartItems.update { current ->
            current.mapNotNull { item ->
                if (item.product.id == productId && item.product.parsedUnitType == ProductUnitType.PACK) {
                    val nextQty = item.quantityUnits - 1.0
                    if (nextQty <= 0.0) null
                    else {
                        val countInt = nextQty.toInt()
                        item.copy(
                            quantityUnits = nextQty,
                            quantityLabel = "$countInt ${if (countInt == 1) "pack" else "packs"}"
                        )
                    }
                } else item
            }
        }
        if (_cartItems.value.isEmpty()) _negotiatedTotal.value = null
    }

    fun addLooseItemToCart(
        product: Product,
        mode: LooseEntryMode,
        rawValue: Double,
        replaceExisting: Boolean = false
    ) {
        if (rawValue <= 0.0 || (product.sellingPrice <= 0.0 && mode == LooseEntryMode.RUPEES)) return

        val weightKg: Double = when (mode) {
            LooseEntryMode.KILOGRAM -> rawValue
            LooseEntryMode.GRAM -> rawValue / 1000.0
            LooseEntryMode.RUPEES -> rawValue / product.sellingPrice
        }
        if (weightKg <= 0.0) return

        _cartItems.update { current ->
            val existingIdx = current.indexOfFirst { it.product.id == product.id }
            if (existingIdx >= 0) {
                current.mapIndexed { idx, item ->
                    if (idx == existingIdx) {
                        val combinedKg = if (replaceExisting) weightKg else item.quantityUnits + weightKg
                        item.copy(
                            quantityUnits = combinedKg,
                            quantityLabel = formatWeightLabel(combinedKg)
                        )
                    } else item
                }
            } else {
                current + CartItem(
                    cartKey = "loose_${product.id}_${System.nanoTime()}",
                    product = product,
                    quantityUnits = weightKg,
                    quantityLabel = formatWeightLabel(weightKg)
                )
            }
        }
    }

    fun addCustomCounterItem(name: String, sellingPrice: Double, costPrice: Double) {
        val cleanName = name.trim().ifBlank { "Custom Counter Item" }.take(80)
        if (sellingPrice <= 0.0) return
        val customId = "custom_${System.nanoTime()}"
        val pseudoProduct = Product(
            id = customId,
            userId = currentUserId,
            name = cleanName,
            category = "Custom",
            barcode = "COUNTER",
            unitType = ProductUnitType.PACK.name,
            sellingPrice = KiranaRepository.roundTwo(sellingPrice),
            costPrice = KiranaRepository.roundTwo(costPrice.coerceAtLeast(0.0)),
            stockQty = 1.0
        )
        _cartItems.update { current ->
            current + CartItem(
                cartKey = customId,
                product = pseudoProduct,
                quantityUnits = 1.0,
                quantityLabel = "1 item"
            )
        }
        viewModelScope.launch {
            _events.emit("Added $cleanName to bill")
        }
    }

    private fun formatWeightLabel(weightKg: Double): String {
        val grams = (weightKg * 1000.0).toInt()
        return if (weightKg >= 1.0) {
            String.format(Locale.US, "%.2f kg (%dg)", weightKg, grams)
        } else {
            "${grams}g"
        }
    }

    fun removeCartLine(cartKey: String) {
        _cartItems.update { list -> list.filterNot { it.cartKey == cartKey } }
        if (_cartItems.value.isEmpty()) _negotiatedTotal.value = null
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _negotiatedTotal.value = null
    }

    fun restoreCart(items: List<CartItem>, negotiatedTotal: Double?) {
        _cartItems.value = items
        _negotiatedTotal.value = negotiatedTotal?.takeIf { it.isFinite() && it >= 0.0 }
    }

    fun applyNegotiatedTotal(finalAmount: Double?) {
        _negotiatedTotal.value = finalAmount?.takeIf { it.isFinite() && it >= 0.0 }
    }

    fun parkCurrentCart(customerLabel: String = "") {
        val currentItems = _cartItems.value
        if (currentItems.isEmpty()) return
        val lastSeq = KiranaRepository.getLastParkedTicketSeqLocal(appContext, currentUserId)
        val ticketNumber = KiranaRepository.computeNextParkedTicketNumber(
            existingLabels = _parkedCarts.value.map { it.customerLabel },
            lastSavedSeq = lastSeq
        )
        KiranaRepository.saveParkedTicketSeqLocal(appContext, currentUserId, ticketNumber)
        val label = customerLabel.trim().ifBlank { "Hold Bill #$ticketNumber" }
        val ticket = ParkedCartTicket(
            id = "park_${System.nanoTime()}",
            customerLabel = label,
            items = currentItems,
            negotiatedTotal = _negotiatedTotal.value,
            parkedAtMillis = System.currentTimeMillis()
        )
        _parkedCarts.update { listOf(ticket) + it }
        KiranaRepository.saveParkedCartsLocal(appContext, currentUserId, _parkedCarts.value)
        clearCart()
        viewModelScope.launch {
            _events.emit("Bill parked under '$label' — counter ready for next customer!")
        }
    }

    fun resumeParkedCart(ticketId: String) {
        val target = _parkedCarts.value.firstOrNull { it.id == ticketId } ?: return
        val activeItems = _cartItems.value
        if (activeItems.isNotEmpty()) {
            val lastSeq = KiranaRepository.getLastParkedTicketSeqLocal(appContext, currentUserId)
            val autoNum = KiranaRepository.computeNextParkedTicketNumber(
                existingLabels = _parkedCarts.value.map { it.customerLabel },
                lastSavedSeq = lastSeq
            )
            KiranaRepository.saveParkedTicketSeqLocal(appContext, currentUserId, autoNum)
            val autoTicket = ParkedCartTicket(
                id = "park_${System.nanoTime()}",
                customerLabel = "Hold Bill #$autoNum",
                items = activeItems,
                negotiatedTotal = _negotiatedTotal.value,
                parkedAtMillis = System.currentTimeMillis()
            )
            _parkedCarts.update { list -> listOf(autoTicket) + list.filterNot { it.id == ticketId } }
        } else {
            _parkedCarts.update { list -> list.filterNot { it.id == ticketId } }
        }
        KiranaRepository.saveParkedCartsLocal(appContext, currentUserId, _parkedCarts.value)

        // Reconcile parked items with latest catalog prices/stock
        val latestProducts = (productsState.value as? UiState.Success)?.data.orEmpty()
        val productsById = latestProducts.associateBy { it.id }
        var repricedCount = 0
        var removedCount = 0
        val reconciledItems = target.items.mapNotNull { item ->
            if (item.product.id.startsWith("custom_")) {
                item
            } else {
                val live = productsById[item.product.id]
                if (live == null) {
                    removedCount++
                    null
                } else {
                    if (kotlin.math.abs(live.sellingPrice - item.product.sellingPrice) > 0.01) {
                        repricedCount++
                    }
                    item.copy(product = live)
                }
            }
        }
        _cartItems.value = reconciledItems
        _negotiatedTotal.value = if (repricedCount == 0 && removedCount == 0) target.negotiatedTotal else null
        viewModelScope.launch {
            if (reconciledItems.isEmpty()) {
                _events.emit("All items in ${target.customerLabel} were removed from catalog")
            } else {
                val notes = buildList {
                    if (repricedCount > 0) add("$repricedCount updated price(s)")
                    if (removedCount > 0) add("$removedCount removed item(s)")
                }
                val noteSuffix = if (notes.isNotEmpty()) " • Refreshed: ${notes.joinToString(", ")}" else ""
                _events.emit("Resumed ${target.customerLabel} (${reconciledItems.size} items)$noteSuffix")
            }
        }
    }

    fun discardParkedCart(ticketId: String) {
        _parkedCarts.update { list -> list.filterNot { it.id == ticketId } }
        KiranaRepository.saveParkedCartsLocal(appContext, currentUserId, _parkedCarts.value)
    }

    fun settleUdhaarBill(bill: Bill, settledVia: PaymentMethod) {
        viewModelScope.launch {
            val result = repository.settleUdhaarBill(currentUserId, bill, settledVia)
            result.onSuccess {
                hisabRepository?.recordUdhaarBillSettledSync(currentUserId, bill, settledVia)
                if (_lastCompletedBill.value?.id == bill.id) {
                    _lastCompletedBill.value = _lastCompletedBill.value?.copy(paymentMethod = settledVia.name)
                }
                _events.emit("Khata #${bill.billNumber} settled via ${settledVia.label}!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Failed to settle Udhaar bill")
            }
        }
    }

    fun settleCustomerUdhaar(customerName: String, bills: List<Bill>, settledVia: PaymentMethod) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.settleCustomerUdhaarBills(currentUserId, customerName, bills, settledVia)
            _isBusy.value = false
            result.onSuccess { count ->
                bills.forEach { bill ->
                    hisabRepository?.recordUdhaarBillSettledSync(currentUserId, bill, settledVia)
                }
                _events.emit("Settled $count due bill${if (count == 1) "" else "s"} for $customerName via ${settledVia.label}!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Failed to settle customer Khata")
            }
        }
    }

    fun refundBill(bill: Bill, onRefunded: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.refundBill(currentUserId, bill)
            _isBusy.value = false
            result.onSuccess {
                hisabRepository?.removeSyncedBillRecords(currentUserId, bill.id)
                if (_lastCompletedBill.value?.id == bill.id) {
                    _lastCompletedBill.value = null
                }
                _events.emit("Bill #${bill.billNumber} refunded & stock restored!")
                onRefunded()
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not refund bill")
            }
        }
    }

    fun completeCheckout(
        customerName: String,
        paymentMethod: PaymentMethod,
        cashReceived: Double = 0.0,
        negotiatedTotalOverride: Double? = null
    ) {
        val currentItems = _cartItems.value
        val effectiveNegotiated = negotiatedTotalOverride?.takeIf { it.isFinite() && it >= 0.0 }
            ?: _negotiatedTotal.value
        val summary = if (currentItems.isNotEmpty()) {
            KiranaRepository.computeCartSummary(currentItems, effectiveNegotiated)
        } else {
            cartSummary.value
        }
        if (_isBusy.value || summary.lines.isEmpty()) return

        viewModelScope.launch {
            if (_isBusy.value) return@launch
            _isBusy.value = true
            val billNumber = repository.getNextBillNumber(currentUserId)
            val result = repository.finalizeBill(
                userId = currentUserId,
                billNumber = billNumber,
                customerName = customerName,
                paymentMethod = paymentMethod,
                summary = summary
            )
            _isBusy.value = false
            result.onSuccess { bill ->
                hisabRepository?.recordPosBillSync(currentUserId, bill, cashReceived)
                clearCart()
                _lastCompletedBill.value = bill
                _events.emit("Bill #${bill.billNumber} saved locally!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Failed to save bill")
            }
        }
    }

    fun dismissCompletedBill() {
        _lastCompletedBill.value = null
    }

    fun saveProduct(
        productId: String?,
        name: String,
        category: String,
        barcode: String,
        unitType: ProductUnitType,
        sellingPrice: Double,
        costPrice: Double,
        stockQty: Double,
        onSaved: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProduct(
                userId = currentUserId,
                productId = productId,
                name = name,
                category = category,
                barcode = barcode,
                unitType = unitType,
                sellingPrice = sellingPrice,
                costPrice = costPrice,
                stockQty = stockQty
            )
            _isBusy.value = false
            result.onSuccess {
                _events.emit(if (productId == null) "Product saved to device" else "Product updated")
                onSaved?.invoke()
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save product")
            }
        }
    }

    /**
     * Saves an unlisted scanned product to the local catalog AND immediately adds it to the active bill
     * in a single seamless step so the shopkeeper never has to hunt for the item in the catalog grid.
     */
    fun saveProductAndAddToBill(
        name: String,
        category: String,
        barcode: String,
        unitType: ProductUnitType,
        sellingPrice: Double,
        costPrice: Double?,
        stockQty: Double,
        initialSellQuantity: Double,
        onSavedAndBilled: ((Product) -> Unit)? = null
    ) {
        val resolvedCost = resolveQuickAddCostPrice(sellingPrice, costPrice)
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProduct(
                userId = currentUserId,
                productId = null,
                name = name,
                category = category,
                barcode = barcode,
                unitType = unitType,
                sellingPrice = sellingPrice,
                costPrice = resolvedCost,
                stockQty = stockQty
            )
            _isBusy.value = false
            result.onSuccess { savedProduct ->
                if (savedProduct.parsedUnitType == ProductUnitType.PACK) {
                    val count = initialSellQuantity.toInt().coerceAtLeast(1)
                    addPackQuantityToCart(savedProduct, count)
                } else {
                    val weightKg = initialSellQuantity.coerceAtLeast(0.05)
                    addLooseItemToCart(
                        product = savedProduct,
                        mode = LooseEntryMode.KILOGRAM,
                        rawValue = weightKg,
                        replaceExisting = false
                    )
                }
                _events.emit("Saved & added ${savedProduct.name} to bill!")
                onSavedAndBilled?.invoke(savedProduct)
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not save & bill product")
            }
        }
    }

    private fun addPackQuantityToCart(product: Product, countToAdd: Int) {
        val safeCount = countToAdd.coerceAtLeast(1)
        _cartItems.update { current ->
            val existing = current.firstOrNull { it.cartKey == "pack_${product.id}" }
            if (existing != null) {
                current.map { item ->
                    if (item.cartKey == existing.cartKey) {
                        val nextQty = item.quantityUnits + safeCount
                        item.copy(
                            product = product,
                            quantityUnits = nextQty,
                            quantityLabel = "${nextQty.toInt()} pack${if (nextQty.toInt() > 1) "s" else ""}"
                        )
                    } else item
                }
            } else {
                current + CartItem(
                    cartKey = "pack_${product.id}",
                    product = product,
                    quantityUnits = safeCount.toDouble(),
                    quantityLabel = "$safeCount pack${if (safeCount > 1) "s" else ""}"
                )
            }
        }
    }

    fun deleteProduct(product: Product, onDeleted: ((Product) -> Unit)? = null) {
        viewModelScope.launch {
            val result = repository.deleteProduct(currentUserId, product)
            result.onSuccess {
                if (onDeleted != null) {
                    onDeleted(product)
                } else {
                    _events.emit("Deleted ${product.name}")
                }
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Delete failed")
            }
        }
    }

    fun restoreDeletedProduct(product: Product) {
        viewModelScope.launch {
            val result = repository.restoreDeletedProduct(currentUserId, product)
            result.onSuccess {
                _events.emit("Restored ${product.name}")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not restore ${product.name}")
            }
        }
    }

    fun seedStarterCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedStarterCatalog(currentUserId)
            _isBusy.value = false
            result.onSuccess {
                _events.emit("8 Kirana items (incl. Potatoes & Onions) added!")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Failed to load starter catalog")
            }
        }
    }

    fun recordStickerPrintLog(selections: List<StickerPrintSelection>) {
        viewModelScope.launch {
            repository.recordStickerPrintEvent(currentUserId, selections)
        }
    }

    fun updateShopProfile(shopName: String, ownerName: String, upiId: String, phone: String) {
        val cleanShop = shopName.trim().take(60)
        val cleanOwner = ownerName.trim().take(60)
        val cleanUpi = upiId.trim().take(80)
        val cleanPhone = phone.trim().take(20)
        if (cleanShop.isNotBlank() && cleanOwner.isNotBlank()) {
            _localProfileOverride.value = ShopProfile(
                userId = currentUserId,
                shopName = cleanShop,
                ownerName = cleanOwner,
                upiId = cleanUpi,
                phone = cleanPhone
            )
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateProfile(currentUserId, cleanShop, cleanOwner, cleanUpi, cleanPhone)
            _isBusy.value = false
            result.onSuccess {
                _events.emit("Shop & UPI settings saved")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Failed to save settings")
            }
        }
    }

    fun quickRestockProduct(product: Product, deltaQty: Double) {
        viewModelScope.launch {
            val result = repository.quickStockReplenish(currentUserId, product, deltaQty)
            result.onSuccess { nextStock ->
                val unit = if (product.parsedUnitType == ProductUnitType.LOOSE) "kg" else "packs"
                _events.emit("${product.name} restocked to $nextStock $unit")
            }.onFailure { err ->
                _events.emit(err.localizedMessage ?: "Could not update stock")
            }
        }
    }

    fun exportBackupToUri(context: android.content.Context, targetUri: android.net.Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val exported = repository.exportLocalBackupJson(currentUserId, context)
            exported.onSuccess { jsonStr ->
                val writeResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(targetUri)?.bufferedWriter()?.use {
                            it.write(jsonStr)
                        } ?: error("Could not open backup destination")
                    }
                }
                _isBusy.value = false
                writeResult.onSuccess {
                    _events.emit("Full shop backup (items, bills, profile & logo) exported!")
                }.onFailure { err ->
                    _events.emit("Backup write failed: ${err.localizedMessage}")
                }
            }.onFailure { err ->
                _isBusy.value = false
                _events.emit("Backup failed: ${err.localizedMessage}")
            }
        }
    }

    fun importBackupFromUri(
        context: android.content.Context,
        sourceUri: android.net.Uri,
        onBackupRestored: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val readResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val maxBytes = 5 * 1024 * 1024
                    context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = stream.read(chunk)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                error("Backup file is too large (max 5 MB).")
                            }
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toString(Charsets.UTF_8.name())
                    } ?: error("Could not read selected backup file")
                }
            }
            readResult.onSuccess { rawJson ->
                val importRes = repository.importLocalBackupJson(currentUserId, rawJson, context)
                _isBusy.value = false
                importRes.onSuccess { summary ->
                    summary.restoredProfile?.let { restored ->
                        _localProfileOverride.value = restored
                    }
                    summary.parkedCartsRestored?.let { restoredCarts ->
                        _parkedCarts.value = restoredCarts
                    }
                    if (summary.logoRestored || summary.restoredProfile != null) {
                        onBackupRestored()
                    }
                    _events.emit(summary.message)
                }.onFailure { err ->
                    _events.emit("Invalid backup file: ${err.localizedMessage}")
                }
            }.onFailure { err ->
                _isBusy.value = false
                _events.emit("Restore failed: ${err.localizedMessage}")
            }
        }
    }

    companion object {
        private const val TAG = "PosViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun resolveQuickAddCostPrice(sellingPrice: Double, optionalCostPrice: Double?): Double {
            if (optionalCostPrice != null && optionalCostPrice >= 0.0) {
                return KiranaRepository.roundTwo(optionalCostPrice)
            }
            return KiranaRepository.roundTwo((sellingPrice * 0.85).coerceAtLeast(0.0))
        }

        fun groupPendingUdhaarByCustomer(bills: List<Bill>): List<CustomerKhataSummary> {
            return bills
                .filter { it.parsedPaymentMethod == PaymentMethod.UDHAAR }
                .groupBy { it.customerName.trim().ifBlank { "Walk-in Customer" }.lowercase(Locale.ROOT) }
                .values
                .map { customerBills ->
                    val displayName = customerBills.first().customerName.trim().ifBlank { "Walk-in Customer" }
                    CustomerKhataSummary(
                        customerName = displayName,
                        totalDue = KiranaRepository.roundTwo(customerBills.sumOf { it.finalTotal }),
                        pendingBills = customerBills.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .sortedByDescending { it.totalDue }
        }
    }
}
