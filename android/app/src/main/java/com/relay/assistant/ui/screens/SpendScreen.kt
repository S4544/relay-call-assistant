package com.relay.assistant.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.relay.assistant.data.model.TransactionDto
import com.relay.assistant.ui.components.RelayLogoBadge
import com.relay.assistant.ui.theme.RelayColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
fun SpendScreen(
    userName: String,
    transactions: List<TransactionDto>,
    monthlyBudget: Double,
    onAddTransaction: (amount: Double?, type: String?, merchant: String?, category: String?, sourceApp: String, rawText: String) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onUpdateBudget: (Double) -> Unit,
    onSyncBankSms: () -> Unit,
    onSeeHistory: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        if (perms[android.Manifest.permission.READ_SMS] == true) {
            onSyncBankSms()
        }
    }
    var showAddDialog by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }

    var draftAmount by remember { mutableStateOf("") }
    var draftMerchant by remember { mutableStateOf("") }
    var draftType by remember { mutableStateOf("debit") }
    var draftCategory by remember { mutableStateOf("Food") }
    var draftSms by remember { mutableStateOf("") }
    var draftBudget by remember(monthlyBudget) { mutableStateOf(monthlyBudget.roundToInt().toString()) }

    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }

    val monthTx = remember(transactions, today) {
        transactions.filter { tx ->
            runCatching {
                val d = Instant.parse(tx.timestamp).atZone(zone).toLocalDate()
                d.year == today.year && d.month == today.month
            }.getOrDefault(true)
        }
    }

    val spentMonth = remember(monthTx) { monthTx.filter { it.type == "debit" }.sumOf { it.amount } }
    val incomeMonth = remember(monthTx) { monthTx.filter { it.type == "credit" }.sumOf { it.amount } }
    val spentToday = remember(transactions, today) {
        transactions.filter { tx ->
            tx.type == "debit" && runCatching {
                Instant.parse(tx.timestamp).atZone(zone).toLocalDate() == today
            }.getOrDefault(false)
        }.sumOf { it.amount }
    }
    val remaining = (monthlyBudget - spentMonth).coerceAtLeast(0.0)
    val progress = if (monthlyBudget > 0) (spentMonth / monthlyBudget).toFloat().coerceIn(0f, 1f) else 0f

    val categoryTotals = remember(monthTx) {
        monthTx.filter { it.type == "debit" }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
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
                        Text("UPI & Expense Tracker", style = MaterialTheme.typography.titleLarge)
                        Text("Namaste, $userName • Auto-sync active", style = MaterialTheme.typography.bodySmall)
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

        // Hero Budget Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, RelayColors.Mint.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(RelayColors.Navy, RelayColors.NavyLight, Color(0xFF1E294B))))
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("SPENT THIS MONTH", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "₹${spentMonth.roundToInt()}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { showBudgetDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = RelayColors.Mint, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Budget ₹${monthlyBudget.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = when {
                            progress >= 0.9f -> RelayColors.Danger
                            progress >= 0.7f -> RelayColors.Warning
                            else -> RelayColors.Mint
                        },
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BudgetMiniStat("Today", "₹${spentToday.roundToInt()}", Color.White)
                        BudgetMiniStat("Remaining", "₹${remaining.roundToInt()}", RelayColors.Mint)
                        BudgetMiniStat("Received", "+₹${incomeMonth.roundToInt()}", Color(0xFF60A5FA))
                    }
                }
            }
        }

        // Auto-Capture Notification Access Banner
        item {
            var notifTick by remember { mutableStateOf(0) }
            val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { notifTick++ }
            val hasNotifListener = remember(notifTick) {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            }
            if (!hasNotifListener) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, RelayColors.Indigo.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(RelayColors.IndigoSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = RelayColors.Indigo, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Track GPay, PhonePe & SMS", style = MaterialTheme.typography.titleSmall)
                            Text("Enable Notification Access to log UPI payments automatically.", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    notifLauncher.launch(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                        ) { Text("Enable") }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RelayColors.MintSoft,
                    border = BorderStroke(1.dp, RelayColors.Mint.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = RelayColors.MintDark, modifier = Modifier.size(16.dp))
                        Text(
                            "Auto-Capture ON • Listening to GPay, PhonePe, Paytm & Bank SMS",
                            style = MaterialTheme.typography.bodySmall,
                            color = RelayColors.MintDark
                        )
                    }
                }
            }
        }

        // Quick Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Expense")
                    }
                    OutlinedButton(
                        onClick = { showPasteDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RelayColors.Border)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste UPI SMS")
                    }
                }
                OutlinedButton(
                    onClick = {
                        val hasReadSms = androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.READ_SMS
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (hasReadSms) {
                            onSyncBankSms()
                        } else {
                            smsPermLauncher.launch(
                                arrayOf(
                                    android.Manifest.permission.READ_SMS,
                                    android.Manifest.permission.RECEIVE_SMS
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RelayColors.Indigo.copy(alpha = 0.35f))
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = RelayColors.Indigo, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync Past Bank & UPI SMS (Last 7 Days)", color = RelayColors.Indigo)
                }
            }
        }

        // Category Breakdown
        if (categoryTotals.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Spending by Category", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categoryTotals.forEach { (cat, total) ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                                border = BorderStroke(1.dp, RelayColors.Border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(categoryIcon(cat), contentDescription = null, tint = RelayColors.Indigo, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text(cat, style = MaterialTheme.typography.labelSmall, color = RelayColors.Muted)
                                        Text("₹${total.roundToInt()}", style = MaterialTheme.typography.titleSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent UPI & Bank Activity", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSeeHistory) { Text("See all") }
            }
        }

        if (transactions.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, RelayColors.Border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("No transactions yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap 'Add Expense' or 'Paste UPI SMS' — or enable Notification Access so GPay, PhonePe, Paytm & Bank alerts log automatically.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            items(transactions.take(8), key = { it.id }) { tx ->
                TransactionRowCard(tx = tx, onDelete = { onDeleteTransaction(tx.id) })
            }
        }
    }

    if (showAddDialog) {
        val categories = listOf("Food", "Travel", "Shopping", "Bills", "Transfers", "Other")
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Expense / Income") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = draftType == "debit", onClick = { draftType = "debit" }, label = { Text("Spent (-)") })
                        FilterChip(selected = draftType == "credit", onClick = { draftType = "credit" }, label = { Text("Received (+)") })
                    }
                    OutlinedTextField(
                        value = draftAmount,
                        onValueChange = { draftAmount = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftMerchant,
                        onValueChange = { draftMerchant = it },
                        label = { Text("Merchant / Note (e.g. Zomato, Chai)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(selected = draftCategory == cat, onClick = { draftCategory = cat }, label = { Text(cat) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = draftAmount.trim().toDoubleOrNull()
                        if (amt != null && amt > 0) {
                            onAddTransaction(amt, draftType, draftMerchant.ifBlank { draftCategory }, draftCategory, "Manual", "")
                            draftAmount = ""
                            draftMerchant = ""
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste UPI / Bank SMS") },
            text = {
                OutlinedTextField(
                    value = draftSms,
                    onValueChange = { draftSms = it },
                    label = { Text("e.g. Paid Rs. 250 to Swiggy via UPI") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftSms.isNotBlank()) {
                            onAddTransaction(null, null, null, null, "SMS", draftSms.trim())
                            draftSms = ""
                            showPasteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Parse & Save") }
            },
            dismissButton = { TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") } }
        )
    }

    if (showBudgetDialog) {
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Set Monthly Budget") },
            text = {
                OutlinedTextField(
                    value = draftBudget,
                    onValueChange = { draftBudget = it },
                    label = { Text("Monthly Budget (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val b = draftBudget.trim().toDoubleOrNull()
                        if (b != null && b > 0) {
                            onUpdateBudget(b)
                            showBudgetDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Save Budget") }
            },
            dismissButton = { TextButton(onClick = { showBudgetDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BudgetMiniStat(label: String, value: String, valueColor: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
        Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TransactionRowCard(tx: TransactionDto, onDelete: () -> Unit) {
    val isCredit = tx.type == "credit"
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
        border = BorderStroke(1.dp, RelayColors.Border),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (isCredit) RelayColors.MintSoft else RelayColors.IndigoSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    categoryIcon(tx.category),
                    contentDescription = null,
                    tint = if (isCredit) RelayColors.MintDark else RelayColors.Indigo,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tx.merchant,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(6.dp), color = RelayColors.Background) {
                        Text(
                            tx.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = RelayColors.Muted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = RelayColors.IndigoSoft) {
                        Text(
                            tx.sourceApp,
                            style = MaterialTheme.typography.labelSmall,
                            color = RelayColors.Indigo,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isCredit) "+₹${tx.amount.roundToInt()}" else "-₹${tx.amount.roundToInt()}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCredit) RelayColors.MintDark else RelayColors.Ink,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = RelayColors.Muted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

fun categoryIcon(category: String): ImageVector = when (category) {
    "Food" -> Icons.Rounded.Restaurant
    "Travel" -> Icons.Rounded.DirectionsCar
    "Shopping" -> Icons.Rounded.ShoppingBag
    "Bills" -> Icons.Rounded.ReceiptLong
    "Transfers" -> Icons.Rounded.SwapHoriz
    else -> Icons.Rounded.AccountBalanceWallet
}
