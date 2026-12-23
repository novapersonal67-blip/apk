package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatPkr
import com.example.core.formatTimestampDate
import com.example.core.shareViaWhatsApp
import com.example.data.model.Business
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SupportTicket
import com.example.ui.components.AnimatedIntText
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.StaggeredEntry
import com.example.ui.components.StatusPill
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class StoreHealth(val label: String, val tone: BadgeTone, val color: Color) {
    HEALTHY("Active", BadgeTone.SUCCESS, SuccessGreen),
    AT_RISK("At Risk", BadgeTone.WARNING, WarningAmber),
    INACTIVE("Inactive", BadgeTone.ERROR, ErrorRed)
}

private fun computeStoreHealth(b: Business): StoreHealth {
    if (b.businessStatus != "ACTIVE") return StoreHealth.INACTIVE
    val daysLeft = adminExpiryDaysLeft(b)
    if (daysLeft != null && daysLeft < 0) return StoreHealth.INACTIVE
    val nowMs = System.currentTimeMillis()
    val lastActiveMs = b.updatedAt?.toDate()?.time ?: b.createdAt?.toDate()?.time ?: 0L
    val idleDays = if (lastActiveMs > 0L) ((nowMs - lastActiveMs) / (24L * 60L * 60L * 1000L)).toInt() else 999
    if (idleDays > 7) return StoreHealth.INACTIVE
    if (idleDays in 4..7 || (daysLeft != null && daysLeft <= 7) || (b.productCount == 0L && idleDays >= 2)) {
        return StoreHealth.AT_RISK
    }
    return StoreHealth.HEALTHY
}

private object RenewalReminderTracker {
    private const val PREFS = "atpos_admin_renewal_reminders"
    private fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun loadRemindedToday(context: android.content.Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        val savedDay = prefs.getString("day_key", "")
        if (savedDay != todayKey()) return emptySet()
        return prefs.getStringSet("store_ids", emptySet())?.toSet() ?: emptySet()
    }

    fun markReminded(context: android.content.Context, businessId: String): Set<String> {
        val current = loadRemindedToday(context).toMutableSet()
        current.add(businessId)
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("day_key", todayKey())
            .putStringSet("store_ids", current)
            .apply()
        return current
    }
}

