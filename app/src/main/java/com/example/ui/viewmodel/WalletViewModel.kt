package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BankAccount
import com.example.data.model.UiState
import com.example.data.model.UpiRecipient
import com.example.data.model.UpiTransaction
import com.example.data.repository.PaymentRepository
import com.example.util.SoundEffects
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

sealed interface PinActionMode {
    data class Payment(
        val recipient: UpiRecipient,
        val sourceAccount: BankAccount,
        val amountPaise: Long,
        val note: String?
    ) : PinActionMode

    data class CheckBalance(
        val account: BankAccount
    ) : PinActionMode
}

class WalletViewModel(
    private val repository: PaymentRepository,
    private val holderName: String,
    private val phoneNumber: String,
    private val upiHandlePrefix: String,
    private val isSoundMuted: () -> Boolean = { false }
) : ViewModel() {

    val accountsState: StateFlow<UiState<List<BankAccount>>> = repository.observeAccounts()
        .map<List<BankAccount>, UiState<List<BankAccount>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing accounts", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load bank accounts"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val transactionsState: StateFlow<UiState<List<UpiTransaction>>> = repository.observeTransactions()
        .map<List<UpiTransaction>, UiState<List<UpiTransaction>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing transactions", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load transaction history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _selectedRecipient = MutableStateFlow<UpiRecipient?>(null)
    val selectedRecipient: StateFlow<UpiRecipient?> = _selectedRecipient.asStateFlow()

    private val _pinActionMode = MutableStateFlow<PinActionMode?>(null)
    val pinActionMode: StateFlow<PinActionMode?> = _pinActionMode.asStateFlow()

    private val _activeReceipt = MutableStateFlow<UpiTransaction?>(null)
    val activeReceipt: StateFlow<UpiTransaction?> = _activeReceipt.asStateFlow()

    private val _revealedBalanceAccountIds = MutableStateFlow<Set<String>>(emptySet())
    val revealedBalanceAccountIds: StateFlow<Set<String>> = _revealedBalanceAccountIds.asStateFlow()

    private val _isProcessingPayment = MutableStateFlow(false)
    val isProcessingPayment: StateFlow<Boolean> = _isProcessingPayment.asStateFlow()

    private val _isSimulatingIncoming = MutableStateFlow(false)
    val isSimulatingIncoming: StateFlow<Boolean> = _isSimulatingIncoming.asStateFlow()

    private val _isRefilling = MutableStateFlow(false)
    val isRefilling: StateFlow<Boolean> = _isRefilling.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    private var activePaymentJob: Job? = null

    init {
        viewModelScope.launch {
            val result = try {
                withTimeout(5000L) {
                    repository.initializeAccountsIfNeeded(
                        holderName = holderName,
                        phoneNumber = phoneNumber,
                        upiHandlePrefix = upiHandlePrefix
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Result.failure(IllegalStateException("Account setup timed out. Check connection and retry."))
            }
            result.onFailure { err ->
                _initError.value = err.localizedMessage ?: "Unable to initialize virtual bank account"
            }
        }
    }

    fun selectRecipient(recipient: UpiRecipient) {
        _selectedRecipient.value = recipient
    }

    fun startPaymentPinFlow(
        recipient: UpiRecipient,
        sourceAccount: BankAccount,
        amountPaise: Long,
        note: String?
    ) {
        _pinError.value = null
        _pinActionMode.value = PinActionMode.Payment(
            recipient = recipient,
            sourceAccount = sourceAccount,
            amountPaise = amountPaise,
            note = note
        )
    }

    fun startCheckBalancePinFlow(account: BankAccount) {
        _pinError.value = null
        _pinActionMode.value = PinActionMode.CheckBalance(account)
    }

    fun hideBalance(accountId: String) {
        _revealedBalanceAccountIds.value = _revealedBalanceAccountIds.value - accountId
    }

    fun clearPinError() {
        _pinError.value = null
    }

    fun cancelProcessingPayment() {
        activePaymentJob?.cancel()
        activePaymentJob = null
        _isProcessingPayment.value = false
        _pinError.value = "Verification cancelled. No funds were debited."
    }

    fun verifyPinAndExecute(
        enteredPin: String,
        onBalanceVerified: (BankAccount) -> Unit,
        onPaymentSuccess: (UpiTransaction, Boolean) -> Unit
    ) {
        // Idempotency lock against double-tap duplicate payments
        if (_isProcessingPayment.value) return

        val mode = _pinActionMode.value ?: return
        val expectedPin = when (mode) {
            is PinActionMode.Payment -> mode.sourceAccount.upiPin
            is PinActionMode.CheckBalance -> mode.account.upiPin
        }

        if (enteredPin != expectedPin) {
            _pinError.value = "Incorrect UPI PIN. Default PIN is 1234."
            return
        }

        when (mode) {
            is PinActionMode.CheckBalance -> {
                _revealedBalanceAccountIds.value = _revealedBalanceAccountIds.value + mode.account.id
                _pinActionMode.value = null
                onBalanceVerified(mode.account)
            }

            is PinActionMode.Payment -> {
                if (mode.amountPaise > 10_000_000L && mode.amountPaise > mode.sourceAccount.balancePaise) {
                    _pinError.value = "Max prototype transfer per transaction is ₹1,00,000.00"
                    return
                }
                activePaymentJob?.cancel()
                activePaymentJob = viewModelScope.launch {
                    _isProcessingPayment.value = true
                    _pinError.value = null
                    try {
                        delay(1100L) // Smooth NPCI processing transition (capped under 1.5s)
                        val result = withTimeout(5000L) {
                            repository.executePayment(
                                sourceAccountId = mode.sourceAccount.id,
                                recipient = mode.recipient,
                                amountPaise = mode.amountPaise,
                                note = mode.note
                            )
                        }
                        _isProcessingPayment.value = false
                        result.onSuccess { outcome ->
                            _activeReceipt.value = outcome.transaction
                            _pinActionMode.value = null
                            if (!isSoundMuted()) {
                                launch { SoundEffects.playPaymentSuccessChime() }
                            }
                            onPaymentSuccess(outcome.transaction, outcome.autoRefilledToDefault)
                        }.onFailure { err ->
                            _pinError.value = err.localizedMessage ?: "Transaction failed. Please try again."
                        }
                    } catch (_: TimeoutCancellationException) {
                        _isProcessingPayment.value = false
                        _pinError.value = "Network timed out before confirmation. Please retry."
                    } catch (e: CancellationException) {
                        _isProcessingPayment.value = false
                        throw e
                    } catch (e: Exception) {
                        _isProcessingPayment.value = false
                        _pinError.value = e.localizedMessage ?: "Unable to complete payment."
                    } finally {
                        activePaymentJob = null
                    }
                }
            }
        }
    }

    fun openReceipt(transaction: UpiTransaction) {
        _activeReceipt.value = transaction
    }

    fun simulateIncomingPayment(
        targetAccount: BankAccount,
        amountPaise: Long,
        senderName: String = "Aarav Mehta",
        senderUpiId: String = "aarav.mehta@okicici",
        senderBankName: String = "ICICI Bank",
        note: String? = "Incoming test transfer",
        onCreditSuccess: (UpiTransaction) -> Unit,
        onError: (String) -> Unit
    ) {
        if (_isSimulatingIncoming.value || _isProcessingPayment.value) return
        viewModelScope.launch {
            _isSimulatingIncoming.value = true
            try {
                val result = withTimeout(5000L) {
                    repository.simulateIncomingPayment(
                        targetAccountId = targetAccount.id,
                        senderName = senderName,
                        senderUpiId = senderUpiId,
                        senderBankName = senderBankName,
                        amountPaise = amountPaise,
                        note = note
                    )
                }
                _isSimulatingIncoming.value = false
                result.onSuccess { tx ->
                    _activeReceipt.value = tx
                    if (!isSoundMuted()) {
                        launch { SoundEffects.playPaymentSuccessChime() }
                    }
                    onCreditSuccess(tx)
                }.onFailure { err ->
                    onError(err.localizedMessage ?: "Unable to process incoming credit.")
                }
            } catch (_: TimeoutCancellationException) {
                _isSimulatingIncoming.value = false
                onError("Incoming test payment timed out. Please retry.")
            } catch (e: CancellationException) {
                _isSimulatingIncoming.value = false
                throw e
            } catch (e: Exception) {
                _isSimulatingIncoming.value = false
                onError(e.localizedMessage ?: "Unable to simulate incoming payment.")
            }
        }
    }

    fun refillAccount(
        account: BankAccount,
        onComplete: (String) -> Unit
    ) {
        if (_isRefilling.value) return
        viewModelScope.launch {
            _isRefilling.value = true
            try {
                val res = withTimeout(5000L) {
                    repository.refillAccountToDefault(account.id)
                }
                _isRefilling.value = false
                res.onSuccess {
                    onComplete("Account refilled to ₹1,00,000.00")
                }.onFailure { err ->
                    onComplete(err.localizedMessage ?: "Unable to refill account.")
                }
            } catch (_: TimeoutCancellationException) {
                _isRefilling.value = false
                onComplete("Refill timed out. Please retry.")
            } catch (e: CancellationException) {
                _isRefilling.value = false
                throw e
            }
        }
    }

    fun updateUpiPin(newPin: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repository.updateUpiPin(newPin)
            onResult(res)
        }
    }

    private companion object {
        const val TAG = "WalletVM"
    }
}
