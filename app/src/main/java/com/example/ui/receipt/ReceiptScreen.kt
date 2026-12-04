package com.example.ui.receipt

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BankAccount
import com.example.data.model.TxType
import com.example.data.model.UpiRecipient
import com.example.data.model.UpiTransaction
import com.example.ui.components.BankChip
import com.example.ui.components.InitialsAvatar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianInk
import com.example.ui.theme.SuccessGreen
import com.example.util.IndianFormatters
import com.example.util.ReceiptCardExporter
import kotlinx.coroutines.delay

@Composable
fun ReceiptScreen(
    transaction: UpiTransaction,
    senderUpiId: String = "",
    accounts: List<BankAccount> = emptyList(),
    autoClose: Boolean = false,
    onPayAgain: (UpiRecipient) -> Unit = {},
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isCredit = transaction.direction.equals("CREDIT", ignoreCase = true)

    var showExtraDetails by remember { mutableStateOf(false) }
    var copiedUtr by remember { mutableStateOf(false) }
    var copiedTxnId by remember { mutableStateOf(false) }
    var selectedCategory by remember(transaction.id) { mutableStateOf<String?>(null) }

    val totalHoldMs = 10_000L
    var autoCloseActive by remember(transaction.id, autoClose) { mutableStateOf(autoClose) }
    var remainingMs by remember(transaction.id, autoClose) { mutableLongStateOf(totalHoldMs) }

    LaunchedEffect(transaction.id, autoCloseActive) {
        if (autoCloseActive) {
            while (remainingMs > 0L) {
                delay(100L)
                remainingMs = (remainingMs - 100L).coerceAtLeast(0L)
            }
            if (autoCloseActive) {
                onDone()
            }
        }
    }

    LaunchedEffect(transaction.id) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    LaunchedEffect(copiedUtr) {
        if (copiedUtr) {
            delay(2000L)
            copiedUtr = false
        }
    }

    LaunchedEffect(copiedTxnId) {
        if (copiedTxnId) {
            delay(2000L)
            copiedTxnId = false
        }
    }

    val compactAmount = IndianFormatters.formatInrCompact(transaction.amountPaise)
    val amountWords = IndianFormatters.amountToIndianWords(transaction.amountPaise)
    val timestampText = IndianFormatters.formatTimestamp(transaction.createdAt)
    val txnId = remember(transaction.utrNumber, transaction.createdAt) {
        IndianFormatters.formatTxnId(transaction.utrNumber, transaction.createdAt)
    }
    val resolvedSenderUpi = remember(senderUpiId, transaction.senderName) {
        senderUpiId.ifBlank {
            val clean = transaction.senderName.lowercase().replace(Regex("[^a-z0-9]"), "")
                .ifBlank { "user" }
            "$clean@okhdfcbank"
        }
    }
    val creditedAccountMasked = remember(accounts, transaction.recipientUpiId, transaction.recipientBankName) {
        accounts.firstOrNull {
            it.upiId.equals(transaction.recipientUpiId, ignoreCase = true) ||
                it.bankName.equals(transaction.recipientBankName, ignoreCase = true)
        }?.maskedAccount ?: "•••• 4821"
    }
    val categoryTags = remember { listOf("Food", "Shopping", "Bills", "Travel", "Transfer") }

    val shareDemoCardAction = {
        autoCloseActive = false
        ReceiptCardExporter.shareDemoReceiptCard(
            context = context,
            transaction = transaction,
            senderUpiId = resolvedSenderUpi,
            creditedAccountMasked = creditedAccountMasked,
            categoryTag = selectedCategory
        )
    }

    val shareWhatsAppAction = {
        autoCloseActive = false
        ReceiptCardExporter.shareViaWhatsApp(
            context = context,
            transaction = transaction,
            senderUpiId = resolvedSenderUpi,
            creditedAccountMasked = creditedAccountMasked,
            categoryTag = selectedCategory
        )
    }

    val shareSmsAction = {
        autoCloseActive = false
        ReceiptCardExporter.shareViaSms(
            context = context,
            transaction = transaction,
            senderUpiId = resolvedSenderUpi,
            creditedAccountMasked = creditedAccountMasked,
            categoryTag = selectedCategory
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianInk),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Action Bar on dark obsidian frame (matching monochrome receipt layout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDone,
                    modifier = Modifier.testTag("receipt_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to home",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Swift Pay Receipt",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                TextButton(
                    onClick = shareDemoCardAction,
                    modifier = Modifier.testTag("receipt_top_share_button")
                ) {
                    Text(
                        text = "Share",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Subtle UI Prototype Badge
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("receipt_demo_watermark_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Prototype notice",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.demo_watermark_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        if (autoCloseActive) {
                            val sec = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
                            Text(
                                text = "${sec}s",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                }

                if (autoCloseActive) {
                    LinearProgressIndicator(
                        progress = { (remainingMs.toFloat() / totalHoldMs.toFloat()).coerceIn(0f, 1f) },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("receipt_hold_progress")
                    )
                }

                // Crisp Pure-White Monochrome Confirmation Card
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedMonochromeCheckmark()

                        Text(
                            text = if (isCredit) stringResource(R.string.payment_received)
                            else stringResource(R.string.payment_successful),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isCredit) "+$compactAmount" else compactAmount,
                                style = MaterialTheme.typography.displayLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isCredit) SuccessGreen else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("receipt_amount")
                            )
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Confirmed badge",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Text(
                            text = amountWords,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (isCredit) "Credited • $timestampText" else "Completed • $timestampText",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        if (!isCredit) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                onClick = {
                                    autoCloseActive = false
                                    onPayAgain(
                                        UpiRecipient(
                                            displayName = transaction.recipientName,
                                            bankingName = transaction.recipientBankingName,
                                            upiId = transaction.recipientUpiId,
                                            bankName = transaction.recipientBankName,
                                            txType = TxType.fromRaw(transaction.txType)
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("receipt_pay_again_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.pay_again),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        DashedReceiptDivider()

                        if (isCredit) {
                            // Received From
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                InitialsAvatar(name = transaction.senderName, size = 44.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "From",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = transaction.senderName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    BankChip(bankName = transaction.senderBankName)
                                }
                                Text(
                                    text = "+$compactAmount",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen
                                )
                            }

                            HorizontalDivider()

                            // Credit Account
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Credit Account",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${transaction.recipientBankName} $creditedAccountMasked",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = transaction.recipientUpiId,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BankChip(bankName = transaction.recipientBankName)
                            }
                        } else {
                            // To
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                InitialsAvatar(name = transaction.recipientName, size = 44.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "To",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = transaction.recipientName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = transaction.recipientUpiId,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    BankChip(bankName = transaction.recipientBankName)
                                }
                                Text(
                                    text = compactAmount,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            HorizontalDivider()

                            // Debit Account
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Debit Account",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${transaction.senderBankName} ${transaction.senderMaskedAccount}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = resolvedSenderUpi,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BankChip(bankName = transaction.senderBankName)
                            }
                        }
                    }
                }

                // Transaction ID, UTR & Audit Card
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Transaction ID (TXN...)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Transaction ID",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = txnId,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("receipt_txn_id")
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Transaction ID", txnId))
                                    copiedTxnId = true
                                }
                            ) {
                                Icon(
                                    imageVector = if (copiedTxnId) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                                    contentDescription = "Copy Transaction ID",
                                    tint = if (copiedTxnId) SuccessGreen else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        HorizontalDivider()

                        // UPI Reference ID / UTR
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "UPI Ref ID / UTR Number",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = transaction.utrNumber,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("receipt_utr_number")
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("UTR Number", transaction.utrNumber))
                                    copiedUtr = true
                                }
                            ) {
                                Icon(
                                    imageVector = if (copiedUtr) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                                    contentDescription = "Copy UTR number",
                                    tint = if (copiedUtr) SuccessGreen else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = if (isCredit) "Received on" else "Paid on",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = timestampText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCredit) "Credit Account" else "Debit Account",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (isCredit) {
                                        "${transaction.recipientBankName} $creditedAccountMasked"
                                    } else {
                                        "${transaction.senderBankName} ${transaction.senderMaskedAccount}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = if (isCredit) "+$compactAmount" else compactAmount,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isCredit) SuccessGreen else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (!transaction.note.isNullOrBlank()) {
                            HorizontalDivider()
                            Column {
                                Text(
                                    text = "PAYMENT NOTE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = transaction.note,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        HorizontalDivider()

                        // Category Tags
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CATEGORY TAG",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (selectedCategory != null) {
                                    Text(
                                        text = "Saved under $selectedCategory",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(categoryTags) { tag ->
                                    val isSelected = selectedCategory == tag
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedCategory = if (isSelected) null else tag
                                        },
                                        label = { Text(tag) },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        modifier = Modifier.testTag("receipt_tag_${tag.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Expandable Details Section
                        AnimatedVisibility(visible = showExtraDetails) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider()
                                ReceiptKeyValue("Verified Banking Name", transaction.recipientBankingName)
                                ReceiptKeyValue("PSP Bank", if (isCredit) transaction.senderBankName else transaction.recipientBankName)
                                ReceiptKeyValue("Payment Rail", "NPCI UPI 2.0")
                                ReceiptKeyValue("Account Action", if (isCredit) "Credit Account" else "Debit Account")
                                ReceiptKeyValue("Mode", "UI Prototype (Simulated)")
                            }
                        }

                        TextButton(
                            onClick = {
                                autoCloseActive = false
                                showExtraDetails = !showExtraDetails
                            },
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("receipt_view_details_button")
                        ) {
                            Text(
                                text = if (showExtraDetails) stringResource(R.string.hide_details)
                                else stringResource(R.string.view_details)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showExtraDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null
                            )
                        }
                    }
                }
            }

            // Bottom Sharing Actions (WhatsApp, SMS) + Receipt Card & Done
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = shareWhatsAppAction,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("receipt_whatsapp_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = shareSmsAction,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("receipt_sms_button")
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SMS", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = shareDemoCardAction,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("receipt_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.share_receipt))
                    }

                    Button(
                        onClick = onDone,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = ObsidianInk),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("receipt_done_button")
                    ) {
                        Text(
                            text = stringResource(R.string.done),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptKeyValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun DashedReceiptDivider(modifier: Modifier = Modifier) {
    val dashColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawLine(
            color = dashColor,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
        )
    }
}

@Composable
private fun AnimatedMonochromeCheckmark() {
    val scaleAnim = remember { Animatable(0.4f) }
    val checkProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scaleAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
        checkProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360)
        )
    }

    Canvas(
        modifier = Modifier
            .size(68.dp)
            .scale(scaleAnim.value)
    ) {
        val radius = size.minDimension / 2f
        drawCircle(
            color = Color(0xFF0A0A0A).copy(alpha = 0.1f),
            radius = radius
        )
        drawCircle(
            color = Color(0xFF0A0A0A),
            radius = radius * 0.8f
        )

        val checkPath = Path().apply {
            moveTo(size.width * 0.30f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.65f)
            lineTo(size.width * 0.71f, size.height * 0.37f)
        }
        val pathMeasure = PathMeasure().apply { setPath(checkPath, false) }
        val partialPath = Path()
        pathMeasure.getSegment(0f, pathMeasure.length * checkProgress.value, partialPath, true)

        drawPath(
            path = partialPath,
            color = Color.White,
            style = Stroke(
                width = 5.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
