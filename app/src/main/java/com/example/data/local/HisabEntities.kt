package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.KhataCustomer
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataTransaction
import com.example.data.model.LedgerAccount
import com.example.data.model.MoneyFlowType
import com.example.data.model.MoneyLedgerEntry
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "khata_customers",
    indices = [Index(value = ["userId"])]
)
data class KhataCustomerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val phone: String,
    val address: String,
    val notes: String,
    val nextReminderMillis: Long?,
    val reminderNote: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): KhataCustomer = KhataCustomer(
        id = id,
        userId = userId,
        name = name,
        phone = phone,
        address = address,
        notes = notes,
        nextReminderMillis = nextReminderMillis,
        reminderNote = reminderNote,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(
    tableName = "khata_transactions",
    indices = [Index(value = ["userId"]), Index(value = ["customerId"])]
)
data class KhataTransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val customerId: String,
    val type: String,
    val amount: Double,
    val reason: String,
    val serviceCategory: String,
    val account: String?,
    val cashReceived: Double,
    val changeReturned: Double,
    val billId: String?,
    val occurredAtMillis: Long,
    val reminderMillis: Long?,
    val reminderDone: Boolean,
    val notes: String
) {
    fun toDomain(): KhataTransaction = KhataTransaction(
        id = id,
        userId = userId,
        customerId = customerId,
        type = KhataEntryType.fromRaw(type),
        amount = if (amount.isFinite()) amount else 0.0,
        reason = reason,
        serviceCategory = serviceCategory,
        account = account?.takeIf { it.isNotBlank() }?.let { LedgerAccount.fromRaw(it) },
        cashReceived = if (cashReceived.isFinite()) cashReceived else 0.0,
        changeReturned = if (changeReturned.isFinite()) changeReturned else 0.0,
        billId = billId,
        occurredAtMillis = occurredAtMillis,
        reminderMillis = reminderMillis,
        reminderDone = reminderDone,
        notes = notes
    )
}

@Entity(
    tableName = "money_ledger_entries",
    indices = [Index(value = ["userId"]), Index(value = ["occurredAtMillis"])]
)
data class MoneyLedgerEntryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val flowType: String,
    val account: String,
    val targetAccount: String?,
    val amount: Double,
    val cashTendered: Double,
    val changeReturned: Double,
    val countsAsEarning: Boolean,
    val title: String,
    val notes: String,
    val customerId: String?,
    val customerName: String,
    val billId: String?,
    val occurredAtMillis: Long
) {
    fun toDomain(): MoneyLedgerEntry = MoneyLedgerEntry(
        id = id,
        userId = userId,
        flowType = MoneyFlowType.fromRaw(flowType),
        account = LedgerAccount.fromRaw(account),
        targetAccount = targetAccount?.takeIf { it.isNotBlank() }?.let { LedgerAccount.fromRaw(it) },
        amount = if (amount.isFinite()) amount else 0.0,
        cashTendered = if (cashTendered.isFinite()) cashTendered else 0.0,
        changeReturned = if (changeReturned.isFinite()) changeReturned else 0.0,
        countsAsEarning = countsAsEarning,
        title = title,
        notes = notes,
        customerId = customerId,
        customerName = customerName,
        billId = billId,
        occurredAtMillis = occurredAtMillis
    )
}

@Dao
interface HisabDao {
    // Customers
    @Query("SELECT * FROM khata_customers WHERE userId = :userId ORDER BY name COLLATE NOCASE ASC")
    fun observeCustomers(userId: String): Flow<List<KhataCustomerEntity>>

