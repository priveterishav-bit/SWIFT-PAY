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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_bank_accounts")
data class LocalBankAccountEntity(
    @PrimaryKey val accountKey: String,
    val ownerPhone: String,
    val accountId: String,
    val bankName: String,
    val maskedAccount: String,
    val upiId: String,
    val holderName: String,
    val balancePaise: Long,
    val upiPin: String,
    val primary: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "local_transactions")
data class LocalTransactionEntity(
    @PrimaryKey val id: String,
    val ownerPhone: String,
    val recipientName: String,
    val recipientBankingName: String,
    val recipientUpiId: String,
    val recipientBankName: String,
    val senderName: String,
    val senderBankName: String,
    val senderMaskedAccount: String,
    val amountPaise: Long,
    val note: String?,
    val utrNumber: String,
    val txType: String,
    val status: String,
    val direction: String,
    val createdAtMillis: Long
)

@Dao
interface LocalBankDao {

    @Query("SELECT * FROM local_bank_accounts WHERE ownerPhone = :ownerPhone ORDER BY `primary` DESC, createdAtMillis ASC")
    fun observeAccounts(ownerPhone: String): Flow<List<LocalBankAccountEntity>>

    @Query("SELECT * FROM local_bank_accounts WHERE accountKey = :accountKey LIMIT 1")
    suspend fun getAccount(accountKey: String): LocalBankAccountEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountIfAbsent(account: LocalBankAccountEntity)

    @Query("UPDATE local_bank_accounts SET balancePaise = :newBalancePaise, updatedAtMillis = :updatedAtMillis WHERE accountKey = :accountKey")
    suspend fun updateBalance(accountKey: String, newBalancePaise: Long, updatedAtMillis: Long)

    @Query("UPDATE local_bank_accounts SET upiPin = :newPin, updatedAtMillis = :updatedAtMillis WHERE ownerPhone = :ownerPhone")
    suspend fun updatePinForOwner(ownerPhone: String, newPin: String, updatedAtMillis: Long)

    @Query("SELECT * FROM local_transactions WHERE ownerPhone = :ownerPhone ORDER BY createdAtMillis DESC")
    fun observeTransactions(ownerPhone: String): Flow<List<LocalTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: LocalTransactionEntity)

    @Transaction
    suspend fun executeAtomicPayment(
        sourceAccountKey: String,
        targetAccountKey: String?,
        amountPaise: Long,
        defaultRefillPaise: Long,
        tx: LocalTransactionEntity
    ): Boolean {
        val source = getAccount(sourceAccountKey)
            ?: throw IllegalStateException("Source account not found")
        if (amountPaise > defaultRefillPaise && source.balancePaise < amountPaise) {
            throw IllegalStateException("Max single transfer is ₹1,00,000.00")
        }
        var wasRefilled = false
        val effectiveBalance = if (source.balancePaise < amountPaise) {
            wasRefilled = true
            maxOf(source.balancePaise, defaultRefillPaise)
        } else {
            source.balancePaise
        }
        var finalSourceBalance = (effectiveBalance - amountPaise).coerceAtLeast(0L)
        if (finalSourceBalance == 0L) {
            finalSourceBalance = defaultRefillPaise
            wasRefilled = true
        }

        val now = System.currentTimeMillis()
        updateBalance(sourceAccountKey, finalSourceBalance, now)
        if (targetAccountKey != null) {
            val target = getAccount(targetAccountKey)
                ?: throw IllegalStateException("Target account not found")
            updateBalance(targetAccountKey, target.balancePaise + amountPaise, now)
        }
        insertTransaction(tx)
        return wasRefilled
    }

    @Transaction
    suspend fun executeAtomicIncomingCredit(
        targetAccountKey: String,
        amountPaise: Long,
        tx: LocalTransactionEntity
    ) {
        val target = getAccount(targetAccountKey)
            ?: throw IllegalStateException("Target account not found")
        val now = System.currentTimeMillis()
        updateBalance(targetAccountKey, target.balancePaise + amountPaise, now)
        insertTransaction(tx)
    }

    @Transaction
    suspend fun refillAccountBalance(accountKey: String, targetBalancePaise: Long) {
        val target = getAccount(accountKey)
            ?: throw IllegalStateException("Account not found")
        val next = maxOf(target.balancePaise, targetBalancePaise)
        updateBalance(accountKey, next, System.currentTimeMillis())
    }
}

@Database(
    entities = [LocalBankAccountEntity::class, LocalTransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PayPulseDatabase : RoomDatabase() {
    abstract fun localBankDao(): LocalBankDao

    companion object {
        @Volatile
        private var INSTANCE: PayPulseDatabase? = null

        fun getInstance(context: Context): PayPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PayPulseDatabase::class.java,
                    "paypulse_sandbox.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
