package com.relay.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.ui.theme.RelayColors

@Composable
fun SettingsScreen(
    config: AssistantConfigDto?,
    serverUrl: String,
    userId: String,
    signedInEmail: String?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSaveConnection: (String, String) -> Unit,
    onSaveConfig: (AssistantConfigDto) -> Unit,
    onOpenHealthCheck: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    var urlDraft by remember(serverUrl) { mutableStateOf(serverUrl) }
    var userIdDraft by remember(userId) { mutableStateOf(userId) }

    var assistantName by remember(config) { mutableStateOf(config?.assistantName ?: "Relay") }
    var userName by remember(config) { mutableStateOf(config?.userName ?: "Alex") }
    var greeting by remember(config) { mutableStateOf(config?.greeting ?: "") }
    var relayNumber by remember(config) { mutableStateOf(config?.relayNumber ?: "+15555550100") }
    var userPhone by remember(config) { mutableStateOf(config?.userPhone ?: "") }
    var globalSpamMute by remember(config) { mutableStateOf(config?.globalSpamMute ?: true) }

    LaunchedEffect(config) {
        if (config != null) {
            assistantName = config.assistantName
            userName = config.userName
            greeting = config.greeting
            relayNumber = config.relayNumber
            userPhone = config.userPhone
            globalSpamMute = config.globalSpamMute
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
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account", style = MaterialTheme.typography.titleMedium)
                    Text(
                        signedInEmail?.let { "Signed in as $it" } ?: "Demo mode (not signed in)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (signedInEmail != null) {
                        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                            Text("Sign out")
                        }
                    } else {
                        Button(
                            onClick = onSignIn,
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sign in with Google")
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backend connection", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        label = { Text("Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = userIdDraft,
                        onValueChange = { userIdDraft = it },
                        label = { Text("User ID (X-User-Id)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveConnection(urlDraft, userIdDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save & reconnect")
                    }
                }
            }
        }

        if (config != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Assistant preferences", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = userName,
                            onValueChange = { userName = it },
                            label = { Text("Your name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = assistantName,
                            onValueChange = { assistantName = it },
                            label = { Text("Assistant name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = greeting,
                            onValueChange = { greeting = it },
                            label = { Text("Opening greeting & disclosure") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = relayNumber,
                            onValueChange = { relayNumber = it },
                            label = { Text("Relay cloud number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = userPhone,
                            onValueChange = { userPhone = it },
                            label = { Text("Your phone number (for call takeover)") },
                            placeholder = { Text("+919876543210") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Global spam mute", style = MaterialTheme.typography.bodyLarge)
                                Text("Auto-decline promotional calls", style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(
                                checked = globalSpamMute,
                                onCheckedChange = { globalSpamMute = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RelayColors.Mint)
                            )
                        }
                        Button(
                            onClick = {
                                onSaveConfig(
                                    config.copy(
                                        userName = userName.trim(),
                                        assistantName = assistantName.trim(),
                                        greeting = greeting.trim(),
                                        relayNumber = relayNumber.trim(),
                                        userPhone = userPhone.trim(),
                                        globalSpamMute = globalSpamMute
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save assistant settings")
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Diagnostics & setup", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onOpenHealthCheck, modifier = Modifier.fillMaxWidth()) {
                        Text("Run Assistant Health Check")
                    }
                    OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.fillMaxWidth()) {
                        Text("Re-run onboarding & forwarding setup")
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}
