package com.example.util

import com.google.firebase.Timestamp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong
import kotlin.random.Random

object IndianFormatters {

    private val indianLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    fun formatInr(paise: Long, includeDecimals: Boolean = true): String {
        val rupees = paise / 100.0
        val symbols = DecimalFormatSymbols(indianLocale)
        val pattern = if (includeDecimals) "#,##,##0.00" else "#,##,##0"
        val formatter = DecimalFormat(pattern, symbols)
        return "₹${formatter.format(rupees)}"
    }

    fun formatInrCompact(paise: Long): String {
        return formatInr(paise, includeDecimals = paise % 100L != 0L)
    }

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.replace(",", "").replace("₹", "").trim()
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value <= 0.0 || value > 100_000_000.0) return null
        return (value * 100.0).roundToLong()
    }

    fun formatTimestamp(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", indianLocale)
        return sdf.format(date)
    }

    fun formatShortDate(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", indianLocale)
        return sdf.format(date)
    }

    fun formatRelativeDate(timestamp: Timestamp?): String {
        val timeMs = timestamp?.toDate()?.time ?: return "Just now"
        val diffMs = (System.currentTimeMillis() - timeMs).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        return when {
            mins < 1L -> "Just now"
            mins < 60L -> "$mins min${if (mins == 1L) "" else "s"} ago"
            hours < 24L -> "$hours hour${if (hours == 1L) "" else "s"} ago"
            else -> SimpleDateFormat("dd MMM yyyy", indianLocale).format(Date(timeMs))
        }
    }

    fun generateUtrNumber(): String {
        val prefix = Random.nextInt(4, 6) // 4 or 5
        val sb = StringBuilder().append(prefix)
        repeat(11) {
            sb.append(Random.nextInt(0, 10))
        }
        return sb.toString()
    }

    fun formatTxnId(utrNumber: String, timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        val sdf = SimpleDateFormat("yyMMddHHmm", indianLocale)
        val suffix = utrNumber.filter { it.isDigit() }.takeLast(6).padStart(6, '0')
        return "TXN${sdf.format(date)}$suffix"
    }

    fun amountToIndianWords(paise: Long): String {
        if (paise <= 0L) return "Rupees Zero Only"
        val rupees = paise / 100L
        val remPaise = (paise % 100L).toInt()
        val rupeesWords = convertNumberToIndianWords(rupees)
        return buildString {
            append("Rupees ")
            append(rupeesWords)
            if (remPaise > 0) {
                append(" and ")
                append(convertNumberToIndianWords(remPaise.toLong()))
                append(" Paise")
            }
            append(" Only")
        }
    }

    private val units = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )

    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun twoDigits(n: Int): String {
        return when {
            n == 0 -> ""
            n < 20 -> units[n]
            else -> {
                val t = tens[n / 10]
                val u = units[n % 10]
                if (u.isEmpty()) t else "$t $u"
            }
        }
    }

    private fun threeDigits(n: Int): String {
        val h = n / 100
        val rem = n % 100
        return when {
            h == 0 -> twoDigits(rem)
            rem == 0 -> "${units[h]} Hundred"
            else -> "${units[h]} Hundred ${twoDigits(rem)}"
        }
    }

    private fun convertNumberToIndianWords(number: Long): String {
        if (number == 0L) return "Zero"
        val parts = mutableListOf<String>()
        var n = number

        val crores = (n / 10_000_000L).toInt()
        n %= 10_000_000L
        if (crores > 0) parts.add("${convertNumberToIndianWords(crores.toLong())} Crore")

        val lakhs = (n / 100_000L).toInt()
        n %= 100_000L
        if (lakhs > 0) parts.add("${twoDigits(lakhs)} Lakh")

        val thousands = (n / 1_000L).toInt()
        n %= 1_000L
        if (thousands > 0) parts.add("${twoDigits(thousands)} Thousand")

        val remainder = n.toInt()
        if (remainder > 0) parts.add(threeDigits(remainder))

        return parts.joinToString(" ").trim()
    }
}
