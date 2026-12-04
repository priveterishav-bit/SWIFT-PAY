package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.UpiTransaction
import java.io.File
import java.io.FileOutputStream

object ReceiptCardExporter {

    fun buildShareSummary(
        transaction: UpiTransaction,
        senderUpiId: String,
        creditedAccountMasked: String = "•••• 4821",
        categoryTag: String?
    ): String {
        val isCredit = transaction.direction.equals("CREDIT", ignoreCase = true)
        val formattedAmount = IndianFormatters.formatInr(transaction.amountPaise)
        val amountWords = IndianFormatters.amountToIndianWords(transaction.amountPaise)
        val timestampText = IndianFormatters.formatTimestamp(transaction.createdAt)
        val txnId = IndianFormatters.formatTxnId(transaction.utrNumber, transaction.createdAt)

        return buildString {
            appendLine("[Simulated / Prototype]")
            appendLine(if (isCredit) "Swift Pay — Payment Received" else "Swift Pay — Payment Completed")
            appendLine("Amount: $formattedAmount ($amountWords)")
            if (isCredit) {
                appendLine("From: ${transaction.senderName} • ${transaction.senderBankName}")
                appendLine("Credit Account: ${transaction.recipientBankName} $creditedAccountMasked (${transaction.recipientUpiId})")
            } else {
                appendLine("To: ${transaction.recipientName} (${transaction.recipientUpiId}) • ${transaction.recipientBankName}")
                appendLine("Debit Account: ${transaction.senderBankName} ${transaction.senderMaskedAccount} ($senderUpiId)")
            }
            appendLine("Date & Time: $timestampText")
            appendLine("Transaction ID: $txnId")
            appendLine("UTR / Ref ID: ${transaction.utrNumber}")
            if (!transaction.note.isNullOrBlank()) appendLine("Note: ${transaction.note}")
            if (!categoryTag.isNullOrBlank()) appendLine("Category: $categoryTag")
        }.trim()
    }

    fun shareViaWhatsApp(
        context: Context,
        transaction: UpiTransaction,
        senderUpiId: String,
        creditedAccountMasked: String = "•••• 4821",
        categoryTag: String?
    ) {
        val text = buildShareSummary(transaction, senderUpiId, creditedAccountMasked, categoryTag)
        val encoded = Uri.encode(text)
        try {
            val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$encoded"))
            context.startActivity(waIntent)
        } catch (_: Exception) {
            sharePlainTextFallback(context, text, "Share via WhatsApp / Apps")
        }
    }

