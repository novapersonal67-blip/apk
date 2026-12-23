package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val activeBusinessId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val businessType: String = "",
    val memberRole: String = "OWNER",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val businessType: String = "General Store",
    val phone: String = "",
    val address: String = "",
    val city: String = "",
    val currency: String = "PKR",
    val taxEnabled: Boolean = false,
    val taxRatePercent: Double = 0.0,
    val receiptFooter: String = "Thank you for shopping with us!",
    val allowNegativeStock: Boolean = false,
    val defaultUnits: List<String> = emptyList(),
    val defaultCategories: List<String> = emptyList(),
    val enabledModules: List<String> = emptyList(),
    val planId: String = "STARTER",
    val subscriptionStatus: String = "TRIAL",
    val businessStatus: String = "ACTIVE",
    val productCount: Long = 0L,
    val staffCount: Long = 0L,
    val invoiceSeq: Long = 0L,
    val purchaseSeq: Long = 0L,
    val ntnOrStrn: String = "",
    val setupComplete: Boolean = false,
    val trialEndsAt: Timestamp? = null,
    val subscriptionEndsAt: Timestamp? = null,
    val referralCode: String = "",
    val referredByCode: String = "",
    val referralCount: Long = 0L,
    val referralRewarded: Boolean = false,
    val featureOverrideEnabled: List<String> = emptyList(),
    val featureOverrideDisabled: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val sku: String = "",
    val barcode: String = "",
    val category: String = "",
    val unit: String = "pc",
    val purchasePrice: Double = 0.0,
    val retailPrice: Double = 0.0,
    val wholesalePrice: Double = 0.0,
    val stockQty: Double = 0.0,
    val minStock: Double = 5.0,
    val variantInfo: String = "",
    val batchNumber: String = "",
    val expiryDate: String = "",
    val imeiOrSerial: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val movementType: String = "IN",
    val quantity: Double = 0.0,
    val previousQty: Double = 0.0,
    val newQty: Double = 0.0,
    val reason: String = "",
    val referenceId: String = "",
    val userId: String = "",
    val userName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val creditLimit: Double = 0.0,
    val cnicOrNtn: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val company: String = "",
    val phone: String = "",
    val address: String = "",
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SaleLineItem(
    val productId: String = "",
    val name: String = "",
    val unit: String = "pc",
    val qty: Double = 0.0,
    val unitPrice: Double = 0.0,
    val costPrice: Double = 0.0,
    val itemDiscount: Double = 0.0,
    val wholesaleRateUsed: Boolean = false,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class Sale(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val customerCnicOrNtn: String = "",
    val items: List<SaleLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val totalCost: Double = 0.0,
    val grossProfit: Double = 0.0,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val changeAmount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val paymentStatus: String = "PAID",
    val wholesaleApplied: Boolean = false,
    val returnedAmount: Double = 0.0,
    val notes: String = "",
    val cashierUid: String = "",
    val cashierName: String = "",
    val idempotencyKey: String = "",
    val dayKey: String = "",
    val monthKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HeldBill(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val label: String = "",
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val items: List<SaleLineItem> = emptyList(),
    val wholesaleApplied: Boolean = false,
    val discountAmount: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PurchaseLineItem(
    val productId: String = "",
    val name: String = "",
    val unit: String = "pc",
    val qty: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class Purchase(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val purchaseNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val items: List<PurchaseLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val paymentStatus: String = "PAID",
    val notes: String = "",
    val userId: String = "",
    val dayKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val partyType: String = "CUSTOMER",
    val partyId: String = "",
    val partyName: String = "",
    val entryType: String = "SALE",
    val debit: Double = 0.0,
    val credit: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val paymentMethod: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "General",
    val amount: Double = 0.0,
    val accountType: String = "CASH",
    val paymentMethod: String = "Cash",
    val notes: String = "",
    val userId: String = "",
    val dayKey: String = "",
    val monthKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceAccount(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val accountType: String = "CASH",
    val accountNumber: String = "",
    val balance: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CashClosing(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val dayKey: String = "",
    val openingCash: Double = 0.0,
    val cashSales: Double = 0.0,
    val cashKhataIn: Double = 0.0,
    val cashOutflows: Double = 0.0,
    val cashExpenses: Double = 0.0,
    val expectedCash: Double = 0.0,
    val actualCash: Double = 0.0,
    val variance: Double = 0.0,
    val notes: String = "",
    val userId: String = "",
    val userName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CashShift(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val dayKey: String = "",
    val openingCash: Double = 0.0,
    val status: String = "OPEN",
    val openedByUid: String = "",
    val openedByName: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessDocument(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val docNumber: String = "",
    val docType: String = "QUOTATION",
    val partyName: String = "",
    val items: List<SaleLineItem> = emptyList(),
    val grandTotal: Double = 0.0,
    val status: String = "DRAFT",
    val notes: String = "",
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val staffRole: String = "CASHIER",
    val permissions: List<String> = emptyList(),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Branch(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val address: String = "",
    val phone: String = "",
    val managerName: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    val userId: String = "",
    val userName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPayment(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val ownerId: String = "",
    val planId: String = "STARTER",
    val billingCycle: String = "MONTHLY",
    val amountPkr: Double = 0.0,
    val originalAmountPkr: Double = 0.0,
    val discountAmountPkr: Double = 0.0,
    val promoCode: String = "",
    val paymentMethod: String = "JAZZCASH",
    val transactionId: String = "",
    val notes: String = "",
    val proofImageBase64: String = "",
    val status: String = "PENDING",
    val adminNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val ownerId: String = "",
    val subject: String = "",
    val message: String = "",
    val status: String = "OPEN",
    val adminReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object PlatformFeatures {
    const val WARRANTY = "WARRANTY"
    const val BARCODE_LABELS = "BARCODE_LABELS"
    const val SMART_REORDER = "SMART_REORDER"
    const val MULTI_BRANCH = "MULTI_BRANCH"

    val ALL: List<String> = listOf(
        WARRANTY,
        BARCODE_LABELS,
        SMART_REORDER,
        MULTI_BRANCH
    )

    val LABELS: Map<String, String> = mapOf(
        WARRANTY to "IMEI & Warranty",
        BARCODE_LABELS to "Barcode Labels",
        SMART_REORDER to "Smart Reorder",
        MULTI_BRANCH to "Multi-Branch"
    )
}

@Keep
@IgnoreExtraProperties
data class PlatformConfig(
    @DocumentId val id: String = "settings",
    val announcementEnabled: Boolean = false,
    val announcementTitle: String = "",
    val announcementMessage: String = "",
    val announcementType: String = "INFO", // INFO | PROMO | ALERT
    val jazzCashName: String = "AT POS TRADER",
    val jazzCashNumber: String = "",
    val easypaisaName: String = "AT POS TRADER",
    val easypaisaNumber: String = "",
    val bankName: String = "",
    val bankAccountTitle: String = "AT POS TRADER",
    val bankAccountNumber: String = "",
    val supportWhatsapp: String = "",
    val trialDays: Long = 14L,
    val starterMonthly: Double = 999.0,
    val starterYearly: Double = 9990.0,
    val proMonthly: Double = 1999.0,
    val proYearly: Double = 19990.0,
    val businessMonthly: Double = 3999.0,
    val businessYearly: Double = 39990.0,
    val maintenanceEnabled: Boolean = false,
    val maintenanceMessage: String = "We are performing scheduled maintenance. Please check back shortly.",
    val minVersionCode: Long = 1L,
    val updateMessage: String = "A newer version of AT POS TRADER is available. Please update for the latest features.",
    val referralBonusDays: Long = 7L,
    val featureFlagsConfigured: Boolean = false,
    val starterFeatures: List<String> = PlatformFeatures.ALL,
    val proFeatures: List<String> = PlatformFeatures.ALL,
    val businessFeatures: List<String> = PlatformFeatures.ALL,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun featuresForPlan(planId: String?): List<String> {
        if (!featureFlagsConfigured) return PlatformFeatures.ALL
        return when (planId?.uppercase()) {
            "BUSINESS" -> businessFeatures
            "PROFESSIONAL", "PRO" -> proFeatures
            else -> starterFeatures
        }
    }

    fun isFeatureEnabled(planId: String?, featureKey: String): Boolean {
        if (!featureFlagsConfigured) return true
        return featuresForPlan(planId).contains(featureKey)
    }

    fun isFeatureEnabled(business: Business?, featureKey: String): Boolean {
        if (business != null) {
            if (business.featureOverrideDisabled.contains(featureKey)) return false
            if (business.featureOverrideEnabled.contains(featureKey)) return true
        }
        return isFeatureEnabled(business?.planId, featureKey)
    }
}

@Keep
@IgnoreExtraProperties
data class RecurringBill(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "Rent",
    val amount: Double = 0.0,
    val accountType: String = "CASH", // CASH | BANK
    val frequency: String = "MONTHLY", // MONTHLY | WEEKLY
    val dueDay: Long = 1L,
    val lastPaidPeriod: String = "",
    val active: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WarrantyRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val productName: String = "",
    val imeiOrSerial: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val invoiceNumber: String = "",
    val saleDateMillis: Long = 0L,
    val warrantyMonths: Long = 12L,
    val expiryDateMillis: Long = 0L,
    val status: String = "ACTIVE", // ACTIVE | CLAIMED | REPLACED | EXPIRED
    val claimNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromoCoupon(
    @DocumentId val id: String = "",
    val code: String = "",
    val description: String = "",
    val discountType: String = "PERCENT", // PERCENT | FIXED
    val discountValue: Double = 0.0,
    val maxUses: Long = 0L, // 0 = unlimited
    val usedCount: Long = 0L,
    val active: Boolean = true,
    val expiresAtMillis: Long = 0L, // 0 = never expires
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAuditLog(
    @DocumentId val id: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val summary: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
