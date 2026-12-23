package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.BluetoothPrinterManager
import com.example.core.ShiftLockManager
import com.example.core.formatTimestampDate
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BadgeTone
import com.example.ui.components.BluetoothPrinterPickerDialog
import com.example.ui.components.SetupShiftPinDialog
import com.example.ui.components.StatusPill
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.LightTeal
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen

@Composable
fun SettingsStaffScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    val biz = state.activeBusiness
    var tab by remember { mutableIntStateOf(0) } // 0=Settings, 1=Staff, 2=Branches, 3=Audit
    var showAddStaff by remember { mutableStateOf(false) }
    var showAddBranch by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (tab == 1 || tab == 2) {
                FloatingActionButton(
                    onClick = {
                        if (tab == 1) showAddStaff = true
                        else if (state.platformConfig.isFeatureEnabled(biz, com.example.data.model.PlatformFeatures.MULTI_BRANCH)) showAddBranch = true
                        else viewModel.notifyFeatureLockedAndUpgrade("Multi-Branch")
                    },
                    containerColor = PrimaryTeal,
                    contentColor = Color.White
                ) { Icon(Icons.Filled.Add, contentDescription = "Add") }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            AtPosHeader(title = "Business Settings", subtitle = biz?.name, onBack = onBack)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(4.dp)
            ) {
                listOf("Store", "Staff", "Branch", "Logs").forEachIndexed { idx, label ->
                    val selected = tab == idx
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                        modifier = Modifier.weight(1f).clickable { tab = idx }
                    ) {
                        Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (tab) {
                0 -> {
                    val context = LocalContext.current
                    val shiftState by ShiftLockManager.state.collectAsStateWithLifecycle()
                    var showPrinterDialog by remember { mutableStateOf(false) }
                    var showPinDialog by remember { mutableStateOf(false) }
                    var printerRefreshKey by remember { mutableIntStateOf(0) }
                    var pinStatusMsg by remember { mutableStateOf<String?>(null) }

                    val savedPrinter = remember(printerRefreshKey) { BluetoothPrinterManager.getSavedPrinter(context) }
                    val savedWidth = remember(printerRefreshKey) { BluetoothPrinterManager.getSavedWidth(context) }
                    val ownerName = state.profile?.displayName?.ifBlank { "Owner" } ?: "Owner"
                    val cashierOptions = remember(ownerName, state.staff) {
                        (listOf(ownerName) + state.staff.filter { it.active }.map { it.name }).distinct()
                    }

                    var name by remember(biz?.name) { mutableStateOf(biz?.name.orEmpty()) }
                    var phone by remember(biz?.phone) { mutableStateOf(biz?.phone.orEmpty()) }
                    var city by remember(biz?.city) { mutableStateOf(biz?.city.orEmpty()) }
                    var address by remember(biz?.address) { mutableStateOf(biz?.address.orEmpty()) }
                    var ntnOrStrn by remember(biz?.ntnOrStrn) { mutableStateOf(biz?.ntnOrStrn.orEmpty()) }
                    var taxEnabled by remember(biz?.taxEnabled) { mutableStateOf(biz?.taxEnabled ?: false) }
                    var taxRate by remember(biz?.taxRatePercent) { mutableStateOf((biz?.taxRatePercent ?: 0.0).toString()) }
                    var footer by remember(biz?.receiptFooter) { mutableStateOf(biz?.receiptFooter.orEmpty()) }
                    var allowNeg by remember(biz?.allowNegativeStock) { mutableStateOf(biz?.allowNegativeStock ?: false) }

                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(name, { name = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone / WhatsApp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(city, { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(
                                        value = ntnOrStrn,
                                        onValueChange = { ntnOrStrn = it.take(40) },
                                        label = { Text("NTN / STRN (Optional B2B)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("settings_ntn_strn_input")
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Enable Sales Tax / GST", style = MaterialTheme.typography.titleMedium)
                                        Switch(checked = taxEnabled, onCheckedChange = { taxEnabled = it })
                                    }
                                    if (taxEnabled) {
                                        OutlinedTextField(taxRate, { taxRate = it }, label = { Text("Tax Rate (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Allow Negative Stock", style = MaterialTheme.typography.titleMedium)
                                            Text("Permit selling when stock is zero", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(checked = allowNeg, onCheckedChange = { allowNeg = it })
                                    }
                                    OutlinedTextField(footer, { footer = it }, label = { Text("Receipt Footer") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                    if (!state.canDelete) {
                                        Text(
                                            "Only the business owner can save store settings.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.updateBusinessSettings(
                                                name.trim(), phone.trim(), address.trim(), city.trim(),
                                                taxEnabled, taxRate.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: 0.0,
                                                footer.trim(), allowNeg, ntnOrStrn.trim()
                                            )
                                        },
                                        enabled = state.canDelete && !state.busy && name.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_save_button")
                                    ) { Text("Save Settings") }
                                }
                            }
                        }

                        // Bluetooth Thermal Printer Card
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = PrimaryTeal)
                                            Text("Bluetooth Thermal Printer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        StatusPill(savedWidth, BadgeTone.SUCCESS)
                                    }
                                    Text(
                                        text = if (savedPrinter != null) "Paired: ${savedPrinter.name} (${savedPrinter.address})"
                                        else "No default printer selected. Supports 58mm & 80mm ESC/POS printers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = { showPrinterDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_bt_printer_button")
                                    ) {
                                        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (savedPrinter != null) "Change / Test Printer" else "Select & Pair Printer")
                                    }
                                }
                            }
                        }

                        // Counter Shift & 4-Digit PIN Lock Card
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Filled.Lock, contentDescription = null, tint = DarkTeal)
                                            Text("Counter Shift & PIN Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        StatusPill(
                                            if (shiftState.pinEnabled) "PIN Active" else "Off",
                                            if (shiftState.pinEnabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                                        )
                                    }
                                    Text(
                                        "Active Cashier: ${shiftState.activeCashierName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PrimaryTeal
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(cashierOptions) { cashier ->
                                            FilterChip(
                                                selected = shiftState.activeCashierName == cashier,
                                                onClick = { ShiftLockManager.setActiveCashier(context, cashier) },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text(cashier) }
                                            )
                                        }
                                    }
                                    pinStatusMsg?.let { msg ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = LightTeal,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                msg,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SuccessGreen,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { showPinDialog = true },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_setup_pin_button")
                                        ) {
                                            Text(if (shiftState.pinEnabled) "Change PIN" else "Set 4-Digit PIN")
                                        }
                                        if (shiftState.pinEnabled) {
                                            Button(
                                                onClick = { ShiftLockManager.lockCounter() },
                                                colors = ButtonDefaults.buttonColors(containerColor = DarkTeal),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_lock_counter_button")
                                            ) {
                                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Lock Now")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showPrinterDialog) {
                        BluetoothPrinterPickerDialog(
                            businessName = biz?.name ?: "AT POS TRADER",
                            onDismiss = {
                                showPrinterDialog = false
                                printerRefreshKey++
                            },
                            onPrinterSelected = { _, _ ->
                                printerRefreshKey++
                            }
                        )
                    }

                    if (showPinDialog) {
                        SetupShiftPinDialog(
                            pinAlreadyEnabled = shiftState.pinEnabled,
                            onDismiss = { showPinDialog = false },
                            onSaved = { msg -> pinStatusMsg = msg }
                        )
                    }
                }

                1 -> {
                    var selectedStaffId by remember(state.staff) { mutableStateOf(state.staff.firstOrNull()?.id) }
                    val selectedStaff = state.staff.firstOrNull { it.id == selectedStaffId } ?: state.staff.firstOrNull()
                    val permissionOptions = listOf(
                        Triple("POS", "POS & Checkout", "Create sales and print receipts"),
                        Triple("PRODUCTS", "Products & Stock", "View catalog and stock counts"),
                        Triple("KHATA", "Customers & Khata", "Record customer payments"),
                        Triple("EXPENSES", "Expenses & Purchases", "Manage operating costs & POs"),
                        Triple("REPORTS", "Financial Reports", "View profit & loss statements")
                    )

                    LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        item {
                            Text("Team Members (${state.staff.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        if (state.staff.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "No staff members yet. Tap + to add cashiers or storekeepers and configure their access.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        state.staff.forEachIndexed { idx, st ->
                                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            val isSelected = selectedStaff?.id == st.id
                                            val initials = st.name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "ST" }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(if (isSelected) com.example.ui.theme.LightTeal else Color.Transparent)
                                                    .clickable { selectedStaffId = st.id }
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    Surface(
                                                        shape = androidx.compose.foundation.shape.CircleShape,
                                                        color = if (isSelected) com.example.ui.theme.DarkTeal else MaterialTheme.colorScheme.surfaceContainerLow,
                                                        modifier = Modifier.height(40.dp)
                                                    ) {
                                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                            Text(initials, style = MaterialTheme.typography.labelLarge, color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface)
                                                        }
                                                    }
                                                    Column {
                                                        Text(st.name, style = MaterialTheme.typography.titleMedium)
                                                        Text("${st.staffRole} · ${st.phone.ifBlank { st.email }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                                StatusPill(if (st.active) "Active" else "Inactive", if (st.active) BadgeTone.SUCCESS else BadgeTone.NEUTRAL)
                                            }
                                        }
                                    }
                                }
                            }

                            if (selectedStaff != null) {
                                item {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${selectedStaff.name.substringBefore(" ")}'s Access", style = MaterialTheme.typography.titleMedium)
                                        Text("Owner-only locked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            permissionOptions.forEachIndexed { idx, (key, title, desc) ->
                                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                val granted = selectedStaff.permissions.contains(key)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(title, style = MaterialTheme.typography.titleMedium)
                                                        Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    Switch(
                                                        checked = granted,
                                                        onCheckedChange = { checked ->
                                                            val next = if (checked) (selectedStaff.permissions + key).distinct()
                                                            else selectedStaff.permissions - key
                                                            viewModel.updateStaffPermissions(selectedStaff, next)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.branches, key = { it.id }) { b ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(b.name, style = MaterialTheme.typography.titleMedium)
                                Text(listOf(b.address, b.phone, b.managerName).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.auditLogs, key = { it.id }) { log ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${log.action} • ${log.entityType}", style = MaterialTheme.typography.labelLarge)
                                Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                                Text("${log.userName} • ${formatTimestampDate(log.createdAt?.toDate())}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddStaff) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("CASHIER") }
        AlertDialog(
            onDismissRequest = { showAddStaff = false },
            title = { Text("Add Staff Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MANAGER" to "Manager", "CASHIER" to "Cashier", "STOCK_MANAGER" to "Stock").forEach { (r, label) ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank() && !state.busy, onClick = {
                    val perms = when (role) {
                        "MANAGER" -> listOf("POS", "PRODUCTS", "KHATA", "REPORTS", "EXPENSES")
                        "STOCK_MANAGER" -> listOf("PRODUCTS", "PURCHASES")
                        else -> listOf("POS")
                    }
                    viewModel.addStaff(name.trim(), email.trim(), phone.trim(), role, perms) { showAddStaff = false }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddStaff = false }) { Text("Cancel") } }
        )
    }

    if (showAddBranch) {
        var name by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var manager by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBranch = false },
            title = { Text("Add Branch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Branch Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(address, { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(manager, { manager = it }, label = { Text("Manager Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank() && !state.busy, onClick = {
                    viewModel.addBranch(name.trim(), address.trim(), phone.trim(), manager.trim()) { showAddBranch = false }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddBranch = false }) { Text("Cancel") } }
        )
    }
}