@Composable
internal fun AdminOverviewTab(
    businesses: List<Business>,
    payments: List<SubscriptionPayment>,
    tickets: List<SupportTicket>,
    busy: Boolean,
    onJumpToTab: (Int) -> Unit,
    onOpenBusiness: (Business) -> Unit,
    onOpenPayment: (SubscriptionPayment) -> Unit,
    onExtend30Days: (Business) -> Unit,
    onOpenExport: () -> Unit
) {
    val context = LocalContext.current
    val pendingPayments = remember(payments) { payments.filter { it.status == "PENDING" } }
    val pendingAmount = remember(pendingPayments) { pendingPayments.sumOf { it.amountPkr } }
    val duplicateTidCount = remember(payments) { findDuplicateTidMap(payments).values.sumOf { it.size } }
    val openTickets = remember(tickets) { tickets.filter { it.status != "RESOLVED" } }
    var remindedToday by remember { mutableStateOf(RenewalReminderTracker.loadRemindedToday(context)) }
    val healthCounts = remember(businesses) {
        val map = businesses.groupingBy { computeStoreHealth(it) }.eachCount()
        Triple(
            map[StoreHealth.HEALTHY] ?: 0,
            map[StoreHealth.AT_RISK] ?: 0,
            map[StoreHealth.INACTIVE] ?: 0
        )
    }
    val expiringStores = remember(businesses) {
        businesses.mapNotNull { b ->
            val d = adminExpiryDaysLeft(b)
            if (d != null && d <= 7 && b.businessStatus == "ACTIVE") b to d else null
        }.sortedBy { it.second }
    }
    val renewalBuckets = remember(expiringStores) {
        listOf(
            Triple("Expired", ErrorRed, expiringStores.filter { it.second < 0 }),
            Triple("1 Day Left", ErrorRed, expiringStores.filter { it.second in 0..1 }),
            Triple("3 Days Left", WarningAmber, expiringStores.filter { it.second in 2..3 }),
            Triple("7 Days Left", PrimaryTeal, expiringStores.filter { it.second in 4..7 })
        ).filter { it.third.isNotEmpty() }
    }
    val recentStores = remember(businesses) { businesses.take(4) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StaggeredEntry(index = 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QueueActionCard(
                        title = "Pending Payments",
                        count = pendingPayments.size,
                        subtitle = formatPkr(pendingAmount),
                        icon = Icons.Filled.Payments,
                        accent = if (pendingPayments.isNotEmpty()) WarningAmber else SuccessGreen,
                        modifier = Modifier.weight(1f).testTag("admin_overview_pending_pay")
                    ) { onJumpToTab(2) }
                    QueueActionCard(
                        title = "Open Tickets",
                        count = openTickets.size,
                        subtitle = if (openTickets.isEmpty()) "All clear" else "Needs reply",
                        icon = Icons.Filled.SupportAgent,
                        accent = if (openTickets.isNotEmpty()) ErrorRed else SuccessGreen,
                        modifier = Modifier.weight(1f).testTag("admin_overview_open_tickets")
                    ) { onJumpToTab(3) }
                }
            }
        }

        if (businesses.isNotEmpty()) {
            item {
                val (healthy, atRisk, inactive) = healthCounts
                val total = (healthy + atRisk + inactive).coerceAtLeast(1).toFloat()
                StaggeredEntry(index = 1) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable { onJumpToTab(1) }
                            .testTag("admin_churn_meter_card")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Store Activity & Churn Meter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusPill(
                                    if (atRisk + inactive == 0) "Healthy" else "${atRisk + inactive} need check",
                                    if (atRisk + inactive == 0) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                if (healthy > 0) Box(Modifier.weight(healthy / total).height(10.dp).background(SuccessGreen))
                                if (atRisk > 0) Box(Modifier.weight(atRisk / total).height(10.dp).background(WarningAmber))
                                if (inactive > 0) Box(Modifier.weight(inactive / total).height(10.dp).background(ErrorRed))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("● Active: $healthy", style = MaterialTheme.typography.labelSmall, color = SuccessGreen, fontWeight = FontWeight.Bold)
                                Text("● At Risk: $atRisk", style = MaterialTheme.typography.labelSmall, color = WarningAmber, fontWeight = FontWeight.Bold)
                                Text("● Inactive: $inactive", style = MaterialTheme.typography.labelSmall, color = ErrorRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (duplicateTidCount > 0) {
            item {
                AccentStripCard(accent = ErrorRed, onClick = { onJumpToTab(2) }) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Duplicate TID Alert", style = MaterialTheme.typography.labelLarge, color = ErrorRed, fontWeight = FontWeight.Bold)
                            Text("$duplicateTidCount payment records share the same Transaction ID. Tap to inspect.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill("Check", BadgeTone.ERROR)
                    }
                }
            }
        }

        if (pendingPayments.isEmpty() && openTickets.isEmpty() && expiringStores.isEmpty()) {
            item {
                StaggeredEntry(index = 1) {
                    EmptyStateCard(
                        icon = Icons.Filled.CheckCircle,
                        title = "All Queues Clear",
                        subtitle = "No pending payments, open support tickets, or expiring stores right now."
                    )
                }
            }
        }

        if (pendingPayments.isNotEmpty()) {
            item {
                StaggeredEntry(index = 1) {
                    Text(
                        "Payments Waiting Approval",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            itemsIndexed(pendingPayments.take(3), key = { _, p -> "ov_pay_${p.id}" }) { idx, p ->
                StaggeredEntry(index = idx + 1) {
                    AccentStripCard(
                        accent = WarningAmber,
                        onClick = { onOpenPayment(p) }
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            InitialsAvatar(
                                name = p.businessName,
                                size = 38.dp,
                                startColor = WarningAmber,
                                endColor = Color(0xFFC27C0E)
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${p.businessName} • ${p.planId}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${p.paymentMethod.replace("_", " ")} • TID: ${p.transactionId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    formatPkr(p.amountPkr),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PrimaryTeal,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill("Review", BadgeTone.WARNING)
                            }
                        }
                    }
                }
            }
        }

        if (renewalBuckets.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(18.dp))
                        Text(
                            "Smart Renewal Queue (${expiringStores.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (remindedToday.isNotEmpty()) {
                        StatusPill("${remindedToday.size} reminded", BadgeTone.SUCCESS)
                    }
                }
            }
            renewalBuckets.forEach { (bucketTitle, bucketColor, bucketStores) ->
                item(key = "bucket_$bucketTitle") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(bucketColor)
                        )
                        Text(
                            "$bucketTitle (${bucketStores.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = bucketColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                itemsIndexed(bucketStores.take(4), key = { _, pair -> "exp_${bucketTitle}_${pair.first.id}" }) { idx, (b, days) ->
                    val alreadyReminded = remindedToday.contains(b.id)
                    StaggeredEntry(index = idx + 2) {
                        AccentStripCard(
                            accent = bucketColor,
                            onClick = { onOpenBusiness(b) }
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    InitialsAvatar(
                                        name = b.name,
                                        size = 38.dp,
                                        startColor = bucketColor,
                                        endColor = DarkTeal
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            b.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${b.planId} • ${b.subscriptionStatus} • ${b.phone.ifBlank { "No phone" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        StatusPill(
                                            if (days < 0) "Expired ${-days}d" else "${days}d left",
                                            if (days <= 1) BadgeTone.ERROR else BadgeTone.WARNING
                                        )
                                        if (alreadyReminded) {
                                            Text("Reminded today", style = MaterialTheme.typography.labelSmall, color = SuccessGreen, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (b.phone.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                val urgency = when {
                                                    days < 0 -> "expire ho chuka hai (${-days} din pehle)"
                                                    days == 0 -> "aaj expire hone wala hai"
                                                    days == 1 -> "sirf 1 din mein expire hone wala hai"
                                                    else -> "$days din mein expire hone wala hai"
                                                }
                                                val msg = "Assalam o Alaikum ${b.name}! Aap ka AT POS TRADER ${b.planId} plan $urgency. Counter billing aur Khata jari rakhne ke liye abhi renew karwa lein. Shukriya!"
                                                shareViaWhatsApp(context, b.phone, msg)
                                                remindedToday = RenewalReminderTracker.markReminded(context, b.id)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_renew_remind_${b.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (alreadyReminded) "Remind Again" else "WhatsApp Remind", color = SuccessGreen, maxLines = 1)
                                        }
                                    }
                                    Button(
                                        enabled = !busy,
                                        onClick = { onExtend30Days(b) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_renew_extend_${b.id}")
                                    ) { Text("+30 Days", maxLines = 1) }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenExport,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_overview_export_button")
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = PrimaryTeal)
                Spacer(Modifier.width(8.dp))
                Text("Export Stores, Payments & Tickets CSV", color = PrimaryTeal, fontWeight = FontWeight.SemiBold)
            }
        }

        if (recentStores.isNotEmpty()) {
            item { Text("Recent Businesses", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            itemsIndexed(recentStores, key = { _, b -> "rec_${b.id}" }) { idx, b ->
                StaggeredEntry(index = idx + 3) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth().bouncyClickable { onOpenBusiness(b) }
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InitialsAvatar(name = b.name, size = 38.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    b.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${b.businessType.replace("_", " ")} • ${b.city.ifBlank { "PK" }} • Joined ${formatTimestampDate(b.createdAt?.toDate())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                b.planId,
                                if (b.subscriptionStatus == "ACTIVE") BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentStripCard(
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.92f)),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth().bouncyClickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.25f))))
            )
            content()
        }
    }
}

@Composable
private fun QueueActionCard(
    title: String,
    count: Int,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        shadowElevation = 4.dp,
        modifier = modifier.bouncyClickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accent)
            )
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                    AnimatedIntText(
                        targetValue = count,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun AdminStoresTab(
    businesses: List<Business>,
    busy: Boolean,
    onOpenBusiness: (Business) -> Unit,
    onToggleStatus: (Business) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }
    var sortBy by remember { mutableStateOf("NEWEST") }

    val filtered = remember(businesses, query, filter, sortBy) {
        val q = query.trim().lowercase()
        val list = businesses.filter { b ->
            val matchQ = q.isEmpty() || b.name.lowercase().contains(q) ||
                b.businessType.lowercase().contains(q) || b.city.lowercase().contains(q) ||
                b.phone.lowercase().contains(q) || b.planId.lowercase().contains(q)
            val days = adminExpiryDaysLeft(b)
            val health = computeStoreHealth(b)
            val matchF = when (filter) {
                "ACTIVE" -> b.businessStatus == "ACTIVE"
                "AT_RISK" -> health == StoreHealth.AT_RISK
                "INACTIVE" -> health == StoreHealth.INACTIVE
                "PAID" -> b.subscriptionStatus == "ACTIVE"
                "TRIAL" -> b.subscriptionStatus == "TRIAL"
                "EXPIRING" -> days != null && days <= 7
                "SUSPENDED" -> b.businessStatus != "ACTIVE"
                else -> true
            }
            matchQ && matchF
        }
        when (sortBy) {
            "NAME" -> list.sortedBy { it.name.lowercase() }
            "EXPIRING" -> list.sortedBy { adminExpiryDaysLeft(it) ?: Int.MAX_VALUE }
            "PRODUCTS" -> list.sortedByDescending { it.productCount }
            else -> list.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    Column {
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
                placeholder = { Text("Search store, city, phone or plan...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_biz_search")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val atRiskCount = businesses.count { computeStoreHealth(it) == StoreHealth.AT_RISK }
                val inactiveCount = businesses.count { computeStoreHealth(it) == StoreHealth.INACTIVE }
                listOf(
                    "ALL" to "All (${businesses.size})",
                    "AT_RISK" to "At Risk ($atRiskCount)",
                    "INACTIVE" to "Inactive ($inactiveCount)",
                    "PAID" to "Paid",
                    "TRIAL" to "Trial",
                    "EXPIRING" to "Expiring",
                    "ACTIVE" to "Active",
                    "SUSPENDED" to "Suspended"
                ).forEach { (id, lbl) ->
                    item { FilterChip(selected = filter == id, onClick = { filter = id }, label = { Text(lbl) }) }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("NEWEST" to "Newest", "NAME" to "A-Z", "EXPIRING" to "Expiry", "PRODUCTS" to "Products").forEach { (id, lbl) ->
                    item {
                        FilterChip(
                            selected = sortBy == id,
                            onClick = { sortBy = id },
                            label = { Text("Sort: $lbl", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Store,
                        title = "No Stores Found",
                        subtitle = "Try clearing your search or changing the active filter chip."
                    )
                }
            }
            itemsIndexed(filtered, key = { _, b -> b.id }) { idx, b ->
                val days = adminExpiryDaysLeft(b)
                val accent = when {
                    b.businessStatus != "ACTIVE" -> ErrorRed
                    days != null && days <= 7 -> WarningAmber
                    else -> SuccessGreen
                }
                StaggeredEntry(index = idx.coerceAtMost(6), delayStepMs = 30L) {
                    AccentStripCard(
                        accent = accent,
                        modifier = Modifier.testTag("admin_store_card_${b.id}"),
                        onClick = { onOpenBusiness(b) }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                InitialsAvatar(
                                    name = b.name,
                                    size = 42.dp,
                                    startColor = if (b.businessStatus == "ACTIVE") PrimaryTeal else ErrorRed,
                                    endColor = DarkTeal
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        b.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        listOfNotNull(
                                            b.businessType.replace("_", " "),
                                            b.city.takeIf { it.isNotBlank() },
                                            b.phone.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusPill(
                                            "${b.planId} (${b.subscriptionStatus})",
                                            if (b.subscriptionStatus == "ACTIVE") BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                                        )
                                        if (days != null) {
                                            StatusPill(
                                                if (days < 0) "Exp ${-days}d" else "${days}d left",
                                                if (days < 0) BadgeTone.ERROR else if (days <= 7) BadgeTone.WARNING else BadgeTone.SUCCESS
                                            )
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        val health = computeStoreHealth(b)
                                        StatusPill("Health: ${health.label}", health.tone)
                                        Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            "${b.productCount} products • ${b.staffCount} staff",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    b.businessStatus,
                                    if (b.businessStatus == "ACTIVE") BadgeTone.SUCCESS else BadgeTone.ERROR
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenBusiness(b) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Manage Plan", maxLines = 1) }
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = { onToggleStatus(b) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(
                                        if (b.businessStatus == "ACTIVE") "Suspend" else "Activate",
                                        color = if (b.businessStatus == "ACTIVE") ErrorRed else SuccessGreen,
                                        maxLines = 1
                                    )
                                }
                                if (b.phone.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFE7F9F1)
                                    ) {
                                        IconButton(onClick = {
                                            shareViaWhatsApp(context, b.phone, "Assalam o Alaikum ${b.name}! AT POS TRADER support se rabta hai.")
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "WhatsApp store owner", tint = SuccessGreen)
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

@Composable
internal fun AdminPaymentsTab(
    payments: List<SubscriptionPayment>,
    busy: Boolean,
    onOpenPayment: (SubscriptionPayment) -> Unit,
    onQuickReview: (SubscriptionPayment, String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }

    val duplicateMap = remember(payments) { findDuplicateTidMap(payments) }
    val duplicateCount = remember(duplicateMap) { duplicateMap.values.sumOf { it.size } }
    val pendingCount = remember(payments) { payments.count { it.status == "PENDING" } }
    val approvedCount = remember(payments) { payments.count { it.status == "APPROVED" } }
    val infoCount = remember(payments) { payments.count { it.status == "INFO_REQUIRED" } }
    val rejectedCount = remember(payments) { payments.count { it.status == "REJECTED" } }
    val pendingVal = remember(payments) { payments.filter { it.status == "PENDING" }.sumOf { it.amountPkr } }

    val filtered = remember(payments, query, filter, duplicateMap) {
        val q = query.trim().lowercase()
        payments.filter { p ->
            val matchQ = q.isEmpty() || p.businessName.lowercase().contains(q) ||
                p.transactionId.lowercase().contains(q) || p.notes.lowercase().contains(q) ||
                p.planId.lowercase().contains(q)
            val normTid = p.transactionId.trim().uppercase()
            val matchF = when (filter) {
                "ALL" -> true
                "DUPLICATES" -> duplicateMap.containsKey(normTid)
                else -> p.status == filter
            }
            matchQ && matchF
        }
    }

    Column {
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
                placeholder = { Text("Search business, TID, sender or plan...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_pay_search")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ALL" to "All (${payments.size})",
                    "PENDING" to "Pending ($pendingCount)",
                    "DUPLICATES" to "Duplicates ($duplicateCount)",
                    "APPROVED" to "Approved ($approvedCount)",
                    "INFO_REQUIRED" to "Need Info ($infoCount)",
                    "REJECTED" to "Rejected ($rejectedCount)"
                ).forEach { (id, lbl) ->
                    item { FilterChip(selected = filter == id, onClick = { filter = id }, label = { Text(lbl) }) }
                }
            }
            if (duplicateCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFEDEB),
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().bouncyClickable { filter = "DUPLICATES" }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                        Text(
                            "Fraud alert: $duplicateCount payments share duplicate Transaction IDs",
                            style = MaterialTheme.typography.labelMedium,
                            color = ErrorRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (pendingCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFEEDB),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f))
                ) {
                    Text(
                        "Pending queue value: ${formatPkr(pendingVal)} ($pendingCount request${if (pendingCount == 1) "" else "s"})",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF7A4E00),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Payments,
                        title = "No Payments Matching",
                        subtitle = "All matching payment proofs will appear here for verification."
                    )
                }
            }
            itemsIndexed(filtered, key = { _, p -> p.id }) { idx, p ->
                val normTid = p.transactionId.trim().uppercase()
                val dupGroup = duplicateMap[normTid].orEmpty()
                val isDuplicate = dupGroup.size > 1
                val accent = when {
                    isDuplicate -> ErrorRed
                    p.status == "APPROVED" -> SuccessGreen
                    p.status == "PENDING" || p.status == "INFO_REQUIRED" -> WarningAmber
                    else -> ErrorRed
                }
                StaggeredEntry(index = idx.coerceAtMost(6), delayStepMs = 30L) {
                    AccentStripCard(
                        accent = accent,
                        modifier = Modifier.testTag("admin_pay_card_${p.id}"),
                        onClick = { onOpenPayment(p) }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${p.businessName} • ${p.planId} (${p.billingCycle})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${p.paymentMethod.replace("_", " ")} • TID: ${p.transactionId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDuplicate) ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isDuplicate) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (isDuplicate || p.promoCode.isNotBlank() || p.proofImageBase64.isNotBlank()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                            if (isDuplicate) {
                                                StatusPill("DUPLICATE TID (${dupGroup.size})", BadgeTone.ERROR)
                                            }
                                            if (p.promoCode.isNotBlank()) {
                                                StatusPill("Coupon: ${p.promoCode}", BadgeTone.SUCCESS)
                                            }
                                            if (p.proofImageBase64.isNotBlank()) {
                                                StatusPill("Screenshot", BadgeTone.NEUTRAL)
                                            }
                                        }
                                    }
                                    if (p.notes.isNotBlank()) {
                                        Text("Sender: ${p.notes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (p.adminNote.isNotBlank()) {
                                        Text("Note: ${p.adminNote}", style = MaterialTheme.typography.labelSmall, color = PrimaryTeal)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        formatPkr(p.amountPkr),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryTeal
                                    )
                                    StatusPill(
                                        p.status.replace("_", " "),
                                        when (p.status) {
                                            "APPROVED" -> BadgeTone.SUCCESS
                                            "PENDING", "INFO_REQUIRED" -> BadgeTone.WARNING
                                            else -> BadgeTone.ERROR
                                        }
                                    )
                                }
                            }
                            if (p.status == "PENDING" || p.status == "INFO_REQUIRED") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = !busy,
                                        onClick = { onQuickReview(p, "APPROVED", "Verified & activated") },
                                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_approve_${p.id}")
                                    ) { Text(if (busy) "Updating..." else "Approve") }
                                    OutlinedButton(
                                        enabled = !busy,
                                        onClick = { onOpenPayment(p) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_reject_${p.id}")
                                    ) { Text("Reject...", color = ErrorRed) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminTicketsTab(
    tickets: List<SupportTicket>,
    busy: Boolean,
    onOpenTicket: (SupportTicket) -> Unit,
    onQuickResolve: (SupportTicket) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }

    val openCount = remember(tickets) { tickets.count { it.status == "OPEN" } }
    val progCount = remember(tickets) { tickets.count { it.status == "IN_PROGRESS" } }
    val resCount = remember(tickets) { tickets.count { it.status == "RESOLVED" } }

    val filtered = remember(tickets, query, filter) {
        val q = query.trim().lowercase()
        tickets.filter { t ->
            val matchQ = q.isEmpty() || t.businessName.lowercase().contains(q) ||
                t.subject.lowercase().contains(q) || t.message.lowercase().contains(q)
            val matchF = filter == "ALL" || t.status == filter
            matchQ && matchF
        }
    }

    Column {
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
                placeholder = { Text("Search business, subject or message...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_ticket_search")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ALL" to "All (${tickets.size})",
                    "OPEN" to "Open ($openCount)",
                    "IN_PROGRESS" to "In Progress ($progCount)",
                    "RESOLVED" to "Resolved ($resCount)"
                ).forEach { (id, lbl) ->
                    item { FilterChip(selected = filter == id, onClick = { filter = id }, label = { Text(lbl) }) }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.SupportAgent,
                        title = "No Tickets Found",
                        subtitle = "All customer support inquiries in this view are handled."
                    )
                }
            }
            itemsIndexed(filtered, key = { _, t -> t.id }) { idx, t ->
                val accent = when (t.status) {
                    "RESOLVED" -> SuccessGreen
                    "IN_PROGRESS" -> PrimaryTeal
                    else -> WarningAmber
                }
                StaggeredEntry(index = idx.coerceAtMost(6), delayStepMs = 30L) {
                    AccentStripCard(
                        accent = accent,
                        onClick = { onOpenTicket(t) }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                InitialsAvatar(
                                    name = t.businessName,
                                    size = 38.dp,
                                    startColor = accent,
                                    endColor = DarkTeal
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${t.businessName}: ${t.subject}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        formatTimestampDate(t.createdAt?.toDate()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    t.status.replace("_", " "),
                                    when (t.status) {
                                        "RESOLVED" -> BadgeTone.SUCCESS
                                        "IN_PROGRESS" -> BadgeTone.NEUTRAL
                                        else -> BadgeTone.WARNING
                                    }
                                )
                            }
                            Text(
                                t.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (t.adminReply.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = LightTeal.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        "Reply: ${t.adminReply}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryTeal,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenTicket(t) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Reply", maxLines = 1) }
                                if (t.status != "RESOLVED") {
                                    Button(
                                        enabled = !busy,
                                        onClick = { onQuickResolve(t) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) { Text("Resolve", maxLines = 1) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminAnalyticsTab(
    businesses: List<Business>,
    payments: List<SubscriptionPayment>,
    onOpenExport: () -> Unit
) {
    val totalBiz = businesses.size.coerceAtLeast(1)
    val approvedPayments = remember(payments) { payments.filter { it.status == "APPROVED" } }
    val rawTotalRev = remember(approvedPayments) { approvedPayments.sumOf { it.amountPkr } }
    val totalRev = rawTotalRev.coerceAtLeast(1.0)

    val planRev = remember(approvedPayments) {
        listOf("BUSINESS", "PROFESSIONAL", "STARTER").map { plan ->
            plan to approvedPayments.filter { it.planId.equals(plan, ignoreCase = true) }.sumOf { it.amountPkr }
        }
    }
    val methodRev = remember(approvedPayments) {
        listOf("JAZZCASH", "EASYPAISA", "BANK_TRANSFER").map { m ->
            m to approvedPayments.filter { it.paymentMethod.equals(m, ignoreCase = true) }.sumOf { it.amountPkr }
        }
    }
    val monthlyBars = remember(approvedPayments) {
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val lblFmt = SimpleDateFormat("MMM", Locale.US)
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, -5)
        (0..5).map {
            val key = keyFmt.format(cal.time)
            val lbl = lblFmt.format(cal.time)
            val sum = approvedPayments.filter { p -> p.createdAt?.toDate()?.let { keyFmt.format(it) } == key }.sumOf { it.amountPkr }
            cal.add(Calendar.MONTH, 1)
            lbl to sum
        }
    }
    val maxMonth = (monthlyBars.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
    var barsReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barsReady = true }

    val topIndustries = remember(businesses) {
        businesses.groupingBy { it.businessType.ifBlank { "General" }.replace("_", " ") }
            .eachCount().entries.sortedByDescending { it.value }.take(6)
    }
    val topCities = remember(businesses) {
        businesses.map { it.city.ifBlank { "Unspecified" } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5)
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            StaggeredEntry(index = 0) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("6-Month Revenue Trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                AnimatedMoneyText(
                                    targetValue = rawTotalRev,
                                    formatter = { "Total: ${formatPkr(it)}" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PrimaryTeal,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            StatusPill("${approvedPayments.size} Paid", BadgeTone.SUCCESS)
                        }
                        Row(
                            Modifier.fillMaxWidth().height(132.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            monthlyBars.forEachIndexed { idx, (lbl, value) ->
                                val targetFrac = if (barsReady) (value / maxMonth).toFloat().coerceIn(0.06f, 1f) else 0.06f
                                val animFrac by animateFloatAsState(
                                    targetValue = targetFrac,
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
                                    label = "admin_rev_bar_$idx"
                                )
                                val isPeak = value > 0 && value >= maxMonth * 0.99
                                Column(
                                    Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    if (value > 0) {
                                        Text(
                                            "${(value / 1000).toInt()}k",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPeak) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        Modifier
                                            .fillMaxWidth(0.68f)
                                            .height((86f * animFrac).dp)
                                            .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                                            .background(
                                                if (value > 0) {
                                                    if (isPeak) Brush.verticalGradient(listOf(SuccessGreen, PrimaryTeal))
                                                    else Brush.verticalGradient(listOf(PrimaryTeal, DarkTeal))
                                                } else {
                                                    Brush.verticalGradient(listOf(LightTeal, LightTeal))
                                                }
                                            )
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(
                                        lbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPeak) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            StaggeredEntry(index = 1) {
                AnalyticsProgressCard(
                    "Revenue by Plan",
                    planRev.map { (k, v) -> k to (v / totalRev).toFloat() to formatPkr(v) },
                    animateIn = barsReady
                )
            }
        }
        item {
            StaggeredEntry(index = 2) {
                AnalyticsProgressCard(
                    "Revenue by Payment Method",
                    methodRev.map { (k, v) -> k.replace("_", " ") to (v / totalRev).toFloat() to formatPkr(v) },
                    animateIn = barsReady
                )
            }
        }
        if (topIndustries.isNotEmpty()) {
            item {
                StaggeredEntry(index = 3) {
                    AnalyticsProgressCard(
                        "Top Industries",
                        topIndustries.map { (k, v) -> k to (v.toFloat() / totalBiz) to "$v stores" },
                        animateIn = barsReady
                    )
                }
            }
        }
        if (topCities.isNotEmpty()) {
            item {
                StaggeredEntry(index = 4) {
                    AnalyticsProgressCard(
                        "Top Cities",
                        topCities.map { (k, v) -> k to (v.toFloat() / totalBiz) to "$v stores" },
                        animateIn = barsReady
                    )
                }
            }
        }
        item {
            Button(
                onClick = onOpenExport,
                colors = ButtonDefaults.buttonColors(containerColor = DarkTeal, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export Full Reports & Summary", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AnalyticsProgressCard(
    title: String,
    rows: List<Pair<Pair<String, Float>, String>>,
    animateIn: Boolean
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            rows.forEachIndexed { idx, (pair, trailing) ->
                val (label, ratio) = pair
                val animProgress by animateFloatAsState(
                    targetValue = if (animateIn) ratio.coerceIn(0f, 1f) else 0f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
                    label = "prog_${title}_$idx"
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        Text(trailing, style = MaterialTheme.typography.labelLarge, color = PrimaryTeal, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { animProgress },
                        color = PrimaryTeal,
                        trackColor = LightTeal,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}
