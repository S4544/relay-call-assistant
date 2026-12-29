package com.relay.assistant.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.ScamReportDto
import com.relay.assistant.ui.components.CallRowCard
import com.relay.assistant.ui.theme.RelayColors

@Composable
fun CallsScreen(
    calls: List<CallDto>,
    scamFeed: List<ScamReportDto>,
    onOpenCall: (CallDto) -> Unit,
    onReportScam: (fromNumber: String, label: String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Activity Log") }
    var filter by remember { mutableStateOf("All") }
    var appFilter by remember { mutableStateOf("All Apps") }
    val filters = listOf("All", "Fraud", "Marketing", "Delivery", "Bank", "Medical", "Urgent")
    val appFilters = remember(calls) {
        val defaults = listOf("All Apps", "Calls", "Instagram", "Snapchat", "WhatsApp", "Telegram", "SMS", "Gmail")
        val extras = calls.map { it.fromNumber.trim() }
            .filter { it.isNotBlank() && it !in defaults && !it.startsWith("+") && it.none { ch -> ch.isDigit() } && it != "Unknown" && it != "Incoming call" }
            .distinct()
        defaults + extras
    }

    var showReportDialog by remember { mutableStateOf(false) }
    var reportNumber by remember { mutableStateOf("") }
    var reportLabel by remember { mutableStateOf("Digital Arrest Scam") }

    val filteredCalls = remember(calls, filter, appFilter, query) {
        val byApp = when (appFilter) {
            "All Apps" -> calls
            "Calls" -> calls.filter { c ->
                c.fromNumber.startsWith("+") ||
                    c.fromNumber.any { it.isDigit() } ||
                    c.fromNumber.equals("Unknown", ignoreCase = true) ||
                    c.fromNumber.equals("Incoming call", ignoreCase = true)
            }
            else -> calls.filter { c ->
                c.fromNumber.equals(appFilter, ignoreCase = true) ||
                    (c.callerLabel?.contains("($appFilter)", ignoreCase = true) == true)
            }
        }
        val byChip = when (filter) {
            "Fraud" -> byApp.filter { it.spam || it.intent.name == "SPAM" }
            "Marketing" -> byApp.filter { it.intent.name == "MARKETING" }
            "Delivery" -> byApp.filter { it.intent.name == "DELIVERY" }
            "Bank" -> byApp.filter { it.intent.name == "BANK" }
            "Medical" -> byApp.filter { it.intent.name == "MEDICAL" }
            "Urgent" -> byApp.filter { it.urgent }
            else -> byApp
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) byChip
        else byChip.filter { c ->
            (c.callerLabel?.lowercase()?.contains(q) == true) ||
                c.fromNumber.lowercase().contains(q) ||
                (c.summary?.lowercase()?.contains(q) == true)
        }
    }

    val filteredFeed = remember(scamFeed, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) scamFeed
        else scamFeed.filter {
            it.number.lowercase().contains(q) || it.label.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Scam Feed", style = MaterialTheme.typography.headlineMedium)
                    Text("Auto-cleaned after 7 days (max 50)", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = { showReportDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Danger),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Report", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RelayColors.Surface,
                border = BorderStroke(1.dp, RelayColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Activity Log", "India Scam Feed").forEach { mode ->
                        val selected = tab == mode
                        Button(
                            onClick = { tab = mode },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) RelayColors.Navy else Color.Transparent,
                                contentColor = if (selected) Color.White else RelayColors.Muted
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
                        ) {
                            Text(mode, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search number, app, or scam type") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RelayColors.Muted) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = RelayColors.Surface,
                    unfocusedContainerColor = RelayColors.Surface,
                    focusedBorderColor = RelayColors.Indigo,
                    unfocusedBorderColor = RelayColors.Border
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (tab == "Activity Log") {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    appFilters.forEach { appName ->
                        FilterChip(
                            selected = appFilter == appName,
                            onClick = { appFilter = appName },
                            label = { Text(appName) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { label ->
                        FilterChip(
                            selected = filter == label,
                            onClick = { filter = label },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tab == "Activity Log") {
                if (filteredCalls.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                            border = BorderStroke(1.dp, RelayColors.Border)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                                Text("No matching activity", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Incoming calls and classified app messages will appear here automatically.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                } else {
                    items(filteredCalls, key = { it.id }) { call ->
                        CallRowCard(call = call, onClick = { onOpenCall(call) })
                    }
                }
            } else {
                if (filteredFeed.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                            border = BorderStroke(1.dp, RelayColors.Border)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                                Text("No matching scam reports", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Use the Report button above to warn others about a fraud number.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                } else {
                    items(filteredFeed, key = { it.number }) { report ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                            border = BorderStroke(1.dp, RelayColors.Border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(RelayColors.DangerSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = RelayColors.Danger,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(report.number, style = MaterialTheme.typography.titleMedium)
                                    Text(report.label, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFB91C1C))
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RelayColors.DangerSoft
                                ) {
                                    Text(
                                        "${report.reports} reports",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RelayColors.Danger,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        val scamPresets = listOf("Digital Arrest Scam", "KYC / Bank / OTP Fraud", "Fake Courier / Customs", "Loan & Lottery Scam")
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Scam Number") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = reportNumber,
                        onValueChange = { reportNumber = it },
                        label = { Text("Phone Number (+91...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reportLabel,
                        onValueChange = { reportLabel = it },
                        label = { Text("Scam Type") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scamPresets.forEach { preset ->
                            FilterChip(
                                selected = reportLabel == preset,
                                onClick = { reportLabel = preset },
                                label = { Text(preset) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reportNumber.isNotBlank() && reportLabel.isNotBlank()) {
                            onReportScam(reportNumber, reportLabel)
                            reportNumber = ""
                            showReportDialog = false
                            tab = "India Scam Feed"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Danger)
                ) { Text("Report Scam") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}
