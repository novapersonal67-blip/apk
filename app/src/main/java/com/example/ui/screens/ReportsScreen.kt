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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import com.example.core.currentMonthKey
import com.example.core.formatPkr
import com.example.core.formatTimestampDate
import com.example.core.last7DayKeys
import com.example.core.shareText
import com.example.core.todayDayKey
import com.example.data.model.Sale
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.CsvExportDialog
import com.example.ui.components.GlassSegmentedTabs
import com.example.ui.components.GradientHeroBox
import com.example.ui.components.StatusPill
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import kotlin.math.roundToInt

@Composable
fun ReportsScreen(
    state: AppUiState,
    viewModel: AppViewModel
) {
    val context = LocalContext.current
    var mainTab by remember { mutableIntStateOf(0) } // 0=P&L, 1=Day Book, 2=Sales
    var range by remember { mutableStateOf("MONTH") } // TODAY | 7D | MONTH | ALL
    var salesQuery by remember { mutableStateOf("") }
    var salesFilter by remember { mutableStateOf("ALL") } // ALL | CASH | DIGITAL | CREDIT | PARTIAL | UNPAID
    var selectedSale by remember { mutableStateOf<Sale?>(null) }
    var returnSale by remember { mutableStateOf<Sale?>(null) }
    var pendingDeleteSale by remember { mutableStateOf<Sale?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val canDelete = state.canDelete
    val canRefund = state.canRefund

    val today = remember { todayDayKey() }
    val last7Keys = remember { last7DayKeys().map { it.first }.toSet() }
    val month = remember { currentMonthKey() }

    val filteredSales = remember(state.sales, range, today, last7Keys, month) {
        when (range) {
            "TODAY" -> state.sales.filter { it.dayKey == today }
            "7D" -> state.sales.filter { it.dayKey in last7Keys }
            "MONTH" -> state.sales.filter { it.monthKey == month }
            else -> state.sales
        }
    }
    val filteredExpenses = remember(state.expenses, range, today, last7Keys, month) {
        when (range) {
            "TODAY" -> state.expenses.filter { it.dayKey == today }
            "7D" -> state.expenses.filter { it.dayKey in last7Keys }
            "MONTH" -> state.expenses.filter { it.monthKey == month }
            else -> state.expenses
        }
    }

    val grossSales = remember(filteredSales) { filteredSales.sumOf { it.subtotal } }
    val totalDiscounts = remember(filteredSales) { filteredSales.sumOf { it.discountAmount } }
    val totalReturns = remember(filteredSales) { filteredSales.sumOf { it.returnedAmount } }
    val netSales = remember(filteredSales) { filteredSales.sumOf { (it.grandTotal - it.returnedAmount).coerceAtLeast(0.0) } }
    val cogs = remember(filteredSales) { filteredSales.sumOf { it.totalCost } }
    val grossProfit = netSales - cogs
    val grossMarginPct = if (netSales > 0) ((grossProfit / netSales) * 100.0).roundToInt() else 0
    val opExpenses = remember(filteredExpenses) { filteredExpenses.sumOf { it.amount } }
    val netProfit = grossProfit - opExpenses
    val netMarginPct = if (netSales > 0) ((netProfit / netSales) * 100.0).roundToInt() else 0

    val categoryByProductId = remember(state.products) {
        state.products.associate { it.id to it.category }
    }
    val stockValue = remember(state.products) { state.products.sumOf { (it.stockQty * it.purchasePrice).coerceAtLeast(0.0) } }
    val receivables = remember(state.customers) { state.customers.sumOf { it.currentBalance.coerceAtLeast(0.0) } }
    val payables = remember(state.suppliers) { state.suppliers.sumOf { it.currentBalance.coerceAtLeast(0.0) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        AtPosHeader(
            title = "Reports & P&L",
            subtitle = state.activeBusiness?.name,
            actions = {
                IconButton(
                    onClick = { showExportDialog = true },
                    modifier = Modifier.testTag("reports_export_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = "Export CSV & reports", tint = PrimaryTeal)
                }
            }
        )

        // Segmented Main Tabs: P&L | Day Book | Sales
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.64f))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            GlassSegmentedTabs(
                labels = listOf("P&L", "Day Book", "Sales (${state.sales.size})"),
                selectedIndex = mainTab,
                onSelect = { mainTab = it },
                testTagPrefix = "reports_tab"
            )
        }
        HorizontalDivider(color = PrimaryTeal.copy(alpha = 0.12f))

        when (mainTab) {
            0 -> {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.56f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("TODAY" to "Today", "7D" to "7 Days", "MONTH" to "This Month", "ALL" to "All Time").forEach { (id, label) ->
                        item {
                            FilterChip(selected = range == id, onClick = { range = id }, label = { Text(label) })
                        }
                    }
                }
                HorizontalDivider(color = PrimaryTeal.copy(alpha = 0.12f))

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Net Profit Hero
                    item {
                        GradientHeroBox(
                            shape = RoundedCornerShape(20.dp),
                            startColor = Color(0xFF0A272D),
                            endColor = DarkTeal,
                            accentColor = if (netProfit >= 0) Color(0xFF9DF8CC) else Color(0xFFFFB4AB)
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Net Profit ($range)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (netProfit >= 0) Color(0xFF9DF8CC).copy(alpha = 0.2f) else Color(0xFFFFB4AB).copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.TrendingUp,
                                                contentDescription = null,
                                                tint = if (netProfit >= 0) Color(0xFF9DF8CC) else Color(0xFFFFB4AB),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                "$netMarginPct% Margin",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (netProfit >= 0) Color(0xFF9DF8CC) else Color(0xFFFFB4AB),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                AnimatedMoneyText(
                                    targetValue = netProfit,
                                    formatter = { formatPkr(it) },
                                    style = MaterialTheme.typography.displayLarge,
                                    color = if (netProfit >= 0) Color(0xFF9DF8CC) else Color(0xFFFFB4AB)
                                )
                                Text(
                                    "${filteredSales.size} invoices • ${filteredExpenses.size} expense entries",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    // Full Income Statement Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.90f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Income Statement", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                SummaryLine("Gross Sales", formatPkr(grossSales))
                                SummaryLine("Discounts & Returns", "-${formatPkr(totalDiscounts + totalReturns)}", ErrorRed)
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SummaryLine("Net Sales", formatPkr(netSales), PrimaryTeal, bold = true)
                                SummaryLine("Cost of Goods Sold (COGS)", "-${formatPkr(cogs)}", MaterialTheme.colorScheme.onSurfaceVariant)
                                SummaryLine("Gross Profit ($grossMarginPct%)", formatPkr(grossProfit), SuccessGreen, bold = true)
                                SummaryLine("Operating Expenses", "-${formatPkr(opExpenses)}", ErrorRed)
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SummaryLine("Net Profit", formatPkr(netProfit), if (netProfit >= 0) SuccessGreen else ErrorRed, bold = true)
                            }
                        }
                    }

                    // Top Profit Categories
                    item {
                        TopProfitCategoriesCard(filteredSales, categoryByProductId)
                    }

                    // Key Valuation Cards
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricBox("Stock Value", formatPkr(stockValue), PrimaryTeal, Modifier.weight(1f))
                            MetricBox("Receivables", formatPkr(receivables), SuccessGreen, Modifier.weight(1f))
                            MetricBox("Payables", formatPkr(payables), ErrorRed, Modifier.weight(1f))
                        }
                    }
                }
            }

            1 -> DayBookTabContent(
                state = state,
                canDelete = canDelete,
                onDeleteSale = { viewModel.deleteSale(it) },
                onDeleteExpense = { viewModel.deleteExpense(it) },
                onDeletePurchase = { viewModel.deletePurchase(it) },
                onDeleteLedgerEntry = { viewModel.deleteLedgerEntry(it) }
            )

            else -> {
                val searchedSales = remember(state.sales, salesQuery, salesFilter) {
                    val q = salesQuery.trim().lowercase()
                    state.sales.filter { s ->
                        val matchesQuery = q.isEmpty() ||
                            s.invoiceNumber.lowercase().contains(q) ||
                            s.customerName.lowercase().contains(q) ||
                            s.cashierName.lowercase().contains(q)
                        val matchesFilter = when (salesFilter) {
                            "CASH" -> s.paymentMethod == "CASH"
                            "DIGITAL" -> s.paymentMethod in listOf("JAZZCASH", "EASYPAISA", "BANK_TRANSFER", "BANK", "CARD")
                            "CREDIT" -> s.paymentMethod == "CREDIT"
                            "PARTIAL" -> s.paymentStatus == "PARTIAL"
                            "UNPAID" -> s.paymentStatus == "UNPAID" || s.paymentStatus == "PENDING"
                            "RETURNED" -> s.returnedAmount > 0.0 || s.paymentStatus == "RETURNED"
                            else -> true
                        }
                        matchesQuery && matchesFilter
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.64f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = salesQuery,
                        onValueChange = { salesQuery = it },
                        placeholder = { Text("Search invoice #, customer or cashier...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("sales_search_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "ALL" to "All",
                            "CASH" to "Cash",
                            "DIGITAL" to "Digital",
                            "CREDIT" to "Credit",
                            "PARTIAL" to "Partial",
                            "UNPAID" to "Unpaid",
                            "RETURNED" to "Returns"
                        ).forEach { (id, label) ->
                            item {
                                FilterChip(selected = salesFilter == id, onClick = { salesFilter = id }, label = { Text(label) })
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(searchedSales.take(80), key = { it.id }) { s ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.90f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSale = s }
                                .testTag("sale_card_${s.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${s.invoiceNumber} • ${s.customerName}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${s.paymentMethod} • ${formatTimestampDate(s.createdAt?.toDate())}" +
                                            if (s.returnedAmount > 0) " • Returned: ${formatPkr(s.returnedAmount)}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StatusPill(
                                        s.paymentStatus,
                                        when (s.paymentStatus) {
                                            "PAID" -> BadgeTone.SUCCESS
                                            "PARTIAL" -> BadgeTone.WARNING
                                            else -> BadgeTone.ERROR
                                        }
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(formatPkr(s.grandTotal), style = MaterialTheme.typography.titleMedium, color = PrimaryTeal, fontWeight = FontWeight.Bold)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        if (canRefund && s.returnedAmount < s.grandTotal) {
                                            OutlinedButton(
                                                onClick = { returnSale = s },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Return")
                                            }
                                        }
                                        if (canDelete) {
                                            IconButton(
                                                onClick = { pendingDeleteSale = s },
                                                modifier = Modifier.testTag("delete_sale_${s.id}")
                                            ) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = "Delete sale ${s.invoiceNumber}",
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

    selectedSale?.let { s ->
        val fresh = state.sales.firstOrNull { it.id == s.id } ?: s
        val custPhone = state.customers.firstOrNull { it.id == fresh.customerId }?.phone.orEmpty()
        SaleDetailsDialog(
            business = state.activeBusiness,
            sale = fresh,
            customerPhone = custPhone,
            onDismiss = { selectedSale = null },
            onReturnItems = if (canRefund) ({ selectedSale = null; returnSale = fresh }) else null,
            onDeleteSale = if (canDelete) ({ selectedSale = null; pendingDeleteSale = fresh }) else null
        )
    }

    pendingDeleteSale?.let { s ->
        ConfirmActionDialog(
            title = "Delete Sale ${s.invoiceNumber}?",
            message = "Delete ${s.customerName}'s sale of ${formatPkr(s.grandTotal)}? Stock quantities, customer khata balance, and cash/bank balance will be reversed.",
            confirmLabel = "Delete Sale",
            dismissLabel = "Cancel",
            busy = state.busy,
            confirmTestTag = "confirm_delete_sale_button",
            dismissTestTag = "cancel_delete_sale_button",
            onConfirm = {
                viewModel.deleteSale(s) { pendingDeleteSale = null }
            },
            onDismiss = { pendingDeleteSale = null }
        )
    }

    returnSale?.let { s ->
        SaleReturnDialog(
            sale = s,
            busy = state.busy,
            onDismiss = { returnSale = null },
            onProcess = { amount, restock, reason, refundMethod, returnedItems, openExchange ->
                viewModel.processSaleReturn(
                    sale = s,
                    returnAmount = amount,
                    restock = restock,
                    reason = reason,
                    refundMethod = refundMethod,
                    returnedItems = returnedItems,
                    openExchangeInPos = openExchange
                )
                returnSale = null
            }
        )
    }

    if (showExportDialog) {
        CsvExportDialog(
            state = state,
            onShareTextSummary = {
                val report = buildString {
                    appendLine("${state.activeBusiness?.name ?: "AT POS TRADER"} — P&L Report ($range)")
                    appendLine("Gross Sales: ${formatPkr(grossSales)}")
                    appendLine("Discounts & Returns: -${formatPkr(totalDiscounts + totalReturns)}")
                    appendLine("Net Sales: ${formatPkr(netSales)}")
                    appendLine("COGS: ${formatPkr(cogs)}")
                    appendLine("Gross Profit: ${formatPkr(grossProfit)} ($grossMarginPct%)")
                    appendLine("Operating Expenses: ${formatPkr(opExpenses)}")
                    appendLine("Net Profit: ${formatPkr(netProfit)} ($netMarginPct%)")
                    appendLine("Inventory Value (Cost): ${formatPkr(stockValue)}")
                    appendLine("Customer Receivables: ${formatPkr(receivables)}")
                    appendLine("Supplier Payables: ${formatPkr(payables)}")
                }
                shareText(context, "Business Report ($range)", report)
            },
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
internal fun MetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.90f)),
        shadowElevation = 3.dp,
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
