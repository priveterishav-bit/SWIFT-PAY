package com.example.data.repository

import com.example.data.local.LocalBankAccountEntity
import com.example.data.local.LocalBankDao
import com.example.data.local.LocalTransactionEntity
import com.example.data.model.BankAccount
import com.example.data.model.TxType
import com.example.data.model.UpiRecipient
import com.example.data.model.UpiTransaction
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.util.IndianFormatters
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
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

data class PaymentExecutionOutcome(
    val transaction: UpiTransaction,
    val autoRefilledToDefault: Boolean
)

interface PaymentRepository {
    fun observeAccounts(): Flow<List<BankAccount>>
    fun observeTransactions(): Flow<List<UpiTransaction>>
    suspend fun initializeAccountsIfNeeded(
        holderName: String,
        phoneNumber: String,
        upiHandlePrefix: String
    ): Result<Unit>
    suspend fun executePayment(
        sourceAccountId: String,
        recipient: UpiRecipient,
        amountPaise: Long,
        note: String?
    ): Result<PaymentExecutionOutcome>
    suspend fun simulateIncomingPayment(
        targetAccountId: String,
        senderName: String,
        senderUpiId: String,
        senderBankName: String,
        amountPaise: Long,
        note: String?
    ): Result<UpiTransaction>
    suspend fun refillAccountToDefault(accountId: String): Result<Long>
    suspend fun updateUpiPin(newPin: String): Result<Unit>
}

class FirestorePaymentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val userId: String
) : PaymentRepository {

    companion object {
        const val PRIMARY_ACCOUNT_ID = "hdfc_primary"
        const val SECONDARY_ACCOUNT_ID = "sbi_secondary"
        const val STARTING_BALANCE_PAISE = 10_000_000L // ₹1,00,000.00
    }

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == userId) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    override fun observeAccounts(): Flow<List<BankAccount>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/accounts"
        emitAll(
            db.collection("users").document(uid).collection("accounts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BankAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<BankAccount> { it.primary }.thenBy { it.bankName })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeTransactions(): Flow<List<UpiTransaction>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UpiTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun initializeAccountsIfNeeded(
        holderName: String,
        phoneNumber: String,
        upiHandlePrefix: String
    ): Result<Unit> {
        var path = "users/$userId/accounts/$PRIMARY_ACCOUNT_ID"
        return try {
            val uid = requireUserId()
            val accountsCol = db.collection("users").document(uid).collection("accounts")
            val primaryRef = accountsCol.document(PRIMARY_ACCOUNT_ID)
            val secondaryRef = accountsCol.document(SECONDARY_ACCOUNT_ID)
            path = primaryRef.path

            val sanitizedName = holderName.trim().ifBlank { "PayPulse User" }.take(80)
            val sanitizedHandle = upiHandlePrefix
                .lowercase()
                .replace(Regex("[^a-z0-9._-]"), "")
                .ifBlank { "paypulse.user" }
                .take(40)
            val sanitizedPhone = phoneNumber.trim().take(20)

            val primarySnap = primaryRef.get().await()
            if (!primarySnap.exists()) {
                val primaryPayload = mapOf(
                    "userId" to uid,
                    "bankName" to "HDFC Bank",
                    "maskedAccount" to "•••• 4821",
                    "upiId" to "$sanitizedHandle@okhdfcbank",
                    "holderName" to sanitizedName,
                    "phoneNumber" to sanitizedPhone,
                    "balancePaise" to STARTING_BALANCE_PAISE,
                    "upiPin" to "1234",
                    "primary" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                primaryRef.set(primaryPayload).await()
            }

            val secondarySnap = secondaryRef.get().await()
            if (!secondarySnap.exists()) {
                val secondaryPayload = mapOf(
                    "userId" to uid,
                    "bankName" to "State Bank of India",
                    "maskedAccount" to "•••• 9104",
                    "upiId" to "$sanitizedHandle@oksbi",
                    "holderName" to sanitizedName,
                    "phoneNumber" to sanitizedPhone,
                    "balancePaise" to 0L,
                    "upiPin" to "1234",
                    "primary" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                secondaryRef.set(secondaryPayload).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun executePayment(
        sourceAccountId: String,
        recipient: UpiRecipient,
        amountPaise: Long,
        note: String?
    ): Result<PaymentExecutionOutcome> {
        var path = "users/$userId/transactions"
        return try {
            val uid = requireUserId()
            require(sourceAccountId.isNotBlank()) { "Source account is required" }
            require(amountPaise in 1L..10_000_000_000L) { "Invalid transaction amount" }

            val accountsCol = db.collection("users").document(uid).collection("accounts")
            val sourceRef = accountsCol.document(sourceAccountId)
            val targetRef = recipient.targetAccountId
                ?.takeIf { it.isNotBlank() && it != sourceAccountId }
                ?.let { accountsCol.document(it) }
            val txRef = db.collection("users").document(uid).collection("transactions").document()
            path = txRef.path

            val utr = IndianFormatters.generateUtrNumber()
            val cleanNote = note?.trim()?.take(140)?.takeIf { it.isNotEmpty() }
            val safeRecipientName = recipient.displayName.trim().ifBlank { "UPI Recipient" }.take(80)
            val safeBankingName = recipient.bankingName.trim().ifBlank { safeRecipientName.uppercase() }.take(80)
            val safeRecipientUpi = recipient.upiId.trim().ifBlank { "merchant@upi" }.take(100)
            val safeRecipientBank = recipient.bankName.trim().ifBlank { "NPCI UPI" }.take(60)

            val outcome = db.runTransaction { txn ->
                val sourceSnap = txn.get(sourceRef)
                val currentBalance = sourceSnap.getLong("balancePaise")
                    ?: throw IllegalStateException("Linked bank account not found.")
                if (amountPaise > STARTING_BALANCE_PAISE && currentBalance < amountPaise) {
                    throw IllegalStateException("Max single transfer is ₹1,00,000.00.")
                }

                var wasAutoRefilled = false
                val effectiveBalance = if (currentBalance < amountPaise) {
                    wasAutoRefilled = true
                    maxOf(currentBalance, STARTING_BALANCE_PAISE)
                } else {
                    currentBalance
                }
                var nextSourceBalance = (effectiveBalance - amountPaise).coerceAtLeast(0L)
                if (nextSourceBalance == 0L) {
                    nextSourceBalance = STARTING_BALANCE_PAISE
                    wasAutoRefilled = true
                }

                val senderName = (sourceSnap.getString("holderName") ?: "Swift Pay User").take(80)
                val senderBankName = (sourceSnap.getString("bankName") ?: "HDFC Bank").take(60)
                val senderMaskedAccount = (sourceSnap.getString("maskedAccount") ?: "•••• 4821").take(24)

                val targetBalance = if (targetRef != null) {
                    val targetSnap = txn.get(targetRef)
                    targetSnap.getLong("balancePaise") ?: 0L
                } else {
                    0L
                }

                txn.update(
                    sourceRef,
                    mapOf(
                        "balancePaise" to nextSourceBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (targetRef != null) {
                    txn.update(
                        targetRef,
                        mapOf(
                            "balancePaise" to (targetBalance + amountPaise),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val txPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("recipientName", safeRecipientName)
                    put("recipientBankingName", safeBankingName)
                    put("recipientUpiId", safeRecipientUpi)
                    put("recipientBankName", safeRecipientBank)
                    put("senderName", senderName)
                    put("senderBankName", senderBankName)
                    put("senderMaskedAccount", senderMaskedAccount)
                    put("amountPaise", amountPaise)
                    if (cleanNote != null) put("note", cleanNote)
                    put("utrNumber", utr)
                    put("txType", recipient.txType.name)
                    put("status", "SUCCESS")
                    put("direction", "DEBIT")
                    put("createdAt", FieldValue.serverTimestamp())
                }

                txn.set(txRef, txPayload)

                PaymentExecutionOutcome(
                    transaction = UpiTransaction(
                        id = txRef.id,
                        userId = uid,
                        recipientName = safeRecipientName,
                        recipientBankingName = safeBankingName,
                        recipientUpiId = safeRecipientUpi,
                        recipientBankName = safeRecipientBank,
                        senderName = senderName,
                        senderBankName = senderBankName,
                        senderMaskedAccount = senderMaskedAccount,
                        amountPaise = amountPaise,
                        note = cleanNote,
                        utrNumber = utr,
                        txType = recipient.txType.name,
                        status = "SUCCESS",
                        direction = "DEBIT",
                        createdAt = Timestamp.now()
                    ),
                    autoRefilledToDefault = wasAutoRefilled
                )
            }.await()

            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun simulateIncomingPayment(
        targetAccountId: String,
        senderName: String,
        senderUpiId: String,
        senderBankName: String,
        amountPaise: Long,
        note: String?
    ): Result<UpiTransaction> {
        var path = "users/$userId/transactions"
        return try {
            val uid = requireUserId()
            require(targetAccountId.isNotBlank()) { "Target account is required" }
            require(amountPaise in 1L..10_000_000_000L) { "Invalid transaction amount" }

            val accountsCol = db.collection("users").document(uid).collection("accounts")
            val targetRef = accountsCol.document(targetAccountId)
            val txRef = db.collection("users").document(uid).collection("transactions").document()
            path = txRef.path

            val utr = IndianFormatters.generateUtrNumber()
            val cleanNote = note?.trim()?.take(140)?.takeIf { it.isNotEmpty() }
            val safeSenderName = senderName.trim().ifBlank { "UPI Sender" }.take(80)
            val safeSenderBank = senderBankName.trim().ifBlank { "ICICI Bank" }.take(60)
            val safeSenderUpi = senderUpiId.trim().ifBlank { "sender@okicici" }.take(100)

            val createdTx = db.runTransaction { txn ->
                val targetSnap = txn.get(targetRef)
                val currentBalance = targetSnap.getLong("balancePaise")
                    ?: throw IllegalStateException("Linked bank account not found.")
                val nextBalance = currentBalance + amountPaise
                if (nextBalance > 10_000_000_000L) {
                    throw IllegalStateException("Prototype account balance cap reached.")
                }

                val holderName = (targetSnap.getString("holderName") ?: "Swift Pay User").take(80)
                val targetBankName = (targetSnap.getString("bankName") ?: "HDFC Bank").take(60)
                val targetUpiId = (targetSnap.getString("upiId") ?: "user@okhdfcbank").take(100)
                val senderMaskedAccount = "•••• 7312"

                txn.update(
                    targetRef,
                    mapOf(
                        "balancePaise" to nextBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val txPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("recipientName", holderName)
                    put("recipientBankingName", holderName.uppercase().take(80))
                    put("recipientUpiId", targetUpiId)
                    put("recipientBankName", targetBankName)
                    put("senderName", safeSenderName)
                    put("senderBankName", safeSenderBank)
                    put("senderMaskedAccount", senderMaskedAccount)
                    put("amountPaise", amountPaise)
                    if (cleanNote != null) put("note", cleanNote)
                    put("utrNumber", utr)
                    put("txType", TxType.PAYMENT.name)
                    put("status", "SUCCESS")
                    put("direction", "CREDIT")
                    put("createdAt", FieldValue.serverTimestamp())
                }

                txn.set(txRef, txPayload)

                UpiTransaction(
                    id = txRef.id,
                    userId = uid,
                    recipientName = holderName,
                    recipientBankingName = holderName.uppercase().take(80),
                    recipientUpiId = targetUpiId,
                    recipientBankName = targetBankName,
                    senderName = safeSenderName,
                    senderBankName = safeSenderBank,
                    senderMaskedAccount = senderMaskedAccount,
                    amountPaise = amountPaise,
                    note = cleanNote ?: "From $safeSenderUpi",
                    utrNumber = utr,
                    txType = TxType.PAYMENT.name,
                    status = "SUCCESS",
                    direction = "CREDIT",
                    createdAt = Timestamp.now()
                )
            }.await()

            Result.success(createdTx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun refillAccountToDefault(accountId: String): Result<Long> {
        var path = "users/$userId/accounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank()) { "Account ID required" }
            val ref = db.collection("users").document(uid).collection("accounts").document(accountId)
            path = ref.path
            val finalBalance = db.runTransaction { txn ->
                val snap = txn.get(ref)
                val current = snap.getLong("balancePaise") ?: 0L
                val target = maxOf(current, STARTING_BALANCE_PAISE)
                txn.update(
                    ref,
                    mapOf(
                        "balancePaise" to target,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                target
            }.await()
            Result.success(finalBalance)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateUpiPin(newPin: String): Result<Unit> {
        var path = "users/$userId/accounts/$PRIMARY_ACCOUNT_ID"
        return try {
            val uid = requireUserId()
            require(newPin.matches(Regex("^[0-9]{4,6}$"))) { "PIN must be 4 or 6 digits" }
            val accountsCol = db.collection("users").document(uid).collection("accounts")
            val primaryRef = accountsCol.document(PRIMARY_ACCOUNT_ID)
            val secondaryRef = accountsCol.document(SECONDARY_ACCOUNT_ID)
            path = primaryRef.path

            primaryRef.update(
                mapOf("upiPin" to newPin, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            if (secondaryRef.get().await().exists()) {
                secondaryRef.update(
                    mapOf("upiPin" to newPin, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}

class RoomPaymentRepository(
    private val dao: LocalBankDao,
    private val ownerPhone: String
) : PaymentRepository {

    companion object {
        const val PRIMARY_ACCOUNT_ID = "hdfc_primary"
        const val SECONDARY_ACCOUNT_ID = "sbi_secondary"
        const val STARTING_BALANCE_PAISE = 10_000_000L // ₹1,00,000.00
    }

    private fun accountKey(accountId: String) = "${ownerPhone}_$accountId"

    override fun observeAccounts(): Flow<List<BankAccount>> {
        return dao.observeAccounts(ownerPhone).map { list ->
            list.map { entity ->
                BankAccount(
                    id = entity.accountId,
                    userId = entity.ownerPhone,
                    bankName = entity.bankName,
                    maskedAccount = entity.maskedAccount,
                    upiId = entity.upiId,
                    holderName = entity.holderName,
                    phoneNumber = entity.ownerPhone,
                    balancePaise = entity.balancePaise,
                    upiPin = entity.upiPin,
                    primary = entity.primary,
                    createdAt = Timestamp(Date(entity.createdAtMillis)),
                    updatedAt = Timestamp(Date(entity.updatedAtMillis))
                )
            }
        }
    }

    override fun observeTransactions(): Flow<List<UpiTransaction>> {
        return dao.observeTransactions(ownerPhone).map { list ->
            list.map { entity ->
                UpiTransaction(
                    id = entity.id,
                    userId = entity.ownerPhone,
                    recipientName = entity.recipientName,
                    recipientBankingName = entity.recipientBankingName,
                    recipientUpiId = entity.recipientUpiId,
                    recipientBankName = entity.recipientBankName,
                    senderName = entity.senderName,
                    senderBankName = entity.senderBankName,
                    senderMaskedAccount = entity.senderMaskedAccount,
                    amountPaise = entity.amountPaise,
                    note = entity.note,
                    utrNumber = entity.utrNumber,
                    txType = entity.txType,
                    status = entity.status,
                    direction = entity.direction,
                    createdAt = Timestamp(Date(entity.createdAtMillis))
                )
            }
        }
    }

    override suspend fun initializeAccountsIfNeeded(
        holderName: String,
        phoneNumber: String,
        upiHandlePrefix: String
    ): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val sanitizedName = holderName.trim().ifBlank { "PayPulse User" }
            val handle = upiHandlePrefix.lowercase().replace(Regex("[^a-z0-9._-]"), "").ifBlank { ownerPhone }

            dao.insertAccountIfAbsent(
                LocalBankAccountEntity(
                    accountKey = accountKey(PRIMARY_ACCOUNT_ID),
                    ownerPhone = ownerPhone,
                    accountId = PRIMARY_ACCOUNT_ID,
                    bankName = "HDFC Bank",
                    maskedAccount = "•••• 4821",
                    upiId = "$handle@okhdfcbank",
                    holderName = sanitizedName,
                    balancePaise = STARTING_BALANCE_PAISE,
                    upiPin = "1234",
                    primary = true,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            dao.insertAccountIfAbsent(
                LocalBankAccountEntity(
                    accountKey = accountKey(SECONDARY_ACCOUNT_ID),
                    ownerPhone = ownerPhone,
                    accountId = SECONDARY_ACCOUNT_ID,
                    bankName = "State Bank of India",
                    maskedAccount = "•••• 9104",
                    upiId = "$handle@oksbi",
                    holderName = sanitizedName,
                    balancePaise = 0L,
                    upiPin = "1234",
                    primary = false,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun executePayment(
        sourceAccountId: String,
        recipient: UpiRecipient,
        amountPaise: Long,
        note: String?
    ): Result<PaymentExecutionOutcome> {
        return try {
            val sourceKey = accountKey(sourceAccountId)
            val source = dao.getAccount(sourceKey)
                ?: return Result.failure(IllegalStateException("Linked bank account not found."))

            val targetKey = recipient.targetAccountId
                ?.takeIf { it.isNotBlank() && it != sourceAccountId }
                ?.let { accountKey(it) }

            val now = System.currentTimeMillis()
            val txId = UUID.randomUUID().toString()
            val utr = IndianFormatters.generateUtrNumber()
            val cleanNote = note?.trim()?.take(140)?.takeIf { it.isNotEmpty() }

            val entity = LocalTransactionEntity(
                id = txId,
                ownerPhone = ownerPhone,
                recipientName = recipient.displayName,
                recipientBankingName = recipient.bankingName,
                recipientUpiId = recipient.upiId,
                recipientBankName = recipient.bankName,
                senderName = source.holderName,
                senderBankName = source.bankName,
                senderMaskedAccount = source.maskedAccount,
                amountPaise = amountPaise,
                note = cleanNote,
                utrNumber = utr,
                txType = recipient.txType.name,
                status = "SUCCESS",
                direction = "DEBIT",
                createdAtMillis = now
            )

            val wasAutoRefilled = dao.executeAtomicPayment(
                sourceAccountKey = sourceKey,
                targetAccountKey = targetKey,
                amountPaise = amountPaise,
                defaultRefillPaise = STARTING_BALANCE_PAISE,
                tx = entity
            )

            Result.success(
                PaymentExecutionOutcome(
                    transaction = UpiTransaction(
                        id = txId,
                        userId = ownerPhone,
                        recipientName = entity.recipientName,
                        recipientBankingName = entity.recipientBankingName,
                        recipientUpiId = entity.recipientUpiId,
                        recipientBankName = entity.recipientBankName,
                        senderName = entity.senderName,
                        senderBankName = entity.senderBankName,
                        senderMaskedAccount = entity.senderMaskedAccount,
                        amountPaise = amountPaise,
                        note = cleanNote,
                        utrNumber = utr,
                        txType = entity.txType,
                        status = "SUCCESS",
                        direction = "DEBIT",
                        createdAt = Timestamp(Date(now))
                    ),
                    autoRefilledToDefault = wasAutoRefilled
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun simulateIncomingPayment(
        targetAccountId: String,
        senderName: String,
        senderUpiId: String,
        senderBankName: String,
        amountPaise: Long,
        note: String?
    ): Result<UpiTransaction> {
        return try {
            require(amountPaise in 1L..10_000_000_000L) { "Invalid transaction amount" }
            val targetKey = accountKey(targetAccountId)
            val target = dao.getAccount(targetKey)
                ?: return Result.failure(IllegalStateException("Linked bank account not found."))

            val now = System.currentTimeMillis()
            val txId = UUID.randomUUID().toString()
            val utr = IndianFormatters.generateUtrNumber()
            val cleanNote = note?.trim()?.take(140)?.takeIf { it.isNotEmpty() }
            val safeSenderName = senderName.trim().ifBlank { "UPI Sender" }.take(80)
            val safeSenderBank = senderBankName.trim().ifBlank { "ICICI Bank" }.take(60)

            val entity = LocalTransactionEntity(
                id = txId,
                ownerPhone = ownerPhone,
                recipientName = target.holderName,
                recipientBankingName = target.holderName.uppercase(),
                recipientUpiId = target.upiId,
                recipientBankName = target.bankName,
                senderName = safeSenderName,
                senderBankName = safeSenderBank,
                senderMaskedAccount = "•••• 7312",
                amountPaise = amountPaise,
                note = cleanNote,
                utrNumber = utr,
                txType = TxType.PAYMENT.name,
                status = "SUCCESS",
                direction = "CREDIT",
                createdAtMillis = now
            )

            dao.executeAtomicIncomingCredit(
                targetAccountKey = targetKey,
                amountPaise = amountPaise,
                tx = entity
            )

            Result.success(
                UpiTransaction(
                    id = txId,
                    userId = ownerPhone,
                    recipientName = entity.recipientName,
                    recipientBankingName = entity.recipientBankingName,
                    recipientUpiId = entity.recipientUpiId,
                    recipientBankName = entity.recipientBankName,
                    senderName = entity.senderName,
                    senderBankName = entity.senderBankName,
                    senderMaskedAccount = entity.senderMaskedAccount,
                    amountPaise = amountPaise,
                    note = cleanNote,
                    utrNumber = utr,
                    txType = entity.txType,
                    status = "SUCCESS",
                    direction = "CREDIT",
                    createdAt = Timestamp(Date(now))
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun refillAccountToDefault(accountId: String): Result<Long> {
        return try {
            val key = accountKey(accountId)
            dao.refillAccountBalance(key, STARTING_BALANCE_PAISE)
            val updated = dao.getAccount(key)?.balancePaise ?: STARTING_BALANCE_PAISE
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateUpiPin(newPin: String): Result<Unit> {
        return try {
            require(newPin.matches(Regex("^[0-9]{4,6}$"))) { "PIN must be 4 or 6 digits" }
            dao.updatePinForOwner(ownerPhone, newPin, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
