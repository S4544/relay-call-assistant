package com.relay.assistant.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.CallStatus
import com.relay.assistant.data.model.StatsDto
import com.relay.assistant.ui.components.CallRowCard
import com.relay.assistant.ui.components.RelayLogoBadge
import com.relay.assistant.ui.theme.RelayColors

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
    val context = LocalContext.current
    val userName = config?.userName ?: "Alex"
    val isOn = config?.screenUnknown ?: true

    var showAnalyze by remember { mutableStateOf(false) }
    var draftFrom by remember { mutableStateOf("") }
    var draftLabel by remember { mutableStateOf("") }
    var draftText by remember { mutableStateOf("") }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                draftText = if (draftText.isBlank()) spoken else "$draftText\n$spoken"
                showAnalyze = true
            }
        }
    }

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
                    RelayLogoBadge(size = 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Namaste, $userName", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            if (wsConnected) "Relay Shield active • Live protection" else "Connecting to Relay Shield…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                IconButton(onClick = onRefresh) {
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
                        Text("Connecting to server…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = onRefresh) { Text("Retry") }
                    }
                }
            }
        }

        item {
            var roleTick by remember { mutableStateOf(0) }
            val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { roleTick++ }
            val rm = remember(roleTick) { context.getSystemService(android.app.role.RoleManager::class.java) }
            val hasRole = remember(roleTick) { rm?.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true }
            if (!hasRole) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.IndigoSoft)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Enable Caller ID & Call Screener", style = MaterialTheme.typography.titleMedium, color = RelayColors.IndigoDark)
                        Text(
                            "Calls still log automatically via Phone Listener. Grant Call Screener for full caller ID popups.",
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
                                            context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                            ) { Text("Set Call Screener") }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                    }
                                }
                            ) { Text("Default Apps") }
                        }
                    }
                }
            }
        }

        item {
            var notifTick by remember { mutableStateOf(0) }
            val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { notifTick++ }
            val hasNotifListener = remember(notifTick) {
                androidx.core.app.NotificationManagerCompat
                    .getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }
            if (!hasNotifListener) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.WarningSoft)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Enable All-App Message Shield",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFB45309)
                        )
                        Text(
                            "Automatically detect Fraud, Marketing, Delivery & Bank alerts across WhatsApp, SMS, Telegram & all apps.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                runCatching {
                                    notifLauncher.launch(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                        ) { Text("Allow All-App Detection") }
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
                            text = if (isOn) "Family Scam Shield ON" else "Shield Paused",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isOn) "Blocking Digital Arrest, KYC & OTP scams" else "Unknown call screening is paused",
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
                                Text("Live Call Screening", style = MaterialTheme.typography.titleMedium, color = RelayColors.MintDark)
                                Text(liveCall.callerLabel ?: liveCall.fromNumber, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Button(
                            onClick = onOpenLive,
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                        ) { Text("Open") }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(Modifier.weight(1f), stats.screenedToday.toString(), "Calls\ntoday", null, RelayColors.Indigo)
                StatCard(Modifier.weight(1f), stats.spamBlockedToday.toString(), "Scams\nflagged", Icons.Rounded.Shield, RelayColors.MintDark)
                StatCard(Modifier.weight(1f), stats.needAttention.toString(), "Urgent\ncalls", Icons.Rounded.WarningAmber, RelayColors.Warning)
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Quick Scam Check", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Speak or paste a suspicious call or SMS to detect Digital Arrest, KYC/OTP, or fake courier fraud.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak or play suspicious call audio…")
                                    }
                                    speechLauncher.launch(i)
                                }.onFailure {
                                    showAnalyze = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Speak (Mic)", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showAnalyze = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste Text", maxLines = 1)
                        }
                    }
                }
            }
        }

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
                        Text("India Cyber Crime Helpline: 1930", style = MaterialTheme.typography.titleSmall, color = Color(0xFFB91C1C))
                        Text(
                            "Never stay on video calls with fake Police/CBI. Report fraud immediately at 1930 or cybercrime.gov.in.",
                            style = MaterialTheme.typography.bodySmall
                        )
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
                Text("Recent Alerts & Calls", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSeeAllCalls) { Text("See all") }
            }
        }

        if (calls.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("No suspicious calls yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Incoming unknown calls and Quick Scam Checks will appear here automatically.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            items(calls.take(6), key = { it.id }) { call ->
                CallRowCard(call = call, onClick = { onOpenCall(call) })
            }
        }
    }

    if (showAnalyze) {
        AlertDialog(
            onDismissRequest = { showAnalyze = false },
            title = { Text("Check Call or SMS for Scam") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftLabel,
                        onValueChange = { draftLabel = it },
                        label = { Text("Caller name / org (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftFrom,
                        onValueChange = { draftFrom = it },
                        label = { Text("Phone number (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("What did the caller or SMS say?") },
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
                ) { Text("Check Now") }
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
