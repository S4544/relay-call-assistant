package com.relay.assistant.ui.screens

import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.ui.theme.RelayColors

@Composable
fun OnboardingScreen(
    config: AssistantConfigDto?,
    onSaveConfig: (AssistantConfigDto) -> Unit,
    onTestCall: () -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    var tick by remember { mutableIntStateOf(0) }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }

    val roleManager = remember(tick) { context.getSystemService(RoleManager::class.java) }
    val hasRole = remember(tick) { roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true }
    val hasCallAndVoicePerms = remember(tick) {
        listOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.RECORD_AUDIO
        ).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    var voice by remember(config) { mutableStateOf(config?.voice ?: "alloy") }
    var greeting by remember(config) {
        mutableStateOf(
            config?.greeting
                ?: "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Step $step of 3", style = MaterialTheme.typography.labelMedium, color = RelayColors.Indigo)
            TextButton(onClick = onFinish) { Text("Skip") }
        }
        LinearProgressIndicator(
            progress = { step / 3f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = RelayColors.Mint,
            trackColor = RelayColors.Border
        )
        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            when (step) {
                1 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Set Relay to screen & log calls", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Relay identifies unknown callers, flags UPI/KYC scams, and saves summaries in Recent calls.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(if (hasRole) "✓ Call screening role active" else "1. Grant Caller ID & Screening role")
                            Button(
                                onClick = {
                                    val launched = runCatching {
                                        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                                            roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                                            true
                                        } else false
                                    }.getOrDefault(false)
                                    if (!launched) {
                                        runCatching {
                                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                            ) { Text(if (hasRole) "Role granted" else "Set as Call Screener") }

                            Text(
                                if (hasCallAndVoicePerms) "✓ Phone, Mic, Contacts & Notifications granted"
                                else "2. Allow Phone, Microphone, Contacts & Notifications"
                            )
                            OutlinedButton(
                                onClick = {
                                    val perms = buildList {
                                        add(Manifest.permission.READ_CONTACTS)
                                        add(Manifest.permission.READ_PHONE_STATE)
                                        add(Manifest.permission.ANSWER_PHONE_CALLS)
                                        add(Manifest.permission.RECORD_AUDIO)
                                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                                    }.toTypedArray()
                                    permLauncher.launch(perms)
                                }
                            ) { Text("Grant permissions") }
                        }
                    }
                }

                2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Voice & greeting", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Customize how Relay greets callers and summarizes your conversations.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("alloy", "verse", "shimmer").forEach { v ->
                            FilterChip(selected = voice == v, onClick = { voice = v }, label = { Text(v.replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    OutlinedTextField(
                        value = greeting,
                        onValueChange = { greeting = it },
                        label = { Text("Opening greeting") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                3 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("You're ready!", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Try a sample call screening or tap Activate assistant to start logging & analyzing your calls.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = onTestCall,
                        colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Mint, contentColor = RelayColors.Ink),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Text("Try sample call")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 1) {
                OutlinedButton(
                    onClick = { step-- },
                    modifier = Modifier.weight(1f).height(50.dp)
                ) { Text("Back") }
            }
            Button(
                onClick = {
                    if (step == 2 && config != null) {
                        onSaveConfig(config.copy(voice = voice, greeting = greeting))
                    }
                    if (step < 3) step++ else onFinish()
                },
                colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text(if (step < 3) "Continue" else "Activate assistant")
            }
        }
    }
}
