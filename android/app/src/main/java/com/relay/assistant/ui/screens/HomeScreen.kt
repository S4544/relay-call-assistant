package com.relay.assistant.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.CallStatus
import com.relay.assistant.data.model.StatsDto
import com.relay.assistant.ui.components.CallRowCard
import com.relay.assistant.ui.theme.RelayColors

import androidx.compose.material.icons.rounded.Refresh
import com.relay.assistant.ui.components.RelayLogoBadge

@Composable
fun HomeScreen(
    config: AssistantConfigDto?,
    stats: StatsDto,
    calls: List<CallDto>,
    liveCall: CallDto?,
    wsConnected: Boolean,
    onToggleAssistant: (Boolean) -> Unit,
    onSimulateCall: (String) -> Unit,
    onAnalyzeCall: (String, String?, String) -> Unit,
    onOpenCall: (CallDto) -> Unit,
    onOpenLive: () -> Unit,
    onSeeAllCalls: () -> Unit,
    onRefresh: () -> Unit = {}
) {
    val userName = config?.userName ?: "Alex"
    val isOn = config?.screenUnknown ?: true
    var showAnalyze by remember { mutableStateOf(false) }
    var draftFrom by remember { mutableStateOf("") }
    var draftLabel by remember { mutableStateOf("") }
    var draftText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    RelayLogoBadge(size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Good day, $userName", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            if (wsConnected) "Connected • Live screening ready" else "Connecting to server…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                androidx.compose.material3.IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = RelayColors.Indigo)
                }
            }
        }

        if (config == null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.WarningSoft)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Loading settings from server…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = onRefresh) { Text("Retry") }
                    }
                }
            }
        }

        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var roleTick by remember { mutableStateOf(0) }
            val roleLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
            ) { roleTick++ }
            val rm = remember(roleTick) { ctx.getSystemService(android.app.role.RoleManager::class.java) }
            val hasRole = remember(roleTick) { rm?.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true }
            if (!hasRole) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.IndigoSoft)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Enable Call Screening Role", style = MaterialTheme.typography.titleMedium, color = RelayColors.IndigoDark)
                        Text(
                            "Set Relay as your Caller ID & spam app so incoming unknown calls appear in Recent calls.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val launched = runCatching {
                                        if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
                                            roleLauncher.launch(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING))
                                            true
                                        } else false
                                    }.getOrDefault(false)
                                    if (!launched) {
                                        runCatching {
                                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                            ) { Text("Set as Call Screener") }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                    }
                                }
                            ) { Text("Default Apps") }
                        }
                    }
                }
            }
        }

        item {
            val brush = if (isOn) {
                Brush.linearGradient(listOf(RelayColors.Indigo, Color(0xFF5A4DF0)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF4B5563), Color(0xFF374151)))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush, RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isOn) "Assistant is ON" else "Assistant is OFF",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isOn) "Screening unknown & declined calls" else "Unknown calls ring directly",
                            color = Color(0xFFE0E4FF),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = isOn,
                        onCheckedChange = onToggleAssistant,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = RelayColors.Mint
                        )
                    )
                }
            }
        }

        if (liveCall != null && liveCall.status != CallStatus.ENDED) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.MintSoft)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = RelayColors.MintDark)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Live call in progress", style = MaterialTheme.typography.titleMedium, color = RelayColors.MintDark)
                                Text(liveCall.callerLabel ?: liveCall.fromNumber, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Button(
                            onClick = onOpenLive,
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                        ) {
                            Text("Watch")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    value = stats.screenedToday.toString(),
                    label = "Screened\ntoday",
                    icon = null,
                    tint = RelayColors.Indigo
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    value = stats.spamBlockedToday.toString(),
                    label = "Spam\nblocked",
                    icon = Icons.Rounded.Shield,
                    tint = RelayColors.MintDark
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    value = stats.needAttention.toString(),
                    label = "Need\nattention",
                    icon = Icons.Rounded.WarningAmber,
                    tint = RelayColors.Warning
                )
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Test your assistant", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Simulate a live incoming call to see transcript streaming and takeover.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSimulateCall("delivery") },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Delivery", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSimulateCall("medical") },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Clinic", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSimulateCall("spam") },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Spam", maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showAnalyze = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Analyze & summarize a call")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent calls", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSeeAllCalls) {
                    Text("See all")
                }
            }
        }

        items(calls.take(6), key = { it.id }) { call ->
            CallRowCard(call = call, onClick = { onOpenCall(call) })
        }
    }

    if (showAnalyze) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAnalyze = false },
            title = { Text("Analyze & summarize call") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = draftLabel,
                        onValueChange = { draftLabel = it },
                        label = { Text("Caller name / org (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = draftFrom,
                        onValueChange = { draftFrom = it },
                        label = { Text("Phone number (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("Call conversation or notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftText.isNotBlank()) {
                            onAnalyzeCall(draftFrom, draftLabel, draftText)
                            draftFrom = ""
                            draftLabel = ""
                            draftText = ""
                            showAnalyze = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                ) { Text("Analyze") }
            },
            dismissButton = {
                TextButton(onClick = { showAnalyze = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatCard(
    modifier: Modifier,
    value: String,
    label: String,
    icon: ImageVector?,
    tint: Color
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
