package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.model.AuditLog
import com.example.data.model.Bill
import com.example.data.model.BillLineItem
import com.example.data.model.Product
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

@Entity(tableName = "local_products")
data class LocalProductEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val category: String,
    val barcode: String,
    val unitType: String,
    val sellingPrice: Double,
    val costPrice: Double,
    val stockQty: Double,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): Product = Product(
        id = id,
        userId = userId,
        name = name,
        category = category,
        barcode = barcode,
        unitType = unitType,
        sellingPrice = sellingPrice,
        costPrice = costPrice,
        stockQty = stockQty,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )
}

@Entity(tableName = "local_bills")
data class LocalBillEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val billNumber: String,
    val customerName: String,
    val paymentMethod: String,
    val subtotal: Double,
    val discountAmount: Double,
    val finalTotal: Double,
    val totalCost: Double,
    val netProfit: Double,
    val itemCount: Long,
    val itemsJson: String,
    val createdAtMillis: Long
) {
    fun toDomain(): Bill = Bill(
        id = id,
        userId = userId,
        billNumber = billNumber,
        customerName = customerName,
        paymentMethod = paymentMethod,
        subtotal = subtotal,
        discountAmount = discountAmount,
        finalTotal = finalTotal,
        totalCost = totalCost,
        netProfit = netProfit,
        itemCount = itemCount,
        items = decodeLineItems(itemsJson),
        createdAt = Timestamp(Date(createdAtMillis))
    )

    companion object {
        fun encodeLineItems(lines: List<BillLineItem>): String {
            val array = JSONArray()
            lines.forEach { item ->
                array.put(
                    JSONObject().apply {
                        put("productId", item.productId)
                        put("name", item.name)
                        put("unitType", item.unitType)
                        put("quantityLabel", item.quantityLabel)
                        put("quantityUnits", item.quantityUnits)
                        put("unitPrice", item.unitPrice)
                        put("costPrice", item.costPrice)
                        put("originalLineTotal", item.originalLineTotal)
                        put("discountedLineTotal", item.discountedLineTotal)
                        put("lineProfit", item.lineProfit)
                    }
                )
            }
            return array.toString()
        }

        fun decodeLineItems(json: String): List<Map<String, Any?>> {
            if (json.isBlank()) return emptyList()
            fun safeFinite(raw: Double): Double = if (raw.isFinite()) raw else 0.0
            return try {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        add(
                            mapOf(
                                "productId" to obj.optString("productId", ""),
                                "name" to obj.optString("name", "Item"),
                                "unitType" to obj.optString("unitType", "PACK"),
                                "quantityLabel" to obj.optString("quantityLabel", ""),
                                "quantityUnits" to safeFinite(obj.optDouble("quantityUnits", 0.0)).coerceAtLeast(0.0),
                                "unitPrice" to safeFinite(obj.optDouble("unitPrice", 0.0)).coerceAtLeast(0.0),
                                "costPrice" to safeFinite(obj.optDouble("costPrice", 0.0)).coerceAtLeast(0.0),
                                "originalLineTotal" to safeFinite(obj.optDouble("originalLineTotal", 0.0)).coerceAtLeast(0.0),
                                "discountedLineTotal" to safeFinite(obj.optDouble("discountedLineTotal", 0.0)).coerceAtLeast(0.0),
                                "lineProfit" to safeFinite(obj.optDouble("lineProfit", 0.0))
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

@Entity(tableName = "local_audit_logs")
data class LocalAuditLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val eventType: String,
    val title: String,
    val details: String,
    val amount: Double,
    val refId: String,
    val createdAtMillis: Long
) {
    fun toDomain(): AuditLog = AuditLog(
        id = id,
        userId = userId,
        eventType = eventType,
        title = title,
        details = details,
        amount = amount,
        refId = refId,
        createdAt = Timestamp(Date(createdAtMillis))
    )
}

@Dao
interface KiranaDao {
    @Query("SELECT * FROM local_products WHERE userId = :userId ORDER BY name COLLATE NOCASE ASC")
    fun observeProducts(userId: String): Flow<List<LocalProductEntity>>

    @Query("SELECT COUNT(*) FROM local_products WHERE userId = :userId")
    suspend fun getProductCount(userId: String): Int

    @Query("SELECT * FROM local_products WHERE id = :productId AND userId = :userId LIMIT 1")
    suspend fun getProductById(userId: String, productId: String): LocalProductEntity?

    @Query("SELECT * FROM local_products WHERE userId = :userId AND LOWER(TRIM(barcode)) = LOWER(TRIM(:barcode)) LIMIT 1")
    suspend fun findByBarcodeIgnoreCase(userId: String, barcode: String): LocalProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: LocalProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<LocalProductEntity>)

    @Query("DELETE FROM local_products WHERE id = :productId AND userId = :userId")
    suspend fun deleteProductById(userId: String, productId: String)

    @Query("UPDATE local_products SET stockQty = :newStock, updatedAtMillis = :updatedAt WHERE id = :productId AND userId = :userId")
    suspend fun updateStock(userId: String, productId: String, newStock: Double, updatedAt: Long)

    @Query("UPDATE local_products SET stockQty = MAX(0.0, ROUND((stockQty - :soldQty) * 100.0) / 100.0), updatedAtMillis = :updatedAt WHERE id = :productId AND userId = :userId")
    suspend fun decrementStockAtomic(userId: String, productId: String, soldQty: Double, updatedAt: Long)

    @Query("UPDATE local_products SET stockQty = ROUND((stockQty + :addedQty) * 100.0) / 100.0, updatedAtMillis = :updatedAt WHERE id = :productId AND userId = :userId")
    suspend fun incrementStockAtomic(userId: String, productId: String, addedQty: Double, updatedAt: Long)

    @Query("SELECT * FROM local_bills WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeBills(userId: String): Flow<List<LocalBillEntity>>

    @Query("SELECT billNumber FROM local_bills WHERE userId = :userId")
    suspend fun getAllBillNumbersForUser(userId: String): List<String>

    @Query("DELETE FROM local_bills WHERE id = :billId AND userId = :userId")
    suspend fun deleteBillById(userId: String, billId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBill(bill: LocalBillEntity)

    @Query("SELECT * FROM local_audit_logs WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 200")
    fun observeLogs(userId: String): Flow<List<LocalAuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: LocalAuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<LocalAuditLogEntity>)

    @Transaction
    suspend fun saveProductWithAudit(product: LocalProductEntity, log: LocalAuditLogEntity) {
        upsertProduct(product)
        insertLog(log)
    }

    @Transaction
    suspend fun deleteProductWithAudit(userId: String, productId: String, log: LocalAuditLogEntity) {
        deleteProductById(userId, productId)
        insertLog(log)
    }

    @Transaction
    suspend fun seedProductsWithAudit(products: List<LocalProductEntity>, log: LocalAuditLogEntity) {
        upsertProducts(products)
        insertLog(log)
    }

    @Transaction
    suspend fun finalizeBillTransaction(
        bill: LocalBillEntity,
        stockDeductions: Map<String, Double>,
        logs: List<LocalAuditLogEntity>,
        nowMillis: Long
    ) {
        insertBill(bill)
        stockDeductions.forEach { (productId, soldQty) ->
            if (soldQty > 0.0) {
                decrementStockAtomic(bill.userId, productId, soldQty, nowMillis)
            }
        }
        insertLogs(logs)
    }

    @Transaction
    suspend fun refundBillTransaction(
        userId: String,
        billId: String,
        stockRestores: Map<String, Double>,
        log: LocalAuditLogEntity,
        nowMillis: Long
    ) {
        deleteBillById(userId, billId)
        stockRestores.forEach { (productId, restoreQty) ->
            if (restoreQty > 0.0) {
                incrementStockAtomic(userId, productId, restoreQty, nowMillis)
            }
        }
        insertLog(log)
    }

    @Query("SELECT * FROM local_bills WHERE id = :billId AND userId = :userId LIMIT 1")
    suspend fun getBillById(userId: String, billId: String): LocalBillEntity?

    @Query("UPDATE local_bills SET paymentMethod = :newPaymentMethod WHERE id = :billId AND userId = :userId AND paymentMethod = 'UDHAAR'")
    suspend fun updateBillPaymentMethodIfUdhaar(userId: String, billId: String, newPaymentMethod: String): Int

    @Transaction
    suspend fun restoreProductWithAudit(product: LocalProductEntity, log: LocalAuditLogEntity) {
        upsertProduct(product)
        insertLog(log)
    }

    @Transaction
    suspend fun settleUdhaarBillTransaction(
        userId: String,
        billId: String,
        settledViaMethod: String,
        log: LocalAuditLogEntity
    ): Boolean {
        val updatedRows = updateBillPaymentMethodIfUdhaar(userId, billId, settledViaMethod)
        if (updatedRows > 0) {
            insertLog(log)
            return true
        }
        return false
    }

    @Transaction
    suspend fun settleCustomerUdhaarBillsTransaction(
        userId: String,
        billIds: List<String>,
        settledViaMethod: String,
        logsByBillId: Map<String, LocalAuditLogEntity>
    ): Int {
        var settledCount = 0
        for (billId in billIds) {
            val updatedRows = updateBillPaymentMethodIfUdhaar(userId, billId, settledViaMethod)
            if (updatedRows > 0) {
                logsByBillId[billId]?.let { insertLog(it) }
                settledCount++
            }
        }
        return settledCount
    }

    @Query("SELECT COUNT(*) FROM local_bills WHERE userId = :userId")
    suspend fun getBillCount(userId: String): Int

    @Query("SELECT * FROM local_products WHERE userId = :userId ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllProductsForUser(userId: String): List<LocalProductEntity>

    @Query("SELECT * FROM local_bills WHERE userId = :userId ORDER BY createdAtMillis DESC")
    suspend fun getAllBillsForUser(userId: String): List<LocalBillEntity>

    @Query("SELECT * FROM local_audit_logs WHERE userId = :userId ORDER BY createdAtMillis DESC")
    suspend fun getAllLogsForUser(userId: String): List<LocalAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBills(bills: List<LocalBillEntity>)

    @Transaction
    suspend fun restoreAllSnapshot(
        products: List<LocalProductEntity>,
        bills: List<LocalBillEntity>,
        logs: List<LocalAuditLogEntity>
    ) {
        if (products.isNotEmpty()) upsertProducts(products)
        if (bills.isNotEmpty()) insertBills(bills)
        if (logs.isNotEmpty()) insertLogs(logs)
    }

    @Query("UPDATE local_products SET userId = :toUserId WHERE userId = :fromUserId AND id IN (:productIds)")
    suspend fun reassignProductsByIds(fromUserId: String, toUserId: String, productIds: List<String>)

    @Query("UPDATE local_bills SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun reassignBillsUser(fromUserId: String, toUserId: String)

    @Query("UPDATE local_audit_logs SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun reassignLogsUser(fromUserId: String, toUserId: String)

    @Transaction
    suspend fun migrateUserRecords(
        fromUserId: String,
        toUserId: String,
        productIdsToMove: List<String>,
        migrationLog: LocalAuditLogEntity
    ) {
        if (productIdsToMove.isNotEmpty()) {
            productIdsToMove.chunked(500).forEach { chunk ->
                reassignProductsByIds(fromUserId, toUserId, chunk)
            }
        }
        reassignBillsUser(fromUserId, toUserId)
        reassignLogsUser(fromUserId, toUserId)
        insertLog(migrationLog)
    }

    @Query("DELETE FROM local_products WHERE userId = :userId")
    suspend fun deleteAllProductsForUser(userId: String)

    @Query("DELETE FROM local_bills WHERE userId = :userId")
    suspend fun deleteAllBillsForUser(userId: String)

    @Query("DELETE FROM local_audit_logs WHERE userId = :userId")
    suspend fun deleteAllLogsForUser(userId: String)

    @Transaction
    suspend fun clearAllUserData(userId: String) {
        deleteAllProductsForUser(userId)
        deleteAllBillsForUser(userId)
        deleteAllLogsForUser(userId)
    }
}

@Database(
    entities = [
        LocalProductEntity::class,
        LocalBillEntity::class,
        LocalAuditLogEntity::class,
        KhataCustomerEntity::class,
        KhataTransactionEntity::class,
        MoneyLedgerEntryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class KiranaDatabase : RoomDatabase() {
    abstract fun kiranaDao(): KiranaDao
    abstract fun hisabDao(): HisabDao

    companion object {
        @Volatile
        private var INSTANCE: KiranaDatabase? = null

        fun getInstance(context: Context): KiranaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KiranaDatabase::class.java,
                    "kiranaflow_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
