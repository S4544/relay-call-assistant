package com.relay.assistant.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.relay.assistant.data.repository.RelayRepository
import com.relay.assistant.util.Notifications
import com.relay.assistant.util.UpiParser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Real-time SMS receiver for Indian Bank & UPI alerts (SBI, HDFC, ICICI, Axis,
 * Kotak, PNB, etc.) so UPI payments from any app are captured even if
 * Notification Access is disabled or grouped by the SMS app.
 */
@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {

    @Inject lateinit var repo: RelayRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (msgs.isNullOrEmpty()) return

        val sender = msgs.firstOrNull()?.displayOriginatingAddress?.trim().orEmpty()
        val body = msgs.joinToString("") { it.messageBody.orEmpty() }.trim()
        if (body.isBlank()) return

        val parsed = UpiParser.parse(body, sender, "SMS") ?: return

        val pending = goAsync()
        scope.launch {
            try {
                repo.addTransaction(
                    amount = parsed.amount,
                    type = parsed.type,
                    merchant = parsed.merchant,
                    category = parsed.category,
                    sourceApp = "SMS",
                    rawText = body
                ).onSuccess { tx ->
                    val sign = if (tx.type == "credit") "+" else "-"
                    Notifications.showMessageClassificationAlert(
                        context = context.applicationContext,
                        appName = "Bank SMS",
                        sender = tx.merchant,
                        categoryLabel = "Expense Tracked (${sign}₹${tx.amount.toInt()})",
                        preview = "${tx.category} • Logged to Spend",
                        isFraud = false
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
