package com.relay.assistant.util

import android.content.Context
import android.content.Intent
import android.net.Uri

enum class CarrierPreset(val label: String) {
    GSM("AT&T / T-Mobile / Global GSM"),
    VERIZON("Verizon")
}

data class ForwardingCodes(
    val busy: String,
    val noAnswer: String,
    val unreachable: String,
    val disableAll: String
)

object CarrierForwarding {
    fun sanitizeNumber(raw: String): String =
        raw.filter { it.isDigit() || it == '+' }

    fun buildCodes(preset: CarrierPreset, relayNumber: String): ForwardingCodes {
        val num = sanitizeNumber(relayNumber).ifBlank { "+15555550100" }
        return when (preset) {
            CarrierPreset.GSM -> ForwardingCodes(
                busy = "**67*$num#",
                noAnswer = "**61*$num**20#",
                unreachable = "**62*$num#",
                disableAll = "##002#"
            )
            CarrierPreset.VERIZON -> ForwardingCodes(
                busy = "*71$num",
                noAnswer = "*71$num",
                unreachable = "*71$num",
                disableAll = "*73"
            )
        }
    }

    fun dialMmiCode(context: Context, mmiCode: String) {
        val encoded = Uri.encode(mmiCode)
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
