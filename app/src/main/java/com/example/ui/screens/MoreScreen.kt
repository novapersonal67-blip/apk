package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.BluetoothPrinterManager
import com.example.core.ShiftLockManager
import com.example.data.model.PlatformFeatures
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BluetoothPrinterPickerDialog
import com.example.ui.components.GradientHeroBox
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.LivePulseDot
import com.example.ui.components.StaggeredEntry
import com.example.ui.components.bouncyClickable
import com.example.ui.state.AppScreen
import com.example.ui.state.AppUiState
import com.example.ui.theme.DarkTeal
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

@Composable
fun MoreScreen(
    state: AppUiState,
    onNavigate: (AppScreen) -> Unit,
    onSignOut: () -> Unit,
    onFeatureLocked: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val biz = state.activeBusiness
    val shiftState by ShiftLockManager.state.collectAsStateWithLifecycle()
    var showPrinterDialog by remember { mutableStateOf(false) }
    val savedPrinter = remember(showPrinterDialog) { BluetoothPrinterManager.getSavedPrinter(context) }
    val savedWidth = remember(showPrinterDialog) { BluetoothPrinterManager.getSavedWidth(context) }
    val warrantyEnabled = state.platformConfig.isFeatureEnabled(biz, PlatformFeatures.WARRANTY)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        AtPosHeader(
            title = "More Modules",
            subtitle = biz?.name,
            badgeText = biz?.planId
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Store Profile Hero Card
            item {
                StaggeredEntry(index = 0) {
                    GradientHeroBox(shape = RoundedCornerShape(18.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable { onNavigate(AppScreen.BusinessPicker) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            InitialsAvatar(
                                name = biz?.name ?: "AT",
                                size = 50.dp,
                                startColor = Color.White.copy(alpha = 0.22f),
                                endColor = Color.White.copy(alpha = 0.1f),
                                textColor = Color.White
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    biz?.name ?: "AT POS TRADER",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    state.profile?.email.orEmpty().ifBlank { biz?.city.orEmpty().ifBlank { "Manage store" } },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    LivePulseDot(color = Color(0xFF9DF8CC), dotSize = 5.dp)
                                    Text(
                                        "${biz?.planId ?: "STARTER"} • ${biz?.subscriptionStatus ?: "TRIAL"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9DF8CC),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = "Switch business",
                                tint = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // Highlighted Super Admin Entry Card
            if (state.isSuperAdmin) {
                item {
                    StaggeredEntry(index = 1) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DarkTeal,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable { onNavigate(AppScreen.SuperAdmin) }
                                .testTag("more_super_admin")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF9DF8CC).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = Color(0xFF9DF8CC),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Admin Command Center",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Manage stores, payments, coupons & live config",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                                Icon(
                                    Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = Color(0xFF9DF8CC)
                                )
                            }
                        }
                    }
                }
            }

            item {
                StaggeredEntry(index = 2) {
                    Column {
                        Text("Operations", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ModuleTile(Icons.Filled.Inventory2, "Inventory", PrimaryTeal, LightTeal, Modifier.weight(1f)) { onNavigate(AppScreen.Products) }
                                ModuleTile(Icons.Filled.AccountBalanceWallet, "Khata", SuccessGreen, Color(0xFFE7F9F1), Modifier.weight(1f)) { onNavigate(AppScreen.Khata) }
                                ModuleTile(Icons.Filled.ShoppingBag, "Purchases", Color(0xFF4A5D9E), Color(0xFFEDF1FB), Modifier.weight(1f)) { onNavigate(AppScreen.Purchases) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ModuleTile(Icons.Filled.MoneyOff, "Expenses", ErrorRed, Color(0xFFFFEDEB), Modifier.weight(1f)) { onNavigate(AppScreen.Expenses) }
                                ModuleTile(Icons.Filled.ReceiptLong, "Documents", WarningAmber, Color(0xFFFFEEDB), Modifier.weight(1f)) { onNavigate(AppScreen.Documents) }
                                ModuleTile(Icons.Filled.BarChart, "Reports", DarkTeal, Color(0xFFE7EEF0), Modifier.weight(1f)) { onNavigate(AppScreen.Reports) }
                            }
                        }
                    }
                }
            }

            item {
                StaggeredEntry(index = 3) {
                    Column {
                        Text("Account & Settings", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                SettingsRow(
                                    if (warrantyEnabled) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                                    if (warrantyEnabled) "IMEI & Warranty Tracker" else "IMEI & Warranty (Locked)",
                                    if (warrantyEnabled) "${state.warrantyRecords.size} serials tracked • Search & claim slips" else "Upgrade plan to unlock serial & claim tracking",
                                    "more_warranty",
                                    tint = if (warrantyEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                ) {
                                    if (warrantyEnabled) onNavigate(AppScreen.Warranty)
                                    else onFeatureLocked?.invoke("IMEI & Warranty") ?: onNavigate(AppScreen.Subscription)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsRow(Icons.Filled.Settings, "Staff, Branches & Settings", "Team roles, tax, receipt footer, audit logs", "more_settings") {
                                    onNavigate(AppScreen.StaffSettings)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsRow(
                                    Icons.Filled.Bluetooth,
                                    "Thermal Printer ($savedWidth)",
                                    savedPrinter?.name ?: "Pair 58mm / 80mm Bluetooth printer",
                                    "more_thermal_printer"
                                ) {
                                    showPrinterDialog = true
                                }
                                if (shiftState.pinEnabled) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    SettingsRow(
                                        Icons.Filled.Lock,
                                        "Lock Counter",
                                        "Active cashier: ${shiftState.activeCashierName}",
                                        "more_lock_counter"
                                    ) {
                                        ShiftLockManager.lockCounter()
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsRow(Icons.Filled.WorkspacePremium, "Subscription & Plans", "${biz?.planId ?: "STARTER"} • ${biz?.subscriptionStatus ?: "TRIAL"}", "more_subscription") {
                                    onNavigate(AppScreen.Subscription)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsRow(Icons.AutoMirrored.Filled.HelpOutline, "Support & Help", "Submit ticket & view admin replies", "more_support") {
                                    onNavigate(AppScreen.Support)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsRow(Icons.Filled.SwapHoriz, "Switch Business", "Manage another store or create new", "more_switch_biz") {
                                    onNavigate(AppScreen.BusinessPicker)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsRow(Icons.AutoMirrored.Filled.Logout, "Sign Out", state.profile?.email.orEmpty(), "more_sign_out", ErrorRed) {
                                    onSignOut()
                                }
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
            onDismiss = { showPrinterDialog = false }
        )
    }
}

@Composable
private fun ModuleTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier.bouncyClickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    val iconColor = if (tint == ErrorRed) ErrorRed else PrimaryTeal
    val iconBg = if (tint == ErrorRed) Color(0xFFFFEDEB) else LightTeal
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tint)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
