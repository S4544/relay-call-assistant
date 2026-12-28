package com.relay.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.CallStatus
import com.relay.assistant.data.model.Speaker
import com.relay.assistant.ui.components.IntentChip
import com.relay.assistant.ui.theme.RelayColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveCallScreen(
    call: CallDto?,
    onBack: () -> Unit,
    onSendReply: (String) -> Unit,
    onJoinCall: () -> Unit,
    onEndCall: () -> Unit,
    onViewSummary: (String) -> Unit = {}
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val turns = call?.transcript.orEmpty()

    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) listState.animateScrollToItem(turns.lastIndex)
    }

    Scaffold(
        containerColor = RelayColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Live AI Screening", style = MaterialTheme.typography.titleMedium)
                        Text(
                            call?.let { "${it.callerLabel ?: it.fromNumber} • ${it.status.name.lowercase()}" } ?: "Waiting for call…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (call != null) {
                        IntentChip(call.intent, modifier = Modifier.padding(end = 12.dp))
                    } else {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = RelayColors.MintDark, modifier = Modifier.padding(end = 12.dp))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(turns) { turn ->
                    val isCaller = turn.speaker == Speaker.CALLER
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (isCaller) Alignment.CenterStart else Alignment.CenterEnd
                    ) {
                        Surface(
                            modifier = Modifier.widthIn(max = 290.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = when (turn.speaker) {
                                Speaker.CALLER -> RelayColors.Surface
                                Speaker.ASSISTANT -> RelayColors.Indigo
                                Speaker.USER -> RelayColors.MintSoft
                            }
                        ) {
                            Text(
                                text = turn.text,
                                color = when (turn.speaker) {
                                    Speaker.ASSISTANT -> Color.White
                                    else -> RelayColors.Ink
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            if (call != null && call.status != CallStatus.ENDED) {
                Surface(color = RelayColors.Surface, shadowElevation = 4.dp) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val quickReplies = listOf("Leave it at the door", "Call back later", "Ask for email")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickReplies.forEach { chip ->
                                AssistChip(onClick = { onSendReply(chip) }, label = { Text(chip) })
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                placeholder = { Text("Tell Relay what to say…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (draft.isNotBlank()) {
                                        onSendReply(draft)
                                        draft = ""
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = RelayColors.Indigo)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onJoinCall,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RelayColors.Mint,
                                    contentColor = RelayColors.Ink
                                )
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Join call", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onEndCall,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Danger)
                            ) {
                                Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("End")
                            }
                        }
                    }
                }
            } else if (call != null && call.status == CallStatus.ENDED) {
                Surface(color = RelayColors.Surface, shadowElevation = 4.dp) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Button(
                            onClick = { onViewSummary(call.id) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                        ) {
                            Text("View AI summary", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
