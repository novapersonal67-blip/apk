package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatPkr
import com.example.data.model.Customer
import com.example.data.model.Supplier
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassInput
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassSegmentedTabs
import com.example.ui.components.GlassStatCard
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer

@Composable
fun KhataScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val bizName = state.activeBusiness?.name ?: "our shop"
    var tab by remember { mutableIntStateOf(0) } // 0=Customers, 1=Suppliers
    var searchQuery by remember { mutableStateOf("") }
    var showAddParty by remember { mutableStateOf(false) }
    var payCustomer by remember { mutableStateOf<Customer?>(null) }
    var paySupplier by remember { mutableStateOf<Supplier?>(null) }
    var ledgerPartyId by remember { mutableStateOf<String?>(null) }
    var ledgerPartyName by remember { mutableStateOf("") }
    var ledgerPartyType by remember { mutableStateOf("CUSTOMER") }
    var remindCustomer by remember { mutableStateOf<Customer?>(null) }

    val totalReceivable = remember(state.customers) { state.customers.sumOf { it.currentBalance.coerceAtLeast(0.0) } }
    val totalPayable = remember(state.suppliers) { state.suppliers.sumOf { it.currentBalance.coerceAtLeast(0.0) } }

    val filteredCustomers = remember(state.customers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) state.customers
        else state.customers.filter {
            it.name.lowercase().contains(q) || it.phone.lowercase().contains(q) || it.address.lowercase().contains(q)
        }
    }
    val filteredSuppliers = remember(state.suppliers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) state.suppliers
        else state.suppliers.filter {
            it.name.lowercase().contains(q) || it.company.lowercase().contains(q) ||
                it.phone.lowercase().contains(q) || it.address.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        AtPosHeader(
            title = if (tab == 0) "Customers & Khata" else "Suppliers",
            subtitle = bizName,
            onBack = onBack,
            actions = {
                Button(
                    onClick = { showAddParty = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.height(48.dp).testTag("khata_add_button")
                ) {
                    Icon(
                        if (tab == 0) Icons.Filled.PersonAdd else Icons.Filled.AddBusiness,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Add", style = MaterialTheme.typography.labelLarge)
                }
            }
        )

        // Segmented Tabs
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.78f))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassSegmentedTabs(
                labels = listOf("Customers (${state.customers.size})", "Suppliers (${state.suppliers.size})"),
                selectedIndex = tab,
                onSelect = { tab = it; searchQuery = "" },
                modifier = Modifier.widthIn(max = 920.dp),
                testTagPrefix = "khata_tab"
            )
        }
        HorizontalDivider(color = PrimaryTeal.copy(alpha = 0.12f))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 2-col KPI summary
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (tab == 0) {
                        GlassStatCard(
                            label = "You'll Get (Dues)",
                            value = formatPkr(totalReceivable),
                            subtitle = "${state.customers.count { it.currentBalance > 0.0 }} pending",
                            icon = Icons.Filled.AccountBalanceWallet,
                            accent = WarningAmber,
                            modifier = Modifier.weight(1f)
                        )
                        GlassStatCard(
                            label = "Total Customers",
                            value = "${state.customers.size}",
                            subtitle = "${state.customers.count { it.currentBalance <= 0.0 }} settled",
                            icon = Icons.Filled.PersonAdd,
                            accent = PrimaryTeal,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        GlassStatCard(
                            label = "You'll Give",
                            value = formatPkr(totalPayable),
                            subtitle = "${state.suppliers.count { it.currentBalance > 0.0 }} pending",
                            icon = Icons.Filled.AccountBalanceWallet,
                            accent = ErrorRed,
                            modifier = Modifier.weight(1f)
                        )
                        GlassStatCard(
                            label = "Active Suppliers",
                            value = "${state.suppliers.size}",
                            subtitle = "${state.suppliers.count { it.currentBalance <= 0.0 }} settled",
                            icon = Icons.Filled.AddBusiness,
                            accent = PrimaryTeal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Search bar
            item {
                GlassInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = if (tab == 0) "Search customer name or phone..." else "Search supplier name or city...",
                    leadingIcon = Icons.Filled.Search,
                    trailingContent = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    } else null,
                    testTag = "khata_search_input"
                )
            }

            if (tab == 0) {
                if (filteredCustomers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.AccountBalanceWallet,
                            title = if (searchQuery.isBlank()) "No customers yet" else "No matching customers",
                            subtitle = "Add regular or credit customers to track Udhaar and send reminders.",
                            actionLabel = if (searchQuery.isBlank()) "Add Customer" else null,
                            onAction = if (searchQuery.isBlank()) ({ showAddParty = true }) else null
                        )
                    }
                } else {
                    item {
                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                filteredCustomers.forEachIndexed { idx, c ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { ledgerPartyId = c.id; ledgerPartyName = c.name; ledgerPartyType = "CUSTOMER" }
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (c.phone.isNotBlank()) {
                                                    Text(c.phone, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                if (c.address.isNotBlank()) {
                                                    Text(c.address, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            if (c.currentBalance > 0.0) {
                                                Surface(shape = RoundedCornerShape(8.dp), color = WarningContainer) {
                                                    Text(
                                                        "${formatPkr(c.currentBalance)} due",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = OnWarningContainer,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            } else {
                                                GlassPill("Settled", tone = BadgeTone.SUCCESS, icon = Icons.Filled.CheckCircle)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { payCustomer = c },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = LightTeal, contentColor = PrimaryTeal),
                                                modifier = Modifier.weight(1f).height(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Record Payment", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                                            }
                                            if (c.currentBalance > 0.0) {
                                                OutlinedButton(
                                                    onClick = { remindCustomer = c },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "WhatsApp reminder", modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Remind", maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (filteredSuppliers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.AccountBalanceWallet,
                            title = if (searchQuery.isBlank()) "No suppliers yet" else "No matching suppliers",
                            subtitle = "Add distributors or suppliers to record purchases and payables.",
                            actionLabel = if (searchQuery.isBlank()) "Add Supplier" else null,
                            onAction = if (searchQuery.isBlank()) ({ showAddParty = true }) else null
                        )
                    }
                } else {
                    item {
                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                filteredSuppliers.forEachIndexed { idx, s ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val suppliedTotal = state.purchases.filter { it.supplierId == s.id }.sumOf { it.grandTotal }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { ledgerPartyId = s.id; ledgerPartyName = s.name; ledgerPartyType = "SUPPLIER" }
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val contact = listOf(s.phone, s.address.ifBlank { s.company }).filter { it.isNotBlank() }.joinToString(" · ")
                                            if (contact.isNotBlank()) {
                                                Text(contact, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text("Supplied: ${formatPkr(suppliedTotal)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (s.currentBalance > 0.0) {
                                                Surface(shape = RoundedCornerShape(8.dp), color = ErrorContainer) {
                                                    Text(
                                                        "${formatPkr(s.currentBalance)} due",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = OnErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Button(
                                                    onClick = { paySupplier = s },
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = LightTeal, contentColor = PrimaryTeal),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Text("Record Payment", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                }
                                            } else {
                                                GlassPill("Settled", tone = BadgeTone.SUCCESS, icon = Icons.Filled.CheckCircle)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showAddParty) {
        var name by remember { mutableStateOf("") }
        var company by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var opening by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddParty = false },
            title = { Text(if (tab == 0) "Add Customer" else "Add Supplier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (tab == 1) {
                        OutlinedTextField(company, { company = it }, label = { Text("Company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone / WhatsApp") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(address, { address = it }, label = { Text(if (tab == 1) "City / Address" else "Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(opening, { opening = it }, label = { Text("Opening Balance (PKR)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && !state.busy,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    onClick = {
                        if (tab == 0) viewModel.addCustomer(name.trim(), phone.trim(), address.trim(), opening.toDoubleOrNull() ?: 0.0, 0.0) { showAddParty = false }
                        else viewModel.addSupplier(name.trim(), company.trim(), phone.trim(), address.trim(), opening.toDoubleOrNull() ?: 0.0) { showAddParty = false }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddParty = false }) { Text("Cancel") } }
        )
    }

    payCustomer?.let { c ->
        PartyPaymentDialog(
            title = "Receive from ${c.name}",
            currentBalance = c.currentBalance,
            busy = state.busy,
            onDismiss = { payCustomer = null },
            onSubmit = { amt, method, note ->
                viewModel.receiveCustomerPayment(c, amt, method, note) { payCustomer = null }
            }
        )
    }
    paySupplier?.let { s ->
        PartyPaymentDialog(
            title = "Pay ${s.name}",
            currentBalance = s.currentBalance,
            busy = state.busy,
            onDismiss = { paySupplier = null },
            onSubmit = { amt, method, note ->
                viewModel.paySupplier(s, amt, method, note) { paySupplier = null }
            }
        )
    }

    ledgerPartyId?.let { pid ->
        val entries = remember(state.ledgerEntries, pid) { state.ledgerEntries.filter { it.partyId == pid } }
        val customerObj = if (ledgerPartyType == "CUSTOMER") state.customers.firstOrNull { it.id == pid } else null
        val supplierObj = if (ledgerPartyType == "SUPPLIER") state.suppliers.firstOrNull { it.id == pid } else null
        val canDeleteEntry = state.canDelete
        PartyLedgerDialog(
            partyName = ledgerPartyName,
            partyPhone = customerObj?.phone ?: supplierObj?.phone.orEmpty(),
            partyType = ledgerPartyType,
            balance = customerObj?.currentBalance ?: supplierObj?.currentBalance ?: 0.0,
            entries = entries,
            onDismiss = { ledgerPartyId = null },
            onRecordPayment = {
                ledgerPartyId = null
                if (customerObj != null) payCustomer = customerObj
                else if (supplierObj != null) paySupplier = supplierObj
            },
            onSendReminder = if (customerObj != null) ({
                ledgerPartyId = null
                remindCustomer = customerObj
            }) else null,
            canDeleteEntry = canDeleteEntry,
            busy = state.busy,
            onDeleteEntry = { entry -> viewModel.deleteLedgerEntry(entry) }
        )
    }

    remindCustomer?.let { c ->
        WhatsAppReminderDialog(
            businessName = bizName,
            businessPhone = state.activeBusiness?.phone.orEmpty(),
            customerName = c.name,
            customerPhone = c.phone,
            balance = c.currentBalance,
            onlineAccounts = state.accounts,
            onDismiss = { remindCustomer = null }
        )
    }
}

@Composable
private fun PartyPaymentDialog(
    title: String,
    currentBalance: Double,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double, String, String) -> Unit
) {
    var amount by remember { mutableStateOf(if (currentBalance > 0) currentBalance.toInt().toString() else "") }
    var method by remember { mutableStateOf("CASH") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current balance: ${formatPkr(currentBalance)}", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount (PKR)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "JAZZCASH", "EASYPAISA", "BANK").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.take(4)) })
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes / Ref") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = !busy && (amount.toDoubleOrNull() ?: 0.0) > 0.0, onClick = { onSubmit(amount.toDoubleOrNull() ?: 0.0, method, notes.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
