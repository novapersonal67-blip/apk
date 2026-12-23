package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SubscriptionPlans
import com.example.core.formatPkr
import com.example.data.model.Business
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SupportTicket
import com.example.ui.components.AnimatedIntText
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.AtPosHeader
import com.example.ui.components.GradientHeroBox
import com.example.ui.components.LivePulseDot
import com.example.ui.components.bouncyClickable
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.PrimaryTeal

private data class AdminTabMeta(
    val title: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
    val isAlertBadge: Boolean = false
)

@Composable
fun SuperAdminScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onSignOut: (() -> Unit)? = null
) {
    var tab by remember { mutableIntStateOf(0) }
    var selectedBusiness by remember { mutableStateOf<Business?>(null) }
    var selectedPayment by remember { mutableStateOf<SubscriptionPayment?>(null) }
    var selectedTicket by remember { mutableStateOf<SupportTicket?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val refreshSpin by rememberInfiniteTransition(label = "admin_refresh_spin").animateFloat(
        initialValue = 0f,
        targetValue = if (state.busy) 360f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_deg"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        AtPosHeader(
            title = "Admin Command Center",
            subtitle = state.profile?.email?.ifBlank { "Super Admin Only" } ?: "Super Admin Only",
            onBack = if (onSignOut == null) onBack else null,
            actions = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightTeal
                ) {
                    IconButton(
                        onClick = { showExportDialog = true },
                        modifier = Modifier.testTag("admin_export_button")
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = "Export admin CSV reports",
                            tint = PrimaryTeal
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightTeal
                ) {
                    IconButton(
                        onClick = { viewModel.refreshAdminData(forceServer = true) },
                        modifier = Modifier.testTag("admin_refresh_button")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh admin data",
                            tint = PrimaryTeal,
                            modifier = Modifier.rotate(if (state.busy) refreshSpin else 0f)
                        )
                    }
                }
                if (onSignOut != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFEDEB)
                    ) {
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("admin_sign_out_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out admin",
                                tint = ErrorRed
                            )
                        }
                    }
                }
            }
        )

        if (!state.isSuperAdmin) {
            Box(Modifier.padding(16.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Access denied. Sign in with the authorized Super Admin account to manage businesses, payments, and support tickets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            return
        }

        val approvedRevenue = remember(state.adminPayments) {
            state.adminPayments.filter { it.status == "APPROVED" }.sumOf { it.amountPkr }
        }
        val estimatedMrr = remember(state.adminBusinesses, state.platformConfig) {
            state.adminBusinesses
                .filter { it.subscriptionStatus == "ACTIVE" && it.businessStatus == "ACTIVE" }
                .sumOf { SubscriptionPlans.byIdWithConfig(it.planId, state.platformConfig).monthlyPricePkr }
        }
        val activeStores = remember(state.adminBusinesses) { state.adminBusinesses.count { it.businessStatus == "ACTIVE" } }
        val trialStores = remember(state.adminBusinesses) { state.adminBusinesses.count { it.subscriptionStatus == "TRIAL" } }
        val pendingPayments = remember(state.adminPayments) { state.adminPayments.count { it.status == "PENDING" } }
        val openTickets = remember(state.adminTickets) { state.adminTickets.count { it.status != "RESOLVED" } }

        // Executive Layered Dark Teal Revenue Hero + Interactive KPI Strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            GradientHeroBox(
                shape = RoundedCornerShape(20.dp),
                startColor = Color(0xFF0A272D),
                endColor = DarkTeal,
                accentColor = Color(0xFF9DF8CC)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LivePulseDot(color = Color(0xFF9DF8CC), dotSize = 5.dp)
                                Text(
                                    "LIVE SAAS REVENUE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF9DF8CC),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            AnimatedMoneyText(
                                targetValue = approvedRevenue,
                                formatter = { formatPkr(it) },
                                style = MaterialTheme.typography.displayMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Est. MRR: ${formatPkr(estimatedMrr)}/mo",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Store,
                                    contentDescription = null,
                                    tint = Color(0xFF9DF8CC),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "${state.adminBusinesses.size} Stores",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminKpiChip(
                            label = "Active",
                            value = activeStores,
                            valueColor = Color(0xFF9DF8CC),
                            modifier = Modifier.weight(1f),
                            onClick = { tab = 1 }
                        )
                        AdminKpiChip(
                            label = "Trial",
                            value = trialStores,
                            valueColor = Color(0xFFFFEEDB),
                            modifier = Modifier.weight(1f),
                            onClick = { tab = 1 }
                        )
                        AdminKpiChip(
                            label = "Pending",
                            value = pendingPayments,
                            valueColor = if (pendingPayments > 0) Color(0xFFFFD88A) else Color(0xFF9DF8CC),
                            modifier = Modifier.weight(1f),
                            onClick = { tab = 2 }
                        )
                        AdminKpiChip(
                            label = "Tickets",
                            value = openTickets,
                            valueColor = if (openTickets > 0) Color(0xFFFFC1B6) else Color(0xFF9DF8CC),
                            modifier = Modifier.weight(1f),
                            onClick = { tab = 3 }
                        )
                    }
                }
            }
        }

        // Animated Icon + Label 7-Tab Bar
        val tabs = remember(state.adminBusinesses.size, pendingPayments, openTickets) {
            listOf(
                AdminTabMeta("Overview", Icons.Filled.Dashboard),
                AdminTabMeta("Stores", Icons.Filled.Store, badgeCount = state.adminBusinesses.size),
                AdminTabMeta("Payments", Icons.Filled.Payments, badgeCount = pendingPayments, isAlertBadge = pendingPayments > 0),
                AdminTabMeta("Tickets", Icons.Filled.SupportAgent, badgeCount = openTickets, isAlertBadge = openTickets > 0),
                AdminTabMeta("Controls", Icons.Filled.Tune),
                AdminTabMeta("Audit", Icons.Filled.History),
                AdminTabMeta("Analytics", Icons.Filled.Analytics)
            )
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.68f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(tabs) { idx, meta ->
                val selected = tab == idx
                val bg by animateColorAsState(
                    targetValue = if (selected) PrimaryTeal else MaterialTheme.colorScheme.surfaceContainerLow,
                    animationSpec = tween(200),
                    label = "admin_tab_bg_$idx"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "admin_tab_tint_$idx"
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(
                        1.dp,
                        if (selected) PrimaryTeal else MaterialTheme.colorScheme.outlineVariant
                    ),
                    shadowElevation = if (selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .bouncyClickable { tab = idx }
                        .testTag("admin_tab_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = meta.icon,
                            contentDescription = null,
                            tint = contentTint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            meta.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentTint,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (meta.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            selected -> Color.White.copy(alpha = 0.24f)
                                            meta.isAlertBadge -> ErrorRed
                                            else -> PrimaryTeal.copy(alpha = 0.14f)
                                        }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${meta.badgeCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        selected -> Color.White
                                        meta.isAlertBadge -> Color.White
                                        else -> PrimaryTeal
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Smooth animated tab switching
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val forward = targetState > initialState
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) {
                            if (forward) it / 14 else -it / 14
                        }) togetherWith
                        (fadeOut(tween(140)) +
                            slideOutHorizontally(tween(160)) {
                                if (forward) -it / 18 else it / 18
                            })
                },
                label = "admin_tab_content"
            ) { currentTab ->
                when (currentTab) {
                    0 -> AdminOverviewTab(
                        businesses = state.adminBusinesses,
                        payments = state.adminPayments,
                        tickets = state.adminTickets,
                        busy = state.busy,
                        onJumpToTab = { tab = it },
                        onOpenBusiness = { selectedBusiness = it },
                        onOpenPayment = { selectedPayment = it },
                        onExtend30Days = { b ->
                            viewModel.adminUpdateBusinessSubscription(
                                businessId = b.id,
                                planId = b.planId,
                                subscriptionStatus = "ACTIVE",
                                businessStatus = "ACTIVE",
                                extendDays = 30L
                            )
                        },
                        onOpenExport = { showExportDialog = true }
                    )

                    1 -> AdminStoresTab(
                        businesses = state.adminBusinesses,
                        busy = state.busy,
                        onOpenBusiness = { selectedBusiness = it },
                        onToggleStatus = { b ->
                            val next = if (b.businessStatus == "ACTIVE") "SUSPENDED" else "ACTIVE"
                            viewModel.adminToggleBusinessStatus(b.id, next)
                        }
                    )

                    2 -> AdminPaymentsTab(
                        payments = state.adminPayments,
                        busy = state.busy,
                        onOpenPayment = { selectedPayment = it },
                        onQuickReview = { p, status, note -> viewModel.adminReviewPayment(p, status, note) }
                    )

                    3 -> AdminTicketsTab(
                        tickets = state.adminTickets,
                        busy = state.busy,
                        onOpenTicket = { selectedTicket = it },
                        onQuickResolve = { t ->
                            viewModel.adminReplyTicket(t.id, "RESOLVED", "Issue reviewed and resolved by AT POS TRADER support.")
                        }
                    )

                    4 -> AdminControlsTab(
                        config = state.platformConfig,
                        coupons = state.adminCoupons,
                        busy = state.busy,
                        onSaveConfig = { cfg, summary -> viewModel.adminSavePlatformConfig(cfg, summary) },
                        onSaveCoupon = { code, desc, type, value, maxUses, expMs, onDone ->
                            viewModel.adminSavePromoCoupon(code, desc, type, value, maxUses, expMs, true, onDone)
                        },
                        onToggleCoupon = { c, active -> viewModel.adminTogglePromoCoupon(c, active) },
                        onDeleteCoupon = { code -> viewModel.adminDeletePromoCoupon(code) }
                    )

                    5 -> AdminAuditLogTab(logs = state.adminAuditLogs)

                    else -> AdminAnalyticsTab(
                        businesses = state.adminBusinesses,
                        payments = state.adminPayments,
                        onOpenExport = { showExportDialog = true }
                    )
                }
            }
        }
    }

    selectedBusiness?.let { b ->
        val fresh = state.adminBusinesses.firstOrNull { it.id == b.id } ?: b
        AdminBusinessDetailDialog(
            business = fresh,
            payments = state.adminPayments,
            tickets = state.adminTickets,
            busy = state.busy,
            onDismiss = { selectedBusiness = null },
            onSave = { planId, subStatus, bizStatus, extendDays, extendAsTrial, enabledOverrides, disabledOverrides ->
                viewModel.adminUpdateBusinessSubscription(
                    businessId = fresh.id,
                    planId = planId,
                    subscriptionStatus = subStatus,
                    businessStatus = bizStatus,
                    extendDays = extendDays,
                    extendAsTrial = extendAsTrial,
                    featureOverrideEnabled = enabledOverrides,
                    featureOverrideDisabled = disabledOverrides
                ) { selectedBusiness = null }
            }
        )
    }

    selectedPayment?.let { p ->
        val fresh = state.adminPayments.firstOrNull { it.id == p.id } ?: p
        val phone = state.adminBusinesses.firstOrNull { it.id == fresh.businessId }?.phone.orEmpty()
        val normTid = fresh.transactionId.trim().uppercase()
        val duplicates = remember(state.adminPayments, fresh.id, normTid) {
            if (normTid.isBlank()) emptyList()
            else state.adminPayments.filter { it.id != fresh.id && it.transactionId.trim().uppercase() == normTid }
        }
        AdminPaymentReviewDialog(
            payment = fresh,
            businessPhone = phone,
            duplicateMatches = duplicates,
            busy = state.busy,
            onDismiss = { selectedPayment = null },
            onReview = { status, note ->
                viewModel.adminReviewPayment(fresh, status, note)
                selectedPayment = null
            }
        )
    }

    selectedTicket?.let { t ->
        val fresh = state.adminTickets.firstOrNull { it.id == t.id } ?: t
        val phone = state.adminBusinesses.firstOrNull { it.id == fresh.businessId }?.phone.orEmpty()
        AdminTicketReplyDialog(
            ticket = fresh,
            businessPhone = phone,
            busy = state.busy,
            onDismiss = { selectedTicket = null },
            onSubmit = { status, reply ->
                viewModel.adminReplyTicket(fresh.id, status, reply) { selectedTicket = null }
            }
        )
    }

    if (showExportDialog) {
        AdminExportDialog(
            businesses = state.adminBusinesses,
            payments = state.adminPayments,
            tickets = state.adminTickets,
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
private fun AdminKpiChip(
    label: String,
    value: Int,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier.bouncyClickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedIntText(
                targetValue = value,
                style = MaterialTheme.typography.titleMedium,
                color = valueColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1
            )
        }
    }
}
