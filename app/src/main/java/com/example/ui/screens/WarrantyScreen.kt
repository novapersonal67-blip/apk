package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.formatTimestampDate
import com.example.core.shareViaWhatsApp
import com.example.data.model.WarrantyRecord
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarrantyScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val bizName = state.activeBusiness?.name ?: "AT POS TRADER"
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") } // ALL | ACTIVE | EXPIRING | CLAIMED | REPLACED
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedRecord by remember { mutableStateOf<WarrantyRecord?>(null) }
    var pendingDeleteRecord by remember { mutableStateOf<WarrantyRecord?>(null) }

    val nowMs = remember(state.warrantyRecords.size) { System.currentTimeMillis() }
    val filtered = remember(state.warrantyRecords, query, filter, nowMs) {
        val q = query.trim().lowercase()
        state.warrantyRecords.filter { r ->
            val daysLeft = ((r.expiryDateMillis - nowMs) / (24L * 60L * 60L * 1000L)).toInt()
            val matchF = when (filter) {
                "ACTIVE" -> r.status == "ACTIVE" && daysLeft >= 0
                "EXPIRING" -> r.status == "ACTIVE" && daysLeft in 0..30
                "CLAIMED" -> r.status == "CLAIMED"
                "REPLACED" -> r.status == "REPLACED"
                else -> true
            }
            val matchQ = q.isEmpty() ||
                r.imeiOrSerial.lowercase().contains(q) ||
                r.productName.lowercase().contains(q) ||
                r.customerName.lowercase().contains(q) ||
                r.customerPhone.lowercase().contains(q) ||
                r.invoiceNumber.lowercase().contains(q)
            matchF && matchQ
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = PrimaryTeal,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_warranty_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Warranty Record")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
        ) {
            AtPosHeader(
                title = "IMEI & Warranty Tracker",
                subtitle = "${state.warrantyRecords.size} serials tracked",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search IMEI, serial, customer, phone...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("warranty_search_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "ALL" to "All (${state.warrantyRecords.size})",
                        "ACTIVE" to "Active",
                        "EXPIRING" to "Expiring ≤30d",
                        "CLAIMED" to "Claimed",
                        "REPLACED" to "Replaced"
                    ).forEach { (id, lbl) ->
                        item {
                            FilterChip(
                                selected = filter == id,
                                onClick = { filter = id },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.VerifiedUser,
                            title = if (query.isBlank()) "No warranty records yet" else "No matching IMEI/serial",
                            subtitle = "Track phone IMEIs, electronics serial numbers, warranty expiry dates, and claim status.",
                            actionLabel = "Add Warranty",
                            onAction = { showAddDialog = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { rec ->
                        val daysLeft = ((rec.expiryDateMillis - nowMs) / (24L * 60L * 60L * 1000L)).toInt()
                        val displayStatus = if (rec.status == "ACTIVE" && daysLeft < 0) "EXPIRED" else rec.status
                        val tone = when (displayStatus) {
                            "ACTIVE" -> if (daysLeft <= 30) BadgeTone.WARNING else BadgeTone.SUCCESS
                            "CLAIMED" -> BadgeTone.WARNING
                            "REPLACED" -> BadgeTone.NEUTRAL
                            else -> BadgeTone.ERROR
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedRecord = rec }
                                .testTag("warranty_card_${rec.id}")
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(rec.productName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusPill(displayStatus, tone)
                                }
                                Text(
                                    "IMEI/SN: ${rec.imeiOrSerial}",
                                    style = MonoCodeStyle.copy(fontWeight = FontWeight.Bold),
                                    color = PrimaryTeal
                                )
                                Text(
                                    "Customer: ${rec.customerName}" +
                                        (if (rec.customerPhone.isNotBlank()) " • ${rec.customerPhone}" else "") +
                                        (if (rec.invoiceNumber.isNotBlank()) " • Inv: ${rec.invoiceNumber}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${rec.warrantyMonths}m • Exp: ${formatTimestampDate(Date(rec.expiryDateMillis))}" +
                                            if (displayStatus == "ACTIVE") " (${daysLeft.coerceAtLeast(0)}d left)" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (daysLeft < 0 && rec.status == "ACTIVE") ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val msg = buildString {
                                                    append("*WARRANTY SLIP — $bizName*\n")
                                                    append("Item: ${rec.productName}\n")
                                                    append("IMEI/Serial: ${rec.imeiOrSerial}\n")
                                                    append("Customer: ${rec.customerName}\n")
                                                    if (rec.invoiceNumber.isNotBlank()) append("Invoice: ${rec.invoiceNumber}\n")
                                                    append("Warranty: ${rec.warrantyMonths} Months\n")
                                                    append("Valid Until: ${formatTimestampDate(Date(rec.expiryDateMillis))}\n")
                                                    append("Status: $displayStatus")
                                                }
                                                shareViaWhatsApp(context, rec.customerPhone, msg)
                                            },
                                            modifier = Modifier.testTag("warranty_wa_${rec.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Share warranty slip on WhatsApp", tint = SuccessGreen)
                                        }
                                        if (state.canDelete) {
                                            IconButton(
                                                onClick = { pendingDeleteRecord = rec },
                                                modifier = Modifier.testTag("warranty_delete_${rec.id}")
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete warranty record", tint = ErrorRed)
                                            }
                                        }
                                    }
                                }
                                if (rec.claimNotes.isNotBlank()) {
                                    Text("Notes: ${rec.claimNotes}", style = MaterialTheme.typography.labelSmall, color = PrimaryTeal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var productName by remember { mutableStateOf("") }
        var imei by remember { mutableStateOf("") }
        var customerName by remember { mutableStateOf("") }
        var customerPhone by remember { mutableStateOf("") }
        var invoiceNo by remember { mutableStateOf("") }
        var months by remember { mutableStateOf("12") }
        var notes by remember { mutableStateOf("") }
        val valid = productName.isNotBlank() && imei.trim().length >= 2 && customerName.isNotBlank()

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add IMEI / Warranty", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(productName, { productName = it }, label = { Text("Product / Model *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("warranty_product_input"))
                    OutlinedTextField(imei, { imei = it.uppercase() }, label = { Text("IMEI / Serial Number *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("warranty_imei_input"))
                    OutlinedTextField(customerName, { customerName = it }, label = { Text("Customer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("warranty_customer_input"))
                    OutlinedTextField(customerPhone, { customerPhone = it }, label = { Text("Customer Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(invoiceNo, { invoiceNo = it }, label = { Text("Invoice #") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(months, { months = it.filter { c -> c.isDigit() } }, label = { Text("Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.busy && valid,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                    onClick = {
                        viewModel.saveWarrantyRecord(
                            productName = productName.trim(),
                            imeiOrSerial = imei.trim(),
                            customerName = customerName.trim(),
                            customerPhone = customerPhone.trim(),
                            invoiceNumber = invoiceNo.trim(),
                            warrantyMonths = (months.toLongOrNull() ?: 12L).coerceIn(0L, 120L),
                            notes = notes.trim()
                        ) { showAddDialog = false }
                    },
                    modifier = Modifier.testTag("warranty_save_button")
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    selectedRecord?.let { rec ->
        var newStatus by remember(rec.id) { mutableStateOf(rec.status) }
        var claimNotes by remember(rec.id) { mutableStateOf(rec.claimNotes) }
        AlertDialog(
            onDismissRequest = { selectedRecord = null },
            title = { Text("Update Warranty Status", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${rec.productName} • ${rec.imeiOrSerial}", style = MaterialTheme.typography.labelLarge, color = PrimaryTeal)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ACTIVE", "CLAIMED", "REPLACED", "EXPIRED").forEach { st ->
                            FilterChip(selected = newStatus == st, onClick = { newStatus = st }, label = { Text(st) })
                        }
                    }
                    OutlinedTextField(
                        claimNotes,
                        { claimNotes = it },
                        label = { Text("Claim / Service Notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.busy,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                    onClick = {
                        viewModel.updateWarrantyStatus(rec.id, newStatus, claimNotes.trim()) {
                            selectedRecord = null
                        }
                    },
                    modifier = Modifier.testTag("warranty_update_status_button")
                ) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { selectedRecord = null }) { Text("Cancel") } }
        )
    }

    pendingDeleteRecord?.let { rec ->
        ConfirmActionDialog(
            title = "Delete Warranty Record?",
            message = "Delete warranty record for ${rec.productName} (${rec.imeiOrSerial}) — ${rec.customerName}?",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            busy = state.busy,
            confirmTestTag = "confirm_delete_warranty",
            dismissTestTag = "cancel_delete_warranty",
            onConfirm = {
                viewModel.deleteWarrantyRecord(rec.id)
                pendingDeleteRecord = null
            },
            onDismiss = { pendingDeleteRecord = null }
        )
    }
}
