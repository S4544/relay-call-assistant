package com.relay.assistant.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.relay.assistant.data.model.MandateDto
import com.relay.assistant.ui.theme.RelayColors
import kotlin.math.roundToInt

@Composable
fun AutoPayScreen(
    mandates: List<MandateDto>,
    onAddMandate: (serviceName: String, amount: Double, appName: String, cycle: String) -> Unit,
    onToggleMandate: (id: String, active: Boolean) -> Unit,
    onDeleteMandate: (String) -> Unit,
    onSyncSms: () -> Unit
) {
    val context = LocalContext.current
    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        if (perms[Manifest.permission.READ_SMS] == true) {
            onSyncSms()
        }
    }

    var appFilter by remember { mutableStateOf("All Apps") }
    var showAddDialog by remember { mutableStateOf(false) }
    var draftService by remember { mutableStateOf("") }
    var draftAmount by remember { mutableStateOf("") }
    var draftApp by remember { mutableStateOf("GPay") }
    var draftCycle by remember { mutableStateOf("Monthly") }

    val appFilters = remember(mandates) {
        val base = listOf("All Apps", "GPay", "PhonePe", "Paytm", "CRED", "Bank / UPI")
        val extras = mandates.map { it.appName.trim() }.filter { it.isNotBlank() && it !in base }.distinct()
        base + extras
    }

    val filtered = remember(mandates, appFilter) {
        if (appFilter == "All Apps") mandates
        else mandates.filter { it.appName.equals(appFilter, ignoreCase = true) }
    }

    val activeMonthlyTotal = remember(mandates) {
        mandates.filter { it.status == "Active" }.sumOf {
            when (it.cycle) {
                "Yearly" -> it.amount / 12.0
                "Weekly" -> it.amount * 4.0
                else -> it.amount
            }
        }
    }
    val activeCount = remember(mandates) { mandates.count { it.status == "Active" } }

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
                Column {
                    Text("AutoPay & Bills", style = MaterialTheme.typography.headlineMedium)
                    Text("See which AutoPay is active in which UPI app", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Summary Hero Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, RelayColors.Mint.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(RelayColors.Navy, RelayColors.NavyLight)))
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("ACTIVE MONTHLY AUTOPAY", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "₹${activeMonthlyTotal.roundToInt()}/mo",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "$activeCount active mandate${if (activeCount == 1) "" else "s"} across your apps",
                            style = MaterialTheme.typography.bodySmall,
                            color = RelayColors.Mint
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(RelayColors.Mint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = RelayColors.Mint, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }

        // Scan SMS button
        item {
            OutlinedButton(
                onClick = {
                    val hasSms = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                    if (hasSms) onSyncSms()
                    else smsPermLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RelayColors.Indigo.copy(alpha = 0.35f))
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = RelayColors.Indigo, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan SMS (30 Days) for Active AutoPay", color = RelayColors.Indigo)
            }
        }

        // 1-Tap Open UPI Apps to check/manage AutoPay
        item {
            val upiApps = listOf(
                "GPay" to "com.google.android.apps.nbu.paisa.user",
                "PhonePe" to "com.phonepe.app",
                "Paytm" to "net.one97.paytm",
                "CRED" to "com.dreamplug.androidapp",
                "BHIM" to "in.org.npci.upiapp"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Open App to Manage AutoPay", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    upiApps.forEach { (label, pkg) ->
                        OutlinedButton(
                            onClick = {
                                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                                if (launch != null) {
                                    context.startActivity(launch)
                                } else {
                                    android.widget.Toast.makeText(context, "$label is not installed", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RelayColors.Border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Open $label", style = MaterialTheme.typography.labelMedium, color = RelayColors.Ink)
                        }
                    }
                }
            }
        }

        // App filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                appFilters.forEach { app ->
                    FilterChip(
                        selected = appFilter == app,
                        onClick = { appFilter = app },
                        label = { Text(app) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, RelayColors.Border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("No AutoPay mandates found", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap 'Scan SMS (30 Days) for Active AutoPay' or '+ Add' to track Netflix, Jio, SIP, or PhonePe/GPay mandates.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { m ->
                val isActive = m.status == "Active"
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, if (isActive) RelayColors.Border else RelayColors.Border.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (isActive) RelayColors.MintSoft else Color(0xFFF1F5F9)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                m.serviceName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isActive) RelayColors.MintDark else RelayColors.Muted
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.serviceName, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = RoundedCornerShape(6.dp), color = RelayColors.IndigoSoft) {
                                    Text(
                                        "Active in ${m.appName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RelayColors.Indigo,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text("₹${m.amount.roundToInt()} / ${m.cycle}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Switch(
                            checked = isActive,
                            onCheckedChange = { onToggleMandate(m.id, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RelayColors.Mint)
                        )
                        IconButton(onClick = { onDeleteMandate(m.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = RelayColors.Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val apps = listOf("GPay", "PhonePe", "Paytm", "CRED", "BHIM", "Bank / UPI")
        val cycles = listOf("Monthly", "Yearly", "Weekly")
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add AutoPay / Recurring Bill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftService,
                        onValueChange = { draftService = it },
                        label = { Text("Service (e.g. Netflix, Jio, SIP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftAmount,
                        onValueChange = { draftAmount = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Which app has this AutoPay?", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        apps.forEach { app ->
                            FilterChip(selected = draftApp == app, onClick = { draftApp = app }, label = { Text(app) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cycles.forEach { c ->
                            FilterChip(selected = draftCycle == c, onClick = { draftCycle = c }, label = { Text(c) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = draftAmount.trim().toDoubleOrNull()
                        if (draftService.isNotBlank() && amt != null && amt > 0) {
                            onAddMandate(draftService, amt, draftApp, draftCycle)
                            draftService = ""
                            draftAmount = ""
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
