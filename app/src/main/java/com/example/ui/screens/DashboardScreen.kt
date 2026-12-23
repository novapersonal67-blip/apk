package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.Icons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.currentMonthKey
import com.example.core.formatPkr
import com.example.core.formatTimestampTime
import com.example.core.greetingByTime
import com.example.core.last7DayKeys
import com.example.core.todayDayKey
import com.example.data.model.PlatformFeatures
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.example.ui.components.AlertsCenterDialog
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.BadgeTone
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassHeroCard
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassSegmentedTabs
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassSurfaceBar
import com.example.ui.components.LivePulseDot
import com.example.ui.components.StaggeredEntry
import com.example.ui.components.bouncyClickable
import com.example.ui.components.computeExpiryAlerts
import com.example.ui.components.rememberReducedMotion
import com.example.ui.state.AppScreen
import com.example.ui.state.AppUiState
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: AppUiState,
    onNavigate: (AppScreen) -> Unit,
    onSmartReorder: (() -> Unit)? = null,
    onDismissAnnouncement: ((String) -> Unit)? = null,
    onSyncOfflineSales: (() -> Unit)? = null,
    onDeleteOfflineSale: ((String) -> Unit)? = null,
    onFeatureLocked: ((String) -> Unit)? = null
) {
    val biz = state.activeBusiness
    val today = remember { todayDayKey() }
    val month = remember { currentMonthKey() }
    var chartMode by remember { mutableStateOf("7D") } // 7D | MONTH
    var showAlertsDialog by remember { mutableStateOf(false) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    val warrantyEnabled = state.platformConfig.isFeatureEnabled(biz, PlatformFeatures.WARRANTY)

    val todaySales = remember(state.sales, today) {
        state.sales.filter { it.dayKey == today && it.paymentStatus != "CANCELLED" }
    }
    val todayNetSales = remember(todaySales) {
        todaySales.sumOf { (it.grandTotal - it.returnedAmount).coerceAtLeast(0.0) }
    }
    val todayGrossProfit = remember(todaySales) { todaySales.sumOf { it.grossProfit } }

    val receivables = remember(state.customers) {
        state.customers.sumOf { it.currentBalance.coerceAtLeast(0.0) }
    }
    val payables = remember(state.suppliers) {
        state.suppliers.sumOf { it.currentBalance.coerceAtLeast(0.0) }
    }
    val cashAndBank = remember(state.accounts, state.sales, state.expenses) {
        if (state.accounts.isNotEmpty()) state.accounts.sumOf { it.balance }
        else {
            val paidIn = state.sales.sumOf { it.paidAmount }
            val expOut = state.expenses.sumOf { it.amount }
            (paidIn - expOut).coerceAtLeast(0.0)
        }
    }

    val lowStock = remember(state.products) {
        state.products.filter { it.stockQty > 0 && it.stockQty <= it.minStock }
    }
    val outOfStock = remember(state.products) {
        state.products.filter { it.stockQty <= 0 }
    }
    val expiryAlerts = remember(state.products) {
        computeExpiryAlerts(state.products, horizonDays = 60)
    }
    val dueCustomers = remember(state.customers) {
        state.customers.filter { it.currentBalance > 0.0 }
    }
    val dueRecurringBills = remember(state.recurringBills, month) {
        val weekFmt = SimpleDateFormat("yyyy-'W'ww", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Karachi") }
        val weekKey = weekFmt.format(Date())
        state.recurringBills.filter { bill ->
            if (!bill.active) return@filter false
            val period = if (bill.frequency == "WEEKLY") weekKey else month
            bill.lastPaidPeriod != period
        }
    }
    val expiryDaysLeft = remember(biz?.subscriptionEndsAt, biz?.trialEndsAt, biz?.subscriptionStatus) {
        biz?.let { adminExpiryDaysLeft(it) }
    }

    val chartPoints = remember(state.sales, chartMode, month) {
        if (chartMode == "7D") {
            last7DayKeys().map { (key, label) ->
                val sum = state.sales.filter { it.dayKey == key }
                    .sumOf { (it.grandTotal - it.returnedAmount).coerceAtLeast(0.0) }
                label to sum
            }
        } else {
            val monthSales = state.sales.filter { it.monthKey == month }
            listOf("W1" to 1..7, "W2" to 8..14, "W3" to 15..21, "W4" to 22..31).map { (label, range) ->
                val sum = monthSales.filter {
                    val day = it.dayKey.takeLast(2).toIntOrNull() ?: 0
                    day in range
                }.sumOf { (it.grandTotal - it.returnedAmount).coerceAtLeast(0.0) }
                label to sum
            }
        }
    }
    val maxChartVal = remember(chartPoints) { (chartPoints.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0) }
    val reducedMotion = rememberReducedMotion()
    val chartTotal = remember(chartPoints) { chartPoints.sumOf { it.second } }
    val periodBillCount = remember(state.sales, chartMode, month) {
        if (chartMode == "7D") {
            val keys = last7DayKeys().map { it.first }.toSet()
            state.sales.count { it.dayKey in keys && it.paymentStatus != "CANCELLED" }
        } else {
            state.sales.count { it.monthKey == month && it.paymentStatus != "CANCELLED" }
        }
    }
    val totalAlertCount = outOfStock.size + lowStock.size + expiryAlerts.size + dueCustomers.size + dueRecurringBills.size

    val ownerInitials = remember(state.profile?.displayName, biz?.name) {
        val base = state.profile?.displayName?.ifBlank { biz?.name.orEmpty() } ?: "AT"
        base.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "AT" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        // Top Header Bar (Frosted Glass)
        GlassSurfaceBar(alpha = 0.90f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greetingByTime(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = biz?.name ?: "AT POS TRADER",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = LightTeal.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.22f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    LivePulseDot(color = SuccessGreen, dotSize = 5.dp)
                                    Text(
                                        text = biz?.planId ?: "STARTER",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryTeal,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    // Notification / Alerts Bell (48dp target)
                    Box(contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = { showAlertsDialog = true },
                            modifier = Modifier.testTag("dashboard_notifications_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.16f)),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Notifications,
                                        contentDescription = "Business Alerts",
                                        tint = if (totalAlertCount > 0) DarkTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        if (totalAlertCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 4.dp, end = 4.dp)
                                    .height(18.dp)
                                    .widthIn(min = 18.dp)
                                    .clip(CircleShape)
                                    .background(if (outOfStock.isNotEmpty() || expiryAlerts.any { it.daysLeft < 0 }) ErrorRed else WarningAmber)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (totalAlertCount > 9) "9+" else totalAlertCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(9.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = DarkTeal,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .bouncyClickable { onNavigate(AppScreen.BusinessPicker) }
                            .testTag("dashboard_profile_button")
                    ) {
                        Box(
                            modifier = Modifier.background(Brush.linearGradient(listOf(DarkTeal, PrimaryTeal))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ownerInitials,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // #7 Offline Mode / Pending Bills Queue Banner
                if (!state.isOnline || state.offlineSales.isNotEmpty()) {
                    item {
                        val pendingCount = state.offlineSales.size
                        val pendingTotal = state.offlineSales.sumOf { it.grandTotal }
                        val canSync = pendingCount > 0 && state.isOnline && onSyncOfflineSales != null
                        GlassStatusBanner(
                            title = when {
                                state.offlineSyncing -> "Syncing Offline Bills..."
                                !state.isOnline -> "Offline Mode Active"
                                else -> "$pendingCount Offline Bill${if (pendingCount == 1) "" else "s"} Pending"
                            },
                            subtitle = if (pendingCount > 0) "${formatPkr(pendingTotal)} queued safely. Tap to view or sync."
                            else "Checkout bills will queue locally and auto-sync when internet returns.",
                            icon = if (!state.isOnline) Icons.Filled.CloudOff else Icons.Filled.CloudUpload,
                            tone = if (!state.isOnline) BadgeTone.ERROR else BadgeTone.WARNING,
                            actionLabel = if (canSync) (if (state.offlineSyncing) "..." else "Sync") else null,
                            actionEnabled = !state.offlineSyncing,
                            actionTestTag = "dashboard_offline_sync_button",
                            onAction = if (canSync) onSyncOfflineSales else null,
                            onClick = { showOfflineDialog = true },
                            modifier = Modifier.testTag("dashboard_offline_banner")
                        )
                    }
                }

                // Live Super Admin Broadcast Banner
                val cfg = state.platformConfig
                val annKey = "${cfg.announcementTitle}|${cfg.announcementMessage}|${cfg.updatedAt?.seconds ?: 0L}"
                if (cfg.announcementEnabled && cfg.announcementMessage.isNotBlank() && state.dismissedAnnouncementKey != annKey) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AnnouncementPreviewCard(
                                title = cfg.announcementTitle.ifBlank { "AT POS TRADER Notice" },
                                message = cfg.announcementMessage,
                                type = cfg.announcementType
                            )
                            if (onDismissAnnouncement != null) {
                                IconButton(
                                    onClick = { onDismissAnnouncement(annKey) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .testTag("dashboard_dismiss_announcement")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Dismiss announcement",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // #3 App Update Alert Banner
                if (cfg.minVersionCode > BuildConfig.VERSION_CODE.toLong()) {
                    item {
                        GlassStatusBanner(
                            title = "App Update Available",
                            subtitle = cfg.updateMessage.ifBlank { "A newer version of AT POS TRADER is available. Please update for the latest features." },
                            icon = Icons.Filled.SystemUpdate,
                            tone = BadgeTone.WARNING,
                            modifier = Modifier.testTag("dashboard_update_banner")
                        )
                    }
                }

                // #2 Auto Renewal Warning Banner
                val isExpired = biz?.subscriptionStatus == "EXPIRED" || (expiryDaysLeft != null && expiryDaysLeft < 0)
                val isExpiringSoon = expiryDaysLeft != null && expiryDaysLeft in 0..3
                if (biz != null && (isExpired || isExpiringSoon)) {
                    item {
                        val headline = when {
                            isExpired -> "Plan Expired — Renew Now"
                            expiryDaysLeft == 0 -> "Plan Expires Today!"
                            else -> "Plan Expires in $expiryDaysLeft Day${if (expiryDaysLeft == 1) "" else "s"}"
                        }
                        GlassStatusBanner(
                            title = headline,
                            subtitle = "${biz.planId} (${biz.subscriptionStatus}) • Keep uninterrupted billing & Khata access.",
                            icon = Icons.Filled.WorkspacePremium,
                            tone = if (isExpired) BadgeTone.ERROR else BadgeTone.WARNING,
                            actionLabel = "Renew",
                            actionTestTag = "dashboard_renew_button",
                            onAction = { onNavigate(AppScreen.Subscription) },
                            modifier = Modifier.testTag("dashboard_renewal_banner")
                        )
                    }
                }

                // Hero Financial Card (Executive Dark Petrol Glass)
                item {
                    StaggeredEntry(index = 0) {
                        GlassHeroCard(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Today's Net Sales",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        AnimatedMoneyText(
                                            targetValue = todayNetSales,
                                            formatter = { formatPkr(it) },
                                            style = MaterialTheme.typography.displayLarge,
                                            color = Color.White
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "${todaySales.size} bill${if (todaySales.size == 1) "" else "s"} today",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Filled.TrendingUp,
                                                    contentDescription = null,
                                                    tint = Color(0xFF9DF8CC),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "Gross Profit",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.85f)
                                                )
                                            }
                                            AnimatedMoneyText(
                                                targetValue = todayGrossProfit,
                                                formatter = { formatPkr(it) },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = Color(0xFF9DF8CC),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HeroStatItem(
                                        label = "You'll Get",
                                        amount = receivables,
                                        valueColor = Color(0xFF9DF8CC),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .bouncyClickable { onNavigate(AppScreen.Khata) }
                                            .padding(vertical = 4.dp, horizontal = 2.dp)
                                    )
                                    HeroStatItem(
                                        label = "You'll Give",
                                        amount = payables,
                                        valueColor = Color(0xFFFFD3C9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .bouncyClickable { onNavigate(AppScreen.Khata) }
                                            .padding(vertical = 4.dp, horizontal = 2.dp)
                                    )
                                    HeroStatItem(
                                        label = "Cash & Bank",
                                        amount = cashAndBank,
                                        valueColor = Color.White,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .bouncyClickable { onNavigate(AppScreen.Expenses) }
                                            .padding(vertical = 4.dp, horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4x2 Quick Action Grid
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Quick Actions",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickActionTile(
                                icon = Icons.Filled.PointOfSale,
                                label = "New Sale",
                                tint = PrimaryTeal,
                                bg = LightTeal,
                                testTag = "qa_new_sale",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Pos) }
                            )
                            QuickActionTile(
                                icon = Icons.Filled.Inventory2,
                                label = "Products",
                                tint = Color(0xFF0A606B),
                                bg = Color(0xFFDFF3F5),
                                testTag = "qa_products",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Products) }
                            )
                            QuickActionTile(
                                icon = Icons.Filled.AccountBalanceWallet,
                                label = "Khata",
                                tint = SuccessGreen,
                                bg = Color(0xFFE7F9F1),
                                testTag = "qa_khata",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Khata) }
                            )
                            QuickActionTile(
                                icon = Icons.Filled.ShoppingBag,
                                label = "Purchase",
                                tint = Color(0xFF4A5D9E),
                                bg = Color(0xFFEDF1FB),
                                testTag = "qa_purchase",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Purchases) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickActionTile(
                                icon = Icons.Filled.MoneyOff,
                                label = "Expenses",
                                tint = ErrorRed,
                                bg = ErrorContainer,
                                testTag = "qa_expenses",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Expenses) }
                            )
                            QuickActionTile(
                                icon = Icons.Filled.ReceiptLong,
                                label = "Quotes",
                                tint = WarningAmber,
                                bg = WarningContainer,
                                testTag = "qa_docs",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Documents) }
                            )
                            QuickActionTile(
                                icon = Icons.Filled.BarChart,
                                label = "Reports",
                                tint = DarkTeal,
                                bg = Color(0xFFE7EEF0),
                                testTag = "qa_reports",
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(AppScreen.Reports) }
                            )
                            QuickActionTile(
                                icon = if (warrantyEnabled) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                                label = if (warrantyEnabled) "Warranty" else "Warranty (Pro)",
                                tint = if (warrantyEnabled) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                bg = if (warrantyEnabled) LightTeal else MaterialTheme.colorScheme.surfaceContainerLow,
                                testTag = "qa_warranty",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (warrantyEnabled) onNavigate(AppScreen.Warranty)
                                    else onFeatureLocked?.invoke("IMEI & Warranty") ?: onNavigate(AppScreen.Subscription)
                                }
                            )
                        }
                    }
                }

                // Sales Bar Chart (7 Days / Month) with spring-animated bars
                item {
                    StaggeredEntry(index = 2) {
                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Sales Overview", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "$periodBillCount bill${if (periodBillCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AnimatedMoneyText(
                                        targetValue = chartTotal,
                                        formatter = { formatPkr(it) },
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = PrimaryTeal,
                                        fontWeight = FontWeight.Bold
                                    )
                                    GlassSegmentedTabs(
                                        labels = listOf("7 Days", "Month"),
                                        selectedIndex = if (chartMode == "7D") 0 else 1,
                                        onSelect = { idx -> chartMode = if (idx == 0) "7D" else "MONTH" },
                                        modifier = Modifier.fillMaxWidth(),
                                        testTagPrefix = "dash_chart_tab"
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(138.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    chartPoints.forEachIndexed { idx, (label, value) ->
                                        val targetFraction = (value / maxChartVal).toFloat().coerceIn(0.06f, 1f)
                                        val animatedFraction by animateFloatAsState(
                                            targetValue = targetFraction,
                                            animationSpec = if (reducedMotion) snap() else spring(
                                                dampingRatio = 0.72f,
                                                stiffness = Spring.StiffnessLow
                                            ),
                                            label = "dash_bar_$idx"
                                        )
                                        val isHighlight = idx == chartPoints.lastIndex
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Bottom
                                        ) {
                                            if (value > 0) {
                                                Text(
                                                    text = if (value >= 1000) "${(value / 1000).toInt()}k" else "${value.toInt()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isHighlight) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1
                                                )
                                                Spacer(Modifier.height(3.dp))
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.68f)
                                                    .height((92 * animatedFraction).dp)
                                                    .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                                                    .background(
                                                        if (isHighlight) {
                                                            Brush.verticalGradient(listOf(PrimaryTeal, DarkTeal))
                                                        } else {
                                                            Brush.verticalGradient(listOf(PrimaryTeal.copy(alpha = 0.36f), LightTeal))
                                                        }
                                                    )
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isHighlight) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Business Alerts Center (Stock, Expiry & Due Khata)
                if (outOfStock.isNotEmpty() || lowStock.isNotEmpty() || expiryAlerts.isNotEmpty() || dueCustomers.isNotEmpty()) {
                    item {
                        GlassCard(
                            shape = RoundedCornerShape(18.dp),
                            containerColor = Color.White.copy(alpha = 0.90f),
                            accentBorder = WarningAmber.copy(alpha = 0.28f),
                            onClick = { showAlertsDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_alerts_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Warning, contentDescription = null, tint = WarningAmber)
                                        Text("Business Alerts Center", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "View All",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PrimaryTeal
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (outOfStock.isNotEmpty()) {
                                        GlassPill("${outOfStock.size} Out of Stock", tone = BadgeTone.ERROR)
                                    }
                                    if (lowStock.isNotEmpty()) {
                                        GlassPill("${lowStock.size} Low Stock", tone = BadgeTone.WARNING)
                                    }
                                    if (expiryAlerts.isNotEmpty()) {
                                        val expiredCount = expiryAlerts.count { it.daysLeft < 0 }
                                        GlassPill(
                                            if (expiredCount > 0) "${expiryAlerts.size} Expiry ($expiredCount exp)" else "${expiryAlerts.size} Expiring",
                                            tone = if (expiredCount > 0) BadgeTone.ERROR else BadgeTone.WARNING
                                        )
                                    }
                                    if (dueCustomers.isNotEmpty()) {
                                        GlassPill("${dueCustomers.size} Due Khata", tone = BadgeTone.NEUTRAL)
                                    }
                                    if (dueRecurringBills.isNotEmpty()) {
                                        GlassPill("${dueRecurringBills.size} Due Bill${if (dueRecurringBills.size == 1) "" else "s"}", tone = BadgeTone.WARNING)
                                    }
                                }
                                val previewItems = buildList {
                                    if (outOfStock.isNotEmpty() || lowStock.isNotEmpty()) {
                                        add((outOfStock + lowStock).take(2).joinToString(", ") { it.name })
                                    }
                                    if (expiryAlerts.isNotEmpty()) {
                                        add("Exp: ${expiryAlerts.first().product.name} (${expiryAlerts.first().product.expiryDate})")
                                    }
                                    if (dueCustomers.isNotEmpty()) {
                                        add("Dues: ${formatPkr(dueCustomers.sumOf { it.currentBalance })}")
                                    }
                                    if (dueRecurringBills.isNotEmpty()) {
                                        add("Bills: ${dueRecurringBills.take(2).joinToString(", ") { it.title }}")
                                    }
                                }.joinToString(" • ")
                                Text(
                                    text = previewItems,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (outOfStock.isEmpty() && lowStock.isEmpty() && expiryAlerts.isEmpty() && dueCustomers.isEmpty() && dueRecurringBills.isNotEmpty()) {
                    item {
                        GlassStatusBanner(
                            title = "${dueRecurringBills.size} Recurring Bill${if (dueRecurringBills.size == 1) "" else "s"} Due",
                            subtitle = dueRecurringBills.take(2).joinToString(", ") { "${it.title} (${formatPkr(it.amount)})" },
                            icon = Icons.Filled.Warning,
                            tone = BadgeTone.WARNING,
                            actionLabel = "Pay",
                            onAction = { onNavigate(AppScreen.Expenses) },
                            onClick = { onNavigate(AppScreen.Expenses) },
                            modifier = Modifier.testTag("dashboard_due_bills_banner")
                        )
                    }
                }

                // Recent Transactions
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        containerColor = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Recent Sales", style = MaterialTheme.typography.titleMedium)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onNavigate(AppScreen.Reports) }
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "View Reports",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PrimaryTeal
                                    )
                                }
                            }
                            if (state.sales.isEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    Icon(Icons.Filled.AddShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "No sales recorded yet. Tap New Sale to create your first bill.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                state.sales.take(5).forEachIndexed { idx, sale ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onNavigate(AppScreen.Reports) }
                                            .heightIn(min = 48.dp)
                                            .padding(vertical = 6.dp, horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${sale.invoiceNumber} • ${sale.customerName}",
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${sale.paymentMethod} • ${formatTimestampTime(sale.createdAt?.toDate())}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = formatPkr(sale.grandTotal),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = PrimaryTeal
                                            )
                                            GlassPill(
                                                text = sale.paymentStatus,
                                                tone = when (sale.paymentStatus) {
                                                    "PAID" -> BadgeTone.SUCCESS
                                                    "PARTIAL" -> BadgeTone.WARNING
                                                    else -> BadgeTone.ERROR
                                                }
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "View sale in reports",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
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

    if (showAlertsDialog) {
        AlertsCenterDialog(
            businessName = biz?.name ?: "AT POS TRADER",
            lowAndOutProducts = outOfStock + lowStock,
            expiryAlerts = expiryAlerts,
            dueCustomers = dueCustomers,
            onDismiss = { showAlertsDialog = false },
            onNavigate = onNavigate,
            onSmartReorder = onSmartReorder
        )
    }

    if (showOfflineDialog) {
        OfflineSalesQueueDialog(
            pendingSales = state.offlineSales,
            isOnline = state.isOnline,
            syncing = state.offlineSyncing,
            onSyncNow = { onSyncOfflineSales?.invoke() },
            onDelete = { onDeleteOfflineSale?.invoke(it) },
            onDismiss = { showOfflineDialog = false }
        )
    }
}

@Composable
private fun HeroStatItem(
    label: String,
    amount: Double,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.74f),
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        AnimatedMoneyText(
            targetValue = amount,
            formatter = { formatPkr(it) },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        containerColor = Color.White.copy(alpha = 0.90f),
        accentBorder = tint.copy(alpha = 0.16f),
        shadowElevation = 3.dp,
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 84.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
