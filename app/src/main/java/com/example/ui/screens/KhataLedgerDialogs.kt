package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.formatPkr
import com.example.core.formatTimestampDate
import com.example.core.romanUrduPaymentReminder
import com.example.core.shareText
import com.example.core.shareViaWhatsApp
import com.example.data.model.FinanceAccount
import com.example.data.model.LedgerEntry
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnWarningContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningContainer

@Composable
internal fun PartyLedgerDialog(
    partyName: String,
    partyPhone: String,
    partyType: String, // CUSTOMER | SUPPLIER
    balance: Double,
    entries: List<LedgerEntry>,
    onDismiss: () -> Unit,
    onRecordPayment: () -> Unit,
    onSendReminder: (() -> Unit)? = null,
    canDeleteEntry: Boolean = false,
    busy: Boolean = false,
    onDeleteEntry: ((LedgerEntry) -> Unit)? = null
) {
    val totalDebit = remember(entries) { entries.sumOf { it.debit } }
    val totalCredit = remember(entries) { entries.sumOf { it.credit } }
    var pendingDeleteEntry by remember { mutableStateOf<LedgerEntry?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(partyName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(
                        partyType.lowercase().replaceFirstChar { it.uppercase() } + " Ledger",
                        partyPhone.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Dark Teal Balance Hero
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkTeal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Outstanding Balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            formatPkr(balance),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (balance > 0) Color(0xFFFFD3C9) else Color(0xFF9DF8CC),
                            fontWeight = FontWeight.Bold
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Total Debit", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                Text(formatPkr(totalDebit), style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total Credit", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                Text(formatPkr(totalCredit), style = MaterialTheme.typography.labelLarge, color = Color(0xFF9DF8CC))
                            }
                        }
                    }
                }

                // Quick Actions
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRecordPayment,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ledger_record_payment")
                    ) {
                        Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (partyType == "CUSTOMER") "Receive" else "Pay", maxLines = 1)
                    }
                    if (onSendReminder != null && balance > 0.0) {
                        OutlinedButton(
                            onClick = onSendReminder,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ledger_send_reminder")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remind", maxLines = 1)
                        }
                    }
                }

                Text("Transactions (${entries.size})", style = MaterialTheme.typography.labelLarge)
                if (entries.isEmpty()) {
                    Text(
                        "No ledger entries recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries, key = { it.id }) { e ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LightTeal.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(
                                            e.entryType,
                                            if (e.credit > 0 && partyType == "CUSTOMER") BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                formatTimestampDate(e.createdAt?.toDate()),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (canDeleteEntry && onDeleteEntry != null) {
                                                IconButton(
                                                    onClick = { pendingDeleteEntry = e },
                                                    modifier = Modifier.testTag("delete_ledger_entry_${e.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Delete entry ${e.entryType}",
                                                        tint = ErrorRed,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            if (e.debit > 0) "Dr: ${formatPkr(e.debit)}" else "Cr: ${formatPkr(e.credit)}",
                                            style = MonoCodeStyle,
                                            color = if (e.debit > 0) ErrorRed else SuccessGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Bal: ${formatPkr(e.balanceAfter)}",
                                            style = MonoCodeStyle,
                                            color = PrimaryTeal
                                        )
                                    }
                                    if (e.notes.isNotBlank()) {
                                        Text(e.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )

    pendingDeleteEntry?.let { entry ->
        val amt = if (entry.debit > 0) entry.debit else entry.credit
        ConfirmActionDialog(
            title = "Delete Ledger Entry?",
            message = "Delete ${entry.entryType} entry of ${formatPkr(amt)} for $partyName? Party balance${if (entry.entryType in listOf("PAYMENT_RECEIVED", "PAYMENT_MADE")) " and cash/bank balance" else ""} will be adjusted automatically.",
            confirmLabel = "Delete Entry",
            dismissLabel = "Cancel",
            busy = busy,
            confirmTestTag = "confirm_delete_ledger_entry",
            dismissTestTag = "cancel_delete_ledger_entry",
            onConfirm = {
                onDeleteEntry?.invoke(entry)
                pendingDeleteEntry = null
            },
            onDismiss = { pendingDeleteEntry = null }
        )
    }
}

@Composable
internal fun WhatsAppReminderDialog(
    businessName: String,
    businessPhone: String,
    customerName: String,
    customerPhone: String,
    balance: Double,
    onlineAccounts: List<FinanceAccount>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var lang by remember { mutableStateOf("ROMAN_URDU") } // ROMAN_URDU | ENGLISH

    val accountHint = remember(onlineAccounts) {
        val digital = onlineAccounts.filter {
            it.accountType.uppercase() in listOf("BANK", "JAZZCASH", "EASYPAISA", "WALLET")
        }.take(2)
        if (digital.isEmpty()) ""
        else "\nPayment Accounts:\n" + digital.joinToString("\n") { acc ->
            "• ${acc.name}" + if (acc.accountNumber.isNotBlank()) ": ${acc.accountNumber}" else ""
        }
    }

    val defaultRomanUrdu = remember(customerName, balance, businessName, accountHint) {
        romanUrduPaymentReminder(customerName, balance, businessName) + accountHint
    }
    val defaultEnglish = remember(customerName, balance, businessName, accountHint) {
        "Assalam-o-Alaikum $customerName! This is a gentle reminder from $businessName that your pending balance is ${formatPkr(balance)}. Kindly settle it at your earliest convenience. Thank you!$accountHint"
    }

    var message by remember(lang, defaultRomanUrdu, defaultEnglish) {
        mutableStateOf(if (lang == "ROMAN_URDU") defaultRomanUrdu else defaultEnglish)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WhatsApp Reminder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = lang == "ROMAN_URDU",
                        onClick = { lang = "ROMAN_URDU" },
                        label = { Text("Roman Urdu") }
                    )
                    FilterChip(
                        selected = lang == "ENGLISH",
                        onClick = { lang = "ENGLISH" },
                        label = { Text("English") }
                    )
                }

                // Stitch-styled Reminder Card Preview
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DarkTeal)
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                businessName.uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            if (businessPhone.isNotBlank()) {
                                Text(businessPhone, style = MonoCodeStyle, color = Color.White.copy(alpha = 0.78f))
                            }
                        }
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Assalam-o-Alaikum, $customerName",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF182B32),
                                textAlign = TextAlign.Center
                            )
                            Surface(shape = RoundedCornerShape(10.dp), color = WarningContainer) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Pending Balance", style = MaterialTheme.typography.labelSmall, color = OnWarningContainer)
                                    Text(
                                        formatPkr(balance),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = OnWarningContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (onlineAccounts.any { it.accountType.uppercase() in listOf("BANK", "JAZZCASH", "EASYPAISA", "WALLET") }) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(LightTeal.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("Online Payment Accounts", style = MaterialTheme.typography.labelSmall, color = PrimaryTeal, fontWeight = FontWeight.Bold)
                                    onlineAccounts.filter {
                                        it.accountType.uppercase() in listOf("BANK", "JAZZCASH", "EASYPAISA", "WALLET")
                                    }.take(2).forEach { acc ->
                                        Text(
                                            "${acc.name}${if (acc.accountNumber.isNotBlank()) " · ${acc.accountNumber}" else ""}",
                                            style = MonoCodeStyle,
                                            color = Color(0xFF182B32)
                                        )
                                    }
                                }
                            }
                            Text(
                                "Powered by AT POS TRADER",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Message Preview (Editable)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { shareViaWhatsApp(context, customerPhone, message) },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.3f).height(48.dp).testTag("reminder_send_whatsapp")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("WhatsApp", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { shareText(context, "Payment Reminder", message) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
