package com.relay.assistant.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.GuardianDto
import com.relay.assistant.data.model.Speaker
import com.relay.assistant.ui.components.IntentChip
import com.relay.assistant.ui.theme.RelayColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CallSummaryScreen(
    call: CallDto?,
    guardians: List<GuardianDto> = emptyList(),
    onBack: () -> Unit,
    onToggleSpam: (String, Boolean) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var transcriptExpanded by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    val player = remember { MediaPlayer() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player.release() }
        }
    }

    Scaffold(
        containerColor = RelayColors.Background,
        topBar = {
            TopAppBar(
                title = { Text("Call summary") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (call != null) {
                        IconButton(onClick = { onDelete(call.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete call", tint = RelayColors.Danger)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (call == null) {
            Column(modifier = Modifier.padding(padding).padding(16.dp)) {
                Text("Loading call…")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(call.callerLabel ?: call.fromNumber, style = MaterialTheme.typography.headlineMedium)
                        Text("${call.fromNumber} • ${call.durationS}s", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IntentChip(call.intent)
                        if (call.urgent) {
                            Surface(shape = RoundedCornerShape(8.dp), color = RelayColors.Indigo) {
                                Text(
                                    "Important",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (call.spam) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = RelayColors.DangerSoft)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = RelayColors.Danger)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scam / Spam Shield Alert", style = MaterialTheme.typography.titleMedium, color = Color(0xFFB91C1C))
                                Text("Never share OTP, UPI PIN, or KYC details over phone.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("AI SUMMARY", style = MaterialTheme.typography.labelMedium, color = RelayColors.Indigo)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            call.summary ?: "No summary available yet.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    runCatching {
                                        val digits = call.fromNumber.filter { it.isDigit() }
                                        val msg = Uri.encode("Hi, thanks for calling. Following up on: ${call.summary ?: "your call"}")
                                        val url = if (digits.isNotEmpty()) "https://wa.me/$digits?text=$msg" else "https://wa.me/?text=$msg"
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "WhatsApp not available", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.MintDark)
                            ) {
                                Icon(Icons.Rounded.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reply on WhatsApp")
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val i = Intent(Intent.ACTION_INSERT).apply {
                                            data = CalendarContract.Events.CONTENT_URI
                                            putExtra(CalendarContract.Events.TITLE, "Follow up: ${call.callerLabel ?: call.fromNumber}")
                                            putExtra(CalendarContract.Events.DESCRIPTION, call.summary ?: "")
                                        }
                                        context.startActivity(i)
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "No calendar app found", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add to calendar")
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${call.fromNumber}")).apply {
                                            putExtra("sms_body", "Hi, following up on your call.")
                                        }
                                        context.startActivity(i)
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "No SMS app found", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send SMS")
                            }
                            OutlinedButton(
                                onClick = { onToggleSpam(call.id, !call.spam) }
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (call.spam) "Mark safe" else "Report spam")
                            }
                            Button(
                                onClick = {
                                    runCatching {
                                        val guardianDigits = guardians.firstOrNull()?.phone?.filter { it.isDigit() }.orEmpty()
                                        val msg = Uri.encode(
                                            "Relay Shield Alert: Suspicious call from ${call.callerLabel ?: call.fromNumber} (${call.fromNumber}). Summary: ${call.summary ?: "Please check on me."}"
                                        )
                                        val url = if (guardianDigits.isNotEmpty()) {
                                            "https://wa.me/$guardianDigits?text=$msg"
                                        } else {
                                            "https://wa.me/?text=$msg"
                                        }
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "WhatsApp not available", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Danger)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Alert Family on WhatsApp")
                            }
                        }
                    }
                }
            }

            if (!call.recordingUrl.isNullOrBlank()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (playing) {
                                        runCatching { player.pause() }
                                        playing = false
                                    } else {
                                        runCatching {
                                            player.reset()
                                            player.setDataSource(call.recordingUrl)
                                            player.prepareAsync()
                                            player.setOnPreparedListener {
                                                it.start()
                                                playing = true
                                            }
                                            player.setOnCompletionListener { playing = false }
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play recording",
                                    tint = RelayColors.Indigo
                                )
                            }
                            Text(
                                if (playing) "Playing call recording…" else "Call recording (${call.durationS}s)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { transcriptExpanded = !transcriptExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Full transcript (${call.transcript.size})", style = MaterialTheme.typography.titleMedium)
                            Icon(
                                if (transcriptExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                        }
                        if (transcriptExpanded) {
                            Spacer(Modifier.height(12.dp))
                            if (call.transcript.isEmpty()) {
                                Text("No transcript turns recorded.", style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    call.transcript.forEach { turn ->
                                        val who = when (turn.speaker) {
                                            Speaker.CALLER -> "Caller"
                                            Speaker.ASSISTANT -> "Relay"
                                            Speaker.USER -> "You"
                                        }
                                        Column {
                                            Text(
                                                who,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (turn.speaker == Speaker.CALLER) RelayColors.Muted else RelayColors.Indigo,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(turn.text, style = MaterialTheme.typography.bodyLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
