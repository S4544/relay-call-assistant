package com.relay.assistant.ui.screens

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.relay.assistant.ui.theme.RelayColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthCheckScreen(
    serverHealth: String?,
    onCheckServer: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        tick++
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++
    }

    LaunchedEffect(Unit) { onCheckServer() }

    val roleManager = remember(tick) { context.getSystemService(RoleManager::class.java) }
    val hasScreeningRole = remember(tick) {
        roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
    }
    val hasContacts = remember(tick) {
        listOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.RECORD_AUDIO
        ).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
    val hasNotifications = remember(tick) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val hasOverlay = remember(tick) { Settings.canDrawOverlays(context) }
    val serverOk = serverHealth?.startsWith("Connected") == true

    Scaffold(
        containerColor = RelayColors.Background,
        topBar = {
            TopAppBar(
                title = { Text("Assistant Health Check") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CheckItem(
                    title = "Caller ID & Screening Role",
                    detail = if (hasScreeningRole) "Relay is set as your screening app" else "Required to intercept unknown calls",
                    ok = hasScreeningRole,
                    actionLabel = if (hasScreeningRole) null else "Grant",
                    onAction = {
                        val launched = runCatching {
                            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                                true
                            } else false
                        }.getOrDefault(false)
                        if (!launched) {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                            }
                        }
                    }
                )
            }
            item {
                CheckItem(
                    title = "Backend Server",
                    detail = serverHealth ?: "Not checked yet",
                    ok = serverOk,
                    actionLabel = "Re-check",
                    onAction = onCheckServer
                )
            }
            item {
                CheckItem(
                    title = "Phone, Mic, Contacts & Alerts",
                    detail = if (hasContacts && hasNotifications) "Granted" else "Needed so Relay can receive calls, speak, and alert you",
                    ok = hasContacts && hasNotifications,
                    actionLabel = if (hasContacts && hasNotifications) null else "Grant",
                    onAction = {
                        val perms = buildList {
                            add(Manifest.permission.READ_CONTACTS)
                            add(Manifest.permission.READ_PHONE_STATE)
                            add(Manifest.permission.ANSWER_PHONE_CALLS)
                            add(Manifest.permission.RECORD_AUDIO)
                            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                        }.toTypedArray()
                        permLauncher.launch(perms)
                    }
                )
            }
            item {
                CheckItem(
                    title = "Display Over Other Apps",
                    detail = if (hasOverlay) "Granted" else "Optional for floating Green Card overlay",
                    ok = hasOverlay,
                    actionLabel = if (hasOverlay) null else "Open",
                    onAction = {
                        val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        context.startActivity(i)
                    }
                )
            }
        }
    }
}

@Composable
private fun CheckItem(
    title: String,
    detail: String,
    ok: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (ok) RelayColors.MintDark else RelayColors.Warning
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
            if (actionLabel != null) {
                if (ok) {
                    OutlinedButton(onClick = onAction) { Text(actionLabel) }
                } else {
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                    ) { Text(actionLabel) }
                }
            }
        }
    }
}
