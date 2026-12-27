package com.relay.assistant.service

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.content.ContextCompat
import com.relay.assistant.data.preferences.RelayPreferences
import com.relay.assistant.data.repository.RelayRepository
import com.relay.assistant.util.Notifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class RelayScreeningService : CallScreeningService() {

    @Inject lateinit var prefs: RelayPreferences
    @Inject lateinit var repo: RelayRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        val screenUnknown = runBlocking { prefs.isScreenUnknownEnabled() }

        if (!screenUnknown || number.isBlank() || isSavedContact(number)) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        // Rejecting the call triggers carrier conditional busy forwarding (**67* / *71)
        // which sends the caller to our cloud Relay number.
        val response = CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(true)
            .setSkipCallLog(false)
            .setSkipNotification(true)
            .build()
        respondToCall(callDetails, response)

        scope.launch {
            val rep = repo.reportScreeningEvent(number).getOrNull()
            Notifications.showIncomingScreeningAlert(
                context = applicationContext,
                fromNumber = number,
                label = rep?.label ?: "Unknown caller",
                spamScore = rep?.spamScore ?: 0.0
            )
        }
    }

    private fun isSavedContact(phoneNumber: String): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        return runCatching {
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use {
                it.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }
}
