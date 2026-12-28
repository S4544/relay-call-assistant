package com.relay.assistant.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.relay.assistant.data.model.GuardianDto
import com.relay.assistant.data.model.InstructionDto
import com.relay.assistant.ui.theme.RelayColors

@Composable
fun FamilyScreen(
    guardians: List<GuardianDto>,
    instructions: List<InstructionDto>,
    onAddGuardian: (name: String, phone: String, relation: String) -> Unit,
    onDeleteGuardian: (String) -> Unit,
    onToggleInstruction: (InstructionDto, Boolean) -> Unit,
    onAddInstruction: (category: String, text: String) -> Unit,
    onDeleteInstruction: (String) -> Unit
) {
    val context = LocalContext.current
    var showAddGuardian by remember { mutableStateOf(false) }
    var guardianName by remember { mutableStateOf("") }
    var guardianPhone by remember { mutableStateOf("") }
    var guardianRelation by remember { mutableStateOf("Father") }

    var showAddRule by remember { mutableStateOf(false) }
    var ruleCategory by remember { mutableStateOf("Scam Shield") }
    var ruleText by remember { mutableStateOf("") }

    fun sendWhatsAppAlert(phone: String? = null) {
        val names = guardians.joinToString(", ") { it.name }
        val alertText = if (names.isNotBlank()) {
            "Relay Shield Alert: I just received a suspicious scam/fraud call or message. Please check on me or call me back! (Guardians: $names)"
        } else {
            "Relay Shield Alert: I just received a suspicious scam/fraud call or message. Please check on me!"
        }
        runCatching {
            val digits = phone?.filter { it.isDigit() }.orEmpty()
            val encoded = Uri.encode(alertText)
            val url = if (digits.isNotEmpty()) "https://wa.me/$digits?text=$encoded" else "https://wa.me/?text=$encoded"
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "WhatsApp not available", Toast.LENGTH_SHORT).show()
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
            Column {
                Text("Family Shield", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Trusted guardians & automated scam protection rules",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                border = BorderStroke(1.dp, RelayColors.Border),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RelayColors.IndigoSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.FamilyRestroom, contentDescription = null, tint = RelayColors.Indigo, modifier = Modifier.size(18.dp))
                            }
                            Text("Trusted Guardians", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = { showAddGuardian = true },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RelayColors.Border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (guardians.isEmpty()) {
                        Text(
                            "Add Papa, Mummy, or a trusted family member so you can alert them in 1 tap during a scam call.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            guardians.forEach { g ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = RelayColors.Background,
                                    border = BorderStroke(1.dp, RelayColors.Border)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(RelayColors.Navy),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    g.name.take(1).uppercase(),
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                            }
                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(g.name, style = MaterialTheme.typography.titleSmall)
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = RelayColors.IndigoSoft
                                                    ) {
                                                        Text(
                                                            g.relation,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = RelayColors.Indigo,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(g.phone, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(onClick = { sendWhatsAppAlert(g.phone) }) {
                                                Text("Alert")
                                            }
                                            IconButton(onClick = { onDeleteGuardian(g.id) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Remove guardian",
                                                    tint = RelayColors.Danger
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { sendWhatsAppAlert(guardians.firstOrNull()?.phone) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Danger)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Alert All Guardians on WhatsApp")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = RelayColors.MintDark, modifier = Modifier.size(20.dp))
                    Text("Scam Protection Rules", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(
                    onClick = { showAddRule = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RelayColors.Border),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Rule", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (instructions.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RelayColors.Surface),
                    border = BorderStroke(1.dp, RelayColors.Border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("No protection rules yet", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Add rules for Digital Arrest, KYC/OTP scams, or Fake Courier calls.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            items(instructions, key = { it.id }) { ins ->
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = RelayColors.MintSoft
                            ) {
                                Text(
                                    ins.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RelayColors.MintDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(ins.text, style = MaterialTheme.typography.bodyMedium, color = RelayColors.Ink)
                        }
                        Switch(
                            checked = ins.enabled,
                            onCheckedChange = { onToggleInstruction(ins, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = RelayColors.Mint
                            )
                        )
                        IconButton(onClick = { onDeleteInstruction(ins.id) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete rule",
                                tint = RelayColors.Danger
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddGuardian) {
        AlertDialog(
            onDismissRequest = { showAddGuardian = false },
            title = { Text("Add Family Guardian") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = guardianName,
                        onValueChange = { guardianName = it },
                        label = { Text("Name (e.g. Papa, Didi)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = guardianPhone,
                        onValueChange = { guardianPhone = it },
                        label = { Text("WhatsApp Phone (+91...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = guardianRelation,
                        onValueChange = { guardianRelation = it },
                        label = { Text("Relation (Father, Mother, Spouse)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (guardianName.isNotBlank() && guardianPhone.isNotBlank()) {
                            onAddGuardian(guardianName, guardianPhone, guardianRelation)
                            guardianName = ""
                            guardianPhone = ""
                            guardianRelation = "Father"
                            showAddGuardian = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddGuardian = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddRule) {
        AlertDialog(
            onDismissRequest = { showAddRule = false },
            title = { Text("Add Scam Shield Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = ruleCategory,
                        onValueChange = { ruleCategory = it },
                        label = { Text("Category (e.g. Digital Arrest, KYC)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ruleText,
                        onValueChange = { ruleText = it },
                        label = { Text("Rule instruction") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (ruleText.isNotBlank()) {
                            onAddInstruction(ruleCategory.ifBlank { "Scam Shield" }, ruleText)
                            ruleText = ""
                            showAddRule = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Navy)
                ) { Text("Add Rule") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRule = false }) { Text("Cancel") }
            }
        )
    }
}
