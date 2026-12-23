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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.BluetoothPrinterManager
import com.example.core.ShiftLockManager
import com.example.core.buildZReportText
import com.example.core.formatPkr
import com.example.core.formatTimestampDate
import com.example.core.printShiftZReportPdf
import com.example.core.shareViaWhatsApp
import com.example.core.todayDayKey
import com.example.data.model.BusinessDocument
import com.example.data.model.CashClosing
import com.example.data.model.Expense
import com.example.data.model.RecurringBill
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BadgeTone
import com.example.ui.components.BluetoothPrinterPickerDialog
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun ExpensesFinanceScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    initialTab: Int = 0, // 0=Expenses, 1=Cash Closing, 2=Documents, 3=Recurring
    onBack: () -> Unit
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var docFilter by remember { mutableStateOf("ALL") }
    var showAddExpense by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
    var showAddRecurring by remember { mutableStateOf(false) }
    var pendingDeleteExpense by remember { mutableStateOf<Expense?>(null) }
    var pendingDeleteDoc by remember { mutableStateOf<BusinessDocument?>(null) }
    var pendingDeleteBill by remember { mutableStateOf<RecurringBill?>(null) }

    val canDelete = state.canDelete

    val today = remember { todayDayKey() }
    val todayKeyFmt = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Karachi") }
    }
    val todayCashSales = remember(state.sales, today) {
        state.sales.filter { it.dayKey == today && it.paymentMethod == "CASH" }.sumOf { it.paidAmount }
    }
    val todayCashExpenses = remember(state.expenses, today) {
        state.expenses.filter { it.dayKey == today && it.accountType == "CASH" }.sumOf { it.amount }
    }
    val todayCashKhataIn = remember(state.ledgerEntries, today) {
        state.ledgerEntries.filter { entry ->
            val d = entry.createdAt?.toDate()
            val entryDay = if (d != null) todayKeyFmt.format(d) else today
            entryDay == today &&
                entry.entryType.equals("PAYMENT_RECEIVED", ignoreCase = true) &&
                entry.paymentMethod.equals("CASH", ignoreCase = true)
        }.sumOf { it.credit }
    }
    val todayCashOutflows = remember(state.purchases, state.ledgerEntries, today) {
        val purchasePaid = state.purchases.filter { it.dayKey == today }.sumOf { it.paidAmount }
        val supplierCashPaid = state.ledgerEntries.filter { entry ->
            val d = entry.createdAt?.toDate()
            val entryDay = if (d != null) todayKeyFmt.format(d) else today
            entryDay == today &&
                entry.entryType.equals("PAYMENT_MADE", ignoreCase = true) &&
                entry.paymentMethod.equals("CASH", ignoreCase = true)
        }.sumOf { it.debit }
        purchasePaid + supplierCashPaid
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (tab == 0 || tab == 2 || tab == 3) {
                FloatingActionButton(
                    onClick = {
                        when (tab) {
                            0 -> showAddExpense = true
                            2 -> showAddDoc = true
                            else -> showAddRecurring = true
                        }
                    },
                    containerColor = PrimaryTeal,
                    contentColor = Color.White,
                    modifier = Modifier.testTag(
                        when (tab) {
                            0 -> "add_expense_fab"
                            2 -> "add_document_fab"
                            else -> "add_recurring_fab"
                        }
                    )
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
        ) {
            AtPosHeader(
                title = when (tab) {
                    1 -> "Cash Closing"
                    2 -> "Business Documents"
                    3 -> "Recurring Bills"
                    else -> "Expenses & Cash"
                },
                subtitle = state.activeBusiness?.name,
                onBack = onBack
            )

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Expenses", "Cash Close", "Documents", "Recurring (${state.recurringBills.size})").forEachIndexed { idx, label ->
                    item {
                        val selected = tab == idx
                        FilterChip(
                            selected = selected,
                            onClick = { tab = idx },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("finance_tab_$idx")
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (tab) {
                0 -> {
                    val monthKey = remember { com.example.core.currentMonthKey() }
                    val todayExpList = remember(state.expenses, today) { state.expenses.filter { it.dayKey == today } }
                    val todayExpTotal = remember(todayExpList) { todayExpList.sumOf { it.amount } }
                    val monthExpTotal = remember(state.expenses, monthKey) { state.expenses.filter { it.monthKey == monthKey }.sumOf { it.amount } }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Today's Expenses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(formatPkr(todayExpTotal), style = MaterialTheme.typography.titleLarge, color = ErrorRed)
                                        Text("${todayExpList.size} entries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("This Month", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(formatPkr(monthExpTotal), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                        Text(monthKey, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        if (state.accounts.isNotEmpty()) {
                            item {
                                val cashTotal = remember(state.accounts) {
                                    state.accounts.filter { it.accountType.equals("CASH", ignoreCase = true) }.sumOf { it.balance }
                                }
                                val digitalTotal = remember(state.accounts) {
                                    state.accounts.filter { !it.accountType.equals("CASH", ignoreCase = true) }.sumOf { it.balance }
                                }
                                val totalLiquidity = cashTotal + digitalTotal
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = DarkTeal,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "Total Liquidity (Cash & Bank)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            formatPkr(totalLiquidity),
                                            style = MaterialTheme.typography.headlineLarge,
                                            color = Color(0xFF9DF8CC)
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column {
                                                Text("Cash in Drawer", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                                Text(formatPkr(cashTotal), style = MaterialTheme.typography.titleMedium, color = Color.White)
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("Bank & Wallets", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                                Text(formatPkr(digitalTotal), style = MaterialTheme.typography.titleMedium, color = Color(0xFF9DF8CC))
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    state.accounts.take(3).forEach { acc ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(acc.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(formatPkr(acc.balance), style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (state.expenses.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.MoneyOff,
                                    title = "No expenses yet",
                                    subtitle = "Track rent, electricity, salaries, tea, and transport expenses.",
                                    actionLabel = "Add Expense",
                                    onAction = { showAddExpense = true }
                                )
                            }
                        } else {
                            item { Text("Expense History", style = MaterialTheme.typography.titleMedium) }
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        state.expenses.forEachIndexed { idx, e ->
                                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(com.example.ui.theme.LightTeal)
                                                            .padding(10.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Filled.MoneyOff, contentDescription = null, tint = PrimaryTeal)
                                                    }
                                                    Column(Modifier.weight(1f)) {
                                                        Text(e.title, style = MaterialTheme.typography.titleMedium)
                                                        Text("${e.category} · ${e.accountType} · ${e.dayKey}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(formatPkr(e.amount), style = MaterialTheme.typography.titleMedium, color = ErrorRed)
                                                    if (canDelete) {
                                                        IconButton(
                                                            onClick = { pendingDeleteExpense = e },
                                                            modifier = Modifier.testTag("delete_expense_${e.id}")
                                                        ) {
                                                            Icon(
                                                                Icons.Filled.Delete,
                                                                contentDescription = "Delete expense ${e.title}",
                                                                tint = ErrorRed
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
                    }
                }

                1 -> {
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    val shiftState by ShiftLockManager.state.collectAsStateWithLifecycle()
                    val bizName = state.activeBusiness?.name ?: "AT POS TRADER"

                    val todayShift = remember(state.cashShifts, today) {
                        state.cashShifts.firstOrNull { it.dayKey == today }
                    }
                    val lastClosing = remember(state.cashClosings, today) {
                        state.cashClosings.firstOrNull { it.dayKey != today } ?: state.cashClosings.firstOrNull()
                    }

                    var openingText by remember { mutableStateOf(todayShift?.openingCash?.takeIf { it > 0 }?.toInt()?.toString() ?: "0") }
                    var shiftNotes by remember { mutableStateOf(todayShift?.notes.orEmpty()) }
                    var actualText by remember {
                        val initExpected = (todayShift?.openingCash ?: 0.0) + todayCashSales + todayCashKhataIn - todayCashOutflows - todayCashExpenses
                        mutableStateOf(initExpected.coerceAtLeast(0.0).toInt().toString())
                    }
                    var notes by remember { mutableStateOf("") }
                    var btStatus by remember { mutableStateOf<String?>(null) }
                    var btStatusError by remember { mutableStateOf(false) }
                    var btPickerTarget by remember { mutableStateOf<CashClosing?>(null) }

                    LaunchedEffect(todayShift?.id, todayShift?.openingCash) {
                        if (todayShift != null) {
                            openingText = todayShift.openingCash.toInt().toString()
                            if (todayShift.notes.isNotBlank() && shiftNotes.isBlank()) {
                                shiftNotes = todayShift.notes
                            }
                        }
                    }

                    val opening = openingText.toDoubleOrNull() ?: 0.0
                    val expected = opening + todayCashSales + todayCashKhataIn - todayCashOutflows - todayCashExpenses
                    val actual = actualText.toDoubleOrNull() ?: 0.0
                    val variance = actual - expected

                    val liveClosing = CashClosing(
                        dayKey = today,
                        openingCash = opening,
                        cashSales = todayCashSales,
                        cashKhataIn = todayCashKhataIn,
                        cashOutflows = todayCashOutflows,
                        cashExpenses = todayCashExpenses,
                        expectedCash = expected,
                        actualCash = actual,
                        variance = variance,
                        notes = notes.trim(),
                        userName = shiftState.activeCashierName
                    )

                    val printClosingViaBt: (CashClosing) -> Unit = { target ->
                        val saved = BluetoothPrinterManager.getSavedPrinter(context)
                        if (saved == null) {
                            btPickerTarget = target
                        } else {
                            scope.launch {
                                BluetoothPrinterManager.printShiftZReport(
                                    context = context,
                                    businessName = bizName,
                                    closing = target,
                                    cashierName = target.userName.ifBlank { shiftState.activeCashierName }
                                ).onSuccess {
                                    btStatus = "Z-Report printed to ${saved.name}!"
                                    btStatusError = false
                                }.onFailure { err ->
                                    btStatus = err.message ?: "Bluetooth print failed."
                                    btStatusError = true
                                }
                            }
                        }
                    }

                    val shareClosingWhatsApp: (CashClosing) -> Unit = { target ->
                        val msg = buildZReportText(
                            businessName = bizName,
                            dayKey = target.dayKey,
                            cashierName = target.userName.ifBlank { shiftState.activeCashierName },
                            openingCash = target.openingCash,
                            cashSales = target.cashSales,
                            cashKhataIn = target.cashKhataIn,
                            cashOutflows = target.cashOutflows,
                            cashExpenses = target.cashExpenses,
                            expectedCash = target.expectedCash,
                            actualCash = target.actualCash,
                            variance = target.variance,
                            notes = target.notes
                        )
                        shareViaWhatsApp(context, "", msg)
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Open Day Shift (Opening Float) Card
                        item {
                            val shiftStatus = todayShift?.status ?: "NOT OPENED"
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
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.LockOpen, contentDescription = null, tint = PrimaryTeal)
                                            Text("Opening Register Shift", style = MaterialTheme.typography.titleMedium)
                                        }
                                        StatusPill(
                                            text = shiftStatus,
                                            tone = when (shiftStatus) {
                                                "OPEN" -> BadgeTone.SUCCESS
                                                "CLOSED" -> BadgeTone.NEUTRAL
                                                else -> BadgeTone.WARNING
                                            }
                                        )
                                    }
                                    if (todayShift != null) {
                                        Text(
                                            "Opened by ${todayShift.openedByName.ifBlank { shiftState.activeCashierName }} • Float: ${formatPkr(todayShift.openingCash)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedTextField(
                                        value = openingText,
                                        onValueChange = { openingText = it },
                                        label = { Text("Opening Cash Drawer (PKR)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth().testTag("opening_float_input")
                                    )
                                    OutlinedTextField(
                                        value = shiftNotes,
                                        onValueChange = { shiftNotes = it },
                                        label = { Text("Shift Notes (Optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (lastClosing != null && lastClosing.actualCash > 0.0) {
                                            OutlinedButton(
                                                onClick = { openingText = lastClosing.actualCash.toInt().toString() },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("use_last_closing_button")
                                            ) {
                                                Text("Use Last (${formatPkr(lastClosing.actualCash)})", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        Button(
                                            onClick = { viewModel.openCashShift(opening.coerceAtLeast(0.0), shiftNotes.trim()) },
                                            enabled = !state.busy,
                                            colors = ButtonDefaults.buttonColors(containerColor = DarkTeal, contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("open_cash_shift_button")
                                        ) {
                                            Text(if (todayShift == null) "Open Shift" else "Update Float", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Daily Cash Reconciliation ($today)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Active Cashier: ${shiftState.activeCashierName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    SummaryLine("Opening Float", formatPkr(opening))
                                    SummaryLine("+ Today's Cash Sales", formatPkr(todayCashSales), SuccessGreen)
                                    if (todayCashKhataIn > 0.0) {
                                        SummaryLine("+ Khata Cash Received", formatPkr(todayCashKhataIn), SuccessGreen)
                                    }
                                    if (todayCashOutflows > 0.0) {
                                        SummaryLine("- Purchases / Supplier Paid", "-${formatPkr(todayCashOutflows)}", ErrorRed)
                                    }
                                    SummaryLine("- Today's Cash Expenses", "-${formatPkr(todayCashExpenses)}", ErrorRed)
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    SummaryLine("Expected Closing Cash", formatPkr(expected), PrimaryTeal, bold = true)
                                    OutlinedTextField(actualText, { actualText = it }, label = { Text("Actual Counted Cash (PKR)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                                    SummaryLine("Variance", formatPkr(variance), if (variance < 0) ErrorRed else SuccessGreen, bold = true)
                                    OutlinedTextField(notes, { notes = it }, label = { Text("Closing Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    Button(
                                        onClick = {
                                            viewModel.recordCashClosing(
                                                openingCash = opening,
                                                cashSales = todayCashSales,
                                                cashKhataIn = todayCashKhataIn,
                                                cashOutflows = todayCashOutflows,
                                                cashExpenses = todayCashExpenses,
                                                actualCash = actual,
                                                notes = notes.trim()
                                            )
                                        },
                                        enabled = !state.busy,
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_cash_closing_button")
                                    ) { Text("Close Day & Save Z-Report") }

                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                printShiftZReportPdf(context, bizName, liveClosing, shiftState.activeCashierName)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("zreport_live_pdf_button")
                                        ) {
                                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Z-Report PDF", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { printClosingViaBt(liveClosing) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("zreport_live_bt_button")
                                        ) {
                                            Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("BT Print", maxLines = 1)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { shareClosingWhatsApp(liveClosing) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("zreport_live_whatsapp_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("WhatsApp Z-Report", color = SuccessGreen, maxLines = 1)
                                    }

                                    btStatus?.let { msg ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (btStatusError) com.example.ui.theme.ErrorContainer else LightTeal,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = msg,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (btStatusError) ErrorRed else SuccessGreen,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        items(state.cashClosings, key = { it.id }) { c ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(c.dayKey, style = MaterialTheme.typography.titleMedium)
                                        Text("Expected: ${formatPkr(c.expectedCash)} • Actual: ${formatPkr(c.actualCash)}", style = MaterialTheme.typography.labelSmall)
                                        Spacer(Modifier.height(4.dp))
                                        StatusPill(
                                            if (c.variance == 0.0) "Balanced" else formatPkr(c.variance),
                                            if (c.variance < 0) BadgeTone.ERROR else BadgeTone.SUCCESS
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { shareClosingWhatsApp(c) },
                                            modifier = Modifier.testTag("zreport_wa_${c.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Share Z-Report on WhatsApp", tint = SuccessGreen)
                                        }
                                        IconButton(
                                            onClick = {
                                                printShiftZReportPdf(
                                                    context,
                                                    bizName,
                                                    c,
                                                    c.userName.ifBlank { shiftState.activeCashierName }
                                                )
                                            },
                                            modifier = Modifier.testTag("zreport_pdf_${c.id}")
                                        ) {
                                            Icon(Icons.Filled.Print, contentDescription = "Print Z-Report PDF", tint = PrimaryTeal)
                                        }
                                        IconButton(
                                            onClick = { printClosingViaBt(c) },
                                            modifier = Modifier.testTag("zreport_bt_${c.id}")
                                        ) {
                                            Icon(Icons.Filled.Bluetooth, contentDescription = "Bluetooth print Z-Report", tint = DarkTeal)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    btPickerTarget?.let { target ->
                        BluetoothPrinterPickerDialog(
                            businessName = bizName,
                            onDismiss = { btPickerTarget = null },
                            onPrinterSelected = { printer, width ->
                                scope.launch {
                                    BluetoothPrinterManager.printShiftZReport(
                                        context = context,
                                        businessName = bizName,
                                        closing = target,
                                        cashierName = target.userName.ifBlank { shiftState.activeCashierName },
                                        printer = printer,
                                        width = width
                                    ).onSuccess {
                                        btStatus = "Z-Report printed to ${printer.name}!"
                                        btStatusError = false
                                    }.onFailure { err ->
                                        btStatus = err.message ?: "Bluetooth print failed."
                                        btStatusError = true
                                    }
                                }
                            }
                        )
                    }
                }

                2 -> {
                    val filteredDocs = remember(state.documents, docFilter) {
                        if (docFilter == "ALL") state.documents
                        else state.documents.filter { it.docType == docFilter }
                    }
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL" to "All", "QUOTATION" to "Quotation", "SALE_ORDER" to "Order", "DELIVERY_CHALLAN" to "Challan", "PURCHASE_ORDER" to "PO").forEach { (id, label) ->
                            item {
                                FilterChip(selected = docFilter == id, onClick = { docFilter = id }, label = { Text(label) })
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (filteredDocs.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "No documents found",
                                subtitle = "Create quotations, sale orders, delivery challans, and purchase orders.",
                                actionLabel = "Create Document",
                                onAction = { showAddDoc = true }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredDocs, key = { it.id }) { d ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${d.docNumber} • ${d.partyName}", style = MaterialTheme.typography.titleMedium)
                                            Text("${d.docType.replace("_", " ")} • ${formatTimestampDate(d.createdAt?.toDate())}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(formatPkr(d.grandTotal), style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
                                                StatusPill(d.status, BadgeTone.NEUTRAL)
                                            }
                                            if (canDelete) {
                                                IconButton(
                                                    onClick = { pendingDeleteDoc = d },
                                                    modifier = Modifier.testTag("delete_document_${d.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Delete document ${d.docNumber}",
                                                        tint = ErrorRed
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

                else -> {
                    val monthPeriod = remember { com.example.core.currentMonthKey() }
                    val weekPeriod = remember {
                        SimpleDateFormat("yyyy-'W'ww", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("Asia/Karachi")
                        }.format(java.util.Date())
                    }
                    val dueCount = remember(state.recurringBills, monthPeriod, weekPeriod) {
                        state.recurringBills.count { b ->
                            val p = if (b.frequency == "WEEKLY") weekPeriod else monthPeriod
                            b.active && b.lastPaidPeriod != p
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (dueCount > 0) com.example.ui.theme.WarningContainer else LightTeal,
                                border = BorderStroke(
                                    1.dp,
                                    (if (dueCount > 0) com.example.ui.theme.WarningAmber else PrimaryTeal).copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(
                                            Icons.Filled.EventRepeat,
                                            contentDescription = null,
                                            tint = if (dueCount > 0) com.example.ui.theme.WarningAmber else PrimaryTeal
                                        )
                                        Column {
                                            Text(
                                                if (dueCount > 0) "$dueCount Bill${if (dueCount == 1) "" else "s"} Due This Period" else "All Bills Paid!",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "Tap Pay Now to log expense & deduct balance automatically.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.recurringBills.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.EventRepeat,
                                    title = "No recurring bills yet",
                                    subtitle = "Add shop rent, electricity, internet, or staff salaries to get due reminders.",
                                    actionLabel = "Add Recurring Bill",
                                    onAction = { showAddRecurring = true }
                                )
                            }
                        } else {
                            items(state.recurringBills, key = { it.id }) { bill ->
                                val period = if (bill.frequency == "WEEKLY") weekPeriod else monthPeriod
                                val isPaid = bill.lastPaidPeriod == period
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(bill.title, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${bill.category} · ${bill.frequency} (Day ${bill.dueDay}) · ${bill.accountType}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(formatPkr(bill.amount), style = MaterialTheme.typography.titleMedium, color = ErrorRed)
                                        }
                                        if (bill.notes.isNotBlank()) {
                                            Text(bill.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(
                                                if (isPaid) "PAID ($period)" else "DUE ($period)",
                                                if (isPaid) BadgeTone.SUCCESS else BadgeTone.WARNING
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (!isPaid) {
                                                    Button(
                                                        enabled = !state.busy,
                                                        onClick = { viewModel.payRecurringBill(bill, period) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                        modifier = Modifier.height(48.dp).testTag("pay_bill_${bill.id}")
                                                    ) {
                                                        Text("Pay Now")
                                                    }
                                                }
                                                if (canDelete) {
                                                    IconButton(
                                                        onClick = { pendingDeleteBill = bill },
                                                        modifier = Modifier.testTag("delete_bill_${bill.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = "Delete bill ${bill.title}", tint = ErrorRed)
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
    }

    if (showAddExpense) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Rent") }
        var amount by remember { mutableStateOf("") }
        var account by remember { mutableStateOf("CASH") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddExpense = false },
            title = { Text("Add Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Title *") }, placeholder = { Text("e.g. Shop Electricity Bill") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount (PKR) *") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Rent", "Bills", "Salary", "Tea", "Other").forEach { c ->
                            FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK", "JAZZCASH", "EASYPAISA").forEach { a ->
                            FilterChip(selected = account == a, onClick = { account = a }, label = { Text(a.take(4)) })
                        }
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.busy && title.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0,
                    onClick = { viewModel.addExpense(title.trim(), category, amount.toDoubleOrNull() ?: 0.0, account, notes.trim()) { showAddExpense = false } }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddExpense = false }) { Text("Cancel") } }
        )
    }

    if (showAddDoc) {
        var docType by remember { mutableStateOf("QUOTATION") }
        var party by remember { mutableStateOf("") }
        var total by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDoc = false },
            title = { Text("Create Business Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("QUOTATION" to "Quote", "SALE_ORDER" to "Order", "DELIVERY_CHALLAN" to "Challan", "PURCHASE_ORDER" to "PO").forEach { (id, label) ->
                            FilterChip(selected = docType == id, onClick = { docType = id }, label = { Text(label) })
                        }
                    }
                    OutlinedTextField(party, { party = it }, label = { Text("Party / Customer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(total, { total = it }, label = { Text("Estimated Total (PKR)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("Items / Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.busy && party.isNotBlank(),
                    onClick = { viewModel.createDocument(docType, party.trim(), total.toDoubleOrNull() ?: 0.0, notes.trim()) { showAddDoc = false } }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddDoc = false }) { Text("Cancel") } }
        )
    }

    if (showAddRecurring) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Rent") }
        var amount by remember { mutableStateOf("") }
        var account by remember { mutableStateOf("CASH") }
        var frequency by remember { mutableStateOf("MONTHLY") }
        var dueDay by remember { mutableStateOf("1") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRecurring = false },
            title = { Text("Add Recurring Bill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Bill Name *") }, placeholder = { Text("e.g. Shop Rent / Internet") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("recurring_title_input"))
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount (PKR) *") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().testTag("recurring_amount_input"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Rent", "Electricity", "Internet", "Salary", "Other").forEach { c ->
                            item {
                                FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MONTHLY" to "Monthly", "WEEKLY" to "Weekly").forEach { (id, lbl) ->
                            FilterChip(selected = frequency == id, onClick = { frequency = id }, label = { Text(lbl) })
                        }
                        listOf("CASH" to "Cash", "BANK" to "Bank").forEach { (id, lbl) ->
                            FilterChip(selected = account == id, onClick = { account = id }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(
                        dueDay,
                        { dueDay = it.filter { c -> c.isDigit() } },
                        label = { Text(if (frequency == "WEEKLY") "Day of Week (1–7)" else "Due Day of Month (1–31)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.busy && title.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0,
                    onClick = {
                        viewModel.saveRecurringBill(
                            title = title.trim(),
                            category = category,
                            amount = amount.toDoubleOrNull() ?: 0.0,
                            accountType = account,
                            frequency = frequency,
                            dueDay = (dueDay.toLongOrNull() ?: 1L).coerceIn(1L, if (frequency == "WEEKLY") 7L else 31L),
                            notes = notes.trim()
                        ) { showAddRecurring = false }
                    },
                    modifier = Modifier.testTag("recurring_save_button")
                ) { Text("Save Bill") }
            },
            dismissButton = { TextButton(onClick = { showAddRecurring = false }) { Text("Cancel") } }
        )
    }

    pendingDeleteExpense?.let { exp ->
        ConfirmActionDialog(
            title = "Delete Expense Entry?",
            message = "Delete \"${exp.title}\" (${formatPkr(exp.amount)})? This amount will be refunded back to your ${exp.accountType} account.",
            confirmLabel = "Delete Entry",
            dismissLabel = "Cancel",
            busy = state.busy,
            confirmTestTag = "confirm_delete_expense",
            dismissTestTag = "cancel_delete_expense",
            onConfirm = {
                viewModel.deleteExpense(exp) { pendingDeleteExpense = null }
            },
            onDismiss = { pendingDeleteExpense = null }
        )
    }

    pendingDeleteDoc?.let { doc ->
        ConfirmActionDialog(
            title = "Delete Document?",
            message = "Delete ${doc.docNumber} (${doc.partyName}, ${formatPkr(doc.grandTotal)})?",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            busy = state.busy,
            confirmTestTag = "confirm_delete_document",
            dismissTestTag = "cancel_delete_document",
            onConfirm = {
                viewModel.deleteDocument(doc.id) { pendingDeleteDoc = null }
            },
            onDismiss = { pendingDeleteDoc = null }
        )
    }

    pendingDeleteBill?.let { bill ->
        ConfirmActionDialog(
            title = "Delete Recurring Bill?",
            message = "Remove recurring bill \"${bill.title}\" (${formatPkr(bill.amount)})? Past paid expense entries will stay unchanged.",
            confirmLabel = "Delete Bill",
            dismissLabel = "Cancel",
            busy = state.busy,
            confirmTestTag = "confirm_delete_bill",
            dismissTestTag = "cancel_delete_bill",
            onConfirm = {
                viewModel.deleteRecurringBill(bill.id)
                pendingDeleteBill = null
            },
            onDismiss = { pendingDeleteBill = null }
        )
    }
}
