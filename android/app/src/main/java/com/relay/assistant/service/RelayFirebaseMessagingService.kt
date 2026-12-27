package com.relay.assistant.service

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.relay.assistant.data.repository.RelayRepository
import com.relay.assistant.util.Notifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class RelayFirebaseMessagingService : FirebaseMessagingService() {

    @Inject lateinit var repo: RelayRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        scope.launch { repo.registerFcmToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data["type"] == "call_started") {
            val callId = data["callId"].orEmpty()
            val fromNumber = data["fromNumber"] ?: "Unknown"
            val label = data["callerLabel"]?.takeIf { it.isNotBlank() } ?: "Incoming call"
            Notifications.showIncomingScreeningAlert(
                context = applicationContext,
                fromNumber = fromNumber,
                label = label,
                spamScore = 0.0
            )
            if (callId.isNotBlank()) {
                scope.launch { repo.getCallDetail(callId) }
            }
        }
    }
}
