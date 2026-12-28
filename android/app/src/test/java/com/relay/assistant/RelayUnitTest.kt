package com.relay.assistant

import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.CallStatus
import com.relay.assistant.data.model.IntentType
import com.relay.assistant.data.model.Speaker
import com.relay.assistant.data.model.TranscriptTurn
import com.relay.assistant.util.CarrierForwarding
import com.relay.assistant.util.CarrierPreset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayUnitTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Test
    fun `gsm forwarding codes include busy no-answer unreachable and disable`() {
        val codes = CarrierForwarding.buildCodes(CarrierPreset.GSM, "+1 (415) 555-0100")
        assertEquals("**67*+14155550100#", codes.busy)
        assertEquals("**61*+14155550100**20#", codes.noAnswer)
        assertEquals("**62*+14155550100#", codes.unreachable)
        assertEquals("##002#", codes.disableAll)
    }

    @Test
    fun `verizon forwarding codes use star71 and star73`() {
        val codes = CarrierForwarding.buildCodes(CarrierPreset.VERIZON, "+15555550100")
        assertEquals("*71+15555550100", codes.busy)
        assertEquals("*73", codes.disableAll)
    }

    @Test
    fun `call dto deserializes from API contract json`() {
        val raw = """
            {
              "id": "call-1",
              "fromNumber": "+14155550182",
              "callerLabel": "Amazon Delivery",
              "status": "ended",
              "intent": "delivery",
              "spam": false,
              "urgent": false,
              "startedAt": "2026-12-27T16:00:00.000Z",
              "durationS": 24,
              "summary": "Left package at front door.",
              "actions": ["call_back"],
              "recordingUrl": null,
              "transcript": [
                {"speaker": "caller", "text": "Package at door", "tMs": 1200}
              ]
            }
        """.trimIndent()
        val call = json.decodeFromString(CallDto.serializer(), raw)
        assertEquals("call-1", call.id)
        assertEquals(CallStatus.ENDED, call.status)
        assertEquals(IntentType.DELIVERY, call.intent)
        assertEquals(1, call.transcript.size)
        assertEquals(Speaker.CALLER, call.transcript.first().speaker)
        assertTrue(call.actions.contains("call_back"))
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @Test
    fun `simulate call request omits null fields when explicitNulls is false`() {
        val outJson = Json { encodeDefaults = true; explicitNulls = false }
        val body = outJson.encodeToString(
            com.relay.assistant.data.model.SimulateCallRequest.serializer(),
            com.relay.assistant.data.model.SimulateCallRequest(scenario = "delivery")
        )
        assertEquals("""{"scenario":"delivery"}""", body)
    }
}
