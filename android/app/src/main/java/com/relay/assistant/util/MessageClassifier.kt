package com.relay.assistant.util

import com.relay.assistant.data.model.IntentType

data class MessageClassification(
    val intent: IntentType,
    val label: String,
    val isFraud: Boolean
)

object MessageClassifier {

    private val fraudRegex = Regex(
        """\b(digital arrest|cbi|ncb|trai|police|kyc|otp|upi|aadhaar|pan card|customs|seized|electricity.*disconnect|lottery|prize|winner|crypto|arrest warrant|share pin|cvv|suspended|blocked.*account|verify.*kyc)\b""",
        RegexOption.IGNORE_CASE
    )

    private val marketingRegex = Regex(
        """\b(offer|promotion|discount|sale|cashback|promo|coupon|pre-approved|credit card|personal loan|insurance|emi|warranty|voucher|limited time|flat \d+%|unsubscribe|deal)\b""",
        RegexOption.IGNORE_CASE
    )

    private val deliveryRegex = Regex(
        """\b(deliver|delivery|package|parcel|courier|amazon|flipkart|swiggy|zomato|bluedart|delhivery|dtdc|fedex|dhl|out for delivery|arriving today|shipped|order #)\b""",
        RegexOption.IGNORE_CASE
    )

    private val bankRegex = Regex(
        """\b(bank|sbi|hdfc|icici|axis|kotak|credited|debited|transaction|a/c|account|neft|imps|rtgs|upi ref)\b""",
        RegexOption.IGNORE_CASE
    )

    private val medicalRegex = Regex(
        """\b(doctor|dr\.|clinic|hospital|appointment|pharmacy|prescription|lab report|medical)\b""",
        RegexOption.IGNORE_CASE
    )

    fun classify(text: String, sender: String = ""): MessageClassification {
        val combined = "$sender $text"
        return when {
            fraudRegex.containsMatchIn(combined) -> MessageClassification(IntentType.SPAM, "Fraud / Scam", isFraud = true)
            deliveryRegex.containsMatchIn(combined) -> MessageClassification(IntentType.DELIVERY, "Delivery", isFraud = false)
            marketingRegex.containsMatchIn(combined) -> MessageClassification(IntentType.MARKETING, "Marketing / Promo", isFraud = false)
            bankRegex.containsMatchIn(combined) -> MessageClassification(IntentType.BANK, "Bank / Alert", isFraud = false)
            medicalRegex.containsMatchIn(combined) -> MessageClassification(IntentType.MEDICAL, "Medical", isFraud = false)
            else -> MessageClassification(IntentType.PERSONAL, "Personal / General", isFraud = false)
        }
    }
}
