package com.example.data.repository

import com.example.core.BusinessTemplates
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AdminAuditLog
import com.example.data.model.AuditLog
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.PlatformConfig
import com.example.data.model.PlatformFeatures
import com.example.data.model.PromoCoupon
import com.example.data.model.StaffMember
import com.example.data.model.SubscriptionPayment
import com.example.data.model.SupportTicket
import com.example.data.model.UserMembership
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class BusinessRepository(private val db: FirebaseFirestore) {
    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    private fun handleStreamError(error: Throwable, uid: String, path: String) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val ex = fsError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.LIST, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val user = auth.currentUser!!
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to (user.displayName?.ifBlank { null } ?: "Business Owner").take(120),
                    "email" to (user.email ?: "").take(160),
                    "photoUrl" to (user.photoUrl?.toString() ?: "").take(500),
                    "activeBusinessId" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await()
                Result.success(
                    created.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserProfile(id = uid, userId = uid, displayName = user.displayName ?: "Business Owner")
                )
            } else {
                val raw = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(id = uid, userId = uid, displayName = user.displayName ?: "Business Owner")
                val profile = if (raw.userId.isBlank()) raw.copy(userId = uid) else raw
                Result.success(profile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsSuperAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        val hasAdminClaim = try {
            val token = user.getIdToken(false).await()
            token.claims["admin"] == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (hasAdminClaim) return true
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeMemberships(): Flow<List<UserMembership>> = flow {
        val uid = requireUserId()
        val path = "userBusinesses/$uid/memberships"
        emitAll(
            db.collection("userBusinesses").document(uid).collection("memberships")
                .snapshots()
                .map { it.toObjects(UserMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeBusiness(businessId: String): Flow<Business?> = flow {
        val uid = requireUserId()
        require(businessId.isNotBlank())
        val path = "businesses/$businessId"
        emitAll(
            db.collection("businesses").document(businessId)
                .snapshots()
                .map { it.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun createBusiness(
        name: String,
        businessType: String,
        phone: String,
        address: String,
        city: String,
        currency: String,
        taxEnabled: Boolean,
        taxRatePercent: Double,
        receiptFooter: String,
        trialDays: Long = 14L,
        referredByCodeInput: String = ""
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Business name must be at least 2 characters."))
        }
        val template = BusinessTemplates.forType(businessType)
        val bizRef = db.collection("businesses").document()
        val bizId = bizRef.id
        val cleanRefBy = referredByCodeInput.trim().uppercase()
        val validRefBy = if (cleanRefBy.matches(Regex("^[A-Z0-9_\\-]{4,32}$"))) {
            try {
                val rSnap = db.collection("referralCodes").document(cleanRefBy).get().await()
                if (rSnap.exists() && rSnap.getString("ownerId") != uid) cleanRefBy else ""
            } catch (_: Exception) { "" }
        } else ""
        val myRefCode = ("AT" + bizId.filter { it.isLetterOrDigit() }.uppercase().take(6)).padEnd(8, '7')
        return try {
            val batch = db.batch()
            val safeTrialDays = trialDays.coerceIn(1L, 90L)
            val trialEnd = Timestamp(Date(System.currentTimeMillis() + safeTrialDays * 24L * 60L * 60L * 1000L))
            val bizPayload = mapOf(
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "name" to cleanName.take(120),
                "businessType" to template.id,
                "phone" to phone.trim().take(40),
                "address" to address.trim().take(240),
                "city" to city.trim().take(80),
                "currency" to currency.trim().ifBlank { "PKR" }.take(12),
                "taxEnabled" to taxEnabled,
                "taxRatePercent" to taxRatePercent.coerceIn(0.0, 50.0),
                "receiptFooter" to receiptFooter.trim().ifBlank { "Thank you for shopping with us!" }.take(240),
                "allowNegativeStock" to false,
                "defaultUnits" to template.defaultUnits,
                "defaultCategories" to template.defaultCategories,
                "enabledModules" to template.enabledModules,
                "planId" to "STARTER",
                "subscriptionStatus" to "TRIAL",
                "businessStatus" to "ACTIVE",
                "productCount" to 0,
                "staffCount" to 0,
                "invoiceSeq" to 0,
                "setupComplete" to true,
                "trialEndsAt" to trialEnd,
                "referralCode" to myRefCode,
                "referredByCode" to validRefBy,
                "referralCount" to 0L,
                "referralRewarded" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(bizRef, bizPayload)
            batch.set(
                db.collection("referralCodes").document(myRefCode),
                mapOf(
                    "code" to myRefCode,
                    "businessId" to bizId,
                    "businessName" to cleanName.take(120),
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val membershipRef = db.collection("userBusinesses").document(uid)
                .collection("memberships").document(bizId)
            batch.set(
                membershipRef,
                mapOf(
                    "userId" to uid,
                    "businessId" to bizId,
                    "businessName" to cleanName.take(120),
                    "businessType" to template.id,
                    "memberRole" to "OWNER",
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Default Cash Drawer & Bank Account
            val cashAccRef = bizRef.collection("accounts").document("cash_main")
            batch.set(
                cashAccRef,
                mapOf(
                    "businessId" to bizId,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to "Cash Drawer",
                    "accountType" to "CASH",
                    "accountNumber" to "",
                    "balance" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val bankAccRef = bizRef.collection("accounts").document("bank_main")
            batch.set(
                bankAccRef,
                mapOf(
                    "businessId" to bizId,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to "Bank / Digital Wallet",
                    "accountType" to "BANK",
                    "accountNumber" to "",
                    "balance" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Ensure user profile exists and update activeBusinessId atomically
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val user = auth.currentUser
            if (userSnap.exists()) {
                batch.update(
                    userRef,
                    mapOf("activeBusinessId" to bizId, "updatedAt" to FieldValue.serverTimestamp())
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to (user?.displayName?.ifBlank { null } ?: "Business Owner").take(120),
                        "email" to (user?.email ?: "").take(160),
                        "photoUrl" to (user?.photoUrl?.toString() ?: "").take(500),
                        "activeBusinessId" to bizId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(bizId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/$bizId")
            Result.failure(e)
        }
    }

    suspend fun setActiveBusiness(businessId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val user = auth.currentUser
        return try {
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                userRef.update(
                    mapOf("activeBusinessId" to businessId, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to (user?.displayName?.ifBlank { null } ?: "Business Owner").take(120),
                        "email" to (user?.email ?: "").take(160),
                        "photoUrl" to (user?.photoUrl?.toString() ?: "").take(500),
                        "activeBusinessId" to businessId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateBusinessSettings(
        businessId: String,
        name: String,
        phone: String,
        address: String,
        city: String,
        taxEnabled: Boolean,
        taxRatePercent: Double,
        receiptFooter: String,
        allowNegativeStock: Boolean,
        ntnOrStrn: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val payload = mapOf(
                "name" to name.trim().take(120),
                "phone" to phone.trim().take(40),
                "address" to address.trim().take(240),
                "city" to city.trim().take(80),
                "taxEnabled" to taxEnabled,
                "taxRatePercent" to taxRatePercent.coerceIn(0.0, 50.0),
                "receiptFooter" to receiptFooter.trim().take(240),
                "allowNegativeStock" to allowNegativeStock,
                "ntnOrStrn" to ntnOrStrn.trim().take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("businesses").document(businessId).update(payload).await()
            db.collection("userBusinesses").document(uid).collection("memberships").document(businessId)
                .update(mapOf("businessName" to name.trim().take(120), "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
            Result.failure(e)
        }
    }

    // --- Staff, Branches & Audit Logs ---
    fun observeStaff(businessId: String): Flow<List<StaffMember>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/staff"
        emitAll(
            db.collection("businesses").document(businessId).collection("staff")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(StaffMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun addStaff(
        business: Business,
        name: String,
        email: String,
        phone: String,
        role: String,
        permissions: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (name.trim().isEmpty()) return Result.failure(IllegalArgumentException("Staff name is required."))
        return try {
            val docRef = db.collection("businesses").document(business.id).collection("staff").document()
            docRef.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(uid) },
                    "name" to name.trim().take(120),
                    "email" to email.trim().take(160),
                    "phone" to phone.trim().take(40),
                    "staffRole" to role,
                    "permissions" to permissions.take(20),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(business, "STAFF_ADDED", "STAFF", docRef.id, "Added staff $name ($role)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/staff")
            Result.failure(e)
        }
    }

    suspend fun updateStaffPermissions(
        business: Business,
        staffId: String,
        staffName: String,
        permissions: List<String>
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(business.id).collection("staff").document(staffId)
                .update(
                    mapOf(
                        "permissions" to permissions.distinct().take(20),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            logAudit(business, "STAFF_PERMS_UPDATED", "STAFF", staffId, "Updated permissions for $staffName")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/staff/$staffId")
            Result.failure(e)
        }
    }

    fun observeBranches(businessId: String): Flow<List<Branch>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/branches"
        emitAll(
            db.collection("businesses").document(businessId).collection("branches")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(Branch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun addBranch(business: Business, name: String, address: String, phone: String, manager: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val ref = db.collection("businesses").document(business.id).collection("branches").document()
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(uid) },
                    "name" to name.trim().take(120),
                    "address" to address.trim().take(240),
                    "phone" to phone.trim().take(40),
                    "managerName" to manager.trim().take(120),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/branches")
            Result.failure(e)
        }
    }

    fun observeAuditLogs(businessId: String): Flow<List<AuditLog>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/auditLogs"
        emitAll(
            db.collection("businesses").document(businessId).collection("auditLogs")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                        .take(50)
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun logAudit(business: Business, action: String, entityType: String, entityId: String, summary: String) {
        val user = auth.currentUser ?: return
        try {
            db.collection("businesses").document(business.id).collection("auditLogs").document()
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "action" to action.take(80),
                        "entityType" to entityType.take(60),
                        "entityId" to entityId.take(128),
                        "summary" to summary.take(300),
                        "userId" to user.uid,
                        "userName" to (user.displayName ?: "Owner").take(120),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/auditLogs")
        }
    }

    // --- Subscriptions & Support ---
    fun observeMySubscriptionPayments(): Flow<List<SubscriptionPayment>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("subscriptionPayments")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubscriptionPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, "subscriptionPayments") }
        )
    }

    suspend fun submitSubscriptionPayment(
        business: Business,
        planId: String,
        billingCycle: String,
        amountPkr: Double,
        paymentMethod: String,
        transactionId: String,
        notes: String,
        originalAmountPkr: Double = amountPkr,
        discountAmountPkr: Double = 0.0,
        promoCode: String = "",
        proofImageBase64: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (transactionId.trim().length < 3) {
            return Result.failure(IllegalArgumentException("Enter a valid Transaction ID (min 3 characters)."))
        }
        if (proofImageBase64.length > 450_000) {
            return Result.failure(IllegalArgumentException("Screenshot proof is too large. Please pick a smaller image."))
        }
        return try {
            val payload = mutableMapOf<String, Any>(
                "businessId" to business.id,
                "businessName" to business.name.take(120),
                "ownerId" to uid,
                "planId" to planId,
                "billingCycle" to billingCycle,
                "amountPkr" to amountPkr.coerceAtLeast(1.0),
                "originalAmountPkr" to originalAmountPkr.coerceAtLeast(0.0),
                "discountAmountPkr" to discountAmountPkr.coerceAtLeast(0.0),
                "promoCode" to promoCode.trim().uppercase().take(40),
                "paymentMethod" to paymentMethod,
                "transactionId" to transactionId.trim().take(100),
                "notes" to notes.trim().take(300),
                "status" to "PENDING",
                "adminNote" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (proofImageBase64.isNotBlank()) {
                payload["proofImageBase64"] = proofImageBase64
            }
            db.collection("subscriptionPayments").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "subscriptionPayments")
            Result.failure(e)
        }
    }

    fun observeMySupportTickets(): Flow<List<SupportTicket>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("supportTickets")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, "supportTickets") }
        )
    }

    suspend fun createSupportTicket(business: Business, subject: String, message: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (subject.trim().length < 2 || message.trim().length < 4) {
            return Result.failure(IllegalArgumentException("Please enter a subject and detailed message."))
        }
        return try {
            db.collection("supportTickets").document().set(
                mapOf(
                    "businessId" to business.id,
                    "businessName" to business.name.take(120),
                    "ownerId" to uid,
                    "subject" to subject.trim().take(120),
                    "message" to message.trim().take(1000),
                    "status" to "OPEN",
                    "adminReply" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "supportTickets")
            Result.failure(e)
        }
    }

    // --- Super Admin Operations (enforced by firestore.rules isAdmin()) ---
    suspend fun adminFetchAllBusinesses(forceServer: Boolean = false): Result<List<Business>> {
        val source = if (forceServer) Source.SERVER else Source.DEFAULT
        return try {
            val snap = db.collection("businesses").get(source).await()
            Result.success(snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "businesses")
            Result.failure(e)
        }
    }

    suspend fun adminFetchAllPayments(forceServer: Boolean = false): Result<List<SubscriptionPayment>> {
        val source = if (forceServer) Source.SERVER else Source.DEFAULT
        return try {
            val snap = db.collection("subscriptionPayments").get(source).await()
            Result.success(
                snap.toObjects(SubscriptionPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "subscriptionPayments")
            Result.failure(e)
        }
    }

    suspend fun adminFetchAllTickets(forceServer: Boolean = false): Result<List<SupportTicket>> {
        val source = if (forceServer) Source.SERVER else Source.DEFAULT
        return try {
            val snap = db.collection("supportTickets").get(source).await()
            Result.success(
                snap.toObjects(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "supportTickets")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateBusinessStatus(businessId: String, status: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).update(
                mapOf("businessStatus" to status, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logAdminAction(
                action = if (status == "ACTIVE") "STORE_ACTIVATED" else "STORE_SUSPENDED",
                targetType = "BUSINESS",
                targetId = businessId,
                summary = "Store status changed to $status"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
            Result.failure(e)
        }
    }

    suspend fun adminReviewPayment(
        payment: SubscriptionPayment,
        newStatus: String,
        adminNote: String,
        referralBonusDays: Long = 7L
    ): Result<Timestamp?> {
        if (payment.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid payment reference ID."))
        }
        if (newStatus == "APPROVED" && payment.businessId.isBlank()) {
            return Result.failure(IllegalArgumentException("Payment is missing a valid business ID."))
        }
        val cleanNote = adminNote.trim().take(300)
        if (newStatus == "REJECTED" && cleanNote.length < 4) {
            return Result.failure(IllegalArgumentException("Please enter a rejection reason (at least 4 characters)."))
        }
        return try {
            val endDate = if (newStatus == "APPROVED") {
                val days = if (payment.billingCycle == "YEARLY") 365L else 30L
                Timestamp(Date(System.currentTimeMillis() + days * 24L * 60L * 60L * 1000L))
            } else {
                null
            }
            val payRef = db.collection("subscriptionPayments").document(payment.id)
            val bizRef = if (newStatus == "APPROVED") {
                db.collection("businesses").document(payment.businessId)
            } else {
                null
            }
            val cleanPromo = payment.promoCode.trim().uppercase()
            val couponRef = if (newStatus == "APPROVED" && cleanPromo.matches(Regex("^[A-Z0-9_\\-]{3,32}$"))) {
                db.collection("promoCoupons").document(cleanPromo)
            } else null

            // Pre-resolve referrer business ID if applicable (outside transaction so reads stay simple)
            val safeBonusDays = referralBonusDays.coerceIn(0L, 90L)
            var referrerBizId: String? = null
            if (newStatus == "APPROVED" && safeBonusDays > 0L && bizRef != null) {
                val preBizSnap = bizRef.get().await()
                val alreadyRewarded = preBizSnap.getBoolean("referralRewarded") ?: false
                val refByCode = preBizSnap.getString("referredByCode")?.trim()?.uppercase().orEmpty()
                if (!alreadyRewarded && refByCode.matches(Regex("^[A-Z0-9_\\-]{4,32}$"))) {
                    val codeSnap = db.collection("referralCodes").document(refByCode).get().await()
                    val candidateId = codeSnap.getString("businessId")
                    if (!candidateId.isNullOrBlank() && candidateId != payment.businessId) {
                        referrerBizId = candidateId
                    }
                }
            }
            val referrerRef = referrerBizId?.let { db.collection("businesses").document(it) }
            var finalEndDate = endDate

            db.runTransaction { tx ->
                val paySnap = tx.get(payRef)
                if (!paySnap.exists()) {
                    throw IllegalStateException("Payment record not found.")
                }
                val bizSnap = if (bizRef != null) tx.get(bizRef) else null
                if (bizRef != null && bizSnap?.exists() != true) {
                    throw IllegalStateException("Business record not found for this payment.")
                }
                val couponSnap = if (couponRef != null) tx.get(couponRef) else null
                val refBizSnap = if (referrerRef != null) tx.get(referrerRef) else null
                val canGrantReferral = referrerRef != null && refBizSnap?.exists() == true &&
                    (bizSnap?.getBoolean("referralRewarded") != true) && safeBonusDays > 0L

                tx.update(
                    payRef,
                    mapOf(
                        "status" to newStatus,
                        "adminNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (bizRef != null && endDate != null) {
                    val bonusMs = if (canGrantReferral) safeBonusDays * 24L * 60L * 60L * 1000L else 0L
                    val targetEnd = Timestamp(Date(endDate.toDate().time + bonusMs))
                    finalEndDate = targetEnd
                    val bizUpdate = mutableMapOf<String, Any>(
                        "planId" to payment.planId,
                        "subscriptionStatus" to "ACTIVE",
                        "subscriptionEndsAt" to targetEnd,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (canGrantReferral) {
                        bizUpdate["referralRewarded"] = true
                    }
                    tx.update(bizRef, bizUpdate)
                }
                if (canGrantReferral && referrerRef != null && refBizSnap != null) {
                    val curRefEnd = refBizSnap.getTimestamp("subscriptionEndsAt")?.toDate()?.time ?: 0L
                    val baseMs = maxOf(System.currentTimeMillis(), curRefEnd)
                    val extendedRefEnd = Timestamp(Date(baseMs + safeBonusDays * 24L * 60L * 60L * 1000L))
                    val prevCount = refBizSnap.getLong("referralCount") ?: 0L
                    tx.update(
                        referrerRef,
                        mapOf(
                            "referralCount" to (prevCount + 1L),
                            "subscriptionEndsAt" to extendedRefEnd,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (couponRef != null && couponSnap?.exists() == true) {
                    val prevUses = couponSnap.getLong("usedCount") ?: 0L
                    tx.update(
                        couponRef,
                        mapOf(
                            "usedCount" to (prevUses + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            val refNote = if (referrerBizId != null && safeBonusDays > 0L) " [+$safeBonusDays d referral bonus]" else ""
            logAdminAction(
                action = "PAYMENT_$newStatus",
                targetType = "PAYMENT",
                targetId = payment.id,
                summary = "${payment.businessName} • ${payment.planId} (${payment.billingCycle}) PKR ${payment.amountPkr.toLong()} TID ${payment.transactionId}" +
                    (if (cleanPromo.isNotBlank()) " [Coupon: $cleanPromo]" else "") + refNote
            )
            Result.success(finalEndDate)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "subscriptionPayments/${payment.id}")
            Result.failure(e)
        }
    }

    // --- Real-Time Super Admin Streams (enforced by firestore.rules isAdmin()) ---
    fun adminObserveAllBusinesses(): Flow<List<Business>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("businesses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, "businesses") }
        )
    }

    fun adminObserveAllPayments(): Flow<List<SubscriptionPayment>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("subscriptionPayments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubscriptionPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, "subscriptionPayments") }
        )
    }

    fun adminObserveAllTickets(): Flow<List<SupportTicket>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("supportTickets")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, "supportTickets") }
        )
    }

    suspend fun adminUpdateBusinessSubscription(
        businessId: String,
        planId: String,
        subscriptionStatus: String,
        businessStatus: String,
        extendDays: Long? = null,
        extendAsTrial: Boolean = false,
        featureOverrideEnabled: List<String>? = null,
        featureOverrideDisabled: List<String>? = null
    ): Result<Timestamp?> {
        if (businessId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid business ID."))
        }
        val ref = db.collection("businesses").document(businessId)
        val cleanEnabled = featureOverrideEnabled?.filter { it in PlatformFeatures.ALL }?.distinct()?.take(20)
        val cleanDisabled = featureOverrideDisabled
            ?.filter { it in PlatformFeatures.ALL && (cleanEnabled == null || it !in cleanEnabled) }
            ?.distinct()
            ?.take(20)
        return try {
            var newEnd: Timestamp? = null
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) throw IllegalStateException("Business not found.")
                val payload = mutableMapOf<String, Any>(
                    "planId" to planId,
                    "subscriptionStatus" to subscriptionStatus,
                    "businessStatus" to businessStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (extendDays != null && extendDays > 0L) {
                    val fieldKey = if (extendAsTrial) "trialEndsAt" else "subscriptionEndsAt"
                    val curEndMs = snap.getTimestamp(fieldKey)?.toDate()?.time ?: 0L
                    val baseMs = maxOf(System.currentTimeMillis(), curEndMs)
                    val target = Timestamp(Date(baseMs + extendDays * 24L * 60L * 60L * 1000L))
                    newEnd = target
                    payload[fieldKey] = target
                }
                if (cleanEnabled != null) payload["featureOverrideEnabled"] = cleanEnabled
                if (cleanDisabled != null) payload["featureOverrideDisabled"] = cleanDisabled
                tx.update(ref, payload)
            }.await()
            val extSuffix = when {
                extendDays != null && extendDays > 0L && extendAsTrial -> " (+${extendDays}d trial)"
                extendDays != null && extendDays > 0L -> " (+${extendDays}d)"
                else -> ""
            }
            val ovSuffix = if (cleanEnabled != null || cleanDisabled != null) {
                " • Overrides ON:${cleanEnabled?.size ?: 0} OFF:${cleanDisabled?.size ?: 0}"
            } else ""
            logAdminAction(
                action = "STORE_PLAN_UPDATED",
                targetType = "BUSINESS",
                targetId = businessId,
                summary = "Plan: $planId • Sub: $subscriptionStatus • Access: $businessStatus$extSuffix$ovSuffix"
            )
            Result.success(newEnd)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
            Result.failure(e)
        }
    }

    suspend fun adminReplyTicket(ticketId: String, status: String, reply: String): Result<Unit> {
        return try {
            db.collection("supportTickets").document(ticketId).update(
                mapOf(
                    "status" to status,
                    "adminReply" to reply.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction(
                action = "TICKET_$status",
                targetType = "TICKET",
                targetId = ticketId,
                summary = "Ticket updated to $status: ${reply.trim().take(120)}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "supportTickets/$ticketId")
            Result.failure(e)
        }
    }

    // --- Platform Config (Announcement Banner, Dynamic Plans & Payment Accounts) ---
    fun observePlatformConfig(): Flow<PlatformConfig> = flow {
        val uid = requireUserId()
        val path = "platformConfig/settings"
        emitAll(
            db.collection("platformConfig").document("settings")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PlatformConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: PlatformConfig()
                    } else {
                        PlatformConfig()
                    }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun adminSavePlatformConfig(config: PlatformConfig, summary: String): Result<Unit> {
        return try {
            val payload = mapOf(
                "announcementEnabled" to config.announcementEnabled,
                "announcementTitle" to config.announcementTitle.trim().take(120),
                "announcementMessage" to config.announcementMessage.trim().take(500),
                "announcementType" to config.announcementType.takeIf { it in listOf("INFO", "PROMO", "ALERT") }.orEmpty().ifBlank { "INFO" },
                "jazzCashName" to config.jazzCashName.trim().take(100),
                "jazzCashNumber" to config.jazzCashNumber.trim().take(40),
                "easypaisaName" to config.easypaisaName.trim().take(100),
                "easypaisaNumber" to config.easypaisaNumber.trim().take(40),
                "bankName" to config.bankName.trim().take(100),
                "bankAccountTitle" to config.bankAccountTitle.trim().take(100),
                "bankAccountNumber" to config.bankAccountNumber.trim().take(80),
                "supportWhatsapp" to config.supportWhatsapp.trim().take(40),
                "trialDays" to config.trialDays.coerceIn(1L, 90L),
                "starterMonthly" to config.starterMonthly.coerceAtLeast(1.0),
                "starterYearly" to config.starterYearly.coerceAtLeast(1.0),
                "proMonthly" to config.proMonthly.coerceAtLeast(1.0),
                "proYearly" to config.proYearly.coerceAtLeast(1.0),
                "businessMonthly" to config.businessMonthly.coerceAtLeast(1.0),
                "businessYearly" to config.businessYearly.coerceAtLeast(1.0),
                "maintenanceEnabled" to config.maintenanceEnabled,
                "maintenanceMessage" to config.maintenanceMessage.trim().take(300),
                "minVersionCode" to config.minVersionCode.coerceAtLeast(0L),
                "updateMessage" to config.updateMessage.trim().take(300),
                "referralBonusDays" to config.referralBonusDays.coerceIn(0L, 90L),
                "featureFlagsConfigured" to config.featureFlagsConfigured,
                "starterFeatures" to config.starterFeatures.distinct().take(20),
                "proFeatures" to config.proFeatures.distinct().take(20),
                "businessFeatures" to config.businessFeatures.distinct().take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("platformConfig").document("settings").set(payload).await()
            logAdminAction(
                action = "CONFIG_UPDATED",
                targetType = "CONFIG",
                targetId = "settings",
                summary = summary.take(300)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "platformConfig/settings")
            Result.failure(e)
        }
    }

    // --- Promo / Discount Coupons ---
    suspend fun validatePromoCoupon(rawCode: String): Result<PromoCoupon> {
        val code = rawCode.trim().uppercase()
        if (!code.matches(Regex("^[A-Z0-9_\\-]{3,32}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid coupon code (3–32 letters/numbers)."))
        }
        return try {
            val snap = db.collection("promoCoupons").document(code).get(Source.SERVER).await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Coupon '$code' not found."))
            }
            val coupon = snap.toObject(PromoCoupon::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Invalid coupon data."))
            if (!coupon.active) {
                return Result.failure(IllegalArgumentException("Coupon '$code' is currently inactive."))
            }
            if (coupon.expiresAtMillis > 0L && System.currentTimeMillis() > coupon.expiresAtMillis) {
                return Result.failure(IllegalArgumentException("Coupon '$code' has expired."))
            }
            if (coupon.maxUses > 0L && coupon.usedCount >= coupon.maxUses) {
                return Result.failure(IllegalArgumentException("Coupon '$code' usage limit reached."))
            }
            Result.success(coupon)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "promoCoupons/$code")
            Result.failure(e)
        }
    }

    fun adminObservePromoCoupons(): Flow<List<PromoCoupon>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("promoCoupons")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PromoCoupon::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, "promoCoupons") }
        )
    }

    suspend fun adminSavePromoCoupon(
        codeInput: String,
        description: String,
        discountType: String,
        discountValue: Double,
        maxUses: Long,
        expiresAtMillis: Long,
        active: Boolean = true
    ): Result<Unit> {
        val code = codeInput.trim().uppercase()
        if (!code.matches(Regex("^[A-Z0-9_\\-]{3,32}$"))) {
            return Result.failure(IllegalArgumentException("Code must be 3–32 characters (A–Z, 0–9, - or _)."))
        }
        val safeValue = if (discountType == "PERCENT") discountValue.coerceIn(1.0, 95.0) else discountValue.coerceAtLeast(1.0)
        val ref = db.collection("promoCoupons").document(code)
        return try {
            val snap = ref.get().await()
            val payload = mutableMapOf<String, Any>(
                "code" to code,
                "description" to description.trim().take(160),
                "discountType" to if (discountType == "FIXED") "FIXED" else "PERCENT",
                "discountValue" to safeValue,
                "maxUses" to maxUses.coerceAtLeast(0L),
                "usedCount" to (snap.getLong("usedCount") ?: 0L),
                "active" to active,
                "expiresAtMillis" to expiresAtMillis.coerceAtLeast(0L),
                "createdAt" to (snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            logAdminAction(
                action = if (snap.exists()) "COUPON_UPDATED" else "COUPON_CREATED",
                targetType = "COUPON",
                targetId = code,
                summary = "$code (${if (discountType == "FIXED") "PKR ${safeValue.toLong()}" else "${safeValue.toInt()}%"} off, limit ${if (maxUses == 0L) "∞" else maxUses})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "promoCoupons/$code")
            Result.failure(e)
        }
    }

    suspend fun adminTogglePromoCoupon(coupon: PromoCoupon, active: Boolean): Result<Unit> {
        return try {
            db.collection("promoCoupons").document(coupon.code).update(
                mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logAdminAction(
                action = if (active) "COUPON_ENABLED" else "COUPON_PAUSED",
                targetType = "COUPON",
                targetId = coupon.code,
                summary = "Coupon ${coupon.code} set to ${if (active) "ACTIVE" else "PAUSED"}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "promoCoupons/${coupon.code}")
            Result.failure(e)
        }
    }

    suspend fun adminDeletePromoCoupon(code: String): Result<Unit> {
        return try {
            db.collection("promoCoupons").document(code).delete().await()
            logAdminAction(
                action = "COUPON_DELETED",
                targetType = "COUPON",
                targetId = code,
                summary = "Deleted promo coupon $code"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "promoCoupons/$code")
            Result.failure(e)
        }
    }

    // --- Immutable Super Admin Audit Logs ---
    fun adminObserveAdminAuditLogs(): Flow<List<AdminAuditLog>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("adminAuditLogs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                        .take(150)
                }
                .catch { handleStreamError(it, uid, "adminAuditLogs") }
        )
    }

    suspend fun logAdminAction(
        action: String,
        targetType: String,
        targetId: String,
        summary: String
    ) {
        val user = auth.currentUser ?: return
        try {
            db.collection("adminAuditLogs").document().set(
                mapOf(
                    "action" to action.take(80),
                    "targetType" to targetType.take(40),
                    "targetId" to targetId.take(128),
                    "summary" to summary.take(300),
                    "adminUid" to user.uid,
                    "adminEmail" to (user.email ?: "").take(160),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "adminAuditLogs")
        }
    }
}
