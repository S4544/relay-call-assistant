package com.relay.assistant.data.remote

import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.IntentType
import com.relay.assistant.data.model.TranscriptTurn
import com.relay.assistant.data.model.WsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RelayWebSocketClient @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private var socket: WebSocket? = null
    private var connectJob: Job? = null
    private var currentUrl: String? = null
    private var shouldRun = false

    fun connect(baseHttpUrl: String, userId: String, firebaseToken: String? = null) {
        val wsBase = baseHttpUrl.trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val target = if (!firebaseToken.isNullOrBlank()) {
            "$wsBase/ws?token=${android.net.Uri.encode(firebaseToken)}"
        } else {
            "$wsBase/ws?userId=$userId"
        }
        if (shouldRun && currentUrl == target && socket != null) return
        currentUrl = target
        shouldRun = true
        connectJob?.cancel()
        connectJob = scope.launch {
            var backoffMs = 1000L
            while (shouldRun) {
                openOnce(target)
                // Wait until disconnected before retrying
                while (shouldRun && socket != null) {
                    delay(1000L)
                }
                if (!shouldRun) break
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            }
        }
    }

    private fun openOnce(url: String) {
        socket?.cancel()
        val req = Request.Builder().url(url).build()
        socket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _connected.value = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseWsMessage(text)?.let { _events.tryEmit(it) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
                if (socket === webSocket) socket = null
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _connected.value = false
                if (socket === webSocket) socket = null
            }
        })
    }

    fun disconnect() {
        shouldRun = false
        connectJob?.cancel()
        socket?.close(1000, "bye")
        socket = null
        _connected.value = false
    }

    fun parseWsMessage(raw: String): WsEvent? {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            when (obj["type"]?.jsonPrimitive?.content) {
                "call_started" -> {
                    val call = json.decodeFromJsonElement(CallDto.serializer(), obj.getValue("call"))
                    WsEvent.CallStarted(call)
                }
                "transcript" -> {
                    val callId = obj.getValue("callId").jsonPrimitive.content
                    val turn = json.decodeFromJsonElement(TranscriptTurn.serializer(), obj.getValue("turn"))
                    WsEvent.Transcript(callId, turn)
                }
                "intent" -> {
                    val callId = obj.getValue("callId").jsonPrimitive.content
                    val intent = json.decodeFromJsonElement(IntentType.serializer(), obj.getValue("intent"))
                    val reason = obj["reason"]?.jsonPrimitive?.content ?: ""
                    WsEvent.IntentDetected(callId, intent, reason)
                }
                "call_updated" -> {
                    val call = json.decodeFromJsonElement(CallDto.serializer(), obj.getValue("call"))
                    WsEvent.CallUpdated(call)
                }
                "call_ended" -> {
                    val call = json.decodeFromJsonElement(CallDto.serializer(), obj.getValue("call"))
                    WsEvent.CallEnded(call)
                }
                else -> null
            }
        }.getOrNull()
    }
}
