package com.relay.assistant.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class IntentType {
    @SerialName("delivery") DELIVERY,
    @SerialName("spam") SPAM,
    @SerialName("marketing") MARKETING,
    @SerialName("medical") MEDICAL,
    @SerialName("bank") BANK,
    @SerialName("personal") PERSONAL,
    @SerialName("business") BUSINESS,
    @SerialName("unknown") UNKNOWN;

    fun displayName(): String = when (this) {
        SPAM -> "Fraud / Scam"
        MARKETING -> "Marketing"
        DELIVERY -> "Delivery"
        BANK -> "Bank / Alert"
        else -> name.lowercase().replaceFirstChar { it.uppercase() }
    }
}

@Serializable
enum class CallStatus {
    @SerialName("ringing") RINGING,
    @SerialName("ai_active") AI_ACTIVE,
    @SerialName("user_joined") USER_JOINED,
    @SerialName("ended") ENDED
}

@Serializable
enum class Speaker {
    @SerialName("caller") CALLER,
    @SerialName("assistant") ASSISTANT,
    @SerialName("user") USER
}

@Serializable
data class TranscriptTurn(
    val speaker: Speaker,
    val text: String,
    val tMs: Long = 0L
)

@Serializable
data class CallDto(
    val id: String,
    val fromNumber: String,
    val callerLabel: String? = null,
    val status: CallStatus = CallStatus.RINGING,
    val intent: IntentType = IntentType.UNKNOWN,
    val spam: Boolean = false,
    val urgent: Boolean = false,
    val startedAt: String = "",
    val durationS: Int = 0,
    val summary: String? = null,
    val actions: List<String> = emptyList(),
    val recordingUrl: String? = null,
    val transcript: List<TranscriptTurn> = emptyList()
)

@Serializable
data class InstructionDto(
    val id: String,
    val category: String,
    val text: String,
    val enabled: Boolean
)

@Serializable
data class CreateInstructionRequest(
    val category: String,
    val text: String,
    val enabled: Boolean = true
)

@Serializable
data class UpdateInstructionRequest(
    val category: String? = null,
    val text: String? = null,
    val enabled: Boolean? = null
)

@Serializable
data class AssistantConfigDto(
    val assistantName: String,
    val userName: String,
    val greeting: String,
    val voice: String,
    val screenUnknown: Boolean,
    val globalSpamMute: Boolean,
    val relayNumber: String,
    val userPhone: String = ""
)

@Serializable
data class FcmTokenRequest(val token: String)

@Serializable
data class StatsDto(
    val screenedToday: Int = 0,
    val spamBlockedToday: Int = 0,
    val needAttention: Int = 0
)

@Serializable
data class HealthResponse(
    val ok: Boolean,
    val mode: String = "simulated"
)

@Serializable
data class ReplyRequest(val text: String)

@Serializable
data class JoinResponse(val mode: String, val dialIn: String? = null)

@Serializable
data class SimulateCallRequest(
    val fromNumber: String? = null,
    val scenario: String? = null
)

@Serializable
data class AnalyzeCallRequest(
    val fromNumber: String = "Unknown",
    val callerLabel: String? = null,
    val transcriptText: String
)

@Serializable
data class UpdateCallRequest(
    val spam: Boolean? = null,
    val urgent: Boolean? = null,
    val callerLabel: String? = null
)

@Serializable
data class ScreeningEventRequest(val fromNumber: String)

@Serializable
data class ScreeningEventResponse(val label: String, val spamScore: Double)

@Serializable
data class GuardianDto(
    val id: String,
    val name: String,
    val phone: String,
    val relation: String = "Family"
)

@Serializable
data class CreateGuardianRequest(
    val name: String,
    val phone: String,
    val relation: String = "Family"
)

@Serializable
data class ScamReportDto(
    val number: String,
    val spamScore: Double,
    val label: String,
    val reports: Int
)

@Serializable
data class ReportScamRequest(
    val fromNumber: String,
    val label: String
)

@Serializable
data class TransactionDto(
    val id: String,
    val amount: Double,
    val type: String = "debit",
    val merchant: String,
    val category: String = "Other",
    val sourceApp: String = "Manual",
    val rawText: String = "",
    val timestamp: String = ""
)

@Serializable
data class CreateTransactionRequest(
    val amount: Double? = null,
    val type: String? = null,
    val merchant: String? = null,
    val category: String? = null,
    val sourceApp: String? = null,
    val rawText: String? = null
)

@Serializable
data class BudgetDto(
    val monthlyBudget: Double = 15000.0
)

@Serializable
data class MandateDto(
    val id: String,
    val serviceName: String,
    val amount: Double,
    val appName: String = "UPI",
    val cycle: String = "Monthly",
    val status: String = "Active",
    val nextDueAt: String = "Monthly",
    val rawText: String = ""
)

@Serializable
data class CreateMandateRequest(
    val serviceName: String,
    val amount: Double,
    val appName: String = "UPI",
    val cycle: String = "Monthly",
    val status: String = "Active",
    val nextDueAt: String = "Monthly",
    val rawText: String = ""
)

@Serializable
data class UpdateMandateRequest(
    val status: String
)

sealed interface WsEvent {
    data class CallStarted(val call: CallDto) : WsEvent
    data class Transcript(val callId: String, val turn: TranscriptTurn) : WsEvent
    data class IntentDetected(val callId: String, val intent: IntentType, val reason: String) : WsEvent
    data class CallUpdated(val call: CallDto) : WsEvent
    data class CallEnded(val call: CallDto) : WsEvent
}
