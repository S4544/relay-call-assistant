package com.relay.assistant.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.relay.assistant.data.repository.RelayRepository
import com.relay.assistant.util.Notifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Fallback incoming-call detector so real phone calls are logged to Recent calls
 * even on OEM devices (Xiaomi, Vivo, Oppo, Samsung) where ROLE_CALL_SCREENING
 * is not granted or is bypassed by the default dialer.
 */
@AndroidEntryPoint
class PhoneStateReceiver : BroadcastReceiver() {

    @Inject lateinit var repo: RelayRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        @Suppress("DEPRECATION")
        val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)?.trim()
        val number = rawNumber?.takeIf { it.isNotBlank() } ?: "Incoming call"

        val now = System.currentTimeMillis()
        synchronized(Companion) {
            if (number == lastNumber && now - lastAtMs < 10_000L) return
            lastNumber = number
            lastAtMs = now
        }

        if (rawNumber != null && isSavedContact(context, rawNumber)) return

        val pending = goAsync()
        scope.launch {
            try {
                val rep = repo.reportScreeningEvent(number).getOrNull()
                repo.refreshAll()
                Notifications.showIncomingScreeningAlert(
                    context = context.applicationContext,
                    fromNumber = number,
                    label = rep?.label ?: "Incoming call",
                    spamScore = rep?.spamScore ?: 0.0
                )
            } finally {
                pending.finish()
            }
        }
    }

    private fun isSavedContact(context: Context, phoneNumber: String): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
        return runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use {
                it.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    companion object {
        @Volatile private var lastNumber: String? = null
        @Volatile private var lastAtMs: Long = 0L

        fun markScreened(number: String) {
            synchronized(this) {
                lastNumber = number
                lastAtMs = System.currentTimeMillis()
            }
        }
    }
}
