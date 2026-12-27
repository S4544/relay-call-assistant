package com.relay.assistant.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * Wire DTOs — field names mirror API_CONTRACT.md exactly. Enums are kept as raw strings and mapped
 * to domain enums in Mappers.kt so that new server values never crash deserialization.
 */

@Serializable
data class TranscriptTurnDto(val speaker: String = "caller", val text: String = "", val tMs: Long = 0)

@Serializable
data class CallDto(
    val id: String,
    val fromNumber: String = "",
    val callerLabel: String? = null,
    val status: String = "ended",
    val intent: String = "unknown",
    val spam: Boolean = false,
    val urgent: Boolean = false,
    val startedAt: String? = null,
    val durationS: Int = 0,
    val summary: String? = null,
    val actions: List<String> = emptyList(),
    val recordingUrl: String? = null,
    val transcript: List<TranscriptTurnDto> = emptyList(),
)

@Serializable
data class InstructionDto(val id: String, val category: String = "", val text: String = "", val enabled: Boolean = true)

@Serializable
data class NewInstructionDto(val category: String, val text: String, val enabled: Boolean)

/** Partial update for PUT /api/instructions/:id — null fields are omitted (explicitNulls = false). */
@Serializable
data class InstructionPatchDto(val category: String? = null, val text: String? = null, val enabled: Boolean? = null)

@Serializable
data class AssistantConfigDto(
    val assistantName: String = "Relay",
    val userName: String = "",
    val greeting: String = "",
    val voice: String = "",
    val screenUnknown: Boolean = true,
    val globalSpamMute: Boolean = false,
    val relayNumber: String = "",
)

@Serializable
data class StatsDto(val screenedToday: Int = 0, val spamBlockedToday: Int = 0, val needAttention: Int = 0)

@Serializable
data class HealthDto(val ok: Boolean = false, val mode: String? = null)

@Serializable
data class ReplyDto(val text: String)

@Serializable
data class JoinDto(val mode: String = "conference", val dialIn: String? = null)

@Serializable
data class SimulateCallDto(val fromNumber: String? = null, val scenario: String? = null)

@Serializable
data class ScreeningEventDto(val fromNumber: String)

@Serializable
data class ScreeningResultDto(val label: String? = null, val spamScore: Double? = null)

/** Generic envelope for WS messages; specific fields are decoded according to [type]. */
@Serializable
data class WsMessageDto(
    val type: String,
    val call: CallDto? = null,
    val callId: String? = null,
    val turn: TranscriptTurnDto? = null,
    val intent: String? = null,
    val reason: String? = null,
)

@Suppress("unused")
private typealias Json = JsonObject
