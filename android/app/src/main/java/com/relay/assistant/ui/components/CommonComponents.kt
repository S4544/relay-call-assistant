package com.relay.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.IntentType
import com.relay.assistant.ui.theme.RelayColors
import com.relay.assistant.ui.theme.intentColors

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.Dp

@Composable
fun RelayLogoBadge(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(size * 0.28f),
        color = RelayColors.Indigo
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(size * 0.2f),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val barW = size * 0.09f
            Box(Modifier.width(barW).height(size * 0.24f).clip(CircleShape).background(RelayColors.Mint))
            Box(Modifier.width(barW).height(size * 0.44f).clip(CircleShape).background(RelayColors.Mint))
            Box(Modifier.width(barW).height(size * 0.62f).clip(CircleShape).background(Color.White))
            Box(Modifier.width(barW).height(size * 0.44f).clip(CircleShape).background(RelayColors.Mint))
            Box(Modifier.width(barW).height(size * 0.24f).clip(CircleShape).background(RelayColors.Mint))
        }
    }
}

@Composable
fun IntentChip(intent: IntentType, modifier: Modifier = Modifier) {
    val (bg, fg) = intentColors(intent)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = intent.displayName(),
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun CallRowCard(call: CallDto, onClick: () -> Unit) {
    val icon = when (call.intent) {
        IntentType.DELIVERY -> Icons.Rounded.LocalShipping
        IntentType.SPAM -> Icons.Rounded.Shield
        IntentType.MARKETING -> Icons.Rounded.Campaign
        IntentType.MEDICAL -> Icons.Rounded.MedicalServices
        else -> Icons.Rounded.Person
    }
    val (bg, fg) = intentColors(call.intent)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = call.callerLabel ?: call.fromNumber,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (call.urgent) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = RelayColors.WarningSoft
                        ) {
                            Text(
                                "Urgent",
                                color = Color(0xFFB45309),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = call.summary ?: call.fromNumber,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IntentChip(call.intent)
                    if (call.durationS > 0) {
                        Text("${call.durationS}s", style = MaterialTheme.typography.labelMedium, color = RelayColors.Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingCallerOverlay(
    call: CallDto,
    intentReason: String?,
    onTakeOver: () -> Unit,
    onLetRelayHandle: () -> Unit,
    onDecline: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9111322))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1D243B),
                border = BorderStroke(1.5.dp, RelayColors.Mint)
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(RelayColors.Mint)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "RELAY AI SCREENING",
                            color = RelayColors.Mint,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = call.callerLabel ?: "Unknown number",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = call.fromNumber,
                        color = Color(0xFFB4BCD0),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Relay is talking…", color = Color.White, fontWeight = FontWeight.Medium)
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = RelayColors.Mint)
                    }
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RelayColors.MintSoft
                    ) {
                        Text(
                            text = intentReason ?: "${call.intent.displayName()} • Listening for caller intent",
                            color = RelayColors.MintDark,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    val lastLine = call.transcript.lastOrNull()?.text
                    if (!lastLine.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "“$lastLine”",
                            color = Color(0xFFD5DDF2),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onTakeOver,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Take over", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onLetRelayHandle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(25.dp),
                border = BorderStroke(1.dp, Color(0xFF4B5578)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text("Let Relay handle (watch live)")
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDecline) {
                Text("End call", color = Color(0xFFFF7B7B), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
