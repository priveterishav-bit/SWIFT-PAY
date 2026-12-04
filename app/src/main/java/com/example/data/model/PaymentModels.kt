package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TxType(val label: String) {
    PAYMENT("QR / UPI"),
    CONTACT("Contacts"),
    BANK_TRANSFER("Bank Transfer"),
    SELF_TRANSFER("Self Transfer");

    companion object {
        fun fromRaw(raw: String): TxType =
            entries.firstOrNull { it.name == raw } ?: PAYMENT
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AuthSession {
    data object Loading : AuthSession
    data object Unauthenticated : AuthSession
    data class Google(
        val uid: String,
        val displayName: String,
        val email: String
    ) : AuthSession
    data class MobileSandbox(
        val phone: String,
        val displayName: String
    ) : AuthSession
}

@Keep
@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bankName: String = "HDFC Bank",
    val maskedAccount: String = "•••• 4821",
    val upiId: String = "user@okhdfcbank",
    val holderName: String = "PayPulse User",
    val phoneNumber: String = "",
    val balancePaise: Long = 10_000_000L, // ₹1,00,000.00
    val upiPin: String = "1234",
    val primary: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UpiTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recipientName: String = "",
    val recipientBankingName: String = "",
    val recipientUpiId: String = "",
    val recipientBankName: String = "",
    val senderName: String = "",
    val senderBankName: String = "",
    val senderMaskedAccount: String = "",
    val amountPaise: Long = 0L,
    val note: String? = null,
    val utrNumber: String = "",
    val txType: String = TxType.PAYMENT.name,
    val status: String = "SUCCESS",
    val direction: String = "DEBIT",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class UpiRecipient(
    val displayName: String,
    val bankingName: String,
    val upiId: String,
    val bankName: String,
    val txType: TxType = TxType.PAYMENT,
    val prefilledAmountPaise: Long? = null,
    val prefilledNote: String? = null,
    val targetAccountId: String? = null,
    val merchantCode: String? = null,
    val currency: String = "INR"
)
