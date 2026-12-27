package com.relay.assistant.service

/**
 * Production push-notification hook.
 *
 * In this prototype, live call events stream over the WebSocket while the app
 * is in the foreground. In production, when the app is backgrounded or killed,
 * the backend sends a high-priority FCM data message (`type=call_started`, `callId=...`)
 * so a FirebaseMessagingService implementation wakes the device and posts the
 * full-screen caller card notification.
 */
interface FcmService {
    fun onTokenRefreshed(token: String)
    fun onCallPushReceived(callId: String, fromNumber: String, label: String?)
}
