package com.example.ui.state

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.OfflineSalesQueue
import com.example.core.PendingOfflineSale
import com.example.core.currentMonthKey
import com.example.core.formatPkr
import com.example.core.friendlyErrorMessage
import com.example.core.todayDayKey
import com.example.data.model.AdminAuditLog
import com.example.data.model.AuditLog
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.BusinessDocument
import com.example.data.model.CashClosing
import com.example.data.model.CashShift
import com.example.data.model.Customer
import com.example.data.model.Expense
import com.example.data.model.FinanceAccount
import com.example.data.model.HeldBill
import com.example.data.model.LedgerEntry
import com.example.data.model.PlatformConfig
import com.example.data.model.Product
import com.example.data.model.PromoCoupon
import com.example.data.model.Purchase
import com.example.data.model.PurchaseLineItem
import com.example.data.model.RecurringBill
import com.example.data.model.Sale
import com.example.data.model.SaleLineItem
import com.example.data.model.StaffMember
import com.example.data.model.StockMovement
import com.example.data.model.SubscriptionPayment
import com.example.data.model.Supplier
import com.example.data.model.SupportTicket
import com.example.data.model.UserMembership
import com.example.data.model.UserProfile
import com.example.data.model.WarrantyRecord
import com.example.data.repository.BusinessRepository
import com.example.data.repository.CatalogRepository
import com.example.data.repository.FinanceRepository
import com.example.data.repository.InsufficientStockConflictException
import com.example.data.repository.StockConflictItem
import com.example.data.repository.TradingRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface AppScreen {
    data object Loading : AppScreen
    data object Onboarding : AppScreen
    data object BusinessPicker : AppScreen
    data object Home : AppScreen
    data object Pos : AppScreen
    data object Products : AppScreen
    data object Reports : AppScreen
    data object More : AppScreen
    data object Khata : AppScreen
    data object Purchases : AppScreen
    data object Expenses : AppScreen
    data object Documents : AppScreen
    data object Warranty : AppScreen
    data object StaffSettings : AppScreen
    data object Subscription : AppScreen
    data object Support : AppScreen
    data object SuperAdmin : AppScreen
}

data class CartItem(
    val productId: String,
    val name: String,
    val unit: String,
    val qty: Double,
    val retailPrice: Double,
    val wholesalePrice: Double,
    val costPrice: Double,
    val availableStock: Double,
    val itemDiscount: Double = 0.0,
    val useWholesale: Boolean = false
) {
    val activePrice: Double get() = if (useWholesale && wholesalePrice > 0.0) wholesalePrice else retailPrice
    val lineTotal: Double get() = (activePrice * qty - itemDiscount).coerceAtLeast(0.0)
}

data class OfflineSaleConflict(
    val pendingSale: PendingOfflineSale,
    val stockConflicts: List<StockConflictItem>,
    val message: String
)

data class AppUiState(
    val initialized: Boolean = false,
    val profile: UserProfile? = null,
    val isSuperAdmin: Boolean = false,
    val memberships: List<UserMembership> = emptyList(),
    val activeBusiness: Business? = null,
    val currentScreen: AppScreen = AppScreen.Loading,
    val screenHistory: List<AppScreen> = emptyList(),
    val products: List<Product> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val heldBills: List<HeldBill> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
    val ledgerEntries: List<LedgerEntry> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val accounts: List<FinanceAccount> = emptyList(),
    val cashClosings: List<CashClosing> = emptyList(),
    val cashShifts: List<CashShift> = emptyList(),
    val recurringBills: List<RecurringBill> = emptyList(),
    val warrantyRecords: List<WarrantyRecord> = emptyList(),
    val openSmartReorder: Boolean = false,
    val documents: List<BusinessDocument> = emptyList(),
    val staff: List<StaffMember> = emptyList(),
    val branches: List<Branch> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val subscriptionPayments: List<SubscriptionPayment> = emptyList(),
    val supportTickets: List<SupportTicket> = emptyList(),
    // Global Platform Config & Broadcast Banner
    val platformConfig: PlatformConfig = PlatformConfig(),
    val dismissedAnnouncementKey: String = "",
    // Admin datasets
    val adminBusinesses: List<Business> = emptyList(),
    val adminPayments: List<SubscriptionPayment> = emptyList(),
    val adminTickets: List<SupportTicket> = emptyList(),
    val adminCoupons: List<PromoCoupon> = emptyList(),
    val adminAuditLogs: List<AdminAuditLog> = emptyList(),
    // POS Cart State
    val cart: List<CartItem> = emptyList(),
    val cartWholesaleEnabled: Boolean = false,
    val cartCustomerId: String = "",
    val cartCustomerName: String = "Walk-in Customer",
    val cartDiscount: Double = 0.0,
    val cartNotes: String = "",
    val cartIdempotencyKey: String = UUID.randomUUID().toString(),
    val lastCompletedSale: Sale? = null,
    // Offline Billing Queue
    val offlineSales: List<PendingOfflineSale> = emptyList(),
    val offlineConflicts: List<OfflineSaleConflict> = emptyList(),
    val offlineSyncing: Boolean = false,
    val isOnline: Boolean = true,
    // Feedback & busy flags
    val busy: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
) {
    val activeMemberRole: String
        get() {
            val biz = activeBusiness ?: return "OWNER"
            val uid = profile?.userId.orEmpty()
            if (isSuperAdmin || (uid.isNotBlank() && biz.ownerId == uid)) return "OWNER"
            val memberRole = memberships.firstOrNull { it.businessId == biz.id }?.memberRole
            return memberRole?.uppercase()?.ifBlank { "CASHIER" } ?: "CASHIER"
        }

    val canDelete: Boolean
        get() {
            if (isSuperAdmin) return true
            val uid = profile?.userId?.takeIf { it.isNotBlank() }
                ?: runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
            return uid.isNotBlank() && activeBusiness?.ownerId == uid
        }

    val canRefund: Boolean
        get() = activeMemberRole == "OWNER" || activeMemberRole == "MANAGER"

    val maxDiscountPercent: Double
        get() = if (activeMemberRole == "CASHIER") 10.0 else 100.0
}

