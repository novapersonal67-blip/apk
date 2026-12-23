package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.ShiftLockManager
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.ui.components.AmbientMeshBackground
import com.example.ui.components.AtPosNavigationRail
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.FloatingGlassDock
import com.example.ui.components.FloatingIconBox
import com.example.ui.components.ShiftPinLockOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BusinessPickerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesFinanceScreen
import com.example.ui.screens.KhataScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.PurchasesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsStaffScreen
import com.example.ui.screens.SubscriptionScreen
import com.example.ui.screens.SuperAdminScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.screens.WarrantyScreen
import com.example.ui.state.AppScreen
import com.example.ui.state.AppViewModel
import com.example.ui.theme.AtPosTheme
import com.example.ui.theme.PrimaryTeal
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Initialize Firebase App Check BEFORE setContent or any ViewModel / Firebase AI Logic call.
        configureAppCheck(this, intent)

        setContent {
            AtPosTheme {
                AtPosRootApp()
            }
        }
    }
}

@Composable
private fun AtPosRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(uid = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedShell(uid: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val viewModel: AppViewModel = viewModel(
        key = uid,
        factory = AppViewModel.factory(context)
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shiftState by ShiftLockManager.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.profile?.displayName, state.isSuperAdmin) {
        if (!state.isSuperAdmin) {
            ShiftLockManager.load(
                context,
                state.profile?.displayName?.ifBlank { "Owner" } ?: "Owner"
            )
        }
    }

    LaunchedEffect(state.bannerMessage) {
        if (state.bannerMessage != null) {
            delay(3500)
            viewModel.clearBanner()
        }
    }

    var posCheckoutFocused by remember { mutableStateOf(false) }

    val showPrimaryNav = !posCheckoutFocused && state.currentScreen in setOf(
        AppScreen.Home,
        AppScreen.Pos,
        AppScreen.Products,
        AppScreen.Reports,
        AppScreen.More
    )

    var showSignOutConfirm by remember { mutableStateOf(false) }

    val handleSignOut: () -> Unit = {
        showSignOutConfirm = true
    }

    if (!showPrimaryNav &&
        state.currentScreen !is AppScreen.Loading &&
        state.currentScreen !is AppScreen.Onboarding &&
        !(state.isSuperAdmin && state.currentScreen is AppScreen.SuperAdmin)
    ) {
        BackHandler { viewModel.navigateBack() }
    }

    val cartBadgeCount = remember(state.cart) {
        state.cart.sumOf { it.qty }.toInt()
    }

    AmbientMeshBackground {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val useRail = maxWidth >= 600.dp && showPrimaryNav

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                AtPosNavigationRail(
                    currentScreen = state.currentScreen,
                    cartBadgeCount = cartBadgeCount,
                    onSelect = { viewModel.navigateTo(it, clearStack = true) }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = state.currentScreen,
                        transitionSpec = {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.985f)) togetherWith
                                fadeOut(tween(140, easing = FastOutSlowInEasing))
                        },
                        label = "screen_transition"
                    ) { targetScreen ->
                        when (targetScreen) {
                            AppScreen.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shadowElevation = 2.dp,
                                        modifier = Modifier.size(76.dp)
                                    ) {
                                        FloatingIconBox(modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                Icons.Filled.PointOfSale,
                                                contentDescription = null,
                                                tint = PrimaryTeal,
                                                modifier = Modifier.size(36.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(18.dp))
                                    CircularProgressIndicator(
                                        color = PrimaryTeal,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = "Loading AT POS TRADER...",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Syncing your store securely",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                        AppScreen.Onboarding -> OnboardingScreen(
                            busy = state.busy,
                            canGoBack = state.memberships.isNotEmpty(),
                            onBack = { viewModel.navigateBack() },
                            onCreateBusiness = { name, type, phone, addr, city, cur, taxOn, taxRate, footer, refCode ->
                                viewModel.createBusiness(name, type, phone, addr, city, cur, taxOn, taxRate, footer, refCode)
                            }
                        )

                        AppScreen.BusinessPicker -> BusinessPickerScreen(
                            memberships = state.memberships,
                            activeBusinessId = state.activeBusiness?.id,
                            onSelectBusiness = { viewModel.selectBusiness(it) },
                            onCreateNewBusiness = { viewModel.navigateTo(AppScreen.Onboarding) },
                            onSignOut = handleSignOut
                        )

                        AppScreen.Home -> DashboardScreen(
                            state = state,
                            onNavigate = { viewModel.navigateTo(it) },
                            onSmartReorder = {
                                val allowed = state.platformConfig.isFeatureEnabled(
                                    state.activeBusiness,
                                    com.example.data.model.PlatformFeatures.SMART_REORDER
                                )
                                if (allowed) viewModel.navigateToSmartReorder()
                                else viewModel.notifyFeatureLockedAndUpgrade("Smart Reorder")
                            },
                            onDismissAnnouncement = { viewModel.dismissAnnouncement(it) },
                            onSyncOfflineSales = { viewModel.syncOfflineSales(autoTriggered = false) },
                            onDeleteOfflineSale = { viewModel.deleteOfflineSale(it) },
                            onFeatureLocked = { viewModel.notifyFeatureLockedAndUpgrade(it) }
                        )

                        AppScreen.Pos -> PosScreen(
                            state = state,
                            viewModel = viewModel,
                            onCheckoutFocusChanged = { posCheckoutFocused = it }
                        )

                        AppScreen.Products -> ProductsScreen(
                            state = state,
                            viewModel = viewModel
                        )

                        AppScreen.Reports -> ReportsScreen(
                            state = state,
                            viewModel = viewModel
                        )

                        AppScreen.More -> MoreScreen(
                            state = state,
                            onNavigate = { viewModel.navigateTo(it) },
                            onSignOut = handleSignOut,
                            onFeatureLocked = { viewModel.notifyFeatureLockedAndUpgrade(it) }
                        )

                        AppScreen.Khata -> KhataScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.Purchases -> PurchasesScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.Expenses -> ExpensesFinanceScreen(
                            state = state,
                            viewModel = viewModel,
                            initialTab = 0,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.Documents -> ExpensesFinanceScreen(
                            state = state,
                            viewModel = viewModel,
                            initialTab = 2,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.Warranty -> WarrantyScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.StaffSettings -> SettingsStaffScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.Subscription -> SubscriptionScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.Support -> SupportScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )

                        AppScreen.SuperAdmin -> SuperAdminScreen(
                            state = state,
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() },
                            onSignOut = handleSignOut
                        )
                    }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.bannerMessage != null,
                        enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { -it / 2 },
                        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 2 },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 86.dp)
                    ) {
                        FeedbackBanner(
                            message = state.bannerMessage.orEmpty(),
                            isError = state.bannerIsError,
                            onDismiss = { viewModel.clearBanner() }
                        )
                    }
                }

                if (showPrimaryNav && !useRail) {
                    FloatingGlassDock(
                        currentScreen = state.currentScreen,
                        cartBadgeCount = cartBadgeCount,
                        onSelect = { viewModel.navigateTo(it, clearStack = true) },
                        onCenterLongPress = { viewModel.navigateTo(AppScreen.Pos, clearStack = true) },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
    }

    if (state.initialized && !state.isSuperAdmin && state.platformConfig.maintenanceEnabled) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize().testTag("maintenance_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.Build,
                    contentDescription = "Under Maintenance",
                    tint = PrimaryTeal,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Scheduled Maintenance",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    state.platformConfig.maintenanceMessage.ifBlank {
                        "AT POS TRADER is currently being upgraded. Your shop data is safe. Please check back shortly."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = handleSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("maintenance_sign_out")
                ) {
                    Text("Sign Out")
                }
            }
        }
    } else if (!state.isSuperAdmin && shiftState.isLocked && shiftState.pinEnabled) {
        val ownerName = state.profile?.displayName?.ifBlank { "Owner" } ?: "Owner"
        val cashiers = remember(ownerName, state.staff) {
            (listOf(ownerName) + state.staff.filter { it.active }.map { it.name }).distinct()
        }
        ShiftPinLockOverlay(
            businessName = state.activeBusiness?.name ?: "AT POS TRADER",
            cashierOptions = cashiers,
            activeCashier = shiftState.activeCashierName
        )
    }

    if (showSignOutConfirm) {
        val accountLabel = state.profile?.email?.ifBlank { "your account" } ?: "your account"
        ConfirmActionDialog(
            title = "Sign Out?",
            message = "Are you sure you want to sign out of $accountLabel? Any unsynced offline bills stay safely on this device.",
            confirmLabel = "Sign Out",
            dismissLabel = "Cancel",
            icon = Icons.AutoMirrored.Filled.Logout,
            isDestructive = true,
            confirmTestTag = "confirm_sign_out_button",
            dismissTestTag = "cancel_sign_out_button",
            onConfirm = {
                showSignOutConfirm = false
                viewModel.stopListeners()
                signOutUser(credentialManager, scope)
            },
            onDismiss = { showSignOutConfirm = false }
        )
    }
}
