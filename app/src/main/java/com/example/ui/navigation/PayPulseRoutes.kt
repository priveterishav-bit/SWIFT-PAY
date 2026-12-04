package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object InsightsRoute

@Serializable
data object HistoryRoute

@Serializable
data object HelpCenterRoute

@Serializable
data object ScannerRoute

@Serializable
data class PaymentAmountRoute(
    val sourceAccountId: String? = null
)

@Serializable
data object UpiPinRoute

@Serializable
data class ReceiptRoute(
    val autoClose: Boolean = false
)
