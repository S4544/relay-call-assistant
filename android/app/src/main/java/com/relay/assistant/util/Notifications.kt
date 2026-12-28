package com.relay.assistant.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.relay.assistant.MainActivity

object Notifications {
    const val CHANNEL_SCREENING = "relay_screening_live"
    const val CHANNEL_MESSAGE_SHIELD = "relay_message_shield"
    private const val NOTIF_ID_LIVE = 1001

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_SCREENING,
            "Live Call Screening",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when Relay is screening an incoming unknown call"
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        val msgChannel = NotificationChannel(
            CHANNEL_MESSAGE_SHIELD,
            "All-App Message & Fraud Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts classifying incoming messages from any app as Fraud, Marketing, Delivery, or Bank"
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
        nm.createNotificationChannel(msgChannel)
    }

    fun showIncomingScreeningAlert(
        context: Context,
        fromNumber: String,
        label: String,
        spamScore: Double
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_live", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val subtitle = if (spamScore >= 0.7) {
            "$label (${(spamScore * 100).toInt()}% fraud risk) • Relay Shield alert"
        } else {
            "$label • Relay Shield is screening"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_SCREENING)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Incoming Call: $fromNumber")
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_LIVE, notif)
    }

    fun showMessageClassificationAlert(
        context: Context,
        appName: String,
        sender: String,
        categoryLabel: String,
        preview: String,
        isFraud: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val notifId = ((appName + sender + preview).hashCode() and 0x7fffffff).coerceAtLeast(2000)
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isFraud) {
            "FRAUD ALERT • $appName ($sender)"
        } else {
            "$categoryLabel • $appName ($sender)"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_MESSAGE_SHIELD)
            .setSmallIcon(if (isFraud) android.R.drawable.ic_dialog_alert else android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$categoryLabel detected from $sender ($appName):\n$preview"))
            .setPriority(if (isFraud) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notif)
    }
}