    fun shareViaSms(
        context: Context,
        transaction: UpiTransaction,
        senderUpiId: String,
        creditedAccountMasked: String = "•••• 4821",
        categoryTag: String?
    ) {
        val text = buildShareSummary(transaction, senderUpiId, creditedAccountMasked, categoryTag)
        val encoded = Uri.encode(text)
        try {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("sms:?body=$encoded"))
            context.startActivity(smsIntent)
        } catch (_: Exception) {
            sharePlainTextFallback(context, text, "Share via SMS / Apps")
        }
    }

    private fun sharePlainTextFallback(context: Context, text: String, title: String) {
        try {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, title))
        } catch (_: Exception) {
        }
    }

    fun shareDemoReceiptCard(
        context: Context,
        transaction: UpiTransaction,
        senderUpiId: String,
        creditedAccountMasked: String = "•••• 4821",
        categoryTag: String?
    ) {
        val compactAmount = IndianFormatters.formatInrCompact(transaction.amountPaise)
        val amountWords = IndianFormatters.amountToIndianWords(transaction.amountPaise)
        val timestampText = IndianFormatters.formatTimestamp(transaction.createdAt)
        val txnId = IndianFormatters.formatTxnId(transaction.utrNumber, transaction.createdAt)
        val shareSummary = buildShareSummary(transaction, senderUpiId, creditedAccountMasked, categoryTag)

        try {
            val bitmap = renderMonochromeCardBitmap(
                amount = compactAmount,
                amountWords = amountWords,
                timestampText = timestampText,
                txnId = txnId,
                transaction = transaction,
                senderUpiId = senderUpiId,
                creditedAccountMasked = creditedAccountMasked,
                categoryTag = categoryTag
            )

            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val imageFile = File(receiptsDir, "swiftpay_receipt_${transaction.utrNumber}.png")
            FileOutputStream(imageFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareSummary)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Swift Pay Receipt Card"))
        } catch (_: Exception) {
            sharePlainTextFallback(context, shareSummary, "Share Receipt")
        }
    }

    private fun renderMonochromeCardBitmap(
        amount: String,
        amountWords: String,
        timestampText: String,
        txnId: String,
        transaction: UpiTransaction,
        senderUpiId: String,
        creditedAccountMasked: String,
        categoryTag: String?
    ): Bitmap {
        val isCredit = transaction.direction.equals("CREDIT", ignoreCase = true)
        val width = 1080
        val height = 1480
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Pure crisp monochrome backdrop
        canvas.drawColor(0xFF0A0A0A.toInt())

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val cardRect = RectF(64f, 96f, width - 64f, height - 96f)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0A0A0A.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF525252.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        // Simulated / Prototype Badge at Top of Card
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF5F5F5.toInt() }
        val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD4D4D4.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val badgeRect = RectF(260f, 148f, width - 260f, 204f)
        canvas.drawRoundRect(badgeRect, 28f, 28f, badgeBg)
        canvas.drawRoundRect(badgeRect, 28f, 28f, badgeStroke)

        mutedPaint.textSize = 23f
        canvas.drawText("SIMULATED / PROTOTYPE", width / 2f, 184f, mutedPaint)

        // Checkmark Circle
        canvas.drawCircle(width / 2f, 300f, 56f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0A0A.toInt() })
        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawLine(width / 2f - 22f, 302f, width / 2f - 6f, 318f, checkPaint)
        canvas.drawLine(width / 2f - 6f, 318f, width / 2f + 24f, 282f, checkPaint)

        inkPaint.textSize = 36f
        val titleText = if (isCredit) "Payment Received • Swift Pay" else "Payment Completed • Swift Pay"
        canvas.drawText(titleText, width / 2f, 405f, inkPaint)

        inkPaint.textSize = 84f
        canvas.drawText(if (isCredit) "+$amount" else amount, width / 2f, 505f, inkPaint)

        mutedPaint.textSize = 26f
        canvas.drawText(amountWords.take(54), width / 2f, 555f, mutedPaint)
        canvas.drawText(timestampText, width / 2f, 598f, mutedPaint)

        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD4D4D4.toInt()
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }
        canvas.drawLine(128f, 650f, width - 128f, 650f, dashPaint)

        val leftLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF737373.toInt()
            textAlign = Paint.Align.LEFT
            textSize = 24f
        }
        val leftBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0A0A0A.toInt()
            textAlign = Paint.Align.LEFT
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val leftMono = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF404040.toInt()
            textAlign = Paint.Align.LEFT
            textSize = 26f
            typeface = Typeface.MONOSPACE
        }

        if (isCredit) {
            canvas.drawText("RECEIVED FROM", 128f, 706f, leftLabel)
            canvas.drawText(transaction.senderName, 128f, 750f, leftBold)
            canvas.drawText(transaction.senderBankName, 128f, 790f, leftMono)

            canvas.drawText("CREDIT ACCOUNT", 128f, 868f, leftLabel)
            canvas.drawText("${transaction.recipientBankName} $creditedAccountMasked", 128f, 912f, leftBold)
            canvas.drawText(transaction.recipientUpiId, 128f, 952f, leftMono)
        } else {
            canvas.drawText("PAID TO", 128f, 706f, leftLabel)
            canvas.drawText(transaction.recipientName, 128f, 750f, leftBold)
            canvas.drawText("${transaction.recipientUpiId} • ${transaction.recipientBankName}", 128f, 790f, leftMono)

            canvas.drawText("DEBIT ACCOUNT", 128f, 868f, leftLabel)
            canvas.drawText("${transaction.senderBankName} ${transaction.senderMaskedAccount}", 128f, 912f, leftBold)
            canvas.drawText("${transaction.senderName} • $senderUpiId", 128f, 952f, leftMono)
        }

        canvas.drawLine(128f, 1004f, width - 128f, 1004f, dashPaint)

        canvas.drawText("TRANSACTION ID", 128f, 1060f, leftLabel)
        canvas.drawText(txnId, 128f, 1102f, leftMono)

        canvas.drawText("UPI REF ID / UTR NUMBER", 128f, 1172f, leftLabel)
        canvas.drawText(transaction.utrNumber, 128f, 1214f, leftBold)

        if (!transaction.note.isNullOrBlank() || !categoryTag.isNullOrBlank()) {
            val extra = listOfNotNull(
                categoryTag?.let { "Tag: $it" },
                transaction.note?.let { "Note: $it" }
            ).joinToString("  •  ")
            canvas.drawText(extra.take(56), 128f, 1278f, leftLabel)
        }

        mutedPaint.textSize = 22f
        canvas.drawText("Swift Pay • Simulated / Prototype Receipt", width / 2f, 1344f, mutedPaint)

        return bitmap
    }
}
