package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ParsedScanPayload
import com.example.core.PendingOfflineSale
import com.example.core.SoundFxManager
import com.example.core.formatPkr
import com.example.core.formatQty
import com.example.core.formatTimestampTime
import com.example.data.model.HeldBill
import com.example.data.model.Product
import com.example.data.model.SaleLineItem
import com.example.ui.components.AtPosHeader
import com.example.ui.components.BadgeTone
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassInput
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.computeExpiryAlerts
import com.example.ui.components.rememberReducedMotion
import com.example.ui.components.stockTone
import com.example.ui.state.AppUiState
import com.example.ui.state.AppViewModel
import com.example.ui.state.CartItem
import com.example.ui.state.OfflineSaleConflict
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightTeal
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import java.util.Date
import kotlinx.coroutines.delay

@Composable
fun PosScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onCheckoutFocusChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var sfxEnabled by remember { mutableStateOf(SoundFxManager.isEnabled(context)) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Items, 1=Bill
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var showPayment by remember { mutableStateOf(false) }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var showDiscountDialog by remember { mutableStateOf(false) }
    var showHoldDialog by remember { mutableStateOf(false) }
    var showHeldBillsDialog by remember { mutableStateOf(false) }
    var showOfflineQueueDialog by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var unknownBarcode by remember { mutableStateOf<String?>(null) }
    var quickCreateBarcode by remember { mutableStateOf<String?>(null) }
    var posScannerNotice by remember { mutableStateOf<Pair<String, String>?>(null) }
    var manualConflictReview by remember { mutableStateOf<OfflineSaleConflict?>(null) }
    var editingCartItem by remember { mutableStateOf<CartItem?>(null) }
    var expiredWarningProduct by remember { mutableStateOf<Product?>(null) }
    var pendingResumeBill by remember { mutableStateOf<HeldBill?>(null) }

    val biz = state.activeBusiness
    val allowNeg = biz?.allowNegativeStock ?: false
    val expiryMap = remember(state.products) {
        computeExpiryAlerts(state.products, horizonDays = 60).associateBy { it.product.id }
    }
    val subtotal = remember(state.cart) { state.cart.sumOf { it.lineTotal } }
    val taxable = (subtotal - state.cartDiscount).coerceAtLeast(0.0)
    val taxAmount = if (biz?.taxEnabled == true) taxable * (biz.taxRatePercent / 100.0) else 0.0
    val grandTotal = taxable + taxAmount
    val totalItemCount = remember(state.cart) { state.cart.sumOf { it.qty } }

    val reducedMotion = rememberReducedMotion()
    // Subtle spring pulse when items are added to the bill
    var cartBump by remember { mutableStateOf(false) }
    LaunchedEffect(totalItemCount) {
        if (totalItemCount > 0.0 && !reducedMotion) {
            cartBump = true
            delay(160)
            cartBump = false
        }
    }
    val billBadgeScale by animateFloatAsState(
        targetValue = if (cartBump) 1.12f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "bill_badge_scale"
    )
    val payButtonScale by animateFloatAsState(
        targetValue = if (cartBump) 1.04f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pay_button_scale"
    )

    val handleAddProduct: (Product, Boolean) -> Unit = { product, fromScanner ->
        val exp = expiryMap[product.id]
        if (exp != null && exp.daysLeft < 0) {
            SoundFxManager.playError(context)
            expiredWarningProduct = product
        } else {
            val existingQty = state.cart.firstOrNull { it.productId == product.id }?.qty ?: 0.0
            val blocked = (product.stockQty <= 0.0 || existingQty + 1.0 > product.stockQty) && !allowNeg
            if (blocked) {
                SoundFxManager.playError(context)
            } else if (!fromScanner) {
                SoundFxManager.playAddTick(context)
            }
            viewModel.addToCart(product)
        }
    }

    val handleUpdateQty: (String, Double) -> Unit = { productId, delta ->
        val item = state.cart.firstOrNull { it.productId == productId }
        if (delta > 0 && item != null && item.qty + delta > item.availableStock && !allowNeg) {
            SoundFxManager.playError(context)
        } else if (delta > 0) {
            SoundFxManager.playAddTick(context)
        } else {
            SoundFxManager.playRemoveTick(context)
        }
        viewModel.updateCartQty(productId, delta)
    }

    // If a sale just completed, show Receipt Success view
    val completedSale = state.lastCompletedSale
    val isCheckoutFocused = showPayment || (completedSale != null && biz != null)
    LaunchedEffect(isCheckoutFocused) {
        onCheckoutFocusChanged(isCheckoutFocused)
    }
    DisposableEffect(Unit) {
        onDispose { onCheckoutFocusChanged(false) }
    }

    if (completedSale != null && biz != null) {
        val saleCustPhone = state.customers.firstOrNull { it.id == completedSale.customerId }?.phone.orEmpty()
        PosReceiptSuccessView(
            business = biz,
            sale = completedSale,
            customerPhone = saleCustPhone,
            onNewSale = {
                showPayment = false
                activeTab = 0
                viewModel.dismissCompletedSale()
            }
        )
        return
    }

    if (showPayment) {
        BackHandler { showPayment = false }
        val selectedCustomerCnic = state.customers.firstOrNull { it.id == state.cartCustomerId }?.cnicOrNtn.orEmpty()
        PosPaymentView(
            grandTotal = grandTotal,
            customerSelected = state.cartCustomerId.isNotBlank(),
            customerName = state.cartCustomerName,
            initialCustomerCnicOrNtn = selectedCustomerCnic,
            isWholesale = state.cartWholesaleEnabled,
            busy = state.busy,
            onBack = { showPayment = false },
            onSelectCustomerClick = { showCustomerDialog = true },
            onConfirmPayment = { method, received, notes, cnicOrNtn ->
                viewModel.completeSale(method, received, notes, cnicOrNtn)
            }
        )
        if (showCustomerDialog) {
            CustomerPickerDialog(
                state = state,
                onDismiss = { showCustomerDialog = false },
                onSelect = { id, name ->
                    viewModel.selectCartCustomer(id, name)
                    showCustomerDialog = false
                }
            )
        }
        return
    }

    val categories = remember(state.products) {
        val cats = state.products.filter { it.active && it.category.isNotBlank() }
            .map { it.category.trim() }
            .distinct()
            .sorted()
        listOf("ALL") + cats
    }

    val filteredProducts = remember(state.products, query, selectedCategory) {
        val q = query.trim().lowercase()
        state.products.filter { p ->
            p.active &&
                (selectedCategory == "ALL" || p.category.equals(selectedCategory, ignoreCase = true)) &&
                (q.isEmpty() ||
                    p.name.lowercase().contains(q) ||
                    p.sku.lowercase().contains(q) ||
                    p.barcode.lowercase().contains(q) ||
                    p.variantInfo.lowercase().contains(q) ||
                    p.batchNumber.lowercase().contains(q) ||
                    p.category.lowercase().contains(q))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        AtPosHeader(
            title = "Point of Sale",
            subtitle = biz?.name,
            badgeText = if (state.cartWholesaleEnabled) "Wholesale" else "Retail",
            actions = {
                IconButton(
                    onClick = {
                        val next = !sfxEnabled
                        sfxEnabled = next
                        SoundFxManager.setEnabled(context, next)
                        if (next) SoundFxManager.playAddTick(context)
                    },
                    modifier = Modifier.testTag("pos_sfx_toggle")
                ) {
                    Icon(
                        imageVector = if (sfxEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = if (sfxEnabled) "Mute sound effects" else "Enable sound effects",
                        tint = if (sfxEnabled) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.heldBills.isNotEmpty()) {
                    TextButton(
                        onClick = { showHeldBillsDialog = true },
                        modifier = Modifier.testTag("pos_held_bills_button")
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = "Held bills", tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Held (${state.heldBills.size})", color = PrimaryTeal)
                    }
                }
            }
        )

        // #7 Offline Mode / Pending Bills Queue Bar
        if (!state.isOnline || state.offlineSales.isNotEmpty()) {
            val pendingCount = state.offlineSales.size
            val pendingTotal = remember(state.offlineSales) { state.offlineSales.sumOf { it.grandTotal } }
            val canSync = pendingCount > 0 && state.isOnline && !state.offlineSyncing
            GlassStatusBanner(
                title = when {
                    state.offlineSyncing -> "Syncing $pendingCount offline bill${if (pendingCount == 1) "" else "s"}..."
                    !state.isOnline && pendingCount > 0 -> "Offline • $pendingCount queued (${formatPkr(pendingTotal)})"
                    !state.isOnline -> "Offline Mode Active"
                    else -> "$pendingCount Offline Bill${if (pendingCount == 1) "" else "s"} Pending"
                },
                subtitle = if (pendingCount > 0) "${formatPkr(pendingTotal)} saved locally. Tap to view or sync."
                else "Bills will save locally and auto-sync when internet returns.",
                icon = if (!state.isOnline) Icons.Filled.CloudOff else Icons.Filled.CloudUpload,
                tone = if (!state.isOnline) BadgeTone.ERROR else BadgeTone.WARNING,
                actionLabel = if (canSync) "Sync" else null,
                actionTestTag = "pos_offline_sync_now",
                onAction = if (canSync) ({ viewModel.syncOfflineSales(autoTriggered = false) }) else null,
                onClick = { showOfflineQueueDialog = true },
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("pos_offline_queue_bar")
            )
        }

        // #1 Quick Multi-Cart Parked Bills Switcher Strip
        if (state.heldBills.isNotEmpty() || state.cart.isNotEmpty()) {
            Surface(
                color = Color.White.copy(alpha = 0.68f),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.cart.isNotEmpty()) {
                        item(key = "park_current_chip") {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = LightTeal,
                                border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clickable { showHoldDialog = true }
                                    .testTag("pos_quick_park_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Filled.PauseCircle, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                                    Text(
                                        "Park Bill (${formatQty(totalItemCount)})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PrimaryTeal,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    items(state.heldBills.take(8), key = { "park_chip_${it.id}" }) { bill ->
                        val billTotal = bill.items.sumOf { it.lineTotal }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFFFF4E1),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clickable {
                                    if (state.cart.isNotEmpty()) {
                                        pendingResumeBill = bill
                                    } else {
                                        viewModel.resumeHeldBill(bill)
                                        activeTab = 1
                                    }
                                }
                                .testTag("pos_parked_chip_${bill.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(15.dp))
                                Text(
                                    "${bill.label} • ${formatPkr(billTotal)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF7A4E00),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val isTablet = maxWidth >= 720.dp
            if (isTablet) {
                PosTabletSplitLayout(
                    state = state,
                    business = biz,
                    query = query,
                    onQueryChange = { query = it },
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    filteredProducts = filteredProducts,
                    subtotal = subtotal,
                    taxAmount = taxAmount,
                    grandTotal = grandTotal,
                    totalItemCount = totalItemCount,
                    onAddProduct = { handleAddProduct(it, false) },
                    onUpdateQty = { id, delta -> handleUpdateQty(id, delta) },
                    onToggleItemWholesale = { viewModel.toggleItemWholesale(it) },
                    onToggleCartWholesale = { viewModel.toggleCartWholesale(it) },
                    onShowCustomerDialog = { showCustomerDialog = true },
                    onShowHoldDialog = { showHoldDialog = true },
                    onShowDiscountDialog = { showDiscountDialog = true },
                    onClearCart = {
                        SoundFxManager.playRemoveTick(context)
                        viewModel.clearCart()
                    },
                    onCashExact = { viewModel.completeSale("CASH", grandTotal, "Cash Exact") },
                    onPayClick = { showPayment = true },
                    onScanClick = { showScanner = true },
                    onEditCartItemQty = { editingCartItem = it }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Search + Customer Picker + Segmented Tabs
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.88f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
            GlassInput(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search item, SKU or barcode...",
                leadingIcon = Icons.Filled.Search,
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                        IconButton(
                            onClick = { showScanner = true },
                            modifier = Modifier.testTag("pos_scan_button")
                        ) {
                            Icon(
                                Icons.Filled.QrCodeScanner,
                                contentDescription = "Scan barcode",
                                tint = PrimaryTeal
                            )
                        }
                    }
                },
                testTag = "pos_search_input"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.20f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { showCustomerDialog = true }
                        .testTag("pos_customer_picker")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                        Text(
                            text = state.cartCustomerName,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.toggleCartWholesale(!state.cartWholesaleEnabled) }
                        .padding(end = 4.dp)
                        .testTag("pos_wholesale_toggle")
                ) {
                    Checkbox(
                        checked = state.cartWholesaleEnabled,
                        onCheckedChange = { viewModel.toggleCartWholesale(it) },
                        colors = CheckboxDefaults.colors(checkedColor = PrimaryTeal)
                    )
                    Text("Wholesale", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (categories.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(if (cat == "ALL") "All" else cat) }
                        )
                    }
                }
            }

            // Segmented Tabs: Items | Bill (n)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.56f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Items (${filteredProducts.size})", "Bill (${formatQty(totalItemCount)})").forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Color.White.copy(alpha = 0.96f) else Color.Transparent,
                        shadowElevation = if (selected) 3.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = idx }
                            .testTag(if (idx == 0) "pos_tab_items" else "pos_tab_bill")
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) PrimaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = if (idx == 1) {
                                    Modifier.graphicsLayer {
                                        scaleX = billBadgeScale
                                        scaleY = billBadgeScale
                                    }
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // List Body with smooth tab transition
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "pos_tab_transition",
            modifier = Modifier.weight(1f)
        ) { tab ->
            if (tab == 0) {
                if (filteredProducts.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.PointOfSale,
                            title = "No products found",
                            subtitle = if (query.isBlank()) "Add products in the Products tab to start billing." else "Try another search keyword or SKU."
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredProducts, key = { it.id }) { product ->
                            val inCartQty = state.cart.firstOrNull { it.productId == product.id }?.qty ?: 0.0
                            PosProductRow(
                                product = product,
                                wholesaleMode = state.cartWholesaleEnabled,
                                expiryDaysLeft = expiryMap[product.id]?.daysLeft,
                                inCartQty = inCartQty,
                                onAdd = { handleAddProduct(product, false) },
                                onInc = { handleUpdateQty(product.id, 1.0) },
                                onDec = { handleUpdateQty(product.id, -1.0) }
                            )
                        }
                    }
                }
            } else {
                if (state.cart.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.PointOfSale,
                            title = "Your bill is empty",
                            subtitle = "Switch to Items tab or scan a barcode to add items.",
                            actionLabel = "Browse Items",
                            onAction = { activeTab = 0 }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.cart, key = { it.productId }) { item ->
                            PosCartLineRow(
                                item = item,
                                onToggleWholesale = { viewModel.toggleItemWholesale(item.productId) },
                                onInc = { handleUpdateQty(item.productId, 1.0) },
                                onDec = { handleUpdateQty(item.productId, -1.0) },
                                onEditQty = { editingCartItem = item }
                            )
                        }

                        item {
                            GlassCard(
                                shape = RoundedCornerShape(18.dp),
                                containerColor = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SummaryLine("Subtotal", formatPkr(subtotal))
                                    if (state.cartDiscount > 0.0) {
                                        SummaryLine("Discount", "-${formatPkr(state.cartDiscount)}", PrimaryTeal)
                                    }
                                    if (biz?.taxEnabled == true) {
                                        SummaryLine("Tax (${biz.taxRatePercent}%)", formatPkr(taxAmount))
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    SummaryLine("Grand Total", formatPkr(grandTotal), PrimaryTeal, bold = true)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Checkout Dock (frosted glass lifted cleanly above FloatingGlassDock on phones)
        Surface(
            color = Color.White.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.14f)),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showHoldDialog = true },
                        enabled = state.cart.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pos_hold_button")
                    ) {
                        Icon(Icons.Filled.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hold", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showDiscountDialog = true },
                        enabled = state.cart.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pos_discount_button")
                    ) {
                        Icon(Icons.Filled.Discount, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (state.cartDiscount > 0) "Disc" else "Discount", maxLines = 1)
                    }
                    if (state.cart.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                SoundFxManager.playRemoveTick(context)
                                viewModel.clearCart()
                            },
                            modifier = Modifier.testTag("pos_clear_cart_button")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear bill", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { viewModel.completeSale("CASH", grandTotal, "Cash Exact") },
                        enabled = state.cart.isNotEmpty() && !state.busy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("pos_cash_exact_button")
                    ) {
                        Text("Cash Exact", maxLines = 1)
                    }
                    Button(
                        onClick = { showPayment = true },
                        enabled = state.cart.isNotEmpty() && !state.busy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .graphicsLayer {
                                scaleX = payButtonScale
                                scaleY = payButtonScale
                            }
                            .testTag("pos_pay_button")
                    ) {
                        Text(
                            text = "Pay ${formatPkr(grandTotal)}",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
            }
        }
    }
    }

    if (showCustomerDialog) {
        CustomerPickerDialog(
            state = state,
            onDismiss = { showCustomerDialog = false },
            onSelect = { id, name ->
                viewModel.selectCartCustomer(id, name)
                showCustomerDialog = false
            }
        )
    }
    if (showDiscountDialog) {
        var discText by remember { mutableStateOf(if (state.cartDiscount > 0) state.cartDiscount.toInt().toString() else "") }
        val maxPct = state.maxDiscountPercent
        val maxAllowedAmount = (subtotal * (maxPct / 100.0))
        val isCashierCapped = state.activeMemberRole == "CASHIER"
        val enteredDisc = discText.toDoubleOrNull() ?: 0.0
        val exceedsLimit = isCashierCapped && enteredDisc > maxAllowedAmount + 0.01
        AlertDialog(
            onDismissRequest = { showDiscountDialog = false },
            title = { Text("Bill Discount (PKR)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discText,
                        onValueChange = { discText = it },
                        label = { Text("Discount amount") },
                        isError = exceedsLimit,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pos_discount_input")
                    )
                    if (isCashierCapped) {
                        Text(
                            text = if (exceedsLimit) {
                                "Cashier limit exceeded! Max allowed: ${formatPkr(maxAllowedAmount)} (10%)."
                            } else {
                                "Cashier role limit: up to 10% (${formatPkr(maxAllowedAmount)} max)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (exceedsLimit) ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !exceedsLimit,
                    onClick = {
                        val safeDisc = if (isCashierCapped) enteredDisc.coerceAtMost(maxAllowedAmount) else enteredDisc
                        viewModel.setCartDiscount(safeDisc)
                        showDiscountDialog = false
                    },
                    modifier = Modifier.testTag("pos_discount_apply_button")
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscountDialog = false }) { Text("Cancel") }
            }
        )
    }
    if (showHoldDialog) {
        var label by remember { mutableStateOf(state.cartCustomerName.ifBlank { "Held Bill" }) }
        AlertDialog(
            onDismissRequest = { showHoldDialog = false },
            title = { Text("Hold Current Bill") },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Bill label / Customer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.holdCurrentBill(label.ifBlank { "Held Bill" })
                    showHoldDialog = false
                }) { Text("Hold Bill") }
            },
            dismissButton = {
                TextButton(onClick = { showHoldDialog = false }) { Text("Cancel") }
            }
        )
    }
    if (showHeldBillsDialog) {
        HeldBillsDialog(
            heldBills = state.heldBills,
            onDismiss = { showHeldBillsDialog = false },
            onDelete = { viewModel.deleteHeldBill(it) },
            onResume = { bill ->
                showHeldBillsDialog = false
                if (state.cart.isNotEmpty()) {
                    pendingResumeBill = bill
                } else {
                    viewModel.resumeHeldBill(bill)
                    activeTab = 1
                }
            }
        )
    }

    if (showOfflineQueueDialog) {
        OfflineSalesQueueDialog(
            pendingSales = state.offlineSales,
            isOnline = state.isOnline,
            syncing = state.offlineSyncing,
            onSyncNow = { viewModel.syncOfflineSales(autoTriggered = false) },
            onReviewConflict = { pending ->
                val found = state.offlineConflicts.firstOrNull { it.pendingSale.idempotencyKey == pending.idempotencyKey }
                manualConflictReview = found ?: OfflineSaleConflict(
                    pendingSale = pending,
                    stockConflicts = emptyList(),
                    message = pending.lastError.ifBlank { "Stock changed before sync. Review quantities or force sync." }
                )
            },
            onDelete = { viewModel.deleteOfflineSale(it) },
            onDismiss = { showOfflineQueueDialog = false }
        )
    }

    val activeConflict = manualConflictReview ?: state.offlineConflicts.firstOrNull()
    activeConflict?.let { conflict ->
        OfflineSaleConflictDialog(
            conflict = conflict,
            syncing = state.offlineSyncing,
            onAdjustQty = { updatedItems ->
                viewModel.adjustOfflineSaleQty(conflict.pendingSale.idempotencyKey, updatedItems)
                manualConflictReview = null
            },
            onForceSync = {
                viewModel.forceSyncOfflineSale(conflict.pendingSale.idempotencyKey)
                manualConflictReview = null
            },
            onDiscard = {
                viewModel.deleteOfflineSale(conflict.pendingSale.idempotencyKey)
                manualConflictReview = null
            },
            onLater = {
                manualConflictReview = null
                viewModel.dismissOfflineConflicts()
            }
        )
    }

    pendingResumeBill?.let { billToResume ->
        AlertDialog(
            onDismissRequest = { pendingResumeBill = null },
            title = { Text("Current Bill Has Items") },
            text = {
                Text(
                    "Do you want to hold your current bill (${state.cart.size} items) before resuming \"${billToResume.label}\", or replace it?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    onClick = {
                        viewModel.holdCurrentAndResumeBill(state.cartCustomerName.ifBlank { "Parked Bill" }, billToResume)
                        pendingResumeBill = null
                        activeTab = 1
                    }
                ) { Text("Hold Current & Resume") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        viewModel.resumeHeldBill(billToResume)
                        pendingResumeBill = null
                        activeTab = 1
                    }) { Text("Replace", color = ErrorRed) }
                    TextButton(onClick = { pendingResumeBill = null }) { Text("Cancel") }
                }
            }
        )
    }

    expiredWarningProduct?.let { prod ->
        AlertDialog(
            onDismissRequest = { expiredWarningProduct = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = ErrorRed)
                    Text("Expired Product Alert")
                }
            },
            text = {
                Text(
                    "${prod.name} expired on ${prod.expiryDate}" +
                        (if (prod.batchNumber.isNotBlank()) " (Batch ${prod.batchNumber})" else "") +
                        ". Are you sure you still want to add it to the bill?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed),
                    onClick = {
                        viewModel.addToCart(prod)
                        expiredWarningProduct = null
                    }
                ) { Text("Add Anyway") }
            },
            dismissButton = {
                TextButton(onClick = { expiredWarningProduct = null }) { Text("Cancel") }
            }
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Scan to Bill",
            subtitle = "Point camera at product barcode to add to bill",
            allowBatchMode = true,
            onDismiss = { showScanner = false },
            onPayloadScanned = { payload, isBatch ->
                when (payload) {
                    is ParsedScanPayload.ProductBarcode -> {
                        val matched = state.products.firstOrNull {
                            it.active && (it.barcode.equals(payload.code, ignoreCase = true) ||
                                it.sku.equals(payload.code, ignoreCase = true))
                        }
                        if (matched != null) {
                            handleAddProduct(matched, true)
                            if (!isBatch) showScanner = false
                        } else {
                            SoundFxManager.playError(context)
                            showScanner = false
                            unknownBarcode = payload.code
                        }
                    }
                    is ParsedScanPayload.StructuredProductQr -> {
                        val matched = state.products.firstOrNull {
                            it.active && (it.barcode.equals(payload.code, ignoreCase = true) ||
                                (payload.sku.isNotBlank() && it.sku.equals(payload.sku, ignoreCase = true)) ||
                                it.sku.equals(payload.code, ignoreCase = true))
                        }
                        if (matched != null) {
                            handleAddProduct(matched, true)
                            if (!isBatch) showScanner = false
                            val extra = listOfNotNull(
                                payload.batchNumber.takeIf { it.isNotBlank() }?.let { "Batch $it" },
                                payload.expiryDate.takeIf { it.isNotBlank() }?.let { "Exp $it" }
                            ).joinToString(" • ")
                            if (extra.isNotBlank() && !isBatch) {
                                posScannerNotice = "QR Batch Info" to "${matched.name}\n$extra"
                            }
                        } else {
                            SoundFxManager.playError(context)
                            showScanner = false
                            unknownBarcode = payload.code
                        }
                    }
                    is ParsedScanPayload.StockTransferSlip -> {
                        showScanner = false
                        posScannerNotice = "Stock Transfer Slip (${payload.slipId})" to buildString {
                            append(payload.itemsSummary)
                            if (payload.fromBranch.isNotBlank() || payload.toBranch.isNotBlank()) {
                                append("\n${payload.fromBranch.ifBlank { "Source" }} → ${payload.toBranch.ifBlank { "Destination" }}")
                            }
                        }
                    }
                    is ParsedScanPayload.PaymentOrUrl -> {
                        posScannerNotice = payload.kind to payload.summary
                    }
                    is ParsedScanPayload.UnknownQr -> {
                        posScannerNotice = "Non-Product QR" to "Not searched as a SKU: ${payload.summary}"
                    }
                }
            },
            onBarcodeScanned = { code, isBatch ->
                val matched = state.products.firstOrNull {
                    it.active && (it.barcode.equals(code, ignoreCase = true) || it.sku.equals(code, ignoreCase = true))
                }
                if (matched != null) {
                    handleAddProduct(matched, true)
                    if (!isBatch) {
                        showScanner = false
                    }
                } else {
                    SoundFxManager.playError(context)
                    showScanner = false
                    unknownBarcode = code
                }
            }
        )
    }

    posScannerNotice?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { posScannerNotice = null },
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { posScannerNotice = null }) { Text("OK") }
            }
        )
    }

    unknownBarcode?.let { code ->
        AlertDialog(
            onDismissRequest = { unknownBarcode = null },
            title = { Text("Barcode Not Found") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "No active product matched this barcode:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LightTeal,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = code,
                            style = MonoCodeStyle,
                            color = PrimaryTeal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Text(
                        "You can add it as a new product right now or search manually.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        unknownBarcode = null
                        quickCreateBarcode = code
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.testTag("pos_unknown_add_product_button")
                ) {
                    Text("Add Product")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        query = code
                        unknownBarcode = null
                    }
                ) {
                    Text("Search")
                }
            }
        )
    }

    if (quickCreateBarcode != null && biz != null) {
        val codeToCreate = quickCreateBarcode.orEmpty()
        ProductEditorDialog(
            business = biz,
            existing = null,
            busy = state.busy,
            initialBarcode = codeToCreate,
            onDismiss = { quickCreateBarcode = null },
            onSave = { name, sku, barcode, category, unit, cost, retail, ws, stock, minStock, variant, batch, expiry, imei ->
                viewModel.saveProduct(
                    existingId = null,
                    name = name,
                    sku = sku,
                    barcode = barcode,
                    category = category,
                    unit = unit,
                    purchasePrice = cost,
                    retailPrice = retail,
                    wholesalePrice = ws,
                    openingStock = stock,
                    minStock = minStock,
                    variantInfo = variant,
                    batchNumber = batch,
                    expiryDate = expiry,
                    imeiOrSerial = imei,
                    onDone = {
                        SoundFxManager.playAddTick(context)
                        quickCreateBarcode = null
                    }
                )
            }
        )
    }

    editingCartItem?.let { item ->
        EditCartQtyDialog(
            item = item,
            allowNegativeStock = allowNeg,
            onDismiss = { editingCartItem = null },
            onSave = { newQty ->
                if (newQty <= 0.0) {
                    SoundFxManager.playRemoveTick(context)
                } else {
                    SoundFxManager.playAddTick(context)
                }
                viewModel.setCartItemQty(item.productId, newQty)
                editingCartItem = null
            }
        )
    }
}

