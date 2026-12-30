package com.relay.assistant.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.relay.assistant.data.preferences.RelayPreferences
import com.relay.assistant.data.repository.RelayRepository
import com.relay.assistant.util.MessageClassifier
import com.relay.assistant.util.Notifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Listens to incoming message & call notifications from ALL apps (WhatsApp,
 * SMS/Messages, Telegram, Gmail, Truecaller, etc.), classifies them as
 * Fraud/Scam, Marketing, Delivery, Bank, Medical, or Personal, alerts the user,
 * and logs them to Relay Shield.
 */
@AndroidEntryPoint
class RelayNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var repo: RelayRepository
    @Inject lateinit var prefs: RelayPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val smallText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val linesText = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(" ") { it?.toString()?.trim().orEmpty() }
            .orEmpty()
        val body = bigText.ifBlank { smallText }.ifBlank { linesText }
        val fullText = listOf(title, body, linesText).filter { it.isNotBlank() }.distinct().joinToString(" • ")

        if (fullText.length < 3) return

        val screenEnabled = runCatching { runBlocking { prefs.isScreenUnknownEnabled() } }.getOrDefault(true)
        if (!screenEnabled) return

        val dedupeKey = "$pkg|$title|$body"
        val now = System.currentTimeMillis()
        synchronized(recentMessages) {
            val prev = recentMessages[dedupeKey]
            if (prev != null && now - prev < 15_000L) return
            recentMessages[dedupeKey] = now
            if (recentMessages.size > 100) recentMessages.clear()
        }

        val appName = resolveAppName(pkg)

        val sender = title.ifBlank { appName }

        // 0. Auto-detect UPI AutoPay / Subscription Mandates
        val parsedMandate = com.relay.assistant.util.UpiParser.parseMandate(fullText, sender, appName)
        if (parsedMandate != null) {
            scope.launch {
                repo.addMandate(
                    serviceName = parsedMandate.serviceName,
                    amount = parsedMandate.amount,
                    appName = parsedMandate.appName,
                    cycle = parsedMandate.cycle,
                    rawText = fullText
                )
            }
        }

        // 1. Auto-capture UPI / Bank transactions (GPay, PhonePe, Paytm, Bank SMS) using title + body
        val parsedUpi = com.relay.assistant.util.UpiParser.parse(fullText, sender, appName)
        if (parsedUpi != null) {
            scope.launch {
                repo.addTransaction(
                    amount = parsedUpi.amount,
                    type = parsedUpi.type,
                    merchant = parsedUpi.merchant,
                    category = parsedUpi.category,
                    sourceApp = appName,
                    rawText = fullText
                ).onSuccess { tx ->
                    val sign = if (tx.type == "credit") "+" else "-"
                    Notifications.showMessageClassificationAlert(
                        context = applicationContext,
                        appName = appName,
                        sender = tx.merchant,
                        categoryLabel = "Expense Tracked (${sign}₹${tx.amount.toInt()})",
                        preview = "${tx.category} • Logged to Spend",
                        isFraud = false
                    )
                }
            }
        }

        if (parsedUpi != null) return

        val classification = MessageClassifier.classify(fullText, sender)

        // Priority filter: skip normal personal chats so they don't spam notifications or fill the backend.
        // Only Fraud, Marketing, Delivery, Bank, and Medical alerts are surfaced and logged.
        if (classification.intent == com.relay.assistant.data.model.IntentType.PERSONAL) return

        // Show instant classification alert to the user
        Notifications.showMessageClassificationAlert(
            context = applicationContext,
            appName = appName,
            sender = sender,
            categoryLabel = classification.label,
            preview = fullText,
            isFraud = classification.isFraud
        )

        // Persist & run AI summary on backend so it shows in Recent Alerts & Scam Feed
        scope.launch {
            runCatching {
                repo.analyzeCall(
                    fromNumber = appName,
                    callerLabel = "$sender ($appName)",
                    transcriptText = "[$appName] $sender: $fullText"
                )
            }
        }
    }

    private fun resolveAppName(pkg: String): String = when (pkg) {
        "com.google.android.apps.nbu.paisa.user" -> "GPay"
        "com.phonepe.app" -> "PhonePe"
        "net.one97.paytm" -> "Paytm"
        "in.org.npci.upiapp" -> "BHIM"
        "com.dreamplug.androidapp" -> "CRED"
        "com.instagram.android" -> "Instagram"
        "com.snapchat.android" -> "Snapchat"
        "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
        "org.telegram.messenger", "org.telegram.messenger.web" -> "Telegram"
        "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging" -> "SMS"
        "com.google.android.gm" -> "Gmail"
        else -> runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    companion object {
        private val recentMessages = LinkedHashMap<String, Long>()
    }
}