class AppViewModel(
    private val appContext: Context,
    private val businessRepo: BusinessRepository,
    private val catalogRepo: CatalogRepository,
    private val tradingRepo: TradingRepository,
    private val financeRepo: FinanceRepository
) : ViewModel() {

    private val _state = MutableStateFlow(
        AppUiState(isOnline = OfflineSalesQueue.isNetworkAvailable(appContext))
    )
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var businessJobs: MutableList<Job> = mutableListOf()
    private var membershipJob: Job? = null
    private var userDataJobs: MutableList<Job> = mutableListOf()
    private var adminJobs: MutableList<Job> = mutableListOf()
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        registerNetworkMonitor()
        bootstrap()
    }

    private fun registerNetworkMonitor() {
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = !_state.value.isOnline
                    _state.update { it.copy(isOnline = true) }
                    if (wasOffline && _state.value.offlineSales.isNotEmpty() && _state.value.activeBusiness != null) {
                        syncOfflineSales(autoTriggered = true)
                    }
                }

                override fun onLost(network: Network) {
                    val onlineNow = OfflineSalesQueue.isNetworkAvailable(appContext)
                    _state.update { it.copy(isOnline = onlineNow) }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val onlineNow = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    _state.update { it.copy(isOnline = onlineNow) }
                    if (onlineNow && _state.value.offlineSales.isNotEmpty() && !_state.value.offlineSyncing && _state.value.activeBusiness != null) {
                        syncOfflineSales(autoTriggered = true)
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            connectivityManager = cm
            networkCallback = cb
        } catch (_: Exception) {
            // Keep default online=true fallback if OEM restricts network callbacks
        }
    }

    private fun extractError(error: Throwable, fallback: String): String {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        return friendlyErrorMessage(fsError ?: error, fallback)
    }

    private fun showBanner(message: String, isError: Boolean = false) {
        _state.update { it.copy(bannerMessage = message, bannerIsError = isError) }
    }

    fun clearBanner() {
        _state.update { it.copy(bannerMessage = null) }
    }

    private fun bootstrap() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val profileRes = businessRepo.ensureUserProfile()
            val isAdmin = businessRepo.checkIsSuperAdmin()
            val profile = profileRes.getOrNull()
            if (isAdmin) {
                _state.update {
                    it.copy(
                        profile = profile,
                        isSuperAdmin = true,
                        initialized = true,
                        currentScreen = AppScreen.SuperAdmin,
                        screenHistory = emptyList(),
                        busy = false
                    )
                }
                if (profileRes.isFailure) {
                    showBanner(friendlyErrorMessage(profileRes.exceptionOrNull(), "Could not load admin profile."), true)
                }
                startAdminListeners()
                refreshAdminData(forceServer = true)
                return@launch
            }
            _state.update { it.copy(profile = profile, isSuperAdmin = false, busy = false) }
            if (profileRes.isFailure) {
                showBanner(friendlyErrorMessage(profileRes.exceptionOrNull(), "Could not load profile."), true)
            }
            observeUserLevelStreams(profile?.activeBusinessId.orEmpty())
        }
    }

    private fun startAdminListeners() {
        adminJobs.forEach { it.cancel() }
        adminJobs.clear()
        adminJobs += viewModelScope.launch {
            businessRepo.adminObserveAllBusinesses()
                .catch { e -> showBanner(extractError(e, "Failed to sync businesses."), true) }
                .collect { list -> _state.update { it.copy(adminBusinesses = list) } }
        }
        adminJobs += viewModelScope.launch {
            businessRepo.adminObserveAllPayments()
                .catch { e -> showBanner(extractError(e, "Failed to sync payments."), true) }
                .collect { list -> _state.update { it.copy(adminPayments = list) } }
        }
        adminJobs += viewModelScope.launch {
            businessRepo.adminObserveAllTickets()
                .catch { e -> showBanner(extractError(e, "Failed to sync tickets."), true) }
                .collect { list -> _state.update { it.copy(adminTickets = list) } }
        }
        adminJobs += viewModelScope.launch {
            businessRepo.observePlatformConfig()
                .catch { e -> showBanner(extractError(e, "Failed to sync platform config."), true) }
                .collect { cfg -> _state.update { it.copy(platformConfig = cfg) } }
        }
        adminJobs += viewModelScope.launch {
            businessRepo.adminObservePromoCoupons()
                .catch { e -> showBanner(extractError(e, "Failed to sync promo coupons."), true) }
                .collect { list -> _state.update { it.copy(adminCoupons = list) } }
        }
        adminJobs += viewModelScope.launch {
            businessRepo.adminObserveAdminAuditLogs()
                .catch { e -> showBanner(extractError(e, "Failed to sync audit logs."), true) }
                .collect { list -> _state.update { it.copy(adminAuditLogs = list) } }
        }
    }

    private fun observeUserLevelStreams(initialActiveBizId: String) {
        membershipJob?.cancel()
        membershipJob = viewModelScope.launch {
            businessRepo.observeMemberships()
                .catch { e -> showBanner(extractError(e, "Failed to load businesses."), true) }
                .collect { memberships ->
                    val currentActiveId = _state.value.activeBusiness?.id?.ifBlank { initialActiveBizId }
                        ?: initialActiveBizId
                    _state.update { it.copy(memberships = memberships, initialized = true) }
                    when {
                        memberships.isEmpty() && _state.value.activeBusiness == null -> {
                            _state.update { it.copy(currentScreen = AppScreen.Onboarding, screenHistory = emptyList()) }
                        }
                        currentActiveId.isNotBlank() && memberships.any { it.businessId == currentActiveId } -> {
                            if (_state.value.activeBusiness?.id != currentActiveId) {
                                attachToBusiness(currentActiveId)
                            }
                        }
                        memberships.size == 1 -> {
                            val onlyId = memberships.first().businessId
                            if (_state.value.activeBusiness?.id != onlyId) {
                                attachToBusiness(onlyId)
                            }
                        }
                        else -> {
                            if (_state.value.activeBusiness == null) {
                                _state.update { it.copy(currentScreen = AppScreen.BusinessPicker) }
                            }
                        }
                    }
                }
        }

        userDataJobs.forEach { it.cancel() }
        userDataJobs.clear()
        userDataJobs += viewModelScope.launch {
            businessRepo.observeMySubscriptionPayments()
                .catch { e -> showBanner(extractError(e, "Failed to load payment history."), true) }
                .collect { list -> _state.update { it.copy(subscriptionPayments = list) } }
        }
        userDataJobs += viewModelScope.launch {
            businessRepo.observeMySupportTickets()
                .catch { e -> showBanner(extractError(e, "Failed to load tickets."), true) }
                .collect { list -> _state.update { it.copy(supportTickets = list) } }
        }
        userDataJobs += viewModelScope.launch {
            businessRepo.observePlatformConfig()
                .catch { /* keep defaults silently if config doc is not yet created */ }
                .collect { cfg -> _state.update { it.copy(platformConfig = cfg) } }
        }
    }

    fun selectBusiness(businessId: String) {
        viewModelScope.launch {
            businessRepo.setActiveBusiness(businessId)
            attachToBusiness(businessId)
        }
    }

    private fun attachToBusiness(businessId: String) {
        businessJobs.forEach { it.cancel() }
        businessJobs.clear()
        val queued = OfflineSalesQueue.loadForBusiness(appContext, businessId)
        _state.update { it.copy(offlineSales = queued) }
        if (queued.isNotEmpty() && OfflineSalesQueue.isNetworkAvailable(appContext)) {
            syncOfflineSales(autoTriggered = true)
        }

        businessJobs += viewModelScope.launch {
            businessRepo.observeBusiness(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load business."), true) }
                .collect { biz ->
                    if (biz != null) {
                        val nextScreen = if (_state.value.currentScreen is AppScreen.Loading ||
                            _state.value.currentScreen is AppScreen.Onboarding ||
                            _state.value.currentScreen is AppScreen.BusinessPicker
                        ) AppScreen.Home else _state.value.currentScreen
                        _state.update { it.copy(activeBusiness = biz, currentScreen = nextScreen) }
                    }
                }
        }
        businessJobs += viewModelScope.launch {
            catalogRepo.observeProducts(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load products."), true) }
                .collect { list -> _state.update { it.copy(products = list) } }
        }
        businessJobs += viewModelScope.launch {
            catalogRepo.observeStockMovements(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load stock movements."), true) }
                .collect { list -> _state.update { it.copy(stockMovements = list) } }
        }
        businessJobs += viewModelScope.launch {
            tradingRepo.observeCustomers(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load customers."), true) }
                .collect { list -> _state.update { it.copy(customers = list) } }
        }
        businessJobs += viewModelScope.launch {
            tradingRepo.observeSuppliers(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load suppliers."), true) }
                .collect { list -> _state.update { it.copy(suppliers = list) } }
        }
        businessJobs += viewModelScope.launch {
            tradingRepo.observeSales(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load sales."), true) }
                .collect { list -> _state.update { it.copy(sales = list) } }
        }
        businessJobs += viewModelScope.launch {
            tradingRepo.observeHeldBills(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load held bills."), true) }
                .collect { list -> _state.update { it.copy(heldBills = list) } }
        }
        businessJobs += viewModelScope.launch {
            tradingRepo.observePurchases(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load purchases."), true) }
                .collect { list -> _state.update { it.copy(purchases = list) } }
        }
        businessJobs += viewModelScope.launch {
            tradingRepo.observeLedger(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load khata ledger."), true) }
                .collect { list -> _state.update { it.copy(ledgerEntries = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeExpenses(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load expenses."), true) }
                .collect { list -> _state.update { it.copy(expenses = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeAccounts(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load accounts."), true) }
                .collect { list -> _state.update { it.copy(accounts = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeCashClosings(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load cash closings."), true) }
                .collect { list -> _state.update { it.copy(cashClosings = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeCashShifts(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load cash register shifts."), true) }
                .collect { list -> _state.update { it.copy(cashShifts = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeDocuments(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load documents."), true) }
                .collect { list -> _state.update { it.copy(documents = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeRecurringBills(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load recurring bills."), true) }
                .collect { list -> _state.update { it.copy(recurringBills = list) } }
        }
        businessJobs += viewModelScope.launch {
            financeRepo.observeWarrantyRecords(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load warranty records."), true) }
                .collect { list -> _state.update { it.copy(warrantyRecords = list) } }
        }
        businessJobs += viewModelScope.launch {
            businessRepo.observeStaff(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load staff."), true) }
                .collect { list -> _state.update { it.copy(staff = list) } }
        }
        businessJobs += viewModelScope.launch {
            businessRepo.observeBranches(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load branches."), true) }
                .collect { list -> _state.update { it.copy(branches = list) } }
        }
        businessJobs += viewModelScope.launch {
            businessRepo.observeAuditLogs(businessId)
                .catch { e -> showBanner(extractError(e, "Failed to load audit logs."), true) }
                .collect { list -> _state.update { it.copy(auditLogs = list) } }
        }
    }

    fun stopListeners() {
        membershipJob?.cancel()
        businessJobs.forEach { it.cancel() }
        businessJobs.clear()
        userDataJobs.forEach { it.cancel() }
        userDataJobs.clear()
        adminJobs.forEach { it.cancel() }
        adminJobs.clear()
    }

    // --- Navigation ---
    fun navigateTo(screen: AppScreen, clearStack: Boolean = false) {
        if (_state.value.isSuperAdmin && screen != AppScreen.SuperAdmin) {
            return
        }
        _state.update { s ->
            if (s.currentScreen == screen) return@update s
            val newHistory = if (clearStack) emptyList() else s.screenHistory + s.currentScreen
            s.copy(currentScreen = screen, screenHistory = newHistory.takeLast(12))
        }
        if (screen == AppScreen.SuperAdmin) {
            refreshAdminData(forceServer = true)
        }
    }

    fun navigateToSmartReorder() {
        _state.update { it.copy(openSmartReorder = true) }
        navigateTo(AppScreen.Purchases)
    }

    fun consumeSmartReorderFlag() {
        _state.update { it.copy(openSmartReorder = false) }
    }

    fun navigateBack(): Boolean {
        if (_state.value.isSuperAdmin) {
            return false
        }
        val hist = _state.value.screenHistory
        if (hist.isEmpty()) {
            if (_state.value.currentScreen != AppScreen.Home && _state.value.activeBusiness != null) {
                _state.update { it.copy(currentScreen = AppScreen.Home) }
                return true
            }
            return false
        }
        _state.update { it.copy(currentScreen = hist.last(), screenHistory = hist.dropLast(1)) }
        return true
    }

    // --- Onboarding ---
    fun createBusiness(
        name: String,
        businessType: String,
        phone: String,
        address: String,
        city: String,
        currency: String,
        taxEnabled: Boolean,
        taxRatePercent: Double,
        receiptFooter: String,
        referredByCode: String = ""
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val trialDays = _state.value.platformConfig.trialDays.coerceIn(1L, 90L)
            val res = businessRepo.createBusiness(
                name, businessType, phone, address, city, currency, taxEnabled, taxRatePercent, receiptFooter, trialDays, referredByCode
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess { bizId ->
                showBanner("Business created! $trialDays-day free trial activated.")
                attachToBusiness(bizId)
                _state.update { it.copy(currentScreen = AppScreen.Home, screenHistory = emptyList()) }
            }.onFailure { err ->
                showBanner(friendlyErrorMessage(err, "Failed to create business."), true)
            }
        }
    }

    fun updateBusinessSettings(
        name: String,
        phone: String,
        address: String,
        city: String,
        taxEnabled: Boolean,
        taxRatePercent: Double,
        receiptFooter: String,
        allowNegativeStock: Boolean,
        ntnOrStrn: String = ""
    ) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can edit store settings.", true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.updateBusinessSettings(
                biz.id, name, phone, address, city, taxEnabled, taxRatePercent, receiptFooter, allowNegativeStock, ntnOrStrn
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Business settings updated.") }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    // --- Products & Stock ---
    fun saveProduct(
        existingId: String? = null,
        name: String,
        sku: String,
        barcode: String,
        category: String,
        unit: String,
        purchasePrice: Double,
        retailPrice: Double,
        wholesalePrice: Double,
        openingStock: Double,
        minStock: Double,
        variantInfo: String = "",
        batchNumber: String = "",
        expiryDate: String = "",
        imeiOrSerial: String = "",
        onDone: () -> Unit = {}
    ) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = catalogRepo.saveProduct(
                business = biz,
                existingId = existingId,
                currentStockCount = _state.value.products.size,
                name = name,
                sku = sku,
                barcode = barcode,
                category = category,
                unit = unit,
                purchasePrice = purchasePrice,
                retailPrice = retailPrice,
                wholesalePrice = wholesalePrice,
                openingOrNewStock = openingStock,
                minStock = minStock,
                variantInfo = variantInfo,
                batchNumber = batchNumber,
                expiryDate = expiryDate,
                imeiOrSerial = imeiOrSerial
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                showBanner(if (existingId.isNullOrBlank()) "Product added." else "Product updated.")
                onDone()
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun adjustStock(product: Product, movementType: String, qty: Double, reason: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = catalogRepo.adjustStock(biz, product, movementType, qty, reason)
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                showBanner("Stock updated & movement logged.")
                onDone()
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    // --- POS Cart Actions ---
    fun addToCart(product: Product) {
        val biz = _state.value.activeBusiness
        val allowNeg = biz?.allowNegativeStock ?: false
        _state.update { s ->
            val idx = s.cart.indexOfFirst { it.productId == product.id }
            val updated = s.cart.toMutableList()
            if (idx >= 0) {
                val cur = updated[idx]
                val nextQty = cur.qty + 1.0
                if (nextQty > product.stockQty && !allowNeg) {
                    return@update s.copy(bannerMessage = "Only ${product.stockQty} ${product.unit} available.", bannerIsError = true)
                }
                updated[idx] = cur.copy(qty = nextQty, availableStock = product.stockQty)
            } else {
                if (product.stockQty <= 0.0 && !allowNeg) {
                    return@update s.copy(bannerMessage = "${product.name} is out of stock.", bannerIsError = true)
                }
                updated.add(
                    CartItem(
                        productId = product.id,
                        name = product.name,
                        unit = product.unit,
                        qty = 1.0,
                        retailPrice = product.retailPrice,
                        wholesalePrice = product.wholesalePrice,
                        costPrice = product.purchasePrice,
                        availableStock = product.stockQty,
                        useWholesale = s.cartWholesaleEnabled && product.wholesalePrice > 0.0
                    )
                )
            }
            s.copy(
                cart = updated,
                bannerMessage = "${product.name} added",
                bannerIsError = false
            )
        }
    }

    fun updateCartQty(productId: String, delta: Double) {
        val allowNeg = _state.value.activeBusiness?.allowNegativeStock ?: false
        _state.update { s ->
            var limitHitMessage: String? = null
            val updated = s.cart.mapNotNull { item ->
                if (item.productId != productId) return@mapNotNull item
                val nextQty = item.qty + delta
                when {
                    nextQty <= 0.0 -> null
                    nextQty > item.availableStock && !allowNeg -> {
                        limitHitMessage = "Max available stock reached (${item.availableStock})."
                        item
                    }
                    else -> item.copy(qty = nextQty)
                }
            }
            if (limitHitMessage != null) {
                s.copy(cart = updated, bannerMessage = limitHitMessage, bannerIsError = true)
            } else {
                s.copy(cart = updated)
            }
        }
    }

    fun setCartItemQty(productId: String, exactQty: Double) {
        val allowNeg = _state.value.activeBusiness?.allowNegativeStock ?: false
        _state.update { s ->
            var limitHitMessage: String? = null
            val updated = s.cart.mapNotNull { item ->
                if (item.productId != productId) return@mapNotNull item
                when {
                    exactQty <= 0.0 -> null
                    exactQty > item.availableStock && !allowNeg -> {
                        limitHitMessage = "Max available stock reached (${item.availableStock})."
                        item.copy(qty = item.availableStock)
                    }
                    else -> item.copy(qty = exactQty)
                }
            }
            if (limitHitMessage != null) {
                s.copy(cart = updated, bannerMessage = limitHitMessage, bannerIsError = true)
            } else {
                s.copy(cart = updated)
            }
        }
    }

    fun toggleCartWholesale(enabled: Boolean) {
        _state.update { s ->
            s.copy(
                cartWholesaleEnabled = enabled,
                cart = s.cart.map { it.copy(useWholesale = enabled && it.wholesalePrice > 0.0) }
            )
        }
    }

    fun toggleItemWholesale(productId: String) {
        _state.update { s ->
            s.copy(cart = s.cart.map {
                if (it.productId == productId) it.copy(useWholesale = !it.useWholesale) else it
            })
        }
    }

    fun selectCartCustomer(customerId: String, customerName: String) {
        _state.update { it.copy(cartCustomerId = customerId, cartCustomerName = customerName) }
    }

    fun setCartDiscount(discount: Double) {
        val s = _state.value
        val subtotal = s.cart.sumOf { it.lineTotal }
        val maxAllowed = if (s.activeMemberRole == "CASHIER") subtotal * 0.10 else subtotal
        val safe = discount.coerceAtLeast(0.0).coerceAtMost(maxAllowed)
        if (s.activeMemberRole == "CASHIER" && discount > maxAllowed + 0.01) {
            showBanner("Cashier discount limit is 10% (${formatPkr(maxAllowed)}).", true)
        }
        _state.update { it.copy(cartDiscount = safe) }
    }

    fun clearCart() {
        _state.update {
            it.copy(
                cart = emptyList(),
                cartCustomerId = "",
                cartCustomerName = "Walk-in Customer",
                cartDiscount = 0.0,
                cartNotes = "",
                cartIdempotencyKey = UUID.randomUUID().toString(),
                lastCompletedSale = null
            )
        }
    }

    fun dismissCompletedSale() {
        _state.update { it.copy(lastCompletedSale = null) }
    }

    fun holdCurrentBill(label: String) {
        val biz = _state.value.activeBusiness ?: return
        val s = _state.value
        if (s.cart.isEmpty()) return
        val items = s.cart.map {
            SaleLineItem(
                productId = it.productId, name = it.name, unit = it.unit, qty = it.qty,
                unitPrice = it.activePrice, costPrice = it.costPrice,
                itemDiscount = it.itemDiscount, wholesaleRateUsed = it.useWholesale, lineTotal = it.lineTotal
            )
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.holdBill(
                biz, label, s.cartCustomerId, s.cartCustomerName, items, s.cartWholesaleEnabled, s.cartDiscount
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                clearCart()
                showBanner("Bill held successfully.")
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun resumeHeldBill(bill: HeldBill) {
        val bizId = _state.value.activeBusiness?.id ?: return
        val productsMap = _state.value.products.associateBy { it.id }
        val restored = bill.items.map { item ->
            val p = productsMap[item.productId]
            CartItem(
                productId = item.productId,
                name = item.name,
                unit = item.unit,
                qty = item.qty,
                retailPrice = p?.retailPrice ?: item.unitPrice,
                wholesalePrice = p?.wholesalePrice ?: item.unitPrice,
                costPrice = p?.purchasePrice ?: item.costPrice,
                availableStock = p?.stockQty ?: 999.0,
                itemDiscount = item.itemDiscount,
                useWholesale = item.wholesaleRateUsed
            )
        }
        _state.update {
            it.copy(
                cart = restored,
                cartCustomerId = bill.customerId,
                cartCustomerName = bill.customerName.ifBlank { "Walk-in Customer" },
                cartWholesaleEnabled = bill.wholesaleApplied,
                cartDiscount = bill.discountAmount,
                cartIdempotencyKey = UUID.randomUUID().toString()
            )
        }
        viewModelScope.launch {
            tradingRepo.deleteHeldBill(bizId, bill.id)
        }
        showBanner("Resumed held bill: ${bill.label}")
    }

    fun deleteHeldBill(bill: HeldBill) {
        val bizId = _state.value.activeBusiness?.id ?: return
        viewModelScope.launch {
            tradingRepo.deleteHeldBill(bizId, bill.id)
                .onSuccess { showBanner("Discarded held bill: ${bill.label}") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not discard held bill."), true) }
        }
    }

    fun holdCurrentAndResumeBill(holdLabel: String, billToResume: HeldBill) {
        val biz = _state.value.activeBusiness ?: return
        val s = _state.value
        if (s.cart.isEmpty()) {
            resumeHeldBill(billToResume)
            return
        }
        val items = s.cart.map {
            SaleLineItem(
                productId = it.productId, name = it.name, unit = it.unit, qty = it.qty,
                unitPrice = it.activePrice, costPrice = it.costPrice,
                itemDiscount = it.itemDiscount, wholesaleRateUsed = it.useWholesale, lineTotal = it.lineTotal
            )
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.holdBill(
                biz, holdLabel, s.cartCustomerId, s.cartCustomerName, items, s.cartWholesaleEnabled, s.cartDiscount
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                resumeHeldBill(billToResume)
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun completeSale(
        paymentMethod: String,
        amountReceived: Double,
        notes: String = "",
        customerCnicOrNtn: String = ""
    ) {
        val biz = _state.value.activeBusiness ?: return
        val s = _state.value
        if (s.cart.isEmpty()) {
            showBanner("Add at least one item to the bill.", true)
            return
        }
        if (paymentMethod == "CREDIT" && s.cartCustomerId.isBlank()) {
            showBanner("Please select a Khata customer for Credit / Udhaar sales.", true)
            return
        }
        val items = s.cart.map {
            SaleLineItem(
                productId = it.productId, name = it.name, unit = it.unit, qty = it.qty,
                unitPrice = it.activePrice, costPrice = it.costPrice,
                itemDiscount = it.itemDiscount, wholesaleRateUsed = it.useWholesale, lineTotal = it.lineTotal
            )
        }
        val subtotal = items.sumOf { it.lineTotal }
        if (s.activeMemberRole == "CASHIER" && s.cartDiscount > subtotal * 0.10 + 0.01) {
            showBanner("Cashier discount limit is 10%. Lower the discount to continue.", true)
            return
        }
        val taxable = (subtotal - s.cartDiscount).coerceAtLeast(0.0)
        val taxAmount = if (biz.taxEnabled) taxable * (biz.taxRatePercent / 100.0) else 0.0
        val grandTotal = taxable + taxAmount
        val received = if (paymentMethod != "CREDIT" && amountReceived <= 0.0) grandTotal else amountReceived
        val cleanCnic = customerCnicOrNtn.trim().take(40)

        val pendingRecord = PendingOfflineSale(
            idempotencyKey = s.cartIdempotencyKey,
            businessId = biz.id,
            customerId = s.cartCustomerId,
            customerName = s.cartCustomerName,
            items = items,
            discountAmount = s.cartDiscount,
            taxAmount = taxAmount,
            paymentMethod = paymentMethod,
            amountReceivedInput = received,
            wholesaleApplied = s.cartWholesaleEnabled,
            notes = notes,
            grandTotal = grandTotal,
            createdAtMillis = System.currentTimeMillis(),
            customerCnicOrNtn = cleanCnic
        )

        if (!OfflineSalesQueue.isNetworkAvailable(appContext)) {
            val updatedQueue = OfflineSalesQueue.enqueue(appContext, pendingRecord)
            _state.update {
                it.copy(
                    offlineSales = updatedQueue,
                    isOnline = false,
                    cart = emptyList(),
                    cartCustomerId = "",
                    cartCustomerName = "Walk-in Customer",
                    cartDiscount = 0.0,
                    cartIdempotencyKey = UUID.randomUUID().toString(),
                    lastCompletedSale = pendingRecord.toSyntheticSale(),
                    bannerMessage = "Offline saved! Net aate hi auto-sync hoga.",
                    bannerIsError = false
                )
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.completeSaleCheckout(
                business = biz,
                customerId = s.cartCustomerId,
                customerName = s.cartCustomerName,
                customerCnicOrNtn = cleanCnic,
                items = items,
                discountAmount = s.cartDiscount,
                taxAmount = taxAmount,
                paymentMethod = paymentMethod,
                amountReceivedInput = received,
                wholesaleApplied = s.cartWholesaleEnabled,
                notes = notes,
                idempotencyKey = s.cartIdempotencyKey,
                callerRole = s.activeMemberRole
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess { sale ->
                _state.update {
                    it.copy(
                        cart = emptyList(),
                        cartCustomerId = "",
                        cartCustomerName = "Walk-in Customer",
                        cartDiscount = 0.0,
                        cartIdempotencyKey = UUID.randomUUID().toString(),
                        lastCompletedSale = sale,
                        bannerMessage = "Sale ${sale.invoiceNumber} completed!",
                        bannerIsError = false
                    )
                }
            }.onFailure { err ->
                if (OfflineSalesQueue.isTransientNetworkError(err)) {
                    val saved = pendingRecord.copy(lastError = "Waiting for internet")
                    val updatedQueue = OfflineSalesQueue.enqueue(appContext, saved)
                    _state.update {
                        it.copy(
                            offlineSales = updatedQueue,
                            cart = emptyList(),
                            cartCustomerId = "",
                            cartCustomerName = "Walk-in Customer",
                            cartDiscount = 0.0,
                            cartIdempotencyKey = UUID.randomUUID().toString(),
                            lastCompletedSale = saved.toSyntheticSale(),
                            bannerMessage = "Network weak — bill offline save ho gaya, net aate hi sync hoga.",
                            bannerIsError = false
                        )
                    }
                } else {
                    showBanner(friendlyErrorMessage(err, "Checkout failed."), true)
                }
            }
        }
    }

    fun syncOfflineSales(autoTriggered: Boolean = false) {
        val biz = _state.value.activeBusiness ?: return
        if (_state.value.offlineSyncing) return
        val queue = OfflineSalesQueue.loadForBusiness(appContext, biz.id)
        if (queue.isEmpty()) {
            _state.update { it.copy(offlineSales = emptyList(), offlineConflicts = emptyList()) }
            return
        }
        if (!OfflineSalesQueue.isNetworkAvailable(appContext)) {
            if (!autoTriggered) showBanner("Internet off hai — connect hone par bills sync honge.", true)
            return
        }
        val callerRole = _state.value.activeMemberRole
        viewModelScope.launch {
            _state.update { it.copy(offlineSyncing = true) }
            var syncedCount = 0
            var failedCount = 0
            val conflicts = mutableListOf<OfflineSaleConflict>()
            for (pending in queue.sortedBy { it.createdAtMillis }) {
                val res = tradingRepo.completeSaleCheckout(
                    business = biz,
                    customerId = pending.customerId,
                    customerName = pending.customerName,
                    customerCnicOrNtn = pending.customerCnicOrNtn,
                    items = pending.items,
                    discountAmount = pending.discountAmount,
                    taxAmount = pending.taxAmount,
                    paymentMethod = pending.paymentMethod,
                    amountReceivedInput = pending.amountReceivedInput,
                    wholesaleApplied = pending.wholesaleApplied,
                    notes = pending.notes,
                    idempotencyKey = pending.idempotencyKey,
                    callerRole = callerRole
                )
                if (res.isSuccess) {
                    OfflineSalesQueue.remove(appContext, pending.idempotencyKey)
                    syncedCount++
                } else {
                    val err = res.exceptionOrNull()
                    if (err is InsufficientStockConflictException) {
                        val msg = "Stock conflict: ${err.message.orEmpty()}"
                        OfflineSalesQueue.updateError(appContext, pending.idempotencyKey, msg, conflictReason = "STOCK_CONFLICT")
                        val updatedPending = pending.copy(lastError = msg, conflictReason = "STOCK_CONFLICT")
                        conflicts.add(OfflineSaleConflict(updatedPending, err.conflicts, err.message.orEmpty()))
                        failedCount++
                    } else {
                        val msg = err?.let { friendlyErrorMessage(it, "Sync retry failed") } ?: "Sync retry failed"
                        OfflineSalesQueue.updateError(appContext, pending.idempotencyKey, msg)
                        failedCount++
                        if (err != null && OfflineSalesQueue.isTransientNetworkError(err)) {
                            break
                        }
                    }
                }
            }
            val remaining = OfflineSalesQueue.loadForBusiness(appContext, biz.id)
            _state.update {
                it.copy(
                    offlineSales = remaining,
                    offlineConflicts = conflicts,
                    offlineSyncing = false
                )
            }
            if (syncedCount > 0 && failedCount == 0) {
                showBanner("$syncedCount offline bill${if (syncedCount == 1) "" else "s"} synced live!")
            } else if (conflicts.isNotEmpty()) {
                showBanner("${conflicts.size} offline bill${if (conflicts.size == 1) "" else "s"} need stock conflict review.", true)
            } else if (syncedCount > 0 && failedCount > 0) {
                showBanner("$syncedCount synced, $failedCount pending retry.", true)
            } else if (!autoTriggered && failedCount > 0) {
                showBanner("Offline sync abhi complete nahi hua. Dobara try karein.", true)
            }
        }
    }

    fun dismissOfflineConflicts() {
        _state.update { it.copy(offlineConflicts = emptyList()) }
    }

    fun forceSyncOfflineSale(idempotencyKey: String) {
        val biz = _state.value.activeBusiness ?: return
        val pending = OfflineSalesQueue.loadForBusiness(appContext, biz.id)
            .firstOrNull { it.idempotencyKey == idempotencyKey } ?: return
        val callerRole = _state.value.activeMemberRole
        viewModelScope.launch {
            _state.update { it.copy(offlineSyncing = true) }
            val res = tradingRepo.completeSaleCheckout(
                business = biz,
                customerId = pending.customerId,
                customerName = pending.customerName,
                customerCnicOrNtn = pending.customerCnicOrNtn,
                items = pending.items,
                discountAmount = pending.discountAmount,
                taxAmount = pending.taxAmount,
                paymentMethod = pending.paymentMethod,
                amountReceivedInput = pending.amountReceivedInput,
                wholesaleApplied = pending.wholesaleApplied,
                notes = pending.notes,
                idempotencyKey = pending.idempotencyKey,
                callerRole = callerRole,
                forceAllowNegativeStock = true
            )
            if (res.isSuccess) {
                val sale = res.getOrNull()
                OfflineSalesQueue.remove(appContext, idempotencyKey)
                val remaining = OfflineSalesQueue.loadForBusiness(appContext, biz.id)
                _state.update { s ->
                    s.copy(
                        offlineSales = remaining,
                        offlineConflicts = s.offlineConflicts.filterNot { it.pendingSale.idempotencyKey == idempotencyKey },
                        offlineSyncing = false
                    )
                }
                showBanner("Force-synced ${sale?.invoiceNumber ?: "offline bill"}.")
            } else {
                val msg = res.exceptionOrNull()?.let { friendlyErrorMessage(it, "Force sync failed.") } ?: "Force sync failed."
                _state.update { it.copy(offlineSyncing = false) }
                showBanner(msg, true)
            }
        }
    }

    fun adjustOfflineSaleQty(idempotencyKey: String, updatedItems: List<SaleLineItem>) {
        val biz = _state.value.activeBusiness ?: return
        OfflineSalesQueue.updateItems(
            context = appContext,
            idempotencyKey = idempotencyKey,
            newItems = updatedItems,
            taxRatePercent = biz.taxRatePercent,
            taxEnabled = biz.taxEnabled
        )
        val remaining = OfflineSalesQueue.loadForBusiness(appContext, biz.id)
        _state.update { s ->
            s.copy(
                offlineSales = remaining,
                offlineConflicts = s.offlineConflicts.filterNot { it.pendingSale.idempotencyKey == idempotencyKey }
            )
        }
        syncOfflineSales(autoTriggered = false)
    }

    fun deleteOfflineSale(idempotencyKey: String) {
        val bizId = _state.value.activeBusiness?.id ?: return
        OfflineSalesQueue.remove(appContext, idempotencyKey)
        _state.update { s ->
            s.copy(
                offlineSales = OfflineSalesQueue.loadForBusiness(appContext, bizId),
                offlineConflicts = s.offlineConflicts.filterNot { it.pendingSale.idempotencyKey == idempotencyKey }
            )
        }
        showBanner("Pending offline bill removed.")
    }

    fun notifyFeatureLockedAndUpgrade(featureLabel: String) {
        val plan = _state.value.activeBusiness?.planId ?: "STARTER"
        showBanner("$featureLabel aap ke $plan plan mein off hai. Upgrade plan dekhein.", true)
        navigateTo(AppScreen.Subscription)
    }

    fun processSaleReturn(
        sale: Sale,
        returnAmount: Double,
        restock: Boolean,
        reason: String,
        refundMethod: String = "CASH",
        returnedItems: Map<String, Double> = emptyMap(),
        openExchangeInPos: Boolean = false
    ) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canRefund) {
            showBanner("Cashier role cannot process refunds or returns. Ask Owner/Manager.", true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.processSaleReturn(biz, sale, returnAmount, restock, reason, refundMethod, returnedItems)
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                if (openExchangeInPos) {
                    _state.update {
                        it.copy(
                            cart = emptyList(),
                            cartCustomerId = sale.customerId,
                            cartCustomerName = sale.customerName.ifBlank { "Walk-in Customer" },
                            cartDiscount = 0.0,
                            cartNotes = "Exchange for ${sale.invoiceNumber} (Credit ${formatPkr(returnAmount)})",
                            cartIdempotencyKey = UUID.randomUUID().toString(),
                            bannerMessage = "Return saved! Add exchange items for ${sale.customerName}.",
                            bannerIsError = false
                        )
                    }
                    navigateTo(AppScreen.Pos)
                } else {
                    showBanner("Return processed ($refundMethod).")
                }
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun deleteSale(sale: Sale, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete sales.", true)
            onDone()
            return
        }
        val allowAdmin = _state.value.isSuperAdmin
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.deleteSale(biz, sale, allowAdmin = allowAdmin)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Sale ${sale.invoiceNumber} deleted & stock/balance reversed.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not delete sale."), true) }
            onDone()
        }
    }

    fun deleteLedgerEntry(entry: LedgerEntry, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete ledger entries.", true)
            onDone()
            return
        }
        val allowAdmin = _state.value.isSuperAdmin
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.deleteLedgerEntry(biz, entry, allowAdmin = allowAdmin)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Entry deleted & balance updated.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not delete entry."), true) }
            onDone()
        }
    }

    // --- Customers, Suppliers & Purchases ---
    fun addCustomer(name: String, phone: String, address: String, openingBalance: Double, creditLimit: Double, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.saveCustomer(biz, null, name, phone, address, openingBalance, creditLimit, "")
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Customer added."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun receiveCustomerPayment(customer: Customer, amount: Double, method: String, notes: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.receiveCustomerPayment(biz, customer, amount, method, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Payment received from ${customer.name}."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun addSupplier(name: String, company: String, phone: String, address: String, openingBalance: Double, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.saveSupplier(biz, name, company, phone, address, openingBalance, "")
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Supplier added."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun paySupplier(supplier: Supplier, amount: Double, method: String, notes: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.paySupplier(biz, supplier, amount, method, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Payment recorded for ${supplier.name}."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun recordPurchase(
        supplier: Supplier,
        items: List<PurchaseLineItem>,
        discount: Double,
        paidAmount: Double,
        notes: String,
        onDone: () -> Unit = {}
    ) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.recordPurchase(biz, supplier, items, discount, paidAmount, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Purchase recorded & stock updated."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun deletePurchase(purchase: Purchase, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete purchases.", true)
            onDone()
            return
        }
        val allowAdmin = _state.value.isSuperAdmin
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = tradingRepo.deletePurchase(biz, purchase, allowAdmin = allowAdmin)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Purchase ${purchase.purchaseNumber} deleted & stock/payable reversed.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not delete purchase."), true) }
            onDone()
        }
    }

    // --- Finance & Documents ---
    fun addExpense(title: String, category: String, amount: Double, accountType: String, notes: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.addExpense(biz, title, category, amount, accountType, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Expense recorded."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun deleteExpense(expense: Expense, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete expenses.", true)
            onDone()
            return
        }
        val allowAdmin = _state.value.isSuperAdmin
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.deleteExpense(biz, expense, allowAdmin = allowAdmin)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Expense deleted & balance refunded.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not delete expense."), true) }
            onDone()
        }
    }

    fun deleteDocument(docId: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete documents.", true)
            onDone()
            return
        }
        val allowAdmin = _state.value.isSuperAdmin
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.deleteDocument(biz, docId, allowAdmin = allowAdmin)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Document deleted.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not delete document."), true) }
            onDone()
        }
    }

    fun openCashShift(openingCash: Double, notes: String = "") {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.openCashShift(biz, todayDayKey(), openingCash, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Register shift opened (${formatPkr(openingCash)}).") }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun recordCashClosing(
        openingCash: Double,
        cashSales: Double,
        cashKhataIn: Double = 0.0,
        cashOutflows: Double = 0.0,
        cashExpenses: Double,
        actualCash: Double,
        notes: String
    ) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.recordCashClosing(
                biz, openingCash, cashSales, cashKhataIn, cashOutflows, cashExpenses, actualCash, notes
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Daily Z-Report closing saved.") }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun createDocument(docType: String, partyName: String, grandTotal: Double, notes: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.createDocument(biz, docType, partyName, grandTotal, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Document created."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    // --- Recurring Bills (#9) ---
    fun saveRecurringBill(
        title: String,
        category: String,
        amount: Double,
        accountType: String,
        frequency: String,
        dueDay: Long,
        notes: String,
        onDone: () -> Unit = {}
    ) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.saveRecurringBill(biz, title, category, amount, accountType, frequency, dueDay, notes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Recurring bill saved."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not save recurring bill."), true) }
        }
    }

    fun payRecurringBill(bill: RecurringBill, periodKey: String) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.payRecurringBill(biz, bill, periodKey)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("${bill.title} marked paid & logged in expenses.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not pay bill."), true) }
        }
    }

    fun deleteRecurringBill(billId: String) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete recurring bills.", true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.deleteRecurringBill(biz.id, billId)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Recurring bill removed.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not remove bill."), true) }
        }
    }

    // --- Warranty & IMEI Tracker (#10) ---
    fun saveWarrantyRecord(
        productName: String,
        imeiOrSerial: String,
        customerName: String,
        customerPhone: String,
        invoiceNumber: String,
        warrantyMonths: Long,
        notes: String,
        onDone: () -> Unit = {}
    ) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.saveWarrantyRecord(
                biz, productName, imeiOrSerial, customerName, customerPhone, invoiceNumber, warrantyMonths, notes
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Warranty record saved."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not save warranty record."), true) }
        }
    }

    fun updateWarrantyStatus(recordId: String, status: String, claimNotes: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.updateWarrantyStatus(biz.id, recordId, status, claimNotes)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Warranty status updated to $status."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not update warranty status."), true) }
        }
    }

    fun deleteWarrantyRecord(recordId: String) {
        val biz = _state.value.activeBusiness ?: return
        if (!_state.value.canDelete) {
            showBanner("Only the business owner can delete warranty records.", true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = financeRepo.deleteWarrantyRecord(biz.id, recordId)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Warranty record deleted.") }
                .onFailure { showBanner(friendlyErrorMessage(it, "Could not delete warranty record."), true) }
        }
    }

    // --- Staff, Branches, Subscription, Support ---
    fun addStaff(name: String, email: String, phone: String, role: String, permissions: List<String>, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.addStaff(biz, name, email, phone, role, permissions)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Staff member added."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun updateStaffPermissions(staff: StaffMember, permissions: List<String>) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.updateStaffPermissions(biz, staff.id, staff.name, permissions)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Updated access for ${staff.name}.") }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun addBranch(name: String, address: String, phone: String, manager: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.addBranch(biz, name, address, phone, manager)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Branch added."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun submitSubscriptionPayment(
        planId: String,
        cycle: String,
        amountPkr: Double,
        method: String,
        txnId: String,
        notes: String,
        originalAmountPkr: Double = amountPkr,
        discountAmountPkr: Double = 0.0,
        promoCode: String = "",
        proofImageBase64: String = "",
        onDone: () -> Unit = {}
    ) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.submitSubscriptionPayment(
                business = biz,
                planId = planId,
                billingCycle = cycle,
                amountPkr = amountPkr,
                paymentMethod = method,
                transactionId = txnId,
                notes = notes,
                originalAmountPkr = originalAmountPkr,
                discountAmountPkr = discountAmountPkr,
                promoCode = promoCode,
                proofImageBase64 = proofImageBase64
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                showBanner("Payment proof submitted! Pending verification.")
                onDone()
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun validatePromoCoupon(code: String, onResult: (PromoCoupon?, String?) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.validatePromoCoupon(code)
            _state.update { it.copy(busy = false) }
            res.onSuccess { onResult(it, null) }
                .onFailure { onResult(null, it.message ?: "Invalid coupon code.") }
        }
    }

    fun dismissAnnouncement(key: String) {
        _state.update { it.copy(dismissedAnnouncementKey = key) }
    }

    fun createSupportTicket(subject: String, message: String, onDone: () -> Unit = {}) {
        val biz = _state.value.activeBusiness ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.createSupportTicket(biz, subject, message)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Support ticket submitted."); onDone() }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    // --- Super Admin ---
    fun refreshAdminData(forceServer: Boolean = true) {
        if (!_state.value.isSuperAdmin) return
        viewModelScope.launch {
            val bRes = businessRepo.adminFetchAllBusinesses(forceServer)
            val pRes = businessRepo.adminFetchAllPayments(forceServer)
            val tRes = businessRepo.adminFetchAllTickets(forceServer)
            val firstError = bRes.exceptionOrNull() ?: pRes.exceptionOrNull() ?: tRes.exceptionOrNull()
            _state.update { s ->
                s.copy(
                    adminBusinesses = bRes.getOrElse { s.adminBusinesses },
                    adminPayments = pRes.getOrElse { s.adminPayments },
                    adminTickets = tRes.getOrElse { s.adminTickets }
                )
            }
            if (firstError != null) {
                showBanner(friendlyErrorMessage(firstError, "Failed to refresh admin data."), true)
            }
        }
    }

    fun adminToggleBusinessStatus(businessId: String, targetStatus: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminUpdateBusinessStatus(businessId, targetStatus)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Business status set to $targetStatus."); refreshAdminData(forceServer = true) }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun adminReviewPayment(payment: SubscriptionPayment, status: String, note: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val bonusDays = _state.value.platformConfig.referralBonusDays.coerceIn(0L, 90L)
            val res = businessRepo.adminReviewPayment(payment, status, note, referralBonusDays = bonusDays)
            _state.update { it.copy(busy = false) }
            res.onSuccess { endDate ->
                val cleanNote = note.trim().take(300)
                _state.update { s ->
                    val updatedAdminPayments = s.adminPayments.map { p ->
                        if (p.id == payment.id) p.copy(status = status, adminNote = cleanNote) else p
                    }
                    val updatedOwnerPayments = s.subscriptionPayments.map { p ->
                        if (p.id == payment.id) p.copy(status = status, adminNote = cleanNote) else p
                    }
                    val updatedAdminBusinesses = if (status == "APPROVED") {
                        s.adminBusinesses.map { b ->
                            if (b.id == payment.businessId) {
                                b.copy(
                                    planId = payment.planId,
                                    subscriptionStatus = "ACTIVE",
                                    subscriptionEndsAt = endDate ?: b.subscriptionEndsAt
                                )
                            } else b
                        }
                    } else s.adminBusinesses
                    val updatedActiveBiz = if (status == "APPROVED" && s.activeBusiness?.id == payment.businessId) {
                        s.activeBusiness.copy(
                            planId = payment.planId,
                            subscriptionStatus = "ACTIVE",
                            subscriptionEndsAt = endDate ?: s.activeBusiness.subscriptionEndsAt
                        )
                    } else s.activeBusiness
                    s.copy(
                        adminPayments = updatedAdminPayments,
                        subscriptionPayments = updatedOwnerPayments,
                        adminBusinesses = updatedAdminBusinesses,
                        activeBusiness = updatedActiveBiz
                    )
                }
                showBanner(
                    if (status == "APPROVED") "Payment approved & ${payment.planId} plan activated."
                    else "Payment marked $status."
                )
                refreshAdminData(forceServer = true)
            }.onFailure {
                showBanner(friendlyErrorMessage(it, "Could not update payment status."), true)
            }
        }
    }

    fun adminUpdateBusinessSubscription(
        businessId: String,
        planId: String,
        subscriptionStatus: String,
        businessStatus: String,
        extendDays: Long? = null,
        extendAsTrial: Boolean = false,
        featureOverrideEnabled: List<String>? = null,
        featureOverrideDisabled: List<String>? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminUpdateBusinessSubscription(
                businessId = businessId,
                planId = planId,
                subscriptionStatus = subscriptionStatus,
                businessStatus = businessStatus,
                extendDays = extendDays,
                extendAsTrial = extendAsTrial,
                featureOverrideEnabled = featureOverrideEnabled,
                featureOverrideDisabled = featureOverrideDisabled
            )
            _state.update { it.copy(busy = false) }
            res.onSuccess { newEnd ->
                _state.update { s ->
                    s.copy(
                        adminBusinesses = s.adminBusinesses.map { b ->
                            if (b.id == businessId) {
                                b.copy(
                                    planId = planId,
                                    subscriptionStatus = subscriptionStatus,
                                    businessStatus = businessStatus,
                                    trialEndsAt = if (extendAsTrial && newEnd != null) newEnd else b.trialEndsAt,
                                    subscriptionEndsAt = if (!extendAsTrial && newEnd != null) newEnd else b.subscriptionEndsAt,
                                    featureOverrideEnabled = featureOverrideEnabled ?: b.featureOverrideEnabled,
                                    featureOverrideDisabled = featureOverrideDisabled ?: b.featureOverrideDisabled
                                )
                            } else b
                        },
                        activeBusiness = s.activeBusiness?.let { active ->
                            if (active.id == businessId) {
                                active.copy(
                                    planId = planId,
                                    subscriptionStatus = subscriptionStatus,
                                    businessStatus = businessStatus,
                                    trialEndsAt = if (extendAsTrial && newEnd != null) newEnd else active.trialEndsAt,
                                    subscriptionEndsAt = if (!extendAsTrial && newEnd != null) newEnd else active.subscriptionEndsAt,
                                    featureOverrideEnabled = featureOverrideEnabled ?: active.featureOverrideEnabled,
                                    featureOverrideDisabled = featureOverrideDisabled ?: active.featureOverrideDisabled
                                )
                            } else active
                        }
                    )
                }
                showBanner(
                    when {
                        extendDays != null && extendDays > 0L && extendAsTrial -> "Trial extended +$extendDays days."
                        extendDays != null && extendDays > 0L -> "Plan updated & extended +$extendDays days."
                        else -> "Business plan, status & overrides updated."
                    }
                )
                onDone()
            }.onFailure {
                showBanner(friendlyErrorMessage(it, "Could not update business subscription."), true)
            }
        }
    }

    fun adminReplyTicket(ticketId: String, status: String, reply: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminReplyTicket(ticketId, status, reply)
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                _state.update { s ->
                    s.copy(
                        adminTickets = s.adminTickets.map { t ->
                            if (t.id == ticketId) t.copy(status = status, adminReply = reply.trim().take(1000)) else t
                        }
                    )
                }
                showBanner("Ticket marked $status.")
                onDone()
            }.onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun adminSavePlatformConfig(config: PlatformConfig, summary: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminSavePlatformConfig(config, summary)
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                _state.update { it.copy(platformConfig = config) }
                showBanner("Platform settings saved & synced live!")
                onDone()
            }.onFailure { showBanner(friendlyErrorMessage(it, "Could not save platform settings."), true) }
        }
    }

    fun adminSavePromoCoupon(
        code: String,
        description: String,
        discountType: String,
        discountValue: Double,
        maxUses: Long,
        expiresAtMillis: Long,
        active: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminSavePromoCoupon(code, description, discountType, discountValue, maxUses, expiresAtMillis, active)
            _state.update { it.copy(busy = false) }
            res.onSuccess {
                showBanner("Promo coupon ${code.trim().uppercase()} saved.")
                onDone()
            }.onFailure { showBanner(friendlyErrorMessage(it, "Could not save coupon."), true) }
        }
    }

    fun adminTogglePromoCoupon(coupon: PromoCoupon, active: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminTogglePromoCoupon(coupon, active)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Coupon ${coupon.code} ${if (active) "activated" else "paused"}.") }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    fun adminDeletePromoCoupon(code: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val res = businessRepo.adminDeletePromoCoupon(code)
            _state.update { it.copy(busy = false) }
            res.onSuccess { showBanner("Coupon $code deleted.") }
                .onFailure { showBanner(friendlyErrorMessage(it), true) }
        }
    }

    override fun onCleared() {
        try {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        } catch (_: Exception) { }
        stopListeners()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                AppViewModel(
                    appContext = appCtx,
                    businessRepo = BusinessRepository(db),
                    catalogRepo = CatalogRepository(db),
                    tradingRepo = TradingRepository(db),
                    financeRepo = FinanceRepository(db)
                )
            }
        }
    }
}