    @Query("SELECT * FROM khata_customers WHERE userId = :userId ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllCustomersForUser(userId: String): List<KhataCustomerEntity>

    @Query("SELECT * FROM khata_customers WHERE userId = :userId AND id = :customerId LIMIT 1")
    suspend fun getCustomerById(userId: String, customerId: String): KhataCustomerEntity?

    @Query("SELECT * FROM khata_customers WHERE userId = :userId AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findCustomerByName(userId: String, name: String): KhataCustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(customer: KhataCustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(customers: List<KhataCustomerEntity>)

    @Query("UPDATE khata_customers SET nextReminderMillis = :reminderMillis, reminderNote = :note, updatedAtMillis = :updatedAt WHERE userId = :userId AND id = :customerId")
    suspend fun updateCustomerReminder(
        userId: String,
        customerId: String,
        reminderMillis: Long?,
        note: String,
        updatedAt: Long
    )

    @Query("DELETE FROM khata_customers WHERE userId = :userId AND id = :customerId")
    suspend fun deleteCustomerById(userId: String, customerId: String)

    // Khata Transactions
    @Query("SELECT * FROM khata_transactions WHERE userId = :userId ORDER BY occurredAtMillis DESC")
    fun observeTransactions(userId: String): Flow<List<KhataTransactionEntity>>

    @Query("SELECT * FROM khata_transactions WHERE userId = :userId ORDER BY occurredAtMillis DESC")
    suspend fun getAllTransactionsForUser(userId: String): List<KhataTransactionEntity>

    @Query("SELECT * FROM khata_transactions WHERE userId = :userId AND id = :txId LIMIT 1")
    suspend fun getTransactionById(userId: String, txId: String): KhataTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(tx: KhataTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(txs: List<KhataTransactionEntity>)

    @Query("DELETE FROM khata_transactions WHERE userId = :userId AND id = :txId")
    suspend fun deleteTransactionById(userId: String, txId: String)

    @Query("DELETE FROM khata_transactions WHERE userId = :userId AND customerId = :customerId")
    suspend fun deleteTransactionsForCustomer(userId: String, customerId: String)

    @Query("SELECT * FROM khata_customers WHERE nextReminderMillis IS NOT NULL AND nextReminderMillis > :nowMillis")
    suspend fun getAllCustomersWithFutureReminders(nowMillis: Long): List<KhataCustomerEntity>

    @Query("SELECT * FROM khata_customers WHERE userId = :userId AND nextReminderMillis IS NOT NULL AND nextReminderMillis > :nowMillis")
    suspend fun getUserCustomersWithFutureReminders(userId: String, nowMillis: Long): List<KhataCustomerEntity>

    @Query("SELECT * FROM khata_transactions WHERE userId = :userId AND customerId = :customerId")
    suspend fun getTransactionsForCustomer(userId: String, customerId: String): List<KhataTransactionEntity>

    // Money Ledger Entries (Drawer & Bank)
    @Query("SELECT * FROM money_ledger_entries WHERE userId = :userId ORDER BY occurredAtMillis DESC")
    fun observeMoneyEntries(userId: String): Flow<List<MoneyLedgerEntryEntity>>

    @Query("SELECT * FROM money_ledger_entries WHERE userId = :userId ORDER BY occurredAtMillis DESC")
    suspend fun getAllMoneyEntriesForUser(userId: String): List<MoneyLedgerEntryEntity>

    @Query("SELECT * FROM money_ledger_entries WHERE userId = :userId AND billId = :billId")
    suspend fun getMoneyEntriesForBill(userId: String, billId: String): List<MoneyLedgerEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMoneyEntry(entry: MoneyLedgerEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMoneyEntries(entries: List<MoneyLedgerEntryEntity>)

    @Query("DELETE FROM money_ledger_entries WHERE userId = :userId AND id = :entryId")
    suspend fun deleteMoneyEntryById(userId: String, entryId: String)

    @Query("DELETE FROM money_ledger_entries WHERE userId = :userId AND billId = :billId")
    suspend fun deleteMoneyEntriesForBill(userId: String, billId: String)

    @Query("DELETE FROM khata_transactions WHERE userId = :userId AND billId = :billId")
    suspend fun deleteTransactionsForBill(userId: String, billId: String)

    // Compound transactions
    @Transaction
    suspend fun deleteTransactionWithLinkedMoney(userId: String, txId: String, linkedMoneyIds: List<String>) {
        deleteTransactionById(userId, txId)
        linkedMoneyIds.forEach { moneyId ->
            deleteMoneyEntryById(userId, moneyId)
        }
    }

    @Transaction
    suspend fun deleteMoneyEntriesByIds(userId: String, entryIds: List<String>) {
        entryIds.forEach { entryId ->
            deleteMoneyEntryById(userId, entryId)
        }
    }

    @Transaction
    suspend fun deleteCustomerCascade(userId: String, customerId: String) {
        deleteTransactionsForCustomer(userId, customerId)
        deleteCustomerById(userId, customerId)
    }

    @Transaction
    suspend fun recordDebtWithOptionalCashOut(
        tx: KhataTransactionEntity,
        moneyEntry: MoneyLedgerEntryEntity?,
        reminderMillis: Long?,
        reminderNote: String,
        updatedAt: Long
    ) {
        upsertTransaction(tx)
        if (moneyEntry != null) {
            upsertMoneyEntry(moneyEntry)
        }
        if (reminderMillis != null) {
            updateCustomerReminder(
                userId = tx.userId,
                customerId = tx.customerId,
                reminderMillis = reminderMillis,
                note = reminderNote,
                updatedAt = updatedAt
            )
        }
    }

    @Transaction
    suspend fun recordPaymentWithMoneyIn(
        tx: KhataTransactionEntity,
        moneyEntry: MoneyLedgerEntryEntity,
        clearReminder: Boolean,
        updatedAt: Long
    ) {
        upsertTransaction(tx)
        upsertMoneyEntry(moneyEntry)
        if (clearReminder) {
            updateCustomerReminder(
                userId = tx.userId,
                customerId = tx.customerId,
                reminderMillis = null,
                note = "",
                updatedAt = updatedAt
            )
        }
    }

    // Migration & Cleanup
    @Query("UPDATE khata_customers SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun reassignCustomersUser(fromUserId: String, toUserId: String)

    @Query("UPDATE khata_transactions SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun reassignTransactionsUser(fromUserId: String, toUserId: String)

    @Query("UPDATE money_ledger_entries SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun reassignMoneyEntriesUser(fromUserId: String, toUserId: String)

    @Transaction
    suspend fun migrateUserHisabData(fromUserId: String, toUserId: String) {
        reassignCustomersUser(fromUserId, toUserId)
        reassignTransactionsUser(fromUserId, toUserId)
        reassignMoneyEntriesUser(fromUserId, toUserId)
    }

    @Query("DELETE FROM khata_customers WHERE userId = :userId")
    suspend fun deleteAllCustomersForUser(userId: String)

    @Query("DELETE FROM khata_transactions WHERE userId = :userId")
    suspend fun deleteAllTransactionsForUser(userId: String)

    @Query("DELETE FROM money_ledger_entries WHERE userId = :userId")
    suspend fun deleteAllMoneyEntriesForUser(userId: String)

    @Transaction
    suspend fun clearAllUserHisabData(userId: String) {
        deleteAllTransactionsForUser(userId)
        deleteAllCustomersForUser(userId)
        deleteAllMoneyEntriesForUser(userId)
    }

    @Transaction
    suspend fun restoreAllHisabSnapshot(
        customers: List<KhataCustomerEntity>,
        transactions: List<KhataTransactionEntity>,
        moneyEntries: List<MoneyLedgerEntryEntity>
    ) {
        if (customers.isNotEmpty()) upsertCustomers(customers)
        if (transactions.isNotEmpty()) upsertTransactions(transactions)
        if (moneyEntries.isNotEmpty()) upsertMoneyEntries(moneyEntries)
    }
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `khata_customers` (
                `id` TEXT NOT NULL,
                `userId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `phone` TEXT NOT NULL,
                `address` TEXT NOT NULL,
                `notes` TEXT NOT NULL,
                `nextReminderMillis` INTEGER,
                `reminderNote` TEXT NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_khata_customers_userId` ON `khata_customers` (`userId`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `khata_transactions` (
                `id` TEXT NOT NULL,
                `userId` TEXT NOT NULL,
                `customerId` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `amount` REAL NOT NULL,
                `reason` TEXT NOT NULL,
                `serviceCategory` TEXT NOT NULL,
                `account` TEXT,
                `cashReceived` REAL NOT NULL,
                `changeReturned` REAL NOT NULL,
                `billId` TEXT,
                `occurredAtMillis` INTEGER NOT NULL,
                `reminderMillis` INTEGER,
                `reminderDone` INTEGER NOT NULL,
                `notes` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_khata_transactions_userId` ON `khata_transactions` (`userId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_khata_transactions_customerId` ON `khata_transactions` (`customerId`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `money_ledger_entries` (
                `id` TEXT NOT NULL,
                `userId` TEXT NOT NULL,
                `flowType` TEXT NOT NULL,
                `account` TEXT NOT NULL,
                `targetAccount` TEXT,
                `amount` REAL NOT NULL,
                `cashTendered` REAL NOT NULL,
                `changeReturned` REAL NOT NULL,
                `countsAsEarning` INTEGER NOT NULL,
                `title` TEXT NOT NULL,
                `notes` TEXT NOT NULL,
                `customerId` TEXT,
                `customerName` TEXT NOT NULL,
                `billId` TEXT,
                `occurredAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_ledger_entries_userId` ON `money_ledger_entries` (`userId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_ledger_entries_occurredAtMillis` ON `money_ledger_entries` (`occurredAtMillis`)")
    }
}