@Composable
private fun EditCartQtyDialog(
    item: CartItem,
    allowNegativeStock: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    var qtyText by remember(item.productId) { mutableStateOf(formatQty(item.qty)) }
    val parsed = qtyText.toDoubleOrNull() ?: 0.0
    val quickValues = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Quantity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${formatPkr(item.activePrice)} / ${item.unit}" +
                        if (!allowNegativeStock) " • Stock: ${formatQty(item.availableStock)}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity (${item.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_edit_qty_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickValues) { v ->
                        FilterChip(
                            selected = parsed == v,
                            onClick = { qtyText = formatQty(v) },
                            label = { Text(formatQty(v)) }
                        )
                    }
                }
                if (parsed > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LightTeal,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Line Total", style = MaterialTheme.typography.labelMedium, color = PrimaryTeal)
                            Text(
                                formatPkr(parsed * item.activePrice),
                                style = MaterialTheme.typography.labelLarge,
                                color = PrimaryTeal,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsed.coerceAtLeast(0.0)) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.testTag("pos_edit_qty_save")
            ) {
                Text(if (parsed <= 0.0) "Remove" else "Update")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onSave(0.0) },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                ) {
                    Text("Remove Item")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun PosProductRow(
    product: Product,
    wholesaleMode: Boolean,
    expiryDaysLeft: Int? = null,
    inCartQty: Double,
    onAdd: () -> Unit,
    onInc: () -> Unit,
    onDec: () -> Unit
) {
    val usingWs = wholesaleMode && product.wholesalePrice > 0
    val activePrice = if (usingWs) product.wholesalePrice else product.retailPrice
    val (statusText, tone, _) = stockTone(product.stockQty, product.minStock)
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        containerColor = if (inCartQty > 0) LightTeal.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.90f),
        accentBorder = if (inCartQty > 0) PrimaryTeal.copy(alpha = 0.55f) else PrimaryTeal.copy(alpha = 0.14f),
        shadowElevation = if (inCartQty > 0) 4.dp else 2.dp,
        onClick = onAdd,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        product.variantInfo.takeIf { it.isNotBlank() },
                        product.sku.takeIf { it.isNotBlank() },
                        "${formatQty(product.stockQty)} ${product.unit}"
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = formatPkr(activePrice),
                        style = MaterialTheme.typography.titleMedium,
                        color = PrimaryTeal
                    )
                    if (usingWs) {
                        GlassPill("WS", tone = BadgeTone.NEUTRAL)
                    } else if (product.wholesalePrice > 0.0) {
                        Text(
                            "WS ${formatPkr(product.wholesalePrice)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassPill(text = statusText, tone = tone)
                    if (expiryDaysLeft != null) {
                        GlassPill(
                            text = if (expiryDaysLeft < 0) "EXP" else "${expiryDaysLeft}d",
                            tone = if (expiryDaysLeft < 0) BadgeTone.ERROR else BadgeTone.WARNING
                        )
                    }
                }
            }
            if (inCartQty > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    IconButton(onClick = onDec) {
                        Icon(Icons.Filled.Remove, contentDescription = "Remove one", tint = PrimaryTeal)
                    }
                    Text(formatQty(inCartQty), style = MonoCodeStyle, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onInc) {
                        Icon(Icons.Filled.Add, contentDescription = "Add one", tint = PrimaryTeal)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PrimaryTeal,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClick = onAdd)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = "Add ${product.name}", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SummaryLine(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = if (bold) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

@Composable
private fun CustomerPickerDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onSelect: (id: String, name: String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Customer") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LightTeal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect("", "Walk-in Customer") }
                    ) {
                        Text(
                            text = "Walk-in Customer (Cash Sale)",
                            style = MaterialTheme.typography.titleMedium,
                            color = PrimaryTeal,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                items(state.customers, key = { it.id }) { c ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(c.id, c.name) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium)
                                if (c.phone.isNotBlank()) {
                                    Text(c.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                text = formatPkr(c.currentBalance),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (c.currentBalance > 0) MaterialTheme.colorScheme.error else SuccessGreen
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun HeldBillsDialog(
    heldBills: List<HeldBill>,
    onDismiss: () -> Unit,
    onDelete: (HeldBill) -> Unit,
    onResume: (HeldBill) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var pendingDeleteBill by remember { mutableStateOf<HeldBill?>(null) }
    val filtered = remember(heldBills, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) heldBills
        else heldBills.filter { b ->
            b.label.lowercase().contains(q) ||
                b.customerName.lowercase().contains(q) ||
                b.items.any { it.name.lowercase().contains(q) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Parked / Held Bills (${heldBills.size})") },
        text = {
            if (heldBills.isEmpty()) {
                Text("No parked bills right now.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (heldBills.size > 2) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search parked bill or item...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (search.isNotEmpty()) {
                                    IconButton(onClick = { search = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("held_bills_search_input")
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { bill ->
                            val total = bill.items.sumOf { it.lineTotal }
                            val preview = bill.items.take(2).joinToString(", ") { "${formatQty(it.qty)}x ${it.name}" }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onResume(bill) }
                                    .testTag("held_bill_card_${bill.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(bill.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            if (bill.wholesaleApplied) GlassPill("WS", tone = BadgeTone.NEUTRAL)
                                        }
                                        Text(
                                            "${bill.items.size} items • ${bill.customerName} • ${formatTimestampTime(bill.createdAt?.toDate())}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (preview.isNotBlank()) {
                                            Text(preview, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(formatPkr(total), style = MaterialTheme.typography.titleMedium, color = PrimaryTeal, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteBill = bill },
                                        modifier = Modifier.testTag("delete_held_bill_${bill.id}")
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Discard held bill",
                                            tint = ErrorRed
                                        )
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

    pendingDeleteBill?.let { bill ->
        ConfirmActionDialog(
            title = "Delete Held Bill?",
            message = "Discard held bill \"${bill.label}\" for ${bill.customerName} (${bill.items.size} items)?",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            confirmTestTag = "confirm_delete_held_bill",
            dismissTestTag = "cancel_delete_held_bill",
            onConfirm = {
                onDelete(bill)
                pendingDeleteBill = null
            },
            onDismiss = { pendingDeleteBill = null }
        )
    }
}

@Composable
internal fun OfflineSalesQueueDialog(
    pendingSales: List<PendingOfflineSale>,
    isOnline: Boolean,
    syncing: Boolean,
    onSyncNow: () -> Unit,
    onReviewConflict: ((PendingOfflineSale) -> Unit)? = null,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingDeleteSale by remember { mutableStateOf<PendingOfflineSale?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (isOnline) Icons.Filled.CloudUpload else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = if (isOnline) PrimaryTeal else ErrorRed
                )
                Text("Offline Billing Queue (${pendingSales.size})")
            }
        },
        text = {
            if (pendingSales.isEmpty()) {
                Text(
                    if (isOnline) "All bills are synced with cloud." else "You are offline. Any new checkout will safely queue here and auto-sync when internet returns.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isOnline) "Internet connected! Tap Sync Now to upload queued bills safely (no duplicates)."
                        else "Saved locally on device. Auto-sync will run as soon as internet returns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pendingSales, key = { it.idempotencyKey }) { sale ->
                            val isConflict = sale.conflictReason == "STOCK_CONFLICT"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isConflict) Color(0xFFFFECEA) else Color(0xFFFFF4E1),
                                border = BorderStroke(1.dp, (if (isConflict) ErrorRed else WarningAmber).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                "${sale.customerName} • ${formatPkr(sale.grandTotal)}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "${sale.items.size} items • ${sale.paymentMethod} • ${formatTimestampTime(Date(sale.createdAtMillis))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (sale.lastError.isNotBlank()) {
                                                Text(sale.lastError, style = MaterialTheme.typography.labelSmall, color = ErrorRed, maxLines = 2)
                                            }
                                        }
                                        IconButton(
                                            onClick = { pendingDeleteSale = sale },
                                            modifier = Modifier.testTag("offline_sale_delete_${sale.idempotencyKey}")
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove pending bill", tint = ErrorRed)
                                        }
                                    }
                                    if (isConflict && onReviewConflict != null) {
                                        OutlinedButton(
                                            onClick = { onReviewConflict(sale) },
                                            border = BorderStroke(1.dp, ErrorRed),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .padding(top = 6.dp, end = 8.dp)
                                                .heightIn(min = 48.dp)
                                                .testTag("offline_sale_review_${sale.idempotencyKey}")
                                        ) {
                                            Text("Review / Resolve Conflict", color = ErrorRed, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (pendingSales.isNotEmpty()) {
                Button(
                    enabled = isOnline && !syncing,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("offline_queue_sync_button")
                ) {
                    Text(if (syncing) "Syncing..." else "Sync Now")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    pendingDeleteSale?.let { sale ->
        ConfirmActionDialog(
            title = "Delete Pending Bill?",
            message = "Remove unsynced offline bill for ${sale.customerName} (${formatPkr(sale.grandTotal)})? This bill will NOT be uploaded.",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            confirmTestTag = "confirm_delete_offline_sale",
            dismissTestTag = "cancel_delete_offline_sale",
            onConfirm = {
                onDelete(sale.idempotencyKey)
                pendingDeleteSale = null
            },
            onDismiss = { pendingDeleteSale = null }
        )
    }
}

@Composable
private fun OfflineSaleConflictDialog(
    conflict: OfflineSaleConflict,
    syncing: Boolean,
    onAdjustQty: (List<SaleLineItem>) -> Unit,
    onForceSync: () -> Unit,
    onDiscard: () -> Unit,
    onLater: () -> Unit
) {
    val sale = conflict.pendingSale
    var adjusting by remember(sale.idempotencyKey) { mutableStateOf(false) }
    var editedItems by remember(sale.idempotencyKey) { mutableStateOf(sale.items) }
    var confirmDiscard by remember(sale.idempotencyKey) { mutableStateOf(false) }

    val conflictByProduct = remember(conflict.stockConflicts) {
        conflict.stockConflicts.associateBy { it.productId }
    }

    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = ErrorRed)
                Text("Offline Stock Conflict", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${sale.customerName} • ${formatPkr(sale.grandTotal)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (adjusting) "Adjust item quantities to match available stock, then tap Save & Retry."
                    else conflict.message.ifBlank { "One or more items ran out of stock before this offline bill synced." },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 260.dp)
                ) {
                    items(editedItems, key = { it.productId }) { item ->
                        val sc = conflictByProduct[item.productId]
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sc != null) Color(0xFFFFECEA) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, if (sc != null) ErrorRed.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                if (sc != null) {
                                    Text(
                                        "Requested: ${formatQty(sc.requestedQty)} • Available: ${formatQty(sc.availableQty)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ErrorRed
                                    )
                                }
                                if (adjusting) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val nextQty = (item.qty - 1.0).coerceAtLeast(0.0)
                                                editedItems = editedItems.map { line ->
                                                    if (line.productId == item.productId) {
                                                        line.copy(qty = nextQty, lineTotal = (line.unitPrice * nextQty - line.itemDiscount).coerceAtLeast(0.0))
                                                    } else line
                                                }
                                            },
                                            modifier = Modifier.testTag("conflict_dec_${item.productId}")
                                        ) { Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity") }
                                        Text(formatQty(item.qty), style = MonoCodeStyle, fontWeight = FontWeight.Bold)
                                        IconButton(
                                            onClick = {
                                                val nextQty = item.qty + 1.0
                                                editedItems = editedItems.map { line ->
                                                    if (line.productId == item.productId) {
                                                        line.copy(qty = nextQty, lineTotal = (line.unitPrice * nextQty - line.itemDiscount).coerceAtLeast(0.0))
                                                    } else line
                                                }
                                            },
                                            modifier = Modifier.testTag("conflict_inc_${item.productId}")
                                        ) { Icon(Icons.Filled.Add, contentDescription = "Increase quantity") }
                                        Spacer(Modifier.weight(1f))
                                        if (sc != null && sc.availableQty >= 0.0) {
                                            TextButton(
                                                onClick = {
                                                    val capped = sc.availableQty.coerceAtLeast(0.0)
                                                    editedItems = editedItems.map { line ->
                                                        if (line.productId == item.productId) {
                                                            line.copy(qty = capped, lineTotal = (line.unitPrice * capped - line.itemDiscount).coerceAtLeast(0.0))
                                                        } else line
                                                    }
                                                }
                                            ) { Text("Set ${formatQty(sc.availableQty.coerceAtLeast(0.0))}", style = MaterialTheme.typography.labelSmall) }
                                        }
                                    }
                                } else {
                                    Text(
                                        "${formatQty(item.qty)} ${item.unit} × ${formatPkr(item.unitPrice)} = ${formatPkr(item.lineTotal)}",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                if (adjusting) {
                    val kept = editedItems.filter { it.qty > 0.0 }
                    Button(
                        enabled = !syncing && kept.isNotEmpty(),
                        onClick = { onAdjustQty(kept) },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        modifier = Modifier.testTag("conflict_save_adjust_button")
                    ) { Text("Save & Retry") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { adjusting = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("conflict_adjust_button")
                        ) { Text("Adjust Qty") }
                        Button(
                            enabled = !syncing,
                            onClick = onForceSync,
                            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = Color.White),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("conflict_force_sync_button")
                        ) { Text("Force Sync") }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { confirmDiscard = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                ) { Text("Discard") }
                TextButton(onClick = onLater) { Text("Later") }
            }
        }
    )

    if (confirmDiscard) {
        ConfirmActionDialog(
            title = "Discard Offline Bill?",
            message = "Permanently remove this offline bill for ${sale.customerName} (${formatPkr(sale.grandTotal)})?",
            confirmLabel = "Discard",
            dismissLabel = "Cancel",
            confirmTestTag = "confirm_discard_conflict_sale",
            dismissTestTag = "cancel_discard_conflict_sale",
            onConfirm = {
                confirmDiscard = false
                onDiscard()
            },
            onDismiss = { confirmDiscard = false }
        )
    }
}
