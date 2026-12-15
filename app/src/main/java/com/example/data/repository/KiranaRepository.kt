package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.KiranaDao
import com.example.data.local.LocalAuditLogEntity
import com.example.data.local.LocalBillEntity
import com.example.data.local.LocalProductEntity
import com.example.data.model.AdjustedCartLine
import com.example.data.model.AuditEventType
import com.example.data.model.AuditLog
import com.example.data.model.Bill
import com.example.data.model.BillLineItem
import com.example.data.model.CartItem
import com.example.data.model.CartSummary
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.ShopProfile
import com.example.data.model.StickerPrintSelection
import com.example.util.BarcodeAndReceiptUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

class KiranaRepository(
    private val db: FirebaseFirestore?,
    private val localDao: KiranaDao,
    private val context: Context? = null,
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()
) {
    private fun requireUserId(fallbackUserId: String? = null): String =
        auth?.currentUser?.uid
            ?: fallbackUserId?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in first.")

    private fun newLocalLog(
        uid: String,
        eventType: AuditEventType,
        title: String,
        details: String,
        amount: Double,
        refId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): LocalAuditLogEntity = LocalAuditLogEntity(
        id = "log_${UUID.randomUUID()}",
        userId = uid,
        eventType = eventType.name,
        title = title.trim().take(100),
        details = details.trim().take(300),
        amount = roundTwo(amount),
        refId = refId.take(128),
        createdAtMillis = nowMillis
    )

    // Minimal necessary cloud + local profile (Account identity, Shop name, UPI ID, Phone)
    fun observeProfile(userId: String): Flow<ShopProfile?> = flow {
        val localInitial = loadLocalProfile(context, userId, auth?.currentUser?.displayName)
        emit(localInitial)

        val uid = auth?.currentUser?.uid ?: userId
        val firestore = db
        if (firestore == null || auth?.currentUser == null) {
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            firestore.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    val remote = snapshot.toObject(
                        ShopProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val latestLocal = loadLocalProfile(context, uid, auth?.currentUser?.displayName)
                    if (remote != null && remote.shopName.isNotBlank()) {
                        saveLocalProfile(
                            context = context,
                            userId = uid,
                            shopName = remote.shopName,
                            ownerName = remote.ownerName.ifBlank { latestLocal.ownerName },
                            upiId = remote.upiId.ifBlank { latestLocal.upiId },
                            phone = remote.phone.ifBlank { latestLocal.phone }
                        )
                        remote.copy(
                            ownerName = remote.ownerName.ifBlank { latestLocal.ownerName },
                            upiId = remote.upiId.ifBlank { latestLocal.upiId },
                            phone = remote.phone.ifBlank { latestLocal.phone }
                        )
                    } else {
                        latestLocal
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    emit(loadLocalProfile(context, uid, auth?.currentUser?.displayName))
                }
        )
    }

    suspend fun ensureProfileInitialized(userId: String, displayName: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = auth?.currentUser?.uid ?: userId
            val localProfile = loadLocalProfile(context, uid, displayName)
            saveLocalProfile(
                context = context,
                userId = uid,
                shopName = localProfile.shopName,
                ownerName = localProfile.ownerName,
                upiId = localProfile.upiId,
                phone = localProfile.phone
            )

            val firestore = db
            if (firestore != null && auth?.currentUser != null) {
                val docRef = firestore.collection("users").document(uid)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "shopName" to localProfile.shopName,
                            "ownerName" to localProfile.ownerName,
                            "upiId" to localProfile.upiId,
                            "phone" to localProfile.phone,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    localDao.insertLog(
                        newLocalLog(
                            uid = uid,
                            eventType = AuditEventType.SESSION_SYNC,
                            title = "Shop account initialized",
                            details = "Profile synced; inventory, bills & profits stored locally on device",
                            amount = 0.0,
                            refId = uid
                        )
                    )
                } else {
                    val remote = existing.toObject(
                        ShopProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (remote != null && remote.shopName.isNotBlank()) {
                        saveLocalProfile(
                            context = context,
                            userId = uid,
                            shopName = remote.shopName,
                            ownerName = remote.ownerName.ifBlank { localProfile.ownerName },
                            upiId = remote.upiId.ifBlank { localProfile.upiId },
                            phone = remote.phone.ifBlank { localProfile.phone }
                        )
                    }
                    localDao.insertLog(
                        newLocalLog(
                            uid = uid,
                            eventType = AuditEventType.SESSION_SYNC,
                            title = "Account verified • Local POS active",
                            details = "Shop profile synced; POS catalog & bills running from device storage",
                            amount = 0.0,
                            refId = uid
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.success(Unit)
        }
    }

    suspend fun updateProfile(
        userId: String,
        shopName: String,
        ownerName: String,
        upiId: String,
        phone: String
    ): Result<Unit> {
        val path = "users/$userId"
        val cleanShop = shopName.trim().take(60)
        val cleanOwner = ownerName.trim().take(60)
        val cleanUpi = upiId.trim().take(80)
        val cleanPhone = phone.trim().take(20)
        if (cleanShop.isBlank()) return Result.failure(IllegalArgumentException("Shop name cannot be empty."))
        if (cleanOwner.isBlank()) return Result.failure(IllegalArgumentException("Owner name cannot be empty."))

        val uid = auth?.currentUser?.uid ?: userId
        // Always persist locally immediately so bills, WhatsApp receipts & top header update right away
        saveLocalProfile(
            context = context,
            userId = uid,
            shopName = cleanShop,
            ownerName = cleanOwner,
            upiId = cleanUpi,
            phone = cleanPhone
        )
        runCatching {
            localDao.insertLog(
                newLocalLog(
                    uid = uid,
                    eventType = AuditEventType.PROFILE_UPDATED,
                    title = "Shop & UPI settings updated",
                    details = "Shop: $cleanShop • UPI: ${cleanUpi.ifBlank { "Not set" }}",
                    amount = 0.0,
                    refId = uid
                )
            )
        }

        return try {
            val firestore = db
            if (firestore != null && auth?.currentUser != null) {
                val docRef = firestore.collection("users").document(uid)
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "shopName" to cleanShop,
                            "ownerName" to cleanOwner,
                            "upiId" to cleanUpi,
                            "phone" to cleanPhone,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.update(
                        mapOf(
                            "shopName" to cleanShop,
                            "ownerName" to cleanOwner,
                            "upiId" to cleanUpi,
                            "phone" to cleanPhone,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            // Return success since local device storage was already updated
            Result.success(Unit)
        }
    }

    // Local Room SQLite Storage for Catalog, Bills, Profit & Audit Logs
    fun observeProducts(userId: String): Flow<List<Product>> =
        localDao.observeProducts(userId).map { rows -> rows.map { it.toDomain() } }

    suspend fun saveProduct(
        userId: String,
        productId: String?,
        name: String,
        category: String,
        barcode: String,
        unitType: ProductUnitType,
        sellingPrice: Double,
        costPrice: Double,
        stockQty: Double
    ): Result<Product> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }

            val cleanName = name.trim().take(80)
            val cleanCategory = category.trim().ifBlank { "General" }.take(40)
            val cleanBarcode = barcode.trim().take(64)
            require(cleanName.isNotBlank()) { "Product name is required." }
            require(cleanBarcode.isNotBlank()) { "Barcode is required." }
            require(sellingPrice >= 0.0) { "Selling price must be 0 or higher." }
            require(costPrice >= 0.0) { "Cost price must be 0 or higher." }
            require(stockQty >= 0.0) { "Stock quantity must be 0 or higher." }

            val now = System.currentTimeMillis()
            val isNew = productId.isNullOrBlank()
            val savedId = if (isNew) "prod_${UUID.randomUUID()}" else productId!!
            val existing = if (!isNew) localDao.getProductById(uid, savedId) else null

            val entity = LocalProductEntity(
                id = savedId,
                userId = uid,
                name = cleanName,
                category = cleanCategory,
                barcode = cleanBarcode,
                unitType = unitType.name,
                sellingPrice = roundTwo(sellingPrice),
                costPrice = roundTwo(costPrice),
                stockQty = roundTwo(stockQty),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )

            val log = newLocalLog(
                uid = uid,
                eventType = if (isNew) AuditEventType.PRODUCT_CREATED else AuditEventType.PRODUCT_UPDATED,
                title = if (isNew) "Added $cleanName" else "Updated $cleanName",
                details = "Barcode $cleanBarcode • ${unitType.label} • Sell ${BarcodeAndReceiptUtils.formatRupees(sellingPrice)}",
                amount = sellingPrice,
                refId = savedId,
                nowMillis = now
            )

            localDao.saveProductWithAudit(entity, log)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(userId: String, product: Product): Result<Unit> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            require(product.id.isNotBlank()) { "Product ID required." }
            val log = newLocalLog(
                uid = uid,
                eventType = AuditEventType.PRODUCT_DELETED,
                title = "Deleted ${product.name}",
                details = "Removed barcode ${product.barcode}",
                amount = 0.0,
                refId = product.id
            )
            localDao.deleteProductWithAudit(uid, product.id, log)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun seedStarterCatalog(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val now = System.currentTimeMillis()
            val starterItems = listOf(
                LocalProductEntity(
                    id = "starter_potatoes_$uid",
                    userId = uid,
                    name = "Potatoes (Aloo)",
                    category = "Vegetables & Loose",
                    barcode = "KF-POTA-104",
                    unitType = ProductUnitType.LOOSE.name,
                    sellingPrice = 35.0,
                    costPrice = 26.0,
                    stockQty = 55.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_onions_$uid",
                    userId = uid,
                    name = "Onions (Pyaz)",
                    category = "Vegetables & Loose",
                    barcode = "KF-ONIO-105",
                    unitType = ProductUnitType.LOOSE.name,
                    sellingPrice = 42.0,
                    costPrice = 32.0,
                    stockQty = 48.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_dal_$uid",
                    userId = uid,
                    name = "Toor Dal (Arhar)",
                    category = "Pulses & Dal",
                    barcode = "KF-DAL-101",
                    unitType = ProductUnitType.LOOSE.name,
                    sellingPrice = 150.0,
                    costPrice = 122.0,
                    stockQty = 45.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_rice_$uid",
                    userId = uid,
                    name = "Basmati Rice Premium",
                    category = "Rice & Grains",
                    barcode = "KF-RICE-102",
                    unitType = ProductUnitType.LOOSE.name,
                    sellingPrice = 110.0,
                    costPrice = 88.0,
                    stockQty = 60.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_sugar_$uid",
                    userId = uid,
                    name = "Refined Sugar",
                    category = "Essentials",
                    barcode = "KF-SUGAR-103",
                    unitType = ProductUnitType.LOOSE.name,
                    sellingPrice = 48.0,
                    costPrice = 41.0,
                    stockQty = 50.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_butter_$uid",
                    userId = uid,
                    name = "Amul Butter 100g",
                    category = "Dairy",
                    barcode = "8901262010016",
                    unitType = ProductUnitType.PACK.name,
                    sellingPrice = 58.0,
                    costPrice = 51.0,
                    stockQty = 32.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_parleg_$uid",
                    userId = uid,
                    name = "Parle-G Gold Biscuit",
                    category = "Snacks",
                    barcode = "8901719110016",
                    unitType = ProductUnitType.PACK.name,
                    sellingPrice = 10.0,
                    costPrice = 8.4,
                    stockQty = 80.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                LocalProductEntity(
                    id = "starter_maggi_$uid",
                    userId = uid,
                    name = "Maggi 2-Min Masala",
                    category = "Instant Food",
                    barcode = "8901058851441",
                    unitType = ProductUnitType.PACK.name,
                    sellingPrice = 14.0,
                    costPrice = 11.8,
                    stockQty = 65.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            val log = newLocalLog(
                uid = uid,
                eventType = AuditEventType.PRODUCT_CREATED,
                title = "Loaded 8 starter Kirana items",
                details = "Includes Potatoes, Onions, Dal, Rice, Sugar & packaged SKUs in local storage",
                amount = 0.0,
                refId = uid,
                nowMillis = now
            )
            localDao.seedProductsWithAudit(starterItems, log)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeBills(userId: String): Flow<List<Bill>> =
        localDao.observeBills(userId).map { rows -> rows.map { it.toDomain() } }

    fun observeLogs(userId: String): Flow<List<AuditLog>> =
        localDao.observeLogs(userId).map { rows -> rows.map { it.toDomain() } }

    suspend fun finalizeBill(
        userId: String,
        billNumber: String,
        customerName: String,
        paymentMethod: PaymentMethod,
        summary: CartSummary
    ): Result<Bill> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            require(summary.lines.isNotEmpty() && summary.lines.size <= 50) {
                "Bill must contain between 1 and 50 line items."
            }

            val now = System.currentTimeMillis()
            val billId = "bill_${UUID.randomUUID()}"
            val cleanBillNo = billNumber.trim().ifBlank { "KF-${now % 100000}" }.take(30)
            val cleanCustomer = customerName.trim().ifBlank { "Walk-in Customer" }.take(60)

            val billLineItems = summary.lines.map { line ->
                val item = line.cartItem
                val unitPrice = if (item.quantityUnits > 0.0) {
                    roundTwo(line.originalTotal / item.quantityUnits)
                } else {
                    item.product.sellingPrice
                }
                BillLineItem(
                    productId = item.product.id,
                    name = item.product.name,
                    unitType = item.product.unitType,
                    quantityLabel = item.quantityLabel,
                    quantityUnits = roundThree(item.quantityUnits),
                    unitPrice = unitPrice,
                    costPrice = item.product.costPrice,
                    originalLineTotal = roundTwo(line.originalTotal),
                    discountedLineTotal = roundTwo(line.discountedTotal),
                    lineProfit = roundTwo(line.lineProfit)
                )
            }

            val itemsJson = LocalBillEntity.encodeLineItems(billLineItems)
            val entity = LocalBillEntity(
                id = billId,
                userId = uid,
                billNumber = cleanBillNo,
                customerName = cleanCustomer,
                paymentMethod = paymentMethod.name,
                subtotal = roundTwo(summary.subtotal),
                discountAmount = roundTwo(summary.discountAmount),
                finalTotal = roundTwo(summary.finalTotal),
                totalCost = roundTwo(summary.totalCost),
                netProfit = roundTwo(summary.netProfit),
                itemCount = summary.lines.size.toLong(),
                itemsJson = itemsJson,
                createdAtMillis = now
            )

            val stockUpdates = mutableMapOf<String, Double>()
            summary.lines
                .groupBy { it.cartItem.product.id }
                .filterKeys { it.isNotBlank() && !it.startsWith("custom_") }
                .forEach { (productId, linesForProduct) ->
                    val sampleProduct = linesForProduct.first().cartItem.product
                    val soldQty = linesForProduct.sumOf { it.cartItem.quantityUnits }
                    stockUpdates[productId] = roundTwo(max(0.0, sampleProduct.stockQty - soldQty))
                }

            val logs = buildList {
                add(
                    newLocalLog(
                        uid = uid,
                        eventType = AuditEventType.BILL_CREATED,
                        title = "Bill #$cleanBillNo (${paymentMethod.label})",
                        details = "${summary.lines.size} items • $cleanCustomer • Profit +${BarcodeAndReceiptUtils.formatRupees(summary.netProfit)}",
                        amount = summary.finalTotal,
                        refId = billId,
                        nowMillis = now
                    )
                )
                if (summary.discountAmount > 0.01) {
                    add(
                        newLocalLog(
                            uid = uid,
                            eventType = AuditEventType.DISCOUNT_APPLIED,
                            title = "Bargain discount on #$cleanBillNo",
                            details = "Settled ${BarcodeAndReceiptUtils.formatRupees(summary.finalTotal)} from ${BarcodeAndReceiptUtils.formatRupees(summary.subtotal)}",
                            amount = summary.discountAmount,
                            refId = billId,
                            nowMillis = now + 1L
                        )
                    )
                }
            }

            localDao.finalizeBillTransaction(
                bill = entity,
                stockUpdates = stockUpdates,
                logs = logs,
                nowMillis = now
            )

            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordStickerPrintEvent(
        userId: String,
        selections: List<StickerPrintSelection>
    ) {
        try {
            val uid = requireUserId(userId)
            if (uid != userId) return
            val totalCopies = selections.sumOf { it.copies }
            if (totalCopies <= 0) return
            val previewNames = selections.take(3).joinToString(", ") {
                "${it.product.name} x${it.copies}"
            } + if (selections.size > 3) " +${selections.size - 3} more" else ""
            localDao.insertLog(
                newLocalLog(
                    uid = uid,
                    eventType = AuditEventType.STICKERS_PRINTED,
                    title = "Printed $totalCopies barcode stickers",
                    details = previewNames,
                    amount = 0.0,
                    refId = "stickers_${Date().time}"
                )
            )
        } catch (_: Exception) {
        }
    }

    suspend fun quickStockReplenish(
        userId: String,
        product: Product,
        deltaQty: Double
    ): Result<Double> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val existing = localDao.getProductById(uid, product.id)
                ?: return Result.failure(IllegalArgumentException("Product not found"))
            val nextStock = roundTwo(max(0.0, existing.stockQty + deltaQty))
            val now = System.currentTimeMillis()
            val updated = existing.copy(stockQty = nextStock, updatedAtMillis = now)
            val sign = if (deltaQty >= 0) "+$deltaQty" else "$deltaQty"
            val log = newLocalLog(
                uid = uid,
                eventType = AuditEventType.PRODUCT_UPDATED,
                title = "Restocked ${existing.name} ($sign)",
                details = "Stock updated from ${existing.stockQty} to $nextStock",
                amount = 0.0,
                refId = existing.id,
                nowMillis = now
            )
            localDao.saveProductWithAudit(updated, log)
            Result.success(nextStock)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun settleUdhaarBill(
        userId: String,
        bill: Bill,
        settledVia: PaymentMethod
    ): Result<Unit> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            require(settledVia != PaymentMethod.UDHAAR) { "Select Cash or UPI QR to settle due bill." }
            val now = System.currentTimeMillis()
            val log = newLocalLog(
                uid = uid,
                eventType = AuditEventType.UDHAAR_SETTLED,
                title = "Khata settled for #${bill.billNumber} (${settledVia.label})",
                details = "${bill.customerName} paid ${BarcodeAndReceiptUtils.formatRupees(bill.finalTotal)} via ${settledVia.label}",
                amount = bill.finalTotal,
                refId = bill.id,
                nowMillis = now
            )
            localDao.settleUdhaarBillTransaction(
                userId = uid,
                billId = bill.id,
                settledViaMethod = settledVia.name,
                log = log
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportLocalBackupJson(userId: String): Result<String> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val products = localDao.getAllProductsForUser(uid)
            val bills = localDao.getAllBillsForUser(uid)
            val logs = localDao.getAllLogsForUser(uid)

            val root = org.json.JSONObject().apply {
                put("schemaVersion", 1)
                put("exportedAtMillis", System.currentTimeMillis())
                put(
                    "products",
                    org.json.JSONArray().apply {
                        products.forEach { p ->
                            put(
                                org.json.JSONObject().apply {
                                    put("id", p.id)
                                    put("name", p.name)
                                    put("category", p.category)
                                    put("barcode", p.barcode)
                                    put("unitType", p.unitType)
                                    put("sellingPrice", p.sellingPrice)
                                    put("costPrice", p.costPrice)
                                    put("stockQty", p.stockQty)
                                    put("createdAtMillis", p.createdAtMillis)
                                    put("updatedAtMillis", p.updatedAtMillis)
                                }
                            )
                        }
                    }
                )
                put(
                    "bills",
                    org.json.JSONArray().apply {
                        bills.forEach { b ->
                            put(
                                org.json.JSONObject().apply {
                                    put("id", b.id)
                                    put("billNumber", b.billNumber)
                                    put("customerName", b.customerName)
                                    put("paymentMethod", b.paymentMethod)
                                    put("subtotal", b.subtotal)
                                    put("discountAmount", b.discountAmount)
                                    put("finalTotal", b.finalTotal)
                                    put("totalCost", b.totalCost)
                                    put("netProfit", b.netProfit)
                                    put("itemCount", b.itemCount)
                                    put("itemsJson", b.itemsJson)
                                    put("createdAtMillis", b.createdAtMillis)
                                }
                            )
                        }
                    }
                )
                put(
                    "logs",
                    org.json.JSONArray().apply {
                        logs.forEach { l ->
                            put(
                                org.json.JSONObject().apply {
                                    put("id", l.id)
                                    put("eventType", l.eventType)
                                    put("title", l.title)
                                    put("details", l.details)
                                    put("amount", l.amount)
                                    put("refId", l.refId)
                                    put("createdAtMillis", l.createdAtMillis)
                                }
                            )
                        }
                    }
                )
            }
            Result.success(root.toString(2))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importLocalBackupJson(userId: String, rawJson: String): Result<String> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val root = org.json.JSONObject(rawJson)
            val now = System.currentTimeMillis()

            val prodArray = root.optJSONArray("products") ?: org.json.JSONArray()
            val parsedProducts = buildList {
                for (i in 0 until prodArray.length()) {
                    val o = prodArray.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").ifBlank { "prod_${UUID.randomUUID()}" }
                    val name = o.optString("name", "").trim()
                    if (name.isBlank()) continue
                    add(
                        LocalProductEntity(
                            id = id,
                            userId = uid,
                            name = name,
                            category = o.optString("category", "General"),
                            barcode = o.optString("barcode", "KF-0001"),
                            unitType = o.optString("unitType", ProductUnitType.PACK.name),
                            sellingPrice = o.optDouble("sellingPrice", 0.0),
                            costPrice = o.optDouble("costPrice", 0.0),
                            stockQty = o.optDouble("stockQty", 0.0),
                            createdAtMillis = o.optLong("createdAtMillis", now),
                            updatedAtMillis = o.optLong("updatedAtMillis", now)
                        )
                    )
                }
            }

            val billsArray = root.optJSONArray("bills") ?: org.json.JSONArray()
            val parsedBills = buildList {
                for (i in 0 until billsArray.length()) {
                    val o = billsArray.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").ifBlank { "bill_${UUID.randomUUID()}" }
                    add(
                        LocalBillEntity(
                            id = id,
                            userId = uid,
                            billNumber = o.optString("billNumber", "KF-1001"),
                            customerName = o.optString("customerName", "Walk-in Customer"),
                            paymentMethod = o.optString("paymentMethod", PaymentMethod.UPI.name),
                            subtotal = o.optDouble("subtotal", 0.0),
                            discountAmount = o.optDouble("discountAmount", 0.0),
                            finalTotal = o.optDouble("finalTotal", 0.0),
                            totalCost = o.optDouble("totalCost", 0.0),
                            netProfit = o.optDouble("netProfit", 0.0),
                            itemCount = o.optLong("itemCount", 1L),
                            itemsJson = o.optString("itemsJson", "[]"),
                            createdAtMillis = o.optLong("createdAtMillis", now)
                        )
                    )
                }
            }

            val logsArray = root.optJSONArray("logs") ?: org.json.JSONArray()
            val parsedLogs = buildList {
                for (i in 0 until logsArray.length()) {
                    val o = logsArray.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").ifBlank { "log_${UUID.randomUUID()}" }
                    add(
                        LocalAuditLogEntity(
                            id = id,
                            userId = uid,
                            eventType = o.optString("eventType", AuditEventType.SESSION_SYNC.name),
                            title = o.optString("title", "Restored event"),
                            details = o.optString("details", ""),
                            amount = o.optDouble("amount", 0.0),
                            refId = o.optString("refId", ""),
                            createdAtMillis = o.optLong("createdAtMillis", now)
                        )
                    )
                }
                add(
                    newLocalLog(
                        uid = uid,
                        eventType = AuditEventType.SESSION_SYNC,
                        title = "Restored local backup snapshot",
                        details = "${parsedProducts.size} items • ${parsedBills.size} bills restored",
                        amount = 0.0,
                        refId = "backup_restore_$now",
                        nowMillis = now
                    )
                )
            }

            localDao.restoreAllSnapshot(parsedProducts, parsedBills, parsedLogs)
            Result.success("Restored ${parsedProducts.size} items & ${parsedBills.size} bills!")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "KiranaRepository"
        private const val PREFS_SHOP_PROFILE = "kiranaflow_shop_profile_prefs"

        fun loadLocalProfile(
            context: Context?,
            userId: String,
            displayName: String? = null
        ): ShopProfile {
            val safeOwnerDefault = (displayName?.trim()?.takeIf { it.isNotBlank() } ?: "Shopkeeper").take(60)
            val safeShopDefault = "${safeOwnerDefault.substringBefore(" ")}'s Kirana Store".take(60)
            if (context == null) {
                return ShopProfile(
                    userId = userId,
                    shopName = safeShopDefault,
                    ownerName = safeOwnerDefault,
                    upiId = "",
                    phone = ""
                )
            }
            val prefs = context.applicationContext.getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
            val savedShop = prefs.getString("shop_name_$userId", null)
                ?: prefs.getString("shop_name_latest", null)
            val savedOwner = prefs.getString("owner_name_$userId", null)
                ?: prefs.getString("owner_name_latest", null)
            val savedUpi = prefs.getString("upi_id_$userId", null)
                ?: prefs.getString("upi_id_latest", null)
            val savedPhone = prefs.getString("phone_$userId", null)
                ?: prefs.getString("phone_latest", null)

            return ShopProfile(
                userId = userId,
                shopName = savedShop?.takeIf { it.isNotBlank() } ?: safeShopDefault,
                ownerName = savedOwner?.takeIf { it.isNotBlank() } ?: safeOwnerDefault,
                upiId = savedUpi.orEmpty(),
                phone = savedPhone.orEmpty()
            )
        }

        fun saveLocalProfile(
            context: Context?,
            userId: String,
            shopName: String,
            ownerName: String,
            upiId: String,
            phone: String
        ) {
            if (context == null) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("shop_name_$userId", shopName.trim())
                .putString("owner_name_$userId", ownerName.trim())
                .putString("upi_id_$userId", upiId.trim())
                .putString("phone_$userId", phone.trim())
                .putString("shop_name_latest", shopName.trim())
                .putString("owner_name_latest", ownerName.trim())
                .putString("upi_id_latest", upiId.trim())
                .putString("phone_latest", phone.trim())
                .apply()
        }

        fun createConfiguredFirestore(context: Context): FirebaseFirestore? = try {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            try {
                db.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(memoryCacheSettings {})
                }
            } catch (_: IllegalStateException) {
                // Settings already applied on this Firestore instance
            }
            db
        } catch (e: Exception) {
            Log.w(TAG, "Firestore unavailable, running in local device storage mode: ${e.message}")
            null
        }

        suspend fun clearLocalDeviceData(
            context: Context,
            localDao: KiranaDao? = null,
            userId: String? = null,
            wipeRoomRecords: Boolean = false
        ) {
            try {
                BarcodeAndReceiptUtils.clearCachedShareFiles(context)
                if (wipeRoomRecords) {
                    if (localDao != null && !userId.isNullOrBlank()) {
                        localDao.clearAllUserData(userId)
                    }
                    context.applicationContext
                        .getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                        .edit()
                        .clear()
                        .apply()
                }
                val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                db.terminate().await()
                db.clearPersistence().await()
            } catch (e: Exception) {
                Log.w(TAG, "Local cache cleanup notice: ${e.message}")
            }
        }

        fun computeCartSummary(
            cartItems: List<CartItem>,
            negotiatedTotalOverride: Double?
        ): CartSummary {
            val subtotal = roundTwo(cartItems.sumOf { it.lineSubtotal })
            val totalCost = roundTwo(cartItems.sumOf { it.lineCost })
            val targetFinal = when {
                cartItems.isEmpty() -> 0.0
                negotiatedTotalOverride != null && negotiatedTotalOverride >= 0.0 -> roundTwo(negotiatedTotalOverride)
                else -> subtotal
            }
            val discountAmount = roundTwo(max(0.0, subtotal - targetFinal))
            val ratio = if (subtotal > 0.0) targetFinal / subtotal else 1.0

            var allocatedSum = 0.0
            val adjustedLines = cartItems.mapIndexed { index, item ->
                val orig = roundTwo(item.lineSubtotal)
                val discounted = if (index == cartItems.lastIndex) {
                    roundTwo(max(0.0, targetFinal - allocatedSum))
                } else {
                    val share = roundTwo(orig * ratio)
                    allocatedSum += share
                    share
                }
                val lineCost = roundTwo(item.lineCost)
                AdjustedCartLine(
                    cartItem = item,
                    originalTotal = orig,
                    discountedTotal = discounted,
                    lineProfit = roundTwo(discounted - lineCost)
                )
            }

            return CartSummary(
                lines = adjustedLines,
                subtotal = subtotal,
                discountAmount = discountAmount,
                finalTotal = targetFinal,
                totalCost = totalCost,
                netProfit = roundTwo(targetFinal - totalCost)
            )
        }

        fun roundTwo(value: Double): Double = (value * 100.0).roundToInt() / 100.0
        fun roundThree(value: Double): Double = (value * 1000.0).roundToInt() / 1000.0
    }
}
