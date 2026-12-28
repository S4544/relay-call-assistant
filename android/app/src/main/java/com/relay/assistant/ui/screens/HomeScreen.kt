package com.relay.assistant.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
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
    val userName = config?.userName ?: "User"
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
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
                        Text("Relay Shield", style = MaterialTheme.typography.titleLarge)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (wsConnected) RelayColors.Mint else RelayColors.Warning)
                            )
                            Text(
                                text = if (wsConnected) "Live protection • $userName" else "Connecting • $userName",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = RelayColors.Surface,
                    border = BorderStroke(1.dp, RelayColors.Border)
                ) {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = RelayColors.Ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Hero Protection Card
        item {
            val brush = if (isOn) {
                Brush.linearGradient(listOf(RelayColors.Navy, RelayColors.NavyLight, Color(0xFF1E294B)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF475569)))
            }
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, if (isOn) RelayColors.Mint.copy(alpha = 0.45f) else RelayColors.Border),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(brush)
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isOn) RelayColors.Mint.copy(alpha = 0.18f)
                                        else Color.White.copy(alpha = 0.12f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (isOn) RelayColors.Mint else Color(0xFFCBD5E1),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (isOn) "Shield Active" else "Shield Paused",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = if (isOn) "Calls & all-app messages monitored" else "Turn on to resume protection",
                                    color = Color(0xFFCBD5E1),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Switch(
                            checked = isOn,
                            onCheckedChange = onToggleAssistant,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = RelayColors.Mint,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFF64748B)
                            )
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShieldTag("Fraud", RelayColors.Mint)
                        ShieldTag("Marketing", Color(0xFFFBBF24))
                        ShieldTag("Delivery", Color(0xFF60A5FA))
                        ShieldTag("Bank", Color(0xFFC084FC))
                    }
                }
            }
        }

        // Permissions Setup Banner (shown only if either Call Screener or Notification Access is missing)
        item {
            var roleTick by remember { mutableStateOf(0) }
            val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { roleTick++ }
            val rm = remember(roleTick) { context.getSystemService(android.app.role.RoleManager::class.java) }
            val hasRole = remember(roleTick) { rm?.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true }

            var notifTick by remember { mutableStateOf(0) }
            val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { notifTick++ }
            val hasNotifListener = remember(notifTick) {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            }

            if (!hasRole || !hasNotifListener) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, RelayColors.Indigo.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Complete Shield Setup", style = MaterialTheme.typography.titleMedium, color = RelayColors.IndigoDark)
                        if (!hasNotifListener) {
                            SetupActionRow(
                                icon = Icons.Rounded.NotificationsActive,
                                title = "All-App Message Detector",
                                subtitle = "Classify WhatsApp, SMS & Telegram alerts",
                                buttonText = "Enable",
                                onClick = {
                                    runCatching {
                                        notifLauncher.launch(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    }
                                }
                            )
                        }
                        if (!hasRole) {
                            SetupActionRow(
                                icon = Icons.Rounded.Shield,
                                title = "Caller ID & Call Screener",
                                subtitle = "Identify unknown callers in real time",
                                buttonText = "Set",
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
                                }
                            )
                        }
                    }
                }
            }
        }

        // Live Call Banner
        if (liveCall != null && liveCall.status != CallStatus.ENDED) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.MintSoft),
                    border = BorderStroke(1.dp, RelayColors.Mint.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = RelayColors.MintDark)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Live Call Screening", style = MaterialTheme.typography.titleSmall, color = RelayColors.MintDark)
                                Text(liveCall.callerLabel ?: liveCall.fromNumber, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Button(
                            onClick = onOpenLive,
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                        ) { Text("Open") }
                    }
                }
            }
        }

        // Security Metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(Modifier.weight(1f), stats.screenedToday.toString(), "Screened", Icons.Rounded.GraphicEq, RelayColors.Indigo, RelayColors.IndigoSoft)
                StatCard(Modifier.weight(1f), stats.spamBlockedToday.toString(), "Fraud", Icons.Rounded.Shield, RelayColors.Danger, RelayColors.DangerSoft)
                StatCard(Modifier.weight(1f), stats.needAttention.toString(), "Urgent", Icons.Rounded.WarningAmber, RelayColors.Warning, RelayColors.WarningSoft)
            }
        }

        // Quick Scam Check
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                border = BorderStroke(1.dp, RelayColors.Border),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Quick Scam Check", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Speak or paste any message or call to detect Fraud, Marketing, Delivery, or Bank alerts.",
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
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Speak", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showAnalyze = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RelayColors.Border)
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste Text", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Helpline Strip
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = RelayColors.DangerSoft),
                border = BorderStroke(1.dp, RelayColors.Danger.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(shape = RoundedCornerShape(8.dp), color = RelayColors.Danger) {
                        Text(
                            "1930",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        "India Cyber Crime Helpline • Report fraud at cybercrime.gov.in",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF991B1B),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Recent Alerts Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Alerts & Activity", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSeeAllCalls) { Text("See all") }
            }
        }

        if (calls.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, RelayColors.Border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("All clear so far", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Incoming calls, app messages, and Quick Scam Checks will appear here.",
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
            title = { Text("Check Call or Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftLabel,
                        onValueChange = { draftLabel = it },
                        label = { Text("Sender / App (optional)") },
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
                        label = { Text("Paste message or call text") },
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
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Check Now") }
            },
            dismissButton = {
                TextButton(onClick = { showAnalyze = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ShieldTag(label: String, dotColor: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.08f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE2E8F0))
        }
    }
}

@Composable
private fun SetupActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    buttonText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(RelayColors.IndigoSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = RelayColors.Indigo, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
        ) { Text(buttonText, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier,
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    softBg: Color
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
        border = BorderStroke(1.dp, RelayColors.Border),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(softBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}
