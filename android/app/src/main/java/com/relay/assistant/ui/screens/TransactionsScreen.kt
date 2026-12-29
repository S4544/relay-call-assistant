package com.relay.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.TransactionDto
import com.relay.assistant.ui.theme.RelayColors

@Composable
fun TransactionsScreen(
    transactions: List<TransactionDto>,
    onDeleteTransaction: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("All") }
    var categoryFilter by remember { mutableStateOf("All") }
    val categories = listOf("All", "Food", "Travel", "Shopping", "Bills", "Transfers", "Other")

    val filtered = remember(transactions, query, typeFilter, categoryFilter) {
        transactions.filter { tx ->
            val matchType = when (typeFilter) {
                "Spent" -> tx.type == "debit"
                "Received" -> tx.type == "credit"
                else -> true
            }
            val matchCat = categoryFilter == "All" || tx.category == categoryFilter
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                tx.merchant.lowercase().contains(q) ||
                tx.sourceApp.lowercase().contains(q) ||
                tx.category.lowercase().contains(q)
            matchType && matchCat && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Text("Transaction History", style = MaterialTheme.typography.headlineMedium)
            Text("All auto-captured UPI, Bank & manual entries", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search merchant, GPay, PhonePe, category") },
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
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Spent", "Received").forEach { t ->
                    FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(t) })
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(selected = categoryFilter == cat, onClick = { categoryFilter = cat }, label = { Text(cat) })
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
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                        border = BorderStroke(1.dp, RelayColors.Border)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("No matching transactions", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("Add an expense or enable Notification Access to auto-track UPI payments.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { tx ->
                    TransactionRowCard(tx = tx, onDelete = { onDeleteTransaction(tx.id) })
                }
            }
        }
    }
}
