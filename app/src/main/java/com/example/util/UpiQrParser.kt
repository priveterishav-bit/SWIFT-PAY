package com.example.util

import com.example.data.model.TxType
import com.example.data.model.UpiRecipient
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

sealed interface QrParseResult {
    data class ValidUpi(val recipient: UpiRecipient) : QrParseResult
    data class UnsupportedQr(val rawValue: String) : QrParseResult
}

object UpiQrParser {

    fun parse(rawContent: String): QrParseResult {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return QrParseResult.UnsupportedQr(rawContent)

        if (trimmed.startsWith("upi://", ignoreCase = true)) {
            val params = parseQueryParams(trimmed)
            val pa = params["pa"]?.trim().orEmpty()
            if (pa.isBlank() || !pa.contains("@")) {
                return QrParseResult.UnsupportedQr(rawContent)
            }
            val pn = params["pn"]?.trim()?.takeIf { it.isNotEmpty() }
                ?: deriveNameFromVpa(pa)
            val amPaise = params["am"]?.let { IndianFormatters.parseRupeesToPaise(it) }
            val tn = params["tn"]?.trim()?.takeIf { it.isNotEmpty() }
            val mc = params["mc"]?.trim()?.takeIf { it.isNotEmpty() }
            val cu = params["cu"]?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ENGLISH) ?: "INR"
            val bankName = resolveBankName(pa)
            return QrParseResult.ValidUpi(
                UpiRecipient(
                    displayName = pn,
                    bankingName = pn.uppercase(Locale.ENGLISH),
                    upiId = pa.lowercase(Locale.ENGLISH),
                    bankName = bankName,
                    txType = TxType.PAYMENT,
                    prefilledAmountPaise = amPaise,
                    prefilledNote = tn,
                    merchantCode = mc,
                    currency = cu
                )
            )
        }

        // Direct VPA check (e.g., merchant@okaxis)
        if (isValidVpa(trimmed)) {
            val name = deriveNameFromVpa(trimmed)
            return QrParseResult.ValidUpi(
                UpiRecipient(
                    displayName = name,
                    bankingName = name.uppercase(Locale.ENGLISH),
                    upiId = trimmed.lowercase(Locale.ENGLISH),
                    bankName = resolveBankName(trimmed),
                    txType = TxType.PAYMENT
                )
            )
        }

        // Direct 10-digit Indian mobile number
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length == 10 && digits.first() in '6'..'9') {
            return QrParseResult.ValidUpi(
                UpiRecipient(
                    displayName = "+91 ${digits.substring(0, 5)} ${digits.substring(5)}",
                    bankingName = "VERIFIED MOBILE +91 $digits",
                    upiId = "$digits@paypulse",
                    bankName = "UPI Mobile Link",
                    txType = TxType.CONTACT
                )
            )
        }

        return QrParseResult.UnsupportedQr(rawContent)
    }

    fun fromManualInput(input: String, customName: String? = null, txType: TxType = TxType.PAYMENT): UpiRecipient? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (isValidVpa(trimmed)) {
            val name = customName?.takeIf { it.isNotBlank() } ?: deriveNameFromVpa(trimmed)
            return UpiRecipient(
                displayName = name,
                bankingName = name.uppercase(Locale.ENGLISH),
                upiId = trimmed.lowercase(Locale.ENGLISH),
                bankName = resolveBankName(trimmed),
                txType = txType
            )
        }
        val digits = trimmed.removePrefix("+91").filter { it.isDigit() }
        if (digits.length == 10) {
            val name = customName?.takeIf { it.isNotBlank() }
                ?: "+91 ${digits.substring(0, 5)} ${digits.substring(5)}"
            return UpiRecipient(
                displayName = name,
                bankingName = name.uppercase(Locale.ENGLISH),
                upiId = "$digits@paypulse",
                bankName = "UPI Mobile Link",
                txType = TxType.CONTACT
            )
        }
        return null
    }

    fun isValidVpa(vpa: String): Boolean {
        val regex = Regex("^[a-zA-Z0-9.\\-_]{2,64}@[a-zA-Z0-9]{2,32}$")
        return regex.matches(vpa.trim())
    }

    fun deriveNameFromVpa(vpa: String): String {
        val local = vpa.substringBefore("@")
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        if (local.isBlank()) return "UPI Recipient"
        return local.split(Regex("\\s+")).joinToString(" ") { word ->
            word.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.ENGLISH) else ch.toString()
            }
        }
    }

    fun resolveBankName(upiId: String): String {
        val handle = upiId.substringAfter("@", "").lowercase(Locale.ENGLISH)
        return when {
            handle.contains("hdfc") -> "HDFC Bank"
            handle.contains("icici") -> "ICICI Bank"
            handle.contains("sbi") -> "State Bank of India"
            handle.contains("axis") || handle == "axl" -> "Axis Bank"
            handle == "ybl" -> "Yes Bank / PhonePe"
            handle == "ibl" -> "IndusInd Bank"
            handle.contains("paytm") || handle.startsWith("pt") -> "Paytm Payments Bank"
            handle.contains("kotak") -> "Kotak Mahindra Bank"
            handle.contains("fbl") -> "Federal Bank"
            handle.contains("cnrb") -> "Canara Bank"
            handle.contains("bob") -> "Bank of Baroda"
            handle.contains("pnb") -> "Punjab National Bank"
            handle == "upi" -> "BHIM UPI"
            handle.contains("paypulse") -> "PayPulse Bank"
            else -> "NPCI UPI Network"
        }
    }

    private fun parseQueryParams(uriString: String): Map<String, String> {
        val query = try {
            URI(uriString).rawQuery
        } catch (_: Exception) {
            uriString.substringAfter("?", "")
        } ?: return emptyMap()

        val result = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = decode(pair.substring(0, idx)).lowercase(Locale.ENGLISH)
                val value = decode(pair.substring(idx + 1))
                result[key] = value
            }
        }
        return result
    }

    private fun decode(value: String): String {
        return try {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            value
        }
    }
}
