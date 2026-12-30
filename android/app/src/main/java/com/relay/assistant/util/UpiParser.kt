package com.relay.assistant.util

data class ParsedUpiTransaction(
    val amount: Double,
    val type: String, // "debit" or "credit"
    val merchant: String,
    val category: String
)

object UpiParser {

    private val amountRegex = Regex("""(?:rs\.?|inr|₹)\s*([0-9,]+(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val txnCueRegex = Regex(
        """\b(debited|credited|paid|sent|received|upi|spent|withdrawn|payment|transfer|txn|a/c|account|vpa|bank|gpay|phonepe|paytm|bhim)\b""",
        RegexOption.IGNORE_CASE
    )
    private val ignoreRegex = Regex(
        """\b(failed|declined|unsuccessful|cancelled|canceled|requested|requesting|collect request|pending)\b""",
        RegexOption.IGNORE_CASE
    )
    private val pureOtpRegex = Regex(
        """\b(otp is|is your otp|your otp|one time password|verification code)\b""",
        RegexOption.IGNORE_CASE
    )
    private val creditRegex = Regex("""\b(credited|received|refund|cashback|deposited)\b""", RegexOption.IGNORE_CASE)
    private val debitRegex = Regex("""\b(debited|paid|sent|spent|withdrawn|payment to)\b""", RegexOption.IGNORE_CASE)
    private val merchantRegex = Regex("""\b(?:to|at|from|paid to|sent to|for)\s+([A-Za-z0-9 &._-]{2,32})""", RegexOption.IGNORE_CASE)

    private val paymentApps = setOf("GPay", "PhonePe", "Paytm", "BHIM", "CRED")

    fun parse(text: String, sender: String = "", sourceApp: String = ""): ParsedUpiTransaction? {
        if (ignoreRegex.containsMatchIn(text)) return null
        val hasDebitOrCredit = debitRegex.containsMatchIn(text) || creditRegex.containsMatchIn(text)
        if (!hasDebitOrCredit && pureOtpRegex.containsMatchIn(text)) return null
        val isPaymentApp = sourceApp in paymentApps
        if (!isPaymentApp && !txnCueRegex.containsMatchIn(text)) return null

        val match = amountRegex.find(text) ?: return null
        val amount = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0 || amount > 10_000_000.0) return null

        val isCredit = creditRegex.containsMatchIn(text) && !debitRegex.containsMatchIn(text)
        val type = if (isCredit) "credit" else "debit"

        val merchant = merchantRegex.find(text)?.groupValues?.getOrNull(1)
            ?.trim()?.trimEnd('.', ',', ';')
            ?.takeIf { it.isNotBlank() && !it.equals("UPI", ignoreCase = true) && !it.equals("bank", ignoreCase = true) }
            ?: sender.ifBlank { if (isPaymentApp) sourceApp else "UPI Payment" }

        val category = guessCategory("$merchant $text")
        return ParsedUpiTransaction(amount = amount, type = type, merchant = merchant, category = category)
    }

    data class ParsedMandate(
        val serviceName: String,
        val amount: Double,
        val appName: String,
        val cycle: String
    )

    private val mandateCueRegex = Regex(
        """\b(autopay|auto-pay|mandate|e-mandate|standing instruction|pre-debit|auto debit|subscription|netflix|spotify|youtube|hotstar|amazon prime|google one|icloud|jio|airtel|vi|broadband|electricity|sip|emi)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseMandate(text: String, sender: String = "", sourceApp: String = ""): ParsedMandate? {
        if (!mandateCueRegex.containsMatchIn(text)) return null
        if (ignoreRegex.containsMatchIn(text)) return null
        val match = amountRegex.find(text) ?: return null
        val amount = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0 || amount > 1_000_000.0) return null

        val detectedApp = when {
            Regex("""\b(google pay|gpay)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "GPay"
            Regex("""\bphonepe\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "PhonePe"
            Regex("""\bpaytm\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Paytm"
            Regex("""\bcred\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "CRED"
            Regex("""\bbhim\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "BHIM"
            sourceApp.isNotBlank() && sourceApp != "SMS" -> sourceApp
            else -> "Bank / UPI"
        }

        val knownService = listOf(
            "Netflix", "Spotify", "YouTube", "Hotstar", "Amazon Prime", "Google One",
            "iCloud", "Jio", "Airtel", "Vi", "Electricity", "Broadband", "SIP", "EMI"
        ).firstOrNull { text.contains(it, ignoreCase = true) }

        val serviceName = knownService
            ?: merchantRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', ',', ';')
            ?: sender.ifBlank { "AutoPay Mandate" }

        val cycle = when {
            Regex("""\b(year|yearly|annual)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Yearly"
            Regex("""\b(week|weekly)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Weekly"
            else -> "Monthly"
        }

        return ParsedMandate(serviceName = serviceName, amount = amount, appName = detectedApp, cycle = cycle)
    }

    fun guessCategory(text: String): String = when {
        Regex("""\b(swiggy|zomato|cafe|coffee|tea|chai|restaurant|pizza|burger|food|bakery|blinkit|zepto|instamart)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Food"
        Regex("""\b(uber|ola|rapido|metro|irctc|train|flight|petrol|diesel|fuel|fastag|bus|auto)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Travel"
        Regex("""\b(amazon|flipkart|myntra|ajio|meesho|nykaa|dmart|reliance|mall|store|shop)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Shopping"
        Regex("""\b(jio|airtel|vi|bsnl|electricity|bescom|tata power|water|gas|recharge|bill|netflix|spotify|wifi|broadband)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Bills"
        Regex("""\b(upi|transfer|sent to|received from|paytm|gpay|phonepe)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Transfers"
        else -> "Other"
    }
}
