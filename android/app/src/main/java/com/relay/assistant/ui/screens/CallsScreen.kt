package com.relay.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
    var tab by remember { mutableStateOf("My Call Log") }
    var filter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Fraud", "Marketing", "Delivery", "Bank", "Medical", "Urgent")

    var showReportDialog by remember { mutableStateOf(false) }
    var reportNumber by remember { mutableStateOf("") }
    var reportLabel by remember { mutableStateOf("Digital Arrest Scam") }

    val filteredCalls = remember(calls, filter, query) {
        val byChip = when (filter) {
            "Fraud" -> calls.filter { it.spam || it.intent.name == "SPAM" }
            "Marketing" -> calls.filter { it.intent.name == "MARKETING" }
            "Delivery" -> calls.filter { it.intent.name == "DELIVERY" }
            "Bank" -> calls.filter { it.intent.name == "BANK" }
            "Medical" -> calls.filter { it.intent.name == "MEDICAL" }
            "Urgent" -> calls.filter { it.urgent }
            else -> calls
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
                Text("Scam Feed & Calls", style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(onClick = { showReportDialog = true }) {
                    Icon(Icons.Rounded.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Report")
                }
            }
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("My Call Log", "India Scam Feed").forEach { mode ->
                    FilterChip(
                        selected = tab == mode,
                        onClick = { tab = mode },
                        label = { Text(mode) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search number, scam type, or summary") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = RelayColors.Surface,
                    unfocusedContainerColor = RelayColors.Surface
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (tab == "My Call Log") {
                Spacer(Modifier.height(10.dp))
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
            if (tab == "My Call Log") {
                if (filteredCalls.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                                Text("No calls yet", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Incoming unknown calls and analyzed conversations will appear here automatically.",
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
                            colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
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
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = RelayColors.Danger
                                )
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
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFB91C1C),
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
