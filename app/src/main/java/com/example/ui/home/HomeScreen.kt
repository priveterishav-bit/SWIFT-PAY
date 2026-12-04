package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BankAccount
import com.example.data.model.TxType
import com.example.data.model.UiState
import com.example.data.model.UpiRecipient
import com.example.data.model.UpiTransaction
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.IndianFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    accountsState: UiState<List<BankAccount>>,
    transactionsState: UiState<List<UpiTransaction>>,
    revealedBalanceIds: Set<String>,
    virtualCardOrdered: Boolean = false,
    isRefilling: Boolean = false,
    onOpenProfile: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenMyQr: (BankAccount) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenPayContacts: () -> Unit,
    onOpenBankTransfer: () -> Unit,
    onOpenSelfTransfer: () -> Unit,
    onCheckBalanceClick: (BankAccount) -> Unit,
    onHideBalanceClick: (String) -> Unit,
    onRefillAccount: (BankAccount) -> Unit,
    onOrderVirtualCard: (Boolean) -> Unit,
    onPayAgain: (UpiRecipient) -> Unit,
    onOpenReceipt: (UpiTransaction) -> Unit,
    onViewAllHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accounts = (accountsState as? UiState.Success)?.data.orEmpty()
    val primaryAccount = accounts.firstOrNull { it.primary } ?: accounts.firstOrNull()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()

    var showCardsSheet by remember { mutableStateOf(false) }
    var balanceMasked by remember { mutableStateOf(false) }

    LaunchedEffect(revealedBalanceIds) {
        if (primaryAccount != null && revealedBalanceIds.contains(primaryAccount.id)) {
            balanceMasked = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            // Frame 3 Top Bar: Bold "Swift Pay" on left + subtle UI Prototype pill, Dark Circular Profile Avatar on right
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "UI Prototype",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (primaryAccount != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (!balanceMasked) {
                                            balanceMasked = true
                                            onHideBalanceClick(primaryAccount.id)
                                        } else {
                                            onCheckBalanceClick(primaryAccount)
                                        }
                                    }
                                    .testTag("hero_check_balance_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (balanceMasked) "₹ ••••••" else IndianFormatters.formatInrCompact(primaryAccount.balancePaise),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = if (balanceMasked) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Toggle balance visibility",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Circular Dark Profile Avatar matching Frame 3 top-right
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = onOpenProfile,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("home_profile_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Profile and settings",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Frame 3 Full-Width Dark Pill Button "Scan QR"
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Button(
                        onClick = onOpenScanner,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("qa_scan_qr")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.action_scan_qr),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Frame 3: 2-row x 4-column Rounded Square Action Grid
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Row 1: Pay | Bank | To Contact | To Self
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GridSquareTile(
                            label = "Pay",
                            icon = Icons.Default.AccountBalanceWallet,
                            testTag = "qa_pay_bill",
                            onClick = onOpenPayContacts,
                            modifier = Modifier.weight(1f)
                        )
                        GridSquareTile(
                            label = "Bank",
                            icon = Icons.Default.AccountBalance,
                            testTag = "qa_bank_transfer",
                            onClick = onOpenBankTransfer,
                            modifier = Modifier.weight(1f)
                        )
                        GridSquareTile(
                            label = "To Contact",
                            icon = Icons.Default.Contacts,
                            testTag = "qa_pay_contacts",
                            onClick = onOpenPayContacts,
                            modifier = Modifier.weight(1f)
                        )
                        GridSquareTile(
                            label = "To Self",
                            icon = Icons.Default.SwapHoriz,
                            testTag = "qa_self_transfer",
                            onClick = onOpenSelfTransfer,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 2: Balance | Refill | My QR | Support
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GridSquareTile(
                            label = "Balance",
                            icon = Icons.Default.AccountBalance,
                            testTag = "qa_check_balance",
                            onClick = { primaryAccount?.let(onCheckBalanceClick) },
                            modifier = Modifier.weight(1f)
                        )
                        GridSquareTile(
                            label = if (isRefilling) "Refilling" else "Refill",
                            icon = Icons.Default.Refresh,
                            testTag = "qa_add_refill",
                            onClick = { primaryAccount?.let(onRefillAccount) },
                            modifier = Modifier.weight(1f)
                        )
                        GridSquareTile(
                            label = "My QR",
                            icon = Icons.Default.QrCode2,
                            testTag = "qa_request_qr",
                            onClick = { primaryAccount?.let(onOpenMyQr) },
                            modifier = Modifier.weight(1f)
                        )
                        GridSquareTile(
                            label = "Support",
                            icon = Icons.Default.HeadsetMic,
                            testTag = "home_support_button",
                            onClick = onOpenSupport,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Frame 3: Quick Payments Section (4 Rounded Square Cards)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick Payments",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = onViewAllHistory,
                            modifier = Modifier.testTag("home_view_history_button")
                        ) {
                            Text("History")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickPaymentSquareCard(
                            label = "UPI\nDirectory",
                            icon = Icons.Default.MarkEmailRead,
                            testTag = "qp_upi_directory",
                            onClick = onOpenPayContacts,
                            modifier = Modifier.weight(1f)
                        )
                        QuickPaymentSquareCard(
                            label = "Swift Pay\nCards",
                            icon = Icons.Default.CreditCard,
                            testTag = "qp_cards",
                            onClick = { showCardsSheet = true },
                            modifier = Modifier.weight(1f)
                        )
                        QuickPaymentSquareCard(
                            label = "Payment\nInsights",
                            icon = Icons.Default.BarChart,
                            testTag = "activity_insights_button",
                            onClick = onOpenInsights,
                            modifier = Modifier.weight(1f)
                        )
                        QuickPaymentSquareCard(
                            label = "Activity &\nAlerts",
                            icon = Icons.Default.History,
                            testTag = "home_notifications_button",
                            onClick = onOpenNotifications,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Pay Again Strip when past transactions exist
            val uniquePayees = transactions.distinctBy { it.recipientUpiId }.take(6)
            if (uniquePayees.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(top = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Pay Again",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(uniquePayees, key = { it.recipientUpiId }) { tx ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(68.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onPayAgain(
                                                UpiRecipient(
                                                    displayName = tx.recipientName,
                                                    bankingName = tx.recipientBankingName,
                                                    upiId = tx.recipientUpiId,
                                                    bankName = tx.recipientBankName,
                                                    txType = TxType.fromRaw(tx.txType)
                                                )
                                            )
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    InitialsAvatar(name = tx.recipientName, size = 48.dp)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = tx.recipientName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Transactions preview (when loading or populated)
            if (accountsState is UiState.Loading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (transactions.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Activity",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = onOpenSearch) {
                            Text("Search")
                        }
                    }
                }
                items(transactions.take(3), key = { it.id }) { tx ->
                    TransactionRowCard(
                        transaction = tx,
                        onClick = { onOpenReceipt(tx) },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }

    if (showCardsSheet) {
        ModalBottomSheet(onDismissRequest = { showCardsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!virtualCardOrdered) {
                    Text(
                        text = "No cards yet",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "You don't have a card linked to this account yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { onOrderVirtualCard(true) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("order_card_button")
                    ) {
                        Text("Order card", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF0A0A0A),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Swift Pay Virtual",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "UI PROTOTYPE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                            Text(
                                text = "••••  ••••  ••••  9042",
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = (primaryAccount?.holderName ?: "Swift Pay User").uppercase(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onOrderVirtualCard(false) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("remove_virtual_card_button")
                    ) {
                        Text("Unlink Virtual Card")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun GridSquareTile(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickPaymentSquareCard(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
