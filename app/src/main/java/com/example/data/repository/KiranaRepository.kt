package com.example.data.repository

import android.content.Context
import android.util.Base64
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
import com.example.data.model.ParkedCartTicket
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductUnitType
import com.example.data.model.ShopProfile
import com.example.data.model.StickerPrintSelection
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.GitHubUpdateManager
import com.example.util.LogoBadgeShape
import com.example.util.LogoBorderStyle
import com.example.util.LogoCenterMotif
import com.example.util.LogoColorPalette
import com.example.util.ShopLogoConfig
import com.example.util.ShopLogoGenerator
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
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class BackupImportResult(
    val message: String,
    val restoredProfile: ShopProfile? = null,
    val logoRestored: Boolean = false,
    val parkedCartsRestored: List<ParkedCartTicket>? = null
)

class KiranaRepository(
    private val db: FirebaseFirestore?,
    private val localDao: KiranaDao,
    private val context: Context? = null,
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull(),
    private val hisabDao: com.example.data.local.HisabDao? = null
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
                    val latestLocal = loadLocalProfile(context, uid, auth.currentUser?.displayName)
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
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    emit(loadLocalProfile(context, uid, auth.currentUser?.displayName))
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
            val savedId = productId?.takeIf { it.isNotBlank() } ?: "prod_${UUID.randomUUID()}"
            val isNew = productId.isNullOrBlank()

            // Prevent duplicate barcodes across distinct products (case-insensitive trimmed check)
            val duplicate = localDao.findByBarcodeIgnoreCase(uid, cleanBarcode)
            if (duplicate != null && duplicate.id != savedId) {
                return Result.failure(
                    IllegalArgumentException(
                        "Barcode '$cleanBarcode' is already used by ${duplicate.name}."
                    )
                )
            }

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

    suspend fun restoreDeletedProduct(userId: String, product: Product): Result<Product> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val cleanBarcode = product.barcode.trim().take(64)
            val duplicate = localDao.findByBarcodeIgnoreCase(uid, cleanBarcode)
            if (duplicate != null && duplicate.id != product.id) {
                return Result.failure(
                    IllegalArgumentException(
                        "Cannot restore: barcode '$cleanBarcode' is now used by ${duplicate.name}."
                    )
                )
            }
            val now = System.currentTimeMillis()
            val originalCreatedMillis = product.createdAt?.toDate()?.time ?: now
            val originalUpdatedMillis = product.updatedAt?.toDate()?.time ?: originalCreatedMillis
            val entity = LocalProductEntity(
                id = product.id.ifBlank { "prod_${UUID.randomUUID()}" },
                userId = uid,
                name = product.name.trim().take(80),
                category = product.category.trim().ifBlank { "General" }.take(40),
                barcode = cleanBarcode,
                unitType = product.parsedUnitType.name,
                sellingPrice = safeNonNegativeDouble(product.sellingPrice),
                costPrice = safeNonNegativeDouble(product.costPrice),
                stockQty = safeNonNegativeDouble(product.stockQty),
                createdAtMillis = originalCreatedMillis,
                updatedAtMillis = originalUpdatedMillis
            )
            val log = newLocalLog(
                uid = uid,
                eventType = AuditEventType.PRODUCT_RESTORED,
                title = "Restored ${entity.name}",
                details = "${entity.barcode} • ${BarcodeAndReceiptUtils.formatRupees(entity.sellingPrice)}",
                amount = entity.sellingPrice,
                refId = entity.id,
                nowMillis = now
            )
            localDao.restoreProductWithAudit(entity, log)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNextBillNumber(userId: String): String {
        val uid = auth?.currentUser?.uid ?: userId
        val existingNumbers = runCatching { localDao.getAllBillNumbersForUser(uid) }.getOrDefault(emptyList())
        val prefs = context?.applicationContext?.getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
        val lastSavedSeq = prefs?.getInt("last_bill_seq_$uid", 1000) ?: 1000
        val (nextBillNo, nextSeq) = computeNextBillNumber(existingNumbers, lastSavedSeq)
        prefs?.edit()?.putInt("last_bill_seq_$uid", nextSeq)?.apply()
        return nextBillNo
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

            val stockDeductions = mutableMapOf<String, Double>()
            summary.lines
                .groupBy { it.cartItem.product.id }
                .filterKeys { it.isNotBlank() && !it.startsWith("custom_") }
                .forEach { (productId, linesForProduct) ->
                    val soldQty = roundTwo(linesForProduct.sumOf { it.cartItem.quantityUnits })
                    if (soldQty > 0.0) {
                        stockDeductions[productId] = soldQty
                    }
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
                stockDeductions = stockDeductions,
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
            val existing = localDao.getBillById(uid, bill.id)
                ?: return Result.failure(IllegalStateException("Bill #${bill.billNumber} was not found."))
            if (existing.paymentMethod != PaymentMethod.UDHAAR.name) {
                return Result.failure(IllegalStateException("Bill #${bill.billNumber} is already settled."))
            }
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
            val updated = localDao.settleUdhaarBillTransaction(
                userId = uid,
                billId = bill.id,
                settledViaMethod = settledVia.name,
                log = log
            )
            if (!updated) {
                return Result.failure(IllegalStateException("Bill #${bill.billNumber} is already settled."))
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refundBill(userId: String, bill: Bill): Result<Unit> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val now = System.currentTimeMillis()
            val stockRestores = mutableMapOf<String, Double>()
            bill.parsedItems()
                .groupBy { it.productId }
                .filterKeys { it.isNotBlank() && !it.startsWith("custom_") }
                .forEach { (productId, items) ->
                    val qtyToRestore = roundTwo(items.sumOf { it.quantityUnits })
                    if (qtyToRestore > 0.0) {
                        stockRestores[productId] = qtyToRestore
                    }
                }
            val log = newLocalLog(
                uid = uid,
                eventType = AuditEventType.BILL_REFUNDED,
                title = "Refunded bill #${bill.billNumber}",
                details = "${bill.customerName} • ${BarcodeAndReceiptUtils.formatRupees(bill.finalTotal)} reversed & stock restored",
                amount = -bill.finalTotal,
                refId = bill.id,
                nowMillis = now
            )
            localDao.refundBillTransaction(
                userId = uid,
                billId = bill.id,
                stockRestores = stockRestores,
                log = log,
                nowMillis = now
            )
            recordRefundedBillTombstone(context, uid, bill.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun settleCustomerUdhaarBills(
        userId: String,
        customerName: String,
        bills: List<Bill>,
        settledVia: PaymentMethod
    ): Result<Int> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            require(settledVia != PaymentMethod.UDHAAR) { "Select Cash or UPI QR to settle due bills." }
            val udhaarBills = bills.filter { it.parsedPaymentMethod == PaymentMethod.UDHAAR }
            if (udhaarBills.isEmpty()) {
                return Result.failure(IllegalStateException("No pending Udhaar bills left for $customerName."))
            }
            val now = System.currentTimeMillis()
            val logsByBillId = udhaarBills.associate { bill ->
                bill.id to newLocalLog(
                    uid = uid,
                    eventType = AuditEventType.UDHAAR_SETTLED,
                    title = "Khata settled for #${bill.billNumber} (${settledVia.label})",
                    details = "${bill.customerName} paid ${BarcodeAndReceiptUtils.formatRupees(bill.finalTotal)} via ${settledVia.label}",
                    amount = bill.finalTotal,
                    refId = bill.id,
                    nowMillis = now
                )
            }
            val settledCount = localDao.settleCustomerUdhaarBillsTransaction(
                userId = uid,
                billIds = udhaarBills.map { it.id },
                settledViaMethod = settledVia.name,
                logsByBillId = logsByBillId
            )
            if (settledCount == 0) {
                return Result.failure(IllegalStateException("These bills were already settled."))
            }
            Result.success(settledCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun hasOfflineDataToMigrate(targetUserId: String): Boolean {
        if (targetUserId.isBlank() || targetUserId == OFFLINE_LOCAL_USER_ID) return false
        return runCatching {
            val prodCount = localDao.getProductCount(OFFLINE_LOCAL_USER_ID)
            val billCount = localDao.getBillCount(OFFLINE_LOCAL_USER_ID)
            prodCount > 0 || billCount > 0
        }.getOrDefault(false)
    }

    suspend fun migrateOfflineDataToUser(
        targetUserId: String,
        targetContext: Context? = context
    ): Result<String> {
        return try {
            val uid = requireUserId(targetUserId)
            check(uid == targetUserId && uid != OFFLINE_LOCAL_USER_ID) {
                "Sign in with a valid account before migrating offline data."
            }
            val offlineProducts = localDao.getAllProductsForUser(OFFLINE_LOCAL_USER_ID)
            val existingProducts = localDao.getAllProductsForUser(uid)
            val seenBarcodes = existingProducts
                .mapNotNull { it.barcode.trim().lowercase(Locale.ROOT).takeIf(String::isNotEmpty) }
                .toMutableSet()
            val productIdsToMove = mutableListOf<String>()
            var skippedConflictCount = 0
            for (item in offlineProducts) {
                val normalizedBarcode = item.barcode.trim().lowercase(Locale.ROOT)
                if (normalizedBarcode.isNotEmpty() && !seenBarcodes.add(normalizedBarcode)) {
                    skippedConflictCount++
                } else {
                    productIdsToMove.add(item.id)
                }
            }
            val billCount = localDao.getBillCount(OFFLINE_LOCAL_USER_ID)
            val now = System.currentTimeMillis()
            val conflictNote = if (skippedConflictCount > 0) {
                " ($skippedConflictCount duplicate-barcode item${if (skippedConflictCount == 1) "" else "s"} kept separate)"
            } else ""
            val migrationLog = newLocalLog(
                uid = uid,
                eventType = AuditEventType.SESSION_SYNC,
                title = "Migrated offline shop data",
                details = "Moved ${productIdsToMove.size} products & $billCount bills from Local Offline mode to your account$conflictNote",
                amount = 0.0,
                refId = "migrate_offline_$now",
                nowMillis = now
            )
            localDao.migrateUserRecords(
                fromUserId = OFFLINE_LOCAL_USER_ID,
                toUserId = uid,
                productIdsToMove = productIdsToMove,
                migrationLog = migrationLog
            )

            if (targetContext != null) {
                val offlineProfile = loadLocalProfile(targetContext, OFFLINE_LOCAL_USER_ID)
                if (offlineProfile.shopName.isNotBlank() && offlineProfile.shopName != "Shopkeeper's Kirana Store") {
                    saveLocalProfile(
                        context = targetContext,
                        userId = uid,
                        shopName = offlineProfile.shopName,
                        ownerName = offlineProfile.ownerName,
                        upiId = offlineProfile.upiId,
                        phone = offlineProfile.phone
                    )
                }
                val offlineParked = loadParkedCartsLocal(targetContext, OFFLINE_LOCAL_USER_ID)
                if (offlineParked.isNotEmpty()) {
                    val existingParked = loadParkedCartsLocal(targetContext, uid)
                    val mergedParked = (existingParked + offlineParked).distinctBy { it.id }
                    saveParkedCartsLocal(targetContext, uid, mergedParked)
                    saveParkedCartsLocal(targetContext, OFFLINE_LOCAL_USER_ID, emptyList())
                }
                val offlineRefunded = loadRefundedBillTombstones(targetContext, OFFLINE_LOCAL_USER_ID)
                if (offlineRefunded.isNotEmpty()) {
                    saveRefundedBillTombstones(
                        targetContext,
                        uid,
                        loadRefundedBillTombstones(targetContext, uid) + offlineRefunded
                    )
                }
                val shopPrefs = targetContext.applicationContext
                    .getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                val offlineSeq = shopPrefs.getInt("last_bill_seq_$OFFLINE_LOCAL_USER_ID", 1000)
                val targetSeq = shopPrefs.getInt("last_bill_seq_$uid", 1000)
                if (offlineSeq > targetSeq) {
                    shopPrefs.edit().putInt("last_bill_seq_$uid", offlineSeq).apply()
                }
                if (ShopLogoGenerator.hasSavedLogoConfig(targetContext, OFFLINE_LOCAL_USER_ID) &&
                    !ShopLogoGenerator.hasSavedLogoConfig(targetContext, uid)
                ) {
                    val offlineLogoConfig = ShopLogoGenerator.loadLogoConfig(targetContext, OFFLINE_LOCAL_USER_ID)
                    ShopLogoGenerator.saveLogoConfig(targetContext, uid, offlineLogoConfig)
                }
                if (skippedConflictCount > 0) {
                    setOfflineMigrationDismissed(targetContext, uid, true)
                }
            }
            Result.success("Moved ${productIdsToMove.size} products & $billCount bills to your account!$conflictNote")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportLocalBackupJson(
        userId: String,
        backupContext: Context? = context
    ): Result<String> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            val products = localDao.getAllProductsForUser(uid)
            val bills = localDao.getAllBillsForUser(uid)
            val logs = localDao.getAllLogsForUser(uid)
            val profile = loadLocalProfile(backupContext, uid, auth?.currentUser?.displayName)
            val logoConfig = backupContext?.let { ShopLogoGenerator.loadLogoConfig(it, uid) }
            val customLogoBytes = backupContext?.let { ShopLogoGenerator.exportCustomLogoPngBytes(it) }
            val rawUploadedLogoBytes = backupContext?.let { ShopLogoGenerator.exportRawUploadedLogoPngBytes(it) }
            val lastBillSeq = backupContext?.applicationContext
                ?.getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                ?.getInt("last_bill_seq_$uid", 1000) ?: 1000

            val parkedCarts = loadParkedCartsLocal(backupContext, uid)
            val refundedBillIds = loadRefundedBillTombstones(backupContext, uid)
            val nextParkedSeq = getLastParkedTicketSeqLocal(backupContext, uid)

            val root = org.json.JSONObject().apply {
                put("schemaVersion", 3)
                put("exportedAtMillis", System.currentTimeMillis())
                put("lastBillSeq", lastBillSeq)
                put(
                    "shopProfile",
                    org.json.JSONObject().apply {
                        put("shopName", profile.shopName)
                        put("ownerName", profile.ownerName)
                        put("upiId", profile.upiId)
                        put("phone", profile.phone)
                    }
                )
                if (logoConfig != null) {
                    put(
                        "logoConfig",
                        org.json.JSONObject().apply {
                            put("shape", logoConfig.shape.name)
                            put("palette", logoConfig.palette.name)
                            put("motif", logoConfig.motif.name)
                            put("borderStyle", logoConfig.borderStyle.name)
                            put("monogramText", logoConfig.monogramText)
                            put("ribbonTagline", logoConfig.ribbonTagline)
                            put("showShopBanner", logoConfig.showShopBanner)
                            put("removePhotoBg", logoConfig.removePhotoBg)
                            put("bgRemovalTolerance", logoConfig.bgRemovalTolerance)
                            put("removeInnerWhiteHoles", logoConfig.removeInnerWhiteHoles)
                            put("photoZoomScale", logoConfig.photoZoomScale.toDouble())
                            put("showBadgeBackgroundBehindPhoto", logoConfig.showBadgeBackgroundBehindPhoto)
                        }
                    )
                }
                if (customLogoBytes != null && customLogoBytes.isNotEmpty()) {
                    put(
                        "customLogoBase64",
                        Base64.encodeToString(customLogoBytes, Base64.NO_WRAP)
                    )
                }
                if (rawUploadedLogoBytes != null && rawUploadedLogoBytes.isNotEmpty()) {
                    put(
                        "rawUploadedLogoBase64",
                        Base64.encodeToString(rawUploadedLogoBytes, Base64.NO_WRAP)
                    )
                }
                put("parkedCarts", encodeParkedCartsJson(parkedCarts))
                put("nextParkedTicketSeq", nextParkedSeq)
                put(
                    "refundedBillIds",
                    org.json.JSONArray().apply {
                        refundedBillIds.forEach { put(it) }
                    }
                )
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
            if (hisabDao != null) {
                HisabBackupCodec.appendHisabToBackupJson(hisabDao, uid, root)
            }
            Result.success(root.toString(2))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importLocalBackupJson(
        userId: String,
        rawJson: String,
        restoreContext: Context? = context
    ): Result<BackupImportResult> {
        return try {
            val uid = requireUserId(userId)
            check(uid == userId) { "Authenticated user mismatch." }
            if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_JSON_BYTES) {
                return Result.failure(IllegalArgumentException("Backup file is too large (max 5 MB)."))
            }
            val root = org.json.JSONObject(rawJson)
            val now = System.currentTimeMillis()

            // Merge refunded bill tombstones so older backups cannot resurrect refunded bills
            val localRefundedIds = loadRefundedBillTombstones(restoreContext, uid)
            val backupRefundedIds = mutableSetOf<String>()
            val refundedArr = root.optJSONArray("refundedBillIds")
            if (refundedArr != null) {
                for (i in 0 until refundedArr.length()) {
                    val rid = refundedArr.optString(i, "").trim()
                    if (rid.isNotBlank()) backupRefundedIds.add(rid)
                }
            }
            val allRefundedIds = localRefundedIds + backupRefundedIds

            val existingProducts = localDao.getAllProductsForUser(uid)
            val existingBarcodeToId = existingProducts.associate {
                it.barcode.trim().lowercase() to it.id
            }

            val prodArray = root.optJSONArray("products") ?: org.json.JSONArray()
            val candidateProducts = mutableListOf<LocalProductEntity>()
            for (i in 0 until prodArray.length()) {
                val o = prodArray.optJSONObject(i) ?: continue
                val id = o.optString("id", "").ifBlank { "prod_${UUID.randomUUID()}" }
                val name = o.optString("name", "").trim().take(80)
                if (name.isBlank()) continue
                val cleanBarcode = o.optString("barcode", "KF-0001").trim().ifBlank { "KF-0001" }.take(64)
                candidateProducts.add(
                    LocalProductEntity(
                        id = id,
                        userId = uid,
                        name = name,
                        category = o.optString("category", "General").trim().ifBlank { "General" }.take(40),
                        barcode = cleanBarcode,
                        unitType = ProductUnitType.fromRaw(o.optString("unitType", ProductUnitType.PACK.name)).name,
                        sellingPrice = safeNonNegativeDouble(o.optDouble("sellingPrice", 0.0)),
                        costPrice = safeNonNegativeDouble(o.optDouble("costPrice", 0.0)),
                        stockQty = safeNonNegativeDouble(o.optDouble("stockQty", 0.0)),
                        createdAtMillis = o.optLong("createdAtMillis", now).takeIf { it > 0L } ?: now,
                        updatedAtMillis = o.optLong("updatedAtMillis", now).takeIf { it > 0L } ?: now
                    )
                )
            }

            // Deduplicate barcodes within the backup (keep newest updatedAtMillis) and prevent conflicts with existing IDs
            var skippedDuplicateBarcodes = 0
            val seenBarcodes = mutableMapOf<String, LocalProductEntity>()
            candidateProducts.forEach { prod ->
                val bKey = prod.barcode.trim().lowercase()
                val existingIdForBarcode = existingBarcodeToId[bKey]
                if (existingIdForBarcode != null && existingIdForBarcode != prod.id) {
                    skippedDuplicateBarcodes++
                    return@forEach
                }
                val priorInBackup = seenBarcodes[bKey]
                if (priorInBackup == null || prod.updatedAtMillis >= priorInBackup.updatedAtMillis) {
                    if (priorInBackup != null) skippedDuplicateBarcodes++
                    seenBarcodes[bKey] = prod
                } else {
                    skippedDuplicateBarcodes++
                }
            }
            val parsedProducts = seenBarcodes.values.toList()

            val billsArray = root.optJSONArray("bills") ?: org.json.JSONArray()
            var skippedRefundedBills = 0
            val parsedBills = buildList {
                for (i in 0 until billsArray.length()) {
                    val o = billsArray.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").ifBlank { "bill_${UUID.randomUUID()}" }
                    if (id in allRefundedIds) {
                        skippedRefundedBills++
                        continue
                    }
                    add(
                        LocalBillEntity(
                            id = id,
                            userId = uid,
                            billNumber = o.optString("billNumber", "KF-1001").trim().ifBlank { "KF-1001" }.take(32),
                            customerName = o.optString("customerName", "Walk-in Customer").trim().ifBlank { "Walk-in Customer" }.take(80),
                            paymentMethod = PaymentMethod.fromRaw(o.optString("paymentMethod", PaymentMethod.UPI.name)).name,
                            subtotal = safeNonNegativeDouble(o.optDouble("subtotal", 0.0)),
                            discountAmount = safeNonNegativeDouble(o.optDouble("discountAmount", 0.0)),
                            finalTotal = safeNonNegativeDouble(o.optDouble("finalTotal", 0.0)),
                            totalCost = safeNonNegativeDouble(o.optDouble("totalCost", 0.0)),
                            netProfit = safeFiniteDouble(o.optDouble("netProfit", 0.0)),
                            itemCount = o.optLong("itemCount", 1L).coerceAtLeast(0L),
                            itemsJson = o.optString("itemsJson", "[]"),
                            createdAtMillis = o.optLong("createdAtMillis", now).takeIf { it > 0L } ?: now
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
                            eventType = AuditEventType.fromRaw(o.optString("eventType", AuditEventType.SESSION_SYNC.name)).name,
                            title = o.optString("title", "Restored event").take(100),
                            details = o.optString("details", "").take(300),
                            amount = safeFiniteDouble(o.optDouble("amount", 0.0)),
                            refId = o.optString("refId", "").take(128),
                            createdAtMillis = o.optLong("createdAtMillis", now).takeIf { it > 0L } ?: now
                        )
                    )
                }
                add(
                    newLocalLog(
                        uid = uid,
                        eventType = AuditEventType.SESSION_SYNC,
                        title = "Restored local backup snapshot",
                        details = "${parsedProducts.size} items • ${parsedBills.size} bills restored" +
                            (if (skippedDuplicateBarcodes > 0) " • $skippedDuplicateBarcodes dup barcodes skipped" else "") +
                            (if (skippedRefundedBills > 0) " • $skippedRefundedBills refunded bills kept void" else ""),
                        amount = 0.0,
                        refId = "backup_restore_$now",
                        nowMillis = now
                    )
                )
            }

            localDao.restoreAllSnapshot(parsedProducts, parsedBills, parsedLogs)
            saveRefundedBillTombstones(restoreContext, uid, allRefundedIds)
            val hisabRestoredCounts = if (hisabDao != null) {
                HisabBackupCodec.restoreHisabFromBackupJson(hisabDao, uid, root, now)
            } else {
                Triple(0, 0, 0)
            }

            // Restore shop profile when shopName is present (even if ownerName is blank)
            var restoredProfile: ShopProfile? = null
            val profileObj = root.optJSONObject("shopProfile")
            if (profileObj != null && restoreContext != null) {
                val pShop = profileObj.optString("shopName", "").trim().take(60)
                val existingProfile = loadLocalProfile(restoreContext, uid, auth?.currentUser?.displayName)
                val pOwner = profileObj.optString("ownerName", "").trim().take(60)
                    .ifBlank { existingProfile.ownerName.ifBlank { "Shopkeeper" } }
                val pUpi = profileObj.optString("upiId", "").trim().take(80)
                val pPhone = profileObj.optString("phone", "").trim().take(20)
                if (pShop.isNotBlank()) {
                    saveLocalProfile(restoreContext, uid, pShop, pOwner, pUpi, pPhone)
                    restoredProfile = ShopProfile(
                        userId = uid,
                        shopName = pShop,
                        ownerName = pOwner,
                        upiId = pUpi,
                        phone = pPhone
                    )
                }
            }

            var logoRestored = false
            val logoCfgObj = root.optJSONObject("logoConfig")
            if (logoCfgObj != null && restoreContext != null) {
                val restoredConfig = ShopLogoConfig(
                    shape = LogoBadgeShape.entries.firstOrNull { it.name == logoCfgObj.optString("shape") }
                        ?: LogoBadgeShape.ROUNDED_SHIELD,
                    palette = LogoColorPalette.entries.firstOrNull { it.name == logoCfgObj.optString("palette") }
                        ?: LogoColorPalette.SAFFRON_ROYAL,
                    motif = LogoCenterMotif.entries.firstOrNull { it.name == logoCfgObj.optString("motif") }
                        ?: LogoCenterMotif.KIRANA_BASKET,
                    borderStyle = LogoBorderStyle.entries.firstOrNull { it.name == logoCfgObj.optString("borderStyle") }
                        ?: LogoBorderStyle.DOUBLE_RING,
                    monogramText = logoCfgObj.optString("monogramText", "").take(6),
                    ribbonTagline = logoCfgObj.optString("ribbonTagline", "PURE & TRUSTED").take(24),
                    showShopBanner = logoCfgObj.optBoolean("showShopBanner", true),
                    removePhotoBg = logoCfgObj.optBoolean("removePhotoBg", true),
                    bgRemovalTolerance = logoCfgObj.optInt("bgRemovalTolerance", 42).coerceIn(8, 120),
                    removeInnerWhiteHoles = logoCfgObj.optBoolean("removeInnerWhiteHoles", false),
                    photoZoomScale = safeFiniteDouble(logoCfgObj.optDouble("photoZoomScale", 1.0)).toFloat().coerceIn(0.65f, 1.55f),
                    showBadgeBackgroundBehindPhoto = logoCfgObj.optBoolean("showBadgeBackgroundBehindPhoto", true)
                )
                ShopLogoGenerator.saveLogoConfig(restoreContext, uid, restoredConfig)
                logoRestored = true
            }

            val logoBase64 = root.optString("customLogoBase64", "")
            if (logoBase64.isNotBlank() && restoreContext != null) {
                val decodedBytes = runCatching { Base64.decode(logoBase64, Base64.DEFAULT) }.getOrNull()
                if (decodedBytes != null && ShopLogoGenerator.importCustomLogoPngBytes(restoreContext, decodedBytes)) {
                    logoRestored = true
                }
            }

            val rawLogoBase64 = root.optString("rawUploadedLogoBase64", "")
            if (rawLogoBase64.isNotBlank() && restoreContext != null) {
                val decodedRawBytes = runCatching { Base64.decode(rawLogoBase64, Base64.DEFAULT) }.getOrNull()
                if (decodedRawBytes != null) {
                    ShopLogoGenerator.importRawUploadedLogoPngBytes(restoreContext, decodedRawBytes)
                }
            }

            val savedBillSeq = root.optInt("lastBillSeq", 0)
            if (savedBillSeq > 0 && restoreContext != null) {
                val shopPrefs = restoreContext.applicationContext
                    .getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                val currentBillSeq = shopPrefs.getInt("last_bill_seq_$uid", 1000)
                if (savedBillSeq > currentBillSeq) {
                    shopPrefs.edit().putInt("last_bill_seq_$uid", savedBillSeq).apply()
                }
            }

            val parkedArr = root.optJSONArray("parkedCarts")
            val restoredParkedCarts = if (parkedArr != null && restoreContext != null) {
                val decoded = decodeParkedCartsJson(parkedArr, uid)
                if (decoded.isNotEmpty()) {
                    val existing = loadParkedCartsLocal(restoreContext, uid)
                    val merged = (existing + decoded).distinctBy { it.id }
                    saveParkedCartsLocal(restoreContext, uid, merged)
                    val savedSeq = root.optInt("nextParkedTicketSeq", 0)
                    if (savedSeq > getLastParkedTicketSeqLocal(restoreContext, uid)) {
                        saveParkedTicketSeqLocal(restoreContext, uid, savedSeq)
                    }
                    merged
                } else {
                    null
                }
            } else null

            val extras = buildList {
                if (restoredProfile != null) add("shop profile")
                if (logoRestored) add("logo")
                if (!restoredParkedCarts.isNullOrEmpty()) add("${restoredParkedCarts.size} held bills")
                val (hCust, hTx, hMoney) = hisabRestoredCounts
                if (hCust > 0 || hTx > 0 || hMoney > 0) {
                    add("$hCust khata profile(s), $hTx ledger & $hMoney cash/bank entries")
                }
            }
            val notes = buildList {
                if (skippedDuplicateBarcodes > 0) add("$skippedDuplicateBarcodes duplicate barcode(s) skipped")
                if (skippedRefundedBills > 0) add("$skippedRefundedBills refunded bill(s) kept void")
            }
            val extraSuffix = if (extras.isNotEmpty()) " + ${extras.joinToString(" & ")}" else ""
            val notesSuffix = if (notes.isNotEmpty()) " (${notes.joinToString(", ")})" else ""
            Result.success(
                BackupImportResult(
                    message = "Restored ${parsedProducts.size} items, ${parsedBills.size} bills$extraSuffix$notesSuffix!",
                    restoredProfile = restoredProfile,
                    logoRestored = logoRestored,
                    parkedCartsRestored = restoredParkedCarts
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "KiranaRepository"
        const val OFFLINE_LOCAL_USER_ID = "local_shopkeeper"
        private const val PREFS_SHOP_PROFILE = "kiranaflow_shop_profile_prefs"
        private const val PREFS_PARKED_CARTS = "kiranaflow_parked_carts_prefs"
        private const val PREFS_REFUNDED_BILLS = "kiranaflow_refunded_bills_prefs"
        private const val MAX_BACKUP_JSON_BYTES = 5 * 1024 * 1024

        fun safeFiniteDouble(value: Double, fallback: Double = 0.0): Double =
            if (value.isFinite()) roundTwo(value) else fallback

        fun safeNonNegativeDouble(value: Double, fallback: Double = 0.0): Double =
            if (value.isFinite() && value >= 0.0) roundTwo(value) else fallback

        fun loadRefundedBillTombstones(context: Context?, userId: String): Set<String> {
            if (context == null) return emptySet()
            return runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_REFUNDED_BILLS, Context.MODE_PRIVATE)
                    .getStringSet("refunded_ids_$userId", emptySet())
                    ?.toSet()
                    ?: emptySet()
            }.getOrDefault(emptySet())
        }

        fun saveRefundedBillTombstones(context: Context?, userId: String, ids: Set<String>) {
            if (context == null) return
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_REFUNDED_BILLS, Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("refunded_ids_$userId", ids)
                    .apply()
            }
        }

        fun recordRefundedBillTombstone(context: Context?, userId: String, billId: String) {
            if (context == null || billId.isBlank()) return
            val updated = loadRefundedBillTombstones(context, userId) + billId
            saveRefundedBillTombstones(context, userId, updated)
        }

        fun getLastParkedTicketSeqLocal(context: Context?, userId: String): Int {
            if (context == null) return 0
            return runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_PARKED_CARTS, Context.MODE_PRIVATE)
                    .getInt("parked_seq_$userId", 0)
            }.getOrDefault(0)
        }

        fun saveParkedTicketSeqLocal(context: Context?, userId: String, seq: Int) {
            if (context == null) return
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_PARKED_CARTS, Context.MODE_PRIVATE)
                    .edit()
                    .putInt("parked_seq_$userId", seq)
                    .apply()
            }
        }

        fun computeNextParkedTicketNumber(
            existingLabels: List<String>,
            lastSavedSeq: Int
        ): Int {
            val regex = Regex("#(\\d+)$")
            val maxFromLabels = existingLabels.mapNotNull { label ->
                regex.find(label.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
            }.maxOrNull() ?: 0
            return maxOf(maxFromLabels, lastSavedSeq, 0) + 1
        }

        fun computeNextBillNumber(
            existingBillNumbers: List<String>,
            lastSavedSeq: Int
        ): Pair<String, Int> {
            val regex = Regex("(\\d+)$")
            val maxExisting = existingBillNumbers.mapNotNull { number ->
                regex.find(number.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
            }.maxOrNull() ?: 1000
            val nextSeq = maxOf(maxExisting, lastSavedSeq, 1000) + 1
            return "KF-$nextSeq" to nextSeq
        }

        private fun encodeParkedCartsJson(tickets: List<ParkedCartTicket>): org.json.JSONArray {
            val array = org.json.JSONArray()
            tickets.forEach { ticket ->
                val itemsArray = org.json.JSONArray()
                ticket.items.forEach { item ->
                    val p = item.product
                    itemsArray.put(
                        org.json.JSONObject().apply {
                            put("cartKey", item.cartKey)
                            put("quantityUnits", item.quantityUnits)
                            put("quantityLabel", item.quantityLabel)
                            put("productId", p.id)
                            put("productUserId", p.userId)
                            put("productName", p.name)
                            put("productCategory", p.category)
                            put("productBarcode", p.barcode)
                            put("productUnitType", p.unitType)
                            put("productSellingPrice", p.sellingPrice)
                            put("productCostPrice", p.costPrice)
                            put("productStockQty", p.stockQty)
                        }
                    )
                }
                array.put(
                    org.json.JSONObject().apply {
                        put("id", ticket.id)
                        put("customerLabel", ticket.customerLabel)
                        if (ticket.negotiatedTotal != null) {
                            put("negotiatedTotal", ticket.negotiatedTotal)
                        }
                        put("parkedAtMillis", ticket.parkedAtMillis)
                        put("items", itemsArray)
                    }
                )
            }
            return array
        }

        private fun decodeParkedCartsJson(
            arr: org.json.JSONArray,
            userId: String
        ): List<ParkedCartTicket> = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemsArr = obj.optJSONArray("items") ?: continue
                val items = buildList {
                    for (j in 0 until itemsArr.length()) {
                        val io = itemsArr.optJSONObject(j) ?: continue
                        val product = Product(
                            id = io.optString("productId", ""),
                            userId = io.optString("productUserId", userId),
                            name = io.optString("productName", "Item"),
                            category = io.optString("productCategory", "General"),
                            barcode = io.optString("productBarcode", ""),
                            unitType = ProductUnitType.fromRaw(io.optString("productUnitType", ProductUnitType.PACK.name)).name,
                            sellingPrice = safeNonNegativeDouble(io.optDouble("productSellingPrice", 0.0)),
                            costPrice = safeNonNegativeDouble(io.optDouble("productCostPrice", 0.0)),
                            stockQty = safeNonNegativeDouble(io.optDouble("productStockQty", 0.0))
                        )
                        add(
                            CartItem(
                                cartKey = io.optString("cartKey", "parked_${product.id}_$j"),
                                product = product,
                                quantityUnits = safeNonNegativeDouble(io.optDouble("quantityUnits", 1.0), 1.0),
                                quantityLabel = io.optString("quantityLabel", "1 pack")
                            )
                        )
                    }
                }
                if (items.isNotEmpty()) {
                    add(
                        ParkedCartTicket(
                            id = obj.optString("id", "park_${System.nanoTime()}_$i"),
                            customerLabel = obj.optString("customerLabel", "Hold Bill"),
                            items = items,
                            negotiatedTotal = if (obj.has("negotiatedTotal") && !obj.isNull("negotiatedTotal")) {
                                safeNonNegativeDouble(obj.optDouble("negotiatedTotal", 0.0)).takeIf { it >= 0.0 }
                            } else null,
                            parkedAtMillis = obj.optLong("parkedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }

        fun saveParkedCartsLocal(
            context: Context?,
            userId: String,
            tickets: List<ParkedCartTicket>
        ) {
            if (context == null) return
            runCatching {
                val array = encodeParkedCartsJson(tickets)
                context.applicationContext
                    .getSharedPreferences(PREFS_PARKED_CARTS, Context.MODE_PRIVATE)
                    .edit()
                    .putString("parked_carts_$userId", array.toString())
                    .apply()
            }
        }

        fun loadParkedCartsLocal(
            context: Context?,
            userId: String
        ): List<ParkedCartTicket> {
            if (context == null) return emptyList()
            return runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(PREFS_PARKED_CARTS, Context.MODE_PRIVATE)
                    .getString("parked_carts_$userId", null)
                    ?.takeIf { it.isNotBlank() }
                    ?: return emptyList()
                decodeParkedCartsJson(org.json.JSONArray(raw), userId)
            }.getOrDefault(emptyList())
        }

        fun isOfflineMigrationDismissed(context: Context?, userId: String): Boolean {
            if (context == null || userId.isBlank()) return false
            return context.applicationContext
                .getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                .getBoolean("dismissed_offline_migration_$userId", false)
        }

        fun setOfflineMigrationDismissed(context: Context?, userId: String, dismissed: Boolean = true) {
            if (context == null || userId.isBlank()) return
            context.applicationContext
                .getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("dismissed_offline_migration_$userId", dismissed)
                .apply()
        }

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
                    val shopPrefs = context.applicationContext
                        .getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE)
                    val parkedPrefs = context.applicationContext
                        .getSharedPreferences(PREFS_PARKED_CARTS, Context.MODE_PRIVATE)
                    val refundedPrefs = context.applicationContext
                        .getSharedPreferences(PREFS_REFUNDED_BILLS, Context.MODE_PRIVATE)

                    if (localDao != null && !userId.isNullOrBlank()) {
                        localDao.clearAllUserData(userId)
                    }

                    if (!userId.isNullOrBlank()) {
                        val shopEditor = shopPrefs.edit()
                            .remove("shop_name_$userId")
                            .remove("owner_name_$userId")
                            .remove("upi_id_$userId")
                            .remove("phone_$userId")
                            .remove("last_bill_seq_$userId")
                            .remove("dismissed_offline_migration_$userId")
                        val hasOtherShopProfiles = shopPrefs.all.keys.any { key ->
                            key.startsWith("shop_name_") &&
                                key != "shop_name_latest" &&
                                key != "shop_name_$userId"
                        }
                        if (!hasOtherShopProfiles) {
                            shopEditor.clear()
                        }
                        shopEditor.apply()

                        parkedPrefs.edit()
                            .remove("parked_carts_$userId")
                            .remove("parked_seq_$userId")
                            .apply()

                        refundedPrefs.edit()
                            .remove("refunded_ids_$userId")
                            .apply()
                    } else {
                        shopPrefs.edit().clear().apply()
                        parkedPrefs.edit().clear().apply()
                        refundedPrefs.edit().clear().apply()
                    }

                    ShopLogoGenerator.clearLogoDataForUser(context, userId)
                    GitHubUpdateManager.clearDownloadedUpdates(context)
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
