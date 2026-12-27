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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.ui.components.CallRowCard
import com.relay.assistant.ui.theme.RelayColors

@Composable
fun CallsScreen(
    calls: List<CallDto>,
    onOpenCall: (CallDto) -> Unit
) {
    var filter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Urgent", "Spam", "Delivery", "Medical")

    val filtered = remember(calls, filter) {
        when (filter) {
            "Urgent" -> calls.filter { it.urgent }
            "Spam" -> calls.filter { it.spam }
            "Delivery" -> calls.filter { it.intent.name == "DELIVERY" }
            "Medical" -> calls.filter { it.intent.name == "MEDICAL" }
            else -> calls
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Text("Calls", style = MaterialTheme.typography.headlineMedium)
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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Text(
                        "No calls match this filter yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            } else {
                items(filtered, key = { it.id }) { call ->
                    CallRowCard(call = call, onClick = { onOpenCall(call) })
                }
            }
        }
    }
}
