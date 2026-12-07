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
                                "quantityUnits" to obj.optDouble("quantityUnits", 0.0),
                                "unitPrice" to obj.optDouble("unitPrice", 0.0),
                                "costPrice" to obj.optDouble("costPrice", 0.0),
                                "originalLineTotal" to obj.optDouble("originalLineTotal", 0.0),
                                "discountedLineTotal" to obj.optDouble("discountedLineTotal", 0.0),
                                "lineProfit" to obj.optDouble("lineProfit", 0.0)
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: LocalProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<LocalProductEntity>)

    @Query("DELETE FROM local_products WHERE id = :productId AND userId = :userId")
    suspend fun deleteProductById(userId: String, productId: String)

    @Query("UPDATE local_products SET stockQty = :newStock, updatedAtMillis = :updatedAt WHERE id = :productId AND userId = :userId")
    suspend fun updateStock(userId: String, productId: String, newStock: Double, updatedAt: Long)

    @Query("SELECT * FROM local_bills WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeBills(userId: String): Flow<List<LocalBillEntity>>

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
        stockUpdates: Map<String, Double>,
        logs: List<LocalAuditLogEntity>,
        nowMillis: Long
    ) {
        insertBill(bill)
        stockUpdates.forEach { (productId, newStock) ->
            updateStock(bill.userId, productId, newStock, nowMillis)
        }
        insertLogs(logs)
    }

    @Query("UPDATE local_bills SET paymentMethod = :newPaymentMethod WHERE id = :billId AND userId = :userId")
    suspend fun updateBillPaymentMethod(userId: String, billId: String, newPaymentMethod: String)

    @Transaction
    suspend fun settleUdhaarBillTransaction(
        userId: String,
        billId: String,
        settledViaMethod: String,
        log: LocalAuditLogEntity
    ) {
        updateBillPaymentMethod(userId, billId, settledViaMethod)
        insertLog(log)
    }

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
        LocalAuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KiranaDatabase : RoomDatabase() {
    abstract fun kiranaDao(): KiranaDao

    companion object {
        @Volatile
        private var INSTANCE: KiranaDatabase? = null

        fun getInstance(context: Context): KiranaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KiranaDatabase::class.java,
                    "kiranaflow_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
