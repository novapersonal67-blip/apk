package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.BluetoothPrinterManager
import com.example.core.buildReceiptText
import com.example.core.formatPkr
import com.example.core.formatQty
import com.example.core.formatTimestampDate
import com.example.core.formatTimestampTime
import com.example.core.printInvoicePdf
import com.example.core.shareText
import com.example.core.shareViaWhatsApp
import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.LedgerEntry
import com.example.data.model.Purchase
import com.example.data.model.Sale
import com.example.ui.components.BadgeTone
import com.example.ui.components.BluetoothPrinterPickerDialog
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import com.example.ui.state.AppUiState
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import kotlin.math.roundToInt

internal data class DayBookRow(
    val id: String,
    val rawId: String,
    val type: String, // SALES | PURCHASES | EXPENSES | KHATA
    val title: String,
    val subtitle: String,
    val timestampSeconds: Long,
    val dateLabel: String,
    val cashIn: Double,
    val cashOut: Double
)

@Composable
internal fun DayBookTabContent(
    state: AppUiState,
    canDelete: Boolean = false,
    onDeleteSale: ((Sale) -> Unit)? = null,
    onDeleteExpense: ((Expense) -> Unit)? = null,
    onDeletePurchase: ((Purchase) -> Unit)? = null,
    onDeleteLedgerEntry: ((LedgerEntry) -> Unit)? = null
) {
    var filter by remember { mutableStateOf("ALL") }
    var pendingDeleteRow by remember { mutableStateOf<DayBookRow?>(null) }

    val allRows = remember(state.sales, state.purchases, state.expenses, state.ledgerEntries) {
        val list = mutableListOf<DayBookRow>()
        state.sales.forEach { s ->
            val netPaid = (s.paidAmount - s.returnedAmount).coerceAtLeast(0.0)
            list.add(
                DayBookRow(
                    id = "s_${s.id}",
                    rawId = s.id,
                    type = "SALES",
                    title = "${s.invoiceNumber} • ${s.customerName}",
                    subtitle = "${s.paymentMethod} (${s.paymentStatus})",
                    timestampSeconds = s.createdAt?.seconds ?: 0L,
                    dateLabel = formatTimestampDate(s.createdAt?.toDate()),
                    cashIn = netPaid,
                    cashOut = 0.0
                )
            )
        }
        state.purchases.forEach { p ->
            list.add(
                DayBookRow(
                    id = "p_${p.id}",
                    rawId = p.id,
                    type = "PURCHASES",
                    title = "${p.purchaseNumber} • ${p.supplierName}",
                    subtitle = "Purchase (${p.paymentStatus})",
                    timestampSeconds = p.createdAt?.seconds ?: 0L,
                    dateLabel = formatTimestampDate(p.createdAt?.toDate()),
                    cashIn = 0.0,
                    cashOut = p.paidAmount
                )
            )
        }
        state.expenses.forEach { e ->
            list.add(
                DayBookRow(
                    id = "e_${e.id}",
                    rawId = e.id,
                    type = "EXPENSES",
                    title = e.title,
                    subtitle = "${e.category} • ${e.accountType}",
                    timestampSeconds = e.createdAt?.seconds ?: 0L,
                    dateLabel = e.dayKey.ifBlank { formatTimestampDate(e.createdAt?.toDate()) },
                    cashIn = 0.0,
                    cashOut = e.amount
                )
            )
        }
        state.ledgerEntries.filter {
            it.entryType.contains("PAY", ignoreCase = true) || it.entryType.contains("RECEIPT", ignoreCase = true)
        }.forEach { l ->
            val isCustomerPayment = l.partyType == "CUSTOMER"
            val amt = if (isCustomerPayment) l.credit else l.debit
            list.add(
                DayBookRow(
                    id = "l_${l.id}",
                    rawId = l.id,
                    type = "KHATA",
                    title = "${l.partyName} (${l.entryType})",
                    subtitle = l.paymentMethod.ifBlank { l.partyType },
                    timestampSeconds = l.createdAt?.seconds ?: 0L,
                    dateLabel = formatTimestampDate(l.createdAt?.toDate()),
                    cashIn = if (isCustomerPayment) amt else 0.0,
                    cashOut = if (isCustomerPayment) 0.0 else amt
                )
            )
        }
        list.sortedByDescending { it.timestampSeconds }
    }

    val filtered = remember(allRows, filter) {
        if (filter == "ALL") allRows else allRows.filter { it.type == filter }
    }
    val cashIn = remember(filtered) { filtered.sumOf { it.cashIn } }
    val cashOut = remember(filtered) { filtered.sumOf { it.cashOut } }
    val netCash = cashIn - cashOut

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox("Cash In", formatPkr(cashIn), SuccessGreen, Modifier.weight(1f))
                MetricBox("Cash Out", formatPkr(cashOut), ErrorRed, Modifier.weight(1f))
                MetricBox("Net Cash", formatPkr(netCash), if (netCash >= 0) PrimaryTeal else ErrorRed, Modifier.weight(1f))
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "SALES" to "Sales", "PURCHASES" to "Purchases", "EXPENSES" to "Expenses", "KHATA" to "Khata").forEach { (id, label) ->
                    item {
                        FilterChip(selected = filter == id, onClick = { filter = id }, label = { Text(label) })
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No day book entries",
                    subtitle = "Sales, purchases, expenses, and khata payments will appear here chronologically."
                )
            }
        } else {
            items(filtered.take(80), key = { it.id }) { row ->
                val isIn = row.cashIn > 0.0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.90f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isIn) SuccessContainer else ErrorContainer)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isIn) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = if (isIn) SuccessGreen else ErrorRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(row.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${row.type} • ${row.subtitle} • ${row.dateLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            if (isIn) "+${formatPkr(row.cashIn)}" else "-${formatPkr(row.cashOut)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isIn) SuccessGreen else ErrorRed,
                            fontWeight = FontWeight.Bold
                        )
                        if (canDelete) {
                            IconButton(
                                onClick = { pendingDeleteRow = row },
                                modifier = Modifier.testTag("daybook_delete_${row.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete entry ${row.title}",
                                    tint = ErrorRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteRow?.let { row ->
        val amount = if (row.cashIn > 0.0) row.cashIn else row.cashOut
        ConfirmActionDialog(
            title = "Delete Entry?",
            message = "Delete \"${row.title}\" (${formatPkr(amount)})? Related stock and balances will be reversed automatically.",
            confirmLabel = "Delete Entry",
            dismissLabel = "Cancel",
            busy = state.busy,
            confirmTestTag = "confirm_delete_daybook_entry",
            dismissTestTag = "cancel_delete_daybook_entry",
            onConfirm = {
                when (row.type) {
                    "SALES" -> state.sales.firstOrNull { it.id == row.rawId }?.let { onDeleteSale?.invoke(it) }
                    "PURCHASES" -> state.purchases.firstOrNull { it.id == row.rawId }?.let { onDeletePurchase?.invoke(it) }
                    "EXPENSES" -> state.expenses.firstOrNull { it.id == row.rawId }?.let { onDeleteExpense?.invoke(it) }
                    "KHATA" -> state.ledgerEntries.firstOrNull { it.id == row.rawId }?.let { onDeleteLedgerEntry?.invoke(it) }
                }
                pendingDeleteRow = null
            },
            onDismiss = { pendingDeleteRow = null }
        )
    }
}

@Composable
internal fun TopProfitCategoriesCard(
    sales: List<Sale>,
    categoryByProductId: Map<String, String>
) {
    val categoryProfits = remember(sales, categoryByProductId) {
        val map = mutableMapOf<String, Pair<Double, Double>>() // category -> (revenue, profit)
        sales.forEach { sale ->
            sale.items.forEach { item ->
                val cat = categoryByProductId[item.productId]?.ifBlank { "General" } ?: "General"
                val rev = item.lineTotal
                val profit = item.lineTotal - (item.costPrice * item.qty)
                val prev = map[cat] ?: (0.0 to 0.0)
                map[cat] = (prev.first + rev) to (prev.second + profit)
            }
        }
        map.entries
            .map { Triple(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.third }
            .take(5)
    }
    if (categoryProfits.isEmpty()) return
    val maxProfit = categoryProfits.maxOf { it.third.coerceAtLeast(1.0) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.90f)),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Top Profit Categories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            categoryProfits.forEach { (cat, rev, profit) ->
                val pct = if (rev > 0) ((profit / rev) * 100.0).roundToInt() else 0
                val progress = (profit / maxProfit).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(cat, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${formatPkr(profit)} ($pct%)",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (profit >= 0) PrimaryTeal else ErrorRed
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (profit >= 0) PrimaryTeal else ErrorRed,
                        trackColor = LightTeal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}

@Composable
internal fun SaleDetailsDialog(
    business: Business?,
    sale: Sale,
    customerPhone: String = "",
    onDismiss: () -> Unit,
    onReturnItems: (() -> Unit)? = null,
    onDeleteSale: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeBiz = business ?: Business(name = "AT POS TRADER")
    var showBtPicker by remember { mutableStateOf(false) }
    var btFeedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(sale.invoiceNumber, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "${formatTimestampDate(sale.createdAt?.toDate())} • ${formatTimestampTime(sale.createdAt?.toDate())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    sale.paymentStatus,
                    when (sale.paymentStatus) {
                        "PAID" -> BadgeTone.SUCCESS
                        "PARTIAL" -> BadgeTone.WARNING
                        else -> BadgeTone.ERROR
                    }
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Customer: ${sale.customerName}", style = MaterialTheme.typography.labelLarge)
                        if (sale.customerCnicOrNtn.isNotBlank()) {
                            Text("CNIC / NTN: ${sale.customerCnicOrNtn}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (safeBiz.ntnOrStrn.isNotBlank()) {
                            Text("Store NTN / STRN: ${safeBiz.ntnOrStrn}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "Method: ${sale.paymentMethod}" +
                                if (sale.cashierName.isNotBlank()) " • Cashier: ${sale.cashierName}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text("Items (${sale.items.size})", style = MaterialTheme.typography.labelLarge)
                sale.items.forEach { item ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${formatQty(item.qty)}x ${item.name}",
                            style = MonoCodeStyle,
                            modifier = Modifier.weight(1f)
                        )
                        Text(formatPkr(item.lineTotal), style = MonoCodeStyle, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SummaryLine("Subtotal", formatPkr(sale.subtotal))
                if (sale.discountAmount > 0.0) SummaryLine("Discount", "-${formatPkr(sale.discountAmount)}", PrimaryTeal)
                if (sale.taxAmount > 0.0) SummaryLine("Tax", formatPkr(sale.taxAmount))
                SummaryLine("Grand Total", formatPkr(sale.grandTotal), PrimaryTeal, bold = true)
                SummaryLine("Paid (${sale.paymentMethod})", formatPkr(sale.paidAmount), SuccessGreen)
                if (sale.dueAmount > 0.0) SummaryLine("Due", formatPkr(sale.dueAmount), ErrorRed)
                if (sale.returnedAmount > 0.0) SummaryLine("Returned", "-${formatPkr(sale.returnedAmount)}", ErrorRed)

                btFeedback?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = PrimaryTeal)
                }
                Button(
                    onClick = {
                        val saved = BluetoothPrinterManager.getSavedPrinter(context)
                        if (saved == null || !BluetoothPrinterManager.hasPermissions(context)) {
                            showBtPicker = true
                        } else {
                            scope.launch {
                                BluetoothPrinterManager.printSaleReceipt(context, safeBiz, sale, saved)
                                    .onSuccess { btFeedback = "Sent to ${saved.name}" }
                                    .onFailure { btFeedback = it.message ?: "Print failed" }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DarkTeal, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bluetooth Thermal Print")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { printInvoicePdf(context, safeBiz, sale, "58mm") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("58mm PDF", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { printInvoicePdf(context, safeBiz, sale, "A4") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("A4 PDF", maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { shareViaWhatsApp(context, customerPhone, buildReceiptText(safeBiz, sale)) },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.25f).height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("WhatsApp Bill", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { shareText(context, "Invoice ${sale.invoiceNumber}", buildReceiptText(safeBiz, sale)) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.9f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", maxLines = 1)
                    }
                }
                if (onReturnItems != null && sale.returnedAmount < sale.grandTotal) {
                    Button(
                        onClick = onReturnItems,
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Return Items")
                    }
                }
                if (onDeleteSale != null) {
                    OutlinedButton(
                        onClick = onDeleteSale,
                        border = BorderStroke(1.dp, ErrorRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sale_details_delete_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Sale Invoice", color = ErrorRed)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )

    if (showBtPicker) {
        BluetoothPrinterPickerDialog(
            businessName = safeBiz.name,
            onDismiss = { showBtPicker = false },
            onPrinterSelected = { printer, width ->
                scope.launch {
                    BluetoothPrinterManager.printSaleReceipt(context, safeBiz, sale, printer, width)
                        .onSuccess { btFeedback = "Sent to ${printer.name}" }
                        .onFailure { btFeedback = it.message ?: "Print failed" }
                }
            }
        )
    }
}
