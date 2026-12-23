package com.example.data.repository

import com.example.core.OperationType
import com.example.core.currentMonthKey
import com.example.core.handleFirestoreError
import com.example.core.todayDayKey
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.HeldBill
import com.example.data.model.LedgerEntry
import com.example.data.model.Purchase
import com.example.data.model.PurchaseLineItem
import com.example.data.model.Sale
import com.example.data.model.SaleLineItem
import com.example.data.model.Supplier
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class StockConflictItem(
    val productId: String,
    val name: String,
    val requestedQty: Double,
    val availableQty: Double
)

class InsufficientStockConflictException(
    val conflicts: List<StockConflictItem>,
    message: String = conflicts.joinToString("; ") {
        "${it.name}: need ${it.requestedQty}, left ${it.availableQty}"
    }.ifBlank { "Insufficient stock" }
) : IllegalStateException(message)

class TradingRepository(private val db: FirebaseFirestore) {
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

    // --- Real-time Streams ---
    fun observeCustomers(businessId: String): Flow<List<Customer>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/customers"
        emitAll(
            db.collection("businesses").document(businessId).collection("customers")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeSuppliers(businessId: String): Flow<List<Supplier>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/suppliers"
        emitAll(
            db.collection("businesses").document(businessId).collection("suppliers")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Supplier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeSales(businessId: String): Flow<List<Sale>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/sales"
        emitAll(
            db.collection("businesses").document(businessId).collection("sales")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Sale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeHeldBills(businessId: String): Flow<List<HeldBill>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/heldBills"
        emitAll(
            db.collection("businesses").document(businessId).collection("heldBills")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(HeldBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observePurchases(businessId: String): Flow<List<Purchase>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/purchases"
        emitAll(
            db.collection("businesses").document(businessId).collection("purchases")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Purchase::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeLedger(businessId: String): Flow<List<LedgerEntry>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/ledgerEntries"
        emitAll(
            db.collection("businesses").document(businessId).collection("ledgerEntries")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    // --- Customers ---
    suspend fun saveCustomer(
        business: Business,
        existingId: String? = null,
        name: String,
        phone: String,
        address: String,
        openingBalance: Double,
        creditLimit: Double,
        notes: String
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (name.trim().isEmpty()) return Result.failure(IllegalArgumentException("Customer name is required."))
        val bizRef = db.collection("businesses").document(business.id)
        val ref = if (existingId.isNullOrBlank()) bizRef.collection("customers").document()
        else bizRef.collection("customers").document(existingId)
        return try {
            val batch = db.batch()
            if (existingId.isNullOrBlank()) {
                batch.set(
                    ref,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "name" to name.trim().take(120),
                        "phone" to phone.trim().take(40),
                        "address" to address.trim().take(240),
                        "openingBalance" to openingBalance,
                        "currentBalance" to openingBalance,
                        "creditLimit" to creditLimit.coerceAtLeast(0.0),
                        "notes" to notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (openingBalance > 0.0) {
                    val ledRef = bizRef.collection("ledgerEntries").document()
                    batch.set(
                        ledRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                            "partyType" to "CUSTOMER",
                            "partyId" to ref.id,
                            "partyName" to name.trim().take(120),
                            "entryType" to "OPENING",
                            "debit" to openingBalance,
                            "credit" to 0.0,
                            "balanceAfter" to openingBalance,
                            "paymentMethod" to "OPENING",
                            "referenceId" to ref.id,
                            "notes" to "Opening Khata Balance",
                            "userId" to user.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                batch.update(
                    ref,
                    mapOf(
                        "name" to name.trim().take(120),
                        "phone" to phone.trim().take(40),
                        "address" to address.trim().take(240),
                        "creditLimit" to creditLimit.coerceAtLeast(0.0),
                        "notes" to notes.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun receiveCustomerPayment(
        business: Business,
        customer: Customer,
        amount: Double,
        paymentMethod: String,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be greater than zero."))
        val bizRef = db.collection("businesses").document(business.id)
        val custRef = bizRef.collection("customers").document(customer.id)
        val ledRef = bizRef.collection("ledgerEntries").document()
        val accId = if (paymentMethod == "CASH") "cash_main" else "bank_main"
        val accRef = bizRef.collection("accounts").document(accId)

        return try {
            db.runTransaction { tx ->
                val cSnap = tx.get(custRef)
                val accSnap = tx.get(accRef)
                val curBal = (cSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                val newBal = (curBal - amount).coerceAtLeast(0.0)
                tx.update(custRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                if (accSnap.exists()) {
                    val accBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (accBal + amount), "updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.set(
                    ledRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "partyType" to "CUSTOMER",
                        "partyId" to customer.id,
                        "partyName" to customer.name.take(120),
                        "entryType" to "PAYMENT_RECEIVED",
                        "debit" to 0.0,
                        "credit" to amount,
                        "balanceAfter" to newBal,
                        "paymentMethod" to paymentMethod,
                        "referenceId" to ledRef.id,
                        "notes" to notes.trim().ifBlank { "Payment Received ($paymentMethod)" }.take(300),
                        "userId" to user.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, custRef.path)
            Result.failure(e)
        }
    }

    // --- Suppliers ---
    suspend fun saveSupplier(
        business: Business,
        name: String,
        company: String,
        phone: String,
        address: String,
        openingBalance: Double,
        notes: String
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (name.trim().isEmpty()) return Result.failure(IllegalArgumentException("Supplier name is required."))
        val bizRef = db.collection("businesses").document(business.id)
        val ref = bizRef.collection("suppliers").document()
        return try {
            val batch = db.batch()
            batch.set(
                ref,
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                    "name" to name.trim().take(120),
                    "company" to company.trim().take(120),
                    "phone" to phone.trim().take(40),
                    "address" to address.trim().take(240),
                    "openingBalance" to openingBalance,
                    "currentBalance" to openingBalance,
                    "notes" to notes.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (openingBalance > 0.0) {
                batch.set(
                    bizRef.collection("ledgerEntries").document(),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "partyType" to "SUPPLIER",
                        "partyId" to ref.id,
                        "partyName" to name.trim().take(120),
                        "entryType" to "OPENING",
                        "debit" to 0.0,
                        "credit" to openingBalance,
                        "balanceAfter" to openingBalance,
                        "paymentMethod" to "OPENING",
                        "referenceId" to ref.id,
                        "notes" to "Opening Payable Balance",
                        "userId" to user.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun paySupplier(
        business: Business,
        supplier: Supplier,
        amount: Double,
        paymentMethod: String,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be greater than zero."))
        val bizRef = db.collection("businesses").document(business.id)
        val supRef = bizRef.collection("suppliers").document(supplier.id)
        val ledRef = bizRef.collection("ledgerEntries").document()
        val accId = if (paymentMethod == "CASH") "cash_main" else "bank_main"
        val accRef = bizRef.collection("accounts").document(accId)
        return try {
            db.runTransaction { tx ->
                val sSnap = tx.get(supRef)
                val accSnap = tx.get(accRef)
                val curBal = (sSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                val newBal = (curBal - amount).coerceAtLeast(0.0)
                tx.update(supRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                if (accSnap.exists()) {
                    val accBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (accBal - amount), "updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.set(
                    ledRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "partyType" to "SUPPLIER",
                        "partyId" to supplier.id,
                        "partyName" to supplier.name.take(120),
                        "entryType" to "PAYMENT_MADE",
                        "debit" to amount,
                        "credit" to 0.0,
                        "balanceAfter" to newBal,
                        "paymentMethod" to paymentMethod,
                        "referenceId" to ledRef.id,
                        "notes" to notes.trim().ifBlank { "Paid to Supplier ($paymentMethod)" }.take(300),
                        "userId" to user.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, supRef.path)
            Result.failure(e)
        }
    }

    // --- Atomic POS Checkout ---
    suspend fun completeSaleCheckout(
        business: Business,
        customerId: String,
        customerName: String,
        customerCnicOrNtn: String = "",
        items: List<SaleLineItem>,
        discountAmount: Double,
        taxAmount: Double,
        paymentMethod: String,
        amountReceivedInput: Double,
        wholesaleApplied: Boolean,
        notes: String,
        idempotencyKey: String,
        callerRole: String = "OWNER",
        forceAllowNegativeStock: Boolean = false
    ): Result<Sale> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (items.isEmpty()) return Result.failure(IllegalArgumentException("Cart is empty."))
        val subtotal = items.sumOf { it.lineTotal }
        if (callerRole.equals("CASHIER", ignoreCase = true) && discountAmount > subtotal * 0.10 + 0.01) {
            return Result.failure(
                IllegalStateException("Cashier discount limit is 10%. Ask Owner/Manager for a higher discount.")
            )
        }
        val grandTotal = (subtotal - discountAmount + taxAmount).coerceAtLeast(0.0)
        val totalCost = items.sumOf { it.costPrice * it.qty }
        val grossProfit = grandTotal - totalCost - taxAmount

        val effectivePaid = when (paymentMethod) {
            "CREDIT" -> amountReceivedInput.coerceIn(0.0, grandTotal)
            else -> amountReceivedInput.coerceAtLeast(0.0).coerceAtMost(grandTotal)
        }
        val changeAmount = if (paymentMethod == "CREDIT") 0.0 else (amountReceivedInput - grandTotal).coerceAtLeast(0.0)
        val dueAmount = (grandTotal - effectivePaid).coerceAtLeast(0.0)
        val paymentStatus = when {
            dueAmount <= 0.01 -> "PAID"
            effectivePaid > 0.01 -> "PARTIAL"
            else -> "PENDING"
        }

        val bizRef = db.collection("businesses").document(business.id)
        val safeKey = idempotencyKey.ifBlank { java.util.UUID.randomUUID().toString() }
            .take(120)
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val saleRef = bizRef.collection("sales").document(safeKey)
        val accId = if (paymentMethod == "CASH") "cash_main" else "bank_main"
        val accRef = bizRef.collection("accounts").document(accId)
        val members = (business.memberUids + listOfNotNull(business.ownerId.takeIf { it.isNotBlank() }))
            .ifEmpty { listOf(user.uid) }
            .distinct()
            .take(20)
        val dayKey = todayDayKey()
        val monthKey = currentMonthKey()
        val groupedLines = items.filter { it.productId.isNotBlank() && it.qty > 0.0 }.groupBy { it.productId }
        val cleanCnic = customerCnicOrNtn.trim().take(40)
        val finalNotes = buildString {
            append(notes.trim())
            if (forceAllowNegativeStock && !contains("Force Sync", ignoreCase = true)) {
                if (isNotEmpty()) append(" • ")
                append("[Force Sync]")
            }
        }.take(300)

        return try {
            val savedSale = db.runTransaction { tx ->
                // Idempotent duplicate checkout guard: return existing sale cleanly on retry
                val existingSale = tx.get(saleRef)
                if (existingSale.exists()) {
                    return@runTransaction existingSale.toObject(Sale::class.java)?.copy(id = existingSale.id)
                        ?: Sale(
                            id = existingSale.id,
                            businessId = business.id,
                            invoiceNumber = existingSale.getString("invoiceNumber").orEmpty(),
                            customerId = existingSale.getString("customerId").orEmpty(),
                            customerName = existingSale.getString("customerName") ?: customerName,
                            customerCnicOrNtn = existingSale.getString("customerCnicOrNtn").orEmpty(),
                            items = items,
                            subtotal = (existingSale.get("subtotal") as? Number)?.toDouble() ?: subtotal,
                            discountAmount = (existingSale.get("discountAmount") as? Number)?.toDouble() ?: discountAmount,
                            taxAmount = (existingSale.get("taxAmount") as? Number)?.toDouble() ?: taxAmount,
                            grandTotal = (existingSale.get("grandTotal") as? Number)?.toDouble() ?: grandTotal,
                            paidAmount = (existingSale.get("paidAmount") as? Number)?.toDouble() ?: effectivePaid,
                            dueAmount = (existingSale.get("dueAmount") as? Number)?.toDouble() ?: dueAmount,
                            paymentMethod = existingSale.getString("paymentMethod") ?: paymentMethod,
                            paymentStatus = existingSale.getString("paymentStatus") ?: paymentStatus,
                            idempotencyKey = existingSale.id,
                            dayKey = existingSale.getString("dayKey") ?: dayKey,
                            monthKey = existingSale.getString("monthKey") ?: monthKey
                        )
                }

                val bizSnap = tx.get(bizRef)
                val nextSeq = ((bizSnap.get("invoiceSeq") as? Number)?.toLong() ?: 0L) + 1L
                val invNo = String.format(Locale.US, "INV-%04d", nextSeq)
                val bizAllowNegative = bizSnap.getBoolean("allowNegativeStock") ?: false
                val allowNegative = bizAllowNegative || forceAllowNegativeStock

                // Read all unique product snapshots FIRST (Firestore transaction rule: all reads before writes)
                val groupedSnaps = groupedLines.map { (productId, lines) ->
                    val totalQty = lines.sumOf { it.qty }
                    Triple(lines.first().name, totalQty, tx.get(bizRef.collection("products").document(productId)))
                }
                val custRef = if (customerId.isNotBlank()) bizRef.collection("customers").document(customerId) else null
                val custSnap = if (custRef != null && dueAmount > 0.0) tx.get(custRef) else null
                val accSnap = if (effectivePaid > 0.0) tx.get(accRef) else null

                // Validate stock availability across all grouped lines before writing anything
                val conflicts = mutableListOf<StockConflictItem>()
                for ((prodName, totalQty, pSnap) in groupedSnaps) {
                    if (pSnap.exists()) {
                        val currentStock = (pSnap.get("stockQty") as? Number)?.toDouble() ?: 0.0
                        val newStock = currentStock - totalQty
                        if (newStock < -0.0001 && !allowNegative) {
                            conflicts.add(
                                StockConflictItem(
                                    productId = pSnap.id,
                                    name = prodName,
                                    requestedQty = totalQty,
                                    availableQty = currentStock
                                )
                            )
                        }
                    }
                }
                if (conflicts.isNotEmpty()) {
                    throw InsufficientStockConflictException(conflicts)
                }

                // Perform writes: update atomic gapless invoice sequence
                tx.update(bizRef, mapOf("invoiceSeq" to nextSeq, "updatedAt" to FieldValue.serverTimestamp()))

                // Deduct stock once per unique product + write immutable StockMovements
                for ((prodName, totalQty, pSnap) in groupedSnaps) {
                    if (pSnap.exists()) {
                        val currentStock = (pSnap.get("stockQty") as? Number)?.toDouble() ?: 0.0
                        val newStock = currentStock - totalQty
                        tx.update(
                            pSnap.reference,
                            mapOf("stockQty" to newStock, "updatedAt" to FieldValue.serverTimestamp())
                        )
                        val movRef = bizRef.collection("stockMovements").document()
                        tx.set(
                            movRef,
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to members,
                                "productId" to pSnap.id,
                                "productName" to prodName.take(140),
                                "movementType" to "OUT",
                                "quantity" to totalQty,
                                "previousQty" to currentStock,
                                "newQty" to newStock,
                                "reason" to (if (forceAllowNegativeStock && newStock < 0.0) "POS Sale $invNo (Force Sync)" else "POS Sale $invNo"),
                                "referenceId" to saleRef.id,
                                "userId" to user.uid,
                                "userName" to (user.displayName ?: "Cashier").take(120),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                // Update cash/bank account balance ONLY for amount actually received (never credit!)
                if (effectivePaid > 0.0 && accSnap != null && accSnap.exists()) {
                    val curAccBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curAccBal + effectivePaid), "updatedAt" to FieldValue.serverTimestamp()))
                }

                // Update customer Khata balance + deterministic ledger entry if dueAmount > 0
                if (dueAmount > 0.0 && custRef != null && custSnap != null && custSnap.exists()) {
                    val curCustBal = (custSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                    val newCustBal = curCustBal + dueAmount
                    tx.update(custRef, mapOf("currentBalance" to newCustBal, "updatedAt" to FieldValue.serverTimestamp()))
                    val ledRef = bizRef.collection("ledgerEntries").document("sale_due_${saleRef.id}")
                    tx.set(
                        ledRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to members,
                            "partyType" to "CUSTOMER",
                            "partyId" to customerId,
                            "partyName" to customerName.take(120),
                            "entryType" to "SALE",
                            "debit" to dueAmount,
                            "credit" to 0.0,
                            "balanceAfter" to newCustBal,
                            "paymentMethod" to paymentMethod,
                            "referenceId" to invNo,
                            "notes" to "Credit balance from $invNo",
                            "userId" to user.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = items.map {
                    mapOf(
                        "productId" to it.productId,
                        "name" to it.name,
                        "unit" to it.unit,
                        "qty" to it.qty,
                        "unitPrice" to it.unitPrice,
                        "costPrice" to it.costPrice,
                        "itemDiscount" to it.itemDiscount,
                        "wholesaleRateUsed" to it.wholesaleRateUsed,
                        "lineTotal" to it.lineTotal
                    )
                }

                val salePayload = mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to members,
                    "invoiceNumber" to invNo,
                    "customerId" to customerId,
                    "customerName" to customerName.ifBlank { "Walk-in Customer" }.take(120),
                    "customerCnicOrNtn" to cleanCnic,
                    "items" to itemMaps,
                    "subtotal" to subtotal,
                    "discountAmount" to discountAmount,
                    "taxAmount" to taxAmount,
                    "grandTotal" to grandTotal,
                    "totalCost" to totalCost,
                    "grossProfit" to grossProfit,
                    "paidAmount" to effectivePaid,
                    "dueAmount" to dueAmount,
                    "changeAmount" to changeAmount,
                    "paymentMethod" to paymentMethod,
                    "paymentStatus" to paymentStatus,
                    "wholesaleApplied" to wholesaleApplied,
                    "returnedAmount" to 0.0,
                    "notes" to finalNotes,
                    "cashierUid" to user.uid,
                    "cashierName" to (user.displayName ?: "Cashier").take(120),
                    "idempotencyKey" to saleRef.id,
                    "dayKey" to dayKey,
                    "monthKey" to monthKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(saleRef, salePayload)

                Sale(
                    id = saleRef.id,
                    businessId = business.id,
                    ownerId = business.ownerId,
                    memberUids = members,
                    invoiceNumber = invNo,
                    customerId = customerId,
                    customerName = customerName.ifBlank { "Walk-in Customer" },
                    customerCnicOrNtn = cleanCnic,
                    items = items,
                    subtotal = subtotal,
                    discountAmount = discountAmount,
                    taxAmount = taxAmount,
                    grandTotal = grandTotal,
                    totalCost = totalCost,
                    grossProfit = grossProfit,
                    paidAmount = effectivePaid,
                    dueAmount = dueAmount,
                    changeAmount = changeAmount,
                    paymentMethod = paymentMethod,
                    paymentStatus = paymentStatus,
                    wholesaleApplied = wholesaleApplied,
                    notes = finalNotes,
                    dayKey = dayKey,
                    monthKey = monthKey
                )
            }.await()
            Result.success(savedSale)
        } catch (e: CancellationException) {
            throw e
        } catch (e: InsufficientStockConflictException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, saleRef.path)
            Result.failure(e)
        }
    }

    // --- Sales Return & Exchange ---
    suspend fun processSaleReturn(
        business: Business,
        sale: Sale,
        returnAmount: Double,
        restockItems: Boolean,
        reason: String,
        refundMethod: String = "CASH", // CASH | BANK | KHATA_ONLY
        returnedItems: Map<String, Double> = emptyMap() // productId -> exact qty to restock
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val maxEligible = (sale.grandTotal - sale.returnedAmount).coerceAtLeast(0.0)
        if (returnAmount <= 0.0 || returnAmount > maxEligible + 0.01) {
            return Result.failure(IllegalArgumentException("Return amount must be between Rs 1 and Rs ${maxEligible.toLong()}."))
        }
        val bizRef = db.collection("businesses").document(business.id)
        val saleRef = bizRef.collection("sales").document(sale.id)
        val members = business.memberUids.ifEmpty { listOf(user.uid) }
        val refundAccId = when (refundMethod) {
            "CASH" -> "cash_main"
            "BANK" -> "bank_main"
            else -> null
        }
        val refundAccRef = refundAccId?.let { bizRef.collection("accounts").document(it) }
        return try {
            db.runTransaction { tx ->
                // All reads first using live snapshot state to prevent concurrent over-return
                val sSnap = tx.get(saleRef)
                if (!sSnap.exists()) {
                    throw IllegalStateException("Sale invoice no longer exists.")
                }
                val liveStatus = sSnap.getString("paymentStatus") ?: sale.paymentStatus
                if (liveStatus.equals("CANCELLED", ignoreCase = true)) {
                    throw IllegalStateException("Cannot return a cancelled invoice.")
                }
                val liveGrandTotal = (sSnap.get("grandTotal") as? Number)?.toDouble() ?: sale.grandTotal
                val liveReturned = (sSnap.get("returnedAmount") as? Number)?.toDouble() ?: 0.0
                val liveDue = (sSnap.get("dueAmount") as? Number)?.toDouble() ?: sale.dueAmount
                val liveNotes = sSnap.getString("notes") ?: sale.notes
                val liveCustId = sSnap.getString("customerId") ?: sale.customerId
                val liveCustName = sSnap.getString("customerName") ?: sale.customerName
                val liveInvNo = sSnap.getString("invoiceNumber") ?: sale.invoiceNumber

                val remainingEligible = (liveGrandTotal - liveReturned).coerceAtLeast(0.0)
                if (returnAmount > remainingEligible + 0.01) {
                    throw IllegalStateException("Return exceeds remaining refundable amount (Rs ${remainingEligible.toLong()}).")
                }

                val newReturned = (liveReturned + returnAmount).coerceAtMost(liveGrandTotal)
                val newStatus = if (newReturned >= liveGrandTotal - 0.01) "RETURNED" else liveStatus
                val custRef = if (liveCustId.isNotBlank()) bizRef.collection("customers").document(liveCustId) else null
                val custSnap = if (custRef != null) tx.get(custRef) else null
                val accSnap = if (refundAccRef != null) tx.get(refundAccRef) else null

                val groupedItems = sale.items
                    .filter { item ->
                        item.productId.isNotBlank() &&
                            (if (returnedItems.isEmpty()) item.qty > 0.0 else (returnedItems[item.productId] ?: 0.0) > 0.0)
                    }
                    .groupBy { it.productId }

                val prodSnaps = if (restockItems) {
                    groupedItems.map { (pid, lines) ->
                        val maxQty = lines.sumOf { it.qty }
                        val qtyBack = if (returnedItems.isNotEmpty()) {
                            (returnedItems[pid] ?: 0.0).coerceIn(0.0, maxQty)
                        } else {
                            val ratio = (returnAmount / liveGrandTotal.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
                            maxQty * ratio
                        }
                        Triple(lines.first().name, qtyBack, tx.get(bizRef.collection("products").document(pid)))
                    }
                } else emptyList()

                // Compute new due for accurate reporting
                val updatedDue = (liveDue - if (refundMethod == "KHATA_ONLY") returnAmount else 0.0).coerceAtLeast(0.0)
                val noteSuffix = "Return ($refundMethod): $reason"

                // Writes
                tx.update(
                    saleRef,
                    mapOf(
                        "returnedAmount" to newReturned,
                        "dueAmount" to updatedDue,
                        "paymentStatus" to newStatus,
                        "notes" to "$liveNotes | $noteSuffix".trim(' ', '|').take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Refund from Cash / Bank drawer if selected
                if (refundAccRef != null && accSnap != null && accSnap.exists()) {
                    val curAccBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        refundAccRef,
                        mapOf("balance" to (curAccBal - returnAmount), "updatedAt" to FieldValue.serverTimestamp())
                    )
                }

                if (restockItems) {
                    for ((prodName, qtyBack, pSnap) in prodSnaps) {
                        if (pSnap.exists() && qtyBack > 0.0) {
                            val curStock = (pSnap.get("stockQty") as? Number)?.toDouble() ?: 0.0
                            tx.update(pSnap.reference, mapOf("stockQty" to (curStock + qtyBack), "updatedAt" to FieldValue.serverTimestamp()))
                            tx.set(
                                bizRef.collection("stockMovements").document(),
                                mapOf(
                                    "businessId" to business.id,
                                    "ownerId" to business.ownerId,
                                    "memberUids" to members,
                                    "productId" to pSnap.id,
                                    "productName" to prodName.take(140),
                                    "movementType" to "RETURN",
                                    "quantity" to qtyBack,
                                    "previousQty" to curStock,
                                    "newQty" to (curStock + qtyBack),
                                    "reason" to "Return $liveInvNo ($refundMethod): $reason".take(200),
                                    "referenceId" to sale.id,
                                    "userId" to user.uid,
                                    "userName" to (user.displayName ?: "Owner").take(120),
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                // Adjust customer Khata ledger if linked customer
                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val curBal = (custSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                    val deductFromKhata = if (refundMethod == "KHATA_ONLY") returnAmount else 0.0
                    val newBal = (curBal - deductFromKhata).coerceAtLeast(0.0)
                    if (deductFromKhata > 0.0) {
                        tx.update(custRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    tx.set(
                        bizRef.collection("ledgerEntries").document(),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to members,
                            "partyType" to "CUSTOMER",
                            "partyId" to liveCustId,
                            "partyName" to liveCustName.take(120),
                            "entryType" to "SALE_RETURN",
                            "debit" to 0.0,
                            "credit" to returnAmount,
                            "balanceAfter" to newBal,
                            "paymentMethod" to refundMethod,
                            "referenceId" to liveInvNo,
                            "notes" to "$refundMethod refund: $reason".take(300),
                            "userId" to user.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, saleRef.path)
            Result.failure(e)
        }
    }

    // --- Held Bills ---
    suspend fun holdBill(
        business: Business,
        label: String,
        customerId: String,
        customerName: String,
        items: List<SaleLineItem>,
        wholesaleApplied: Boolean,
        discountAmount: Double
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("businesses").document(business.id).collection("heldBills").document()
        return try {
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                    "label" to label.trim().ifBlank { customerName.ifBlank { "Held Bill" } }.take(120),
                    "customerId" to customerId,
                    "customerName" to customerName.ifBlank { "Walk-in Customer" }.take(120),
                    "items" to items.map {
                        mapOf(
                            "productId" to it.productId,
                            "name" to it.name,
                            "unit" to it.unit,
                            "qty" to it.qty,
                            "unitPrice" to it.unitPrice,
                            "costPrice" to it.costPrice,
                            "itemDiscount" to it.itemDiscount,
                            "wholesaleRateUsed" to it.wholesaleRateUsed,
                            "lineTotal" to it.lineTotal
                        )
                    },
                    "wholesaleApplied" to wholesaleApplied,
                    "discountAmount" to discountAmount,
                    "notes" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteHeldBill(businessId: String, billId: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).collection("heldBills").document(billId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/$businessId/heldBills/$billId")
            Result.failure(e)
        }
    }

    // --- Purchases ---
    suspend fun recordPurchase(
        business: Business,
        supplier: Supplier,
        items: List<PurchaseLineItem>,
        discountAmount: Double,
        paidAmount: Double,
        notes: String,
        paymentMethod: String = "CASH"
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (items.isEmpty()) return Result.failure(IllegalArgumentException("Add at least one product to purchase."))
        val subtotal = items.sumOf { it.lineTotal }
        val grandTotal = (subtotal - discountAmount).coerceAtLeast(0.0)
        val effPaid = paidAmount.coerceIn(0.0, grandTotal)
        val due = (grandTotal - effPaid).coerceAtLeast(0.0)
        val status = when {
            due <= 0.01 -> "PAID"
            effPaid > 0.01 -> "PARTIAL"
            else -> "PENDING"
        }
        val bizRef = db.collection("businesses").document(business.id)
        val purRef = bizRef.collection("purchases").document()
        val supRef = bizRef.collection("suppliers").document(supplier.id)
        val members = business.memberUids.ifEmpty { listOf(user.uid) }
        val accId = if (paymentMethod.equals("BANK", ignoreCase = true)) "bank_main" else "cash_main"
        val groupedItems = items.filter { it.productId.isNotBlank() && it.qty > 0.0 }.groupBy { it.productId }

        return try {
            db.runTransaction { tx ->
                val bizSnap = tx.get(bizRef)
                val nextPoSeq = ((bizSnap.get("purchaseSeq") as? Number)?.toLong() ?: 0L) + 1L
                val poNumber = String.format(Locale.US, "PO-%04d", nextPoSeq)
                val supSnap = tx.get(supRef)
                val prodSnaps = groupedItems.map { (pid, lines) ->
                    Triple(lines.first(), lines.sumOf { it.qty }, tx.get(bizRef.collection("products").document(pid)))
                }
                val accRef = bizRef.collection("accounts").document(accId)
                val accSnap = if (effPaid > 0.0) tx.get(accRef) else null

                tx.update(bizRef, mapOf("purchaseSeq" to nextPoSeq, "updatedAt" to FieldValue.serverTimestamp()))

                for ((firstLine, totalQty, pSnap) in prodSnaps) {
                    if (pSnap.exists()) {
                        val curQty = (pSnap.get("stockQty") as? Number)?.toDouble() ?: 0.0
                        val newQty = curQty + totalQty
                        tx.update(
                            pSnap.reference,
                            mapOf(
                                "stockQty" to newQty,
                                "purchasePrice" to firstLine.purchasePrice,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            bizRef.collection("stockMovements").document(),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to members,
                                "productId" to pSnap.id,
                                "productName" to firstLine.name.take(140),
                                "movementType" to "IN",
                                "quantity" to totalQty,
                                "previousQty" to curQty,
                                "newQty" to newQty,
                                "reason" to "Purchase $poNumber",
                                "referenceId" to purRef.id,
                                "userId" to user.uid,
                                "userName" to (user.displayName ?: "Owner").take(120),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (effPaid > 0.0 && accSnap != null && accSnap.exists()) {
                    val curAcc = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curAcc - effPaid), "updatedAt" to FieldValue.serverTimestamp()))
                }

                if (due > 0.0 && supSnap.exists()) {
                    val curBal = (supSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                    val newBal = curBal + due
                    tx.update(supRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                    tx.set(
                        bizRef.collection("ledgerEntries").document("pur_due_${purRef.id}"),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to members,
                            "partyType" to "SUPPLIER",
                            "partyId" to supplier.id,
                            "partyName" to supplier.name.take(120),
                            "entryType" to "PURCHASE",
                            "debit" to 0.0,
                            "credit" to due,
                            "balanceAfter" to newBal,
                            "paymentMethod" to "CREDIT",
                            "referenceId" to poNumber,
                            "notes" to "Payable from $poNumber",
                            "userId" to user.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    purRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to members,
                        "purchaseNumber" to poNumber,
                        "supplierId" to supplier.id,
                        "supplierName" to supplier.name.take(120),
                        "items" to items.map {
                            mapOf(
                                "productId" to it.productId,
                                "name" to it.name,
                                "unit" to it.unit,
                                "qty" to it.qty,
                                "purchasePrice" to it.purchasePrice,
                                "lineTotal" to it.lineTotal
                            )
                        },
                        "subtotal" to subtotal,
                        "discountAmount" to discountAmount,
                        "taxAmount" to 0.0,
                        "grandTotal" to grandTotal,
                        "paidAmount" to effPaid,
                        "dueAmount" to due,
                        "paymentStatus" to status,
                        "notes" to notes.trim().take(300),
                        "userId" to user.uid,
                        "dayKey" to todayDayKey(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, purRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSale(business: Business, sale: Sale, allowAdmin: Boolean = false): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!allowAdmin && business.ownerId != user.uid) {
            return Result.failure(IllegalStateException("Only the business owner can delete sales."))
        }
        val bizRef = db.collection("businesses").document(business.id)
        val saleRef = bizRef.collection("sales").document(sale.id)
        val members = (business.memberUids + listOfNotNull(business.ownerId.takeIf { it.isNotBlank() }))
            .distinct()
            .ifEmpty { listOf(user.uid) }
        val netPaid = (sale.paidAmount - sale.returnedAmount).coerceAtLeast(0.0)
        val hasCashOrBank = netPaid > 0.0 && sale.paymentMethod != "CREDIT"
        val accRef = if (hasCashOrBank) {
            bizRef.collection("accounts").document(if (sale.paymentMethod == "CASH") "cash_main" else "bank_main")
        } else null
        val custRef = if (sale.dueAmount > 0.0 && sale.customerId.isNotBlank()) {
            bizRef.collection("customers").document(sale.customerId)
        } else null

        val restockRatio = when {
            sale.paymentStatus == "RETURNED" -> 0.0
            sale.grandTotal > 0.0 -> ((sale.grandTotal - sale.returnedAmount) / sale.grandTotal).coerceIn(0.0, 1.0)
            else -> 1.0
        }
        val groupedItems = sale.items
            .filter { it.productId.isNotBlank() && it.qty > 0.0 }
            .groupBy { it.productId }

        return try {
            // Pre-query any linked legacy + deterministic ledger doc refs so deletion stays strictly atomic inside ONE transaction
            val ledgerRefsToDelete = mutableSetOf<com.google.firebase.firestore.DocumentReference>()
            if (sale.dueAmount > 0.0) {
                ledgerRefsToDelete.add(bizRef.collection("ledgerEntries").document("sale_due_${sale.id}"))
            }
            if (sale.customerId.isNotBlank() && sale.invoiceNumber.isNotBlank()) {
                val ledSnap = bizRef.collection("ledgerEntries")
                    .whereArrayContains("memberUids", user.uid)
                    .get().await()
                ledSnap.documents.forEach { doc ->
                    if (doc.getString("partyId") == sale.customerId &&
                        doc.getString("referenceId") == sale.invoiceNumber &&
                        doc.getString("entryType") in listOf("SALE", "SALE_RETURN")
                    ) {
                        ledgerRefsToDelete.add(doc.reference)
                    }
                }
            }

            db.runTransaction { tx ->
                // All reads first
                val sSnap = tx.get(saleRef)
                if (!sSnap.exists()) {
                    throw IllegalStateException("Sale invoice was already deleted.")
                }
                val prodSnaps = if (restockRatio > 0.0) {
                    groupedItems.map { (pid, lines) ->
                        val qty = lines.sumOf { it.qty } * restockRatio
                        Triple(lines.first().name.ifBlank { "Item" }, qty, tx.get(bizRef.collection("products").document(pid)))
                    }
                } else emptyList()
                val accSnap = accRef?.let { tx.get(it) }
                val custSnap = custRef?.let { tx.get(it) }
                val existingLedgerRefs = ledgerRefsToDelete.filter { tx.get(it).exists() }

                // Writes — all reversed and deleted atomically
                for ((prodName, qtyBack, pSnap) in prodSnaps) {
                    if (pSnap.exists() && qtyBack > 0.0) {
                        val curStock = (pSnap.get("stockQty") as? Number)?.toDouble() ?: 0.0
                        val newStock = curStock + qtyBack
                        tx.update(
                            pSnap.reference,
                            mapOf("stockQty" to newStock, "updatedAt" to FieldValue.serverTimestamp())
                        )
                        tx.set(
                            bizRef.collection("stockMovements").document(),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to members,
                                "productId" to pSnap.id,
                                "productName" to prodName.take(140),
                                "movementType" to "RETURN",
                                "quantity" to qtyBack,
                                "previousQty" to curStock,
                                "newQty" to newStock,
                                "reason" to "Deleted Sale ${sale.invoiceNumber}".take(200),
                                "referenceId" to sale.id,
                                "userId" to user.uid,
                                "userName" to (user.displayName?.ifBlank { null } ?: "Owner").take(120),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (accRef != null && accSnap != null && accSnap.exists()) {
                    val curAcc = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curAcc - netPaid), "updatedAt" to FieldValue.serverTimestamp()))
                }

                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val curBal = (custSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                    val newBal = (curBal - sale.dueAmount).coerceAtLeast(0.0)
                    tx.update(custRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                }

                existingLedgerRefs.forEach { tx.delete(it) }
                tx.delete(saleRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, saleRef.path)
            Result.failure(e)
        }
    }

    suspend fun deletePurchase(business: Business, purchase: Purchase, allowAdmin: Boolean = false): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!allowAdmin && business.ownerId != user.uid) {
            return Result.failure(IllegalStateException("Only the business owner can delete purchases."))
        }
        val bizRef = db.collection("businesses").document(business.id)
        val purRef = bizRef.collection("purchases").document(purchase.id)
        val members = (business.memberUids + listOfNotNull(business.ownerId.takeIf { it.isNotBlank() }))
            .distinct()
            .ifEmpty { listOf(user.uid) }
        val supRef = if (purchase.supplierId.isNotBlank() && purchase.dueAmount > 0.0) {
            bizRef.collection("suppliers").document(purchase.supplierId)
        } else null
        val accRef = if (purchase.paidAmount > 0.0) {
            bizRef.collection("accounts").document("cash_main")
        } else null
        val groupedItems = purchase.items
            .filter { it.productId.isNotBlank() && it.qty > 0.0 }
            .groupBy { it.productId }

        return try {
            // Pre-query linked ledger refs so deletion runs strictly inside ONE atomic transaction
            val ledgerRefsToDelete = mutableSetOf<com.google.firebase.firestore.DocumentReference>()
            if (purchase.dueAmount > 0.0) {
                ledgerRefsToDelete.add(bizRef.collection("ledgerEntries").document("pur_due_${purchase.id}"))
            }
            if (purchase.supplierId.isNotBlank() && purchase.purchaseNumber.isNotBlank()) {
                val ledSnap = bizRef.collection("ledgerEntries")
                    .whereArrayContains("memberUids", user.uid)
                    .get().await()
                ledSnap.documents.forEach { doc ->
                    if (doc.getString("partyId") == purchase.supplierId &&
                        doc.getString("referenceId") == purchase.purchaseNumber &&
                        doc.getString("entryType") == "PURCHASE"
                    ) {
                        ledgerRefsToDelete.add(doc.reference)
                    }
                }
            }

            db.runTransaction { tx ->
                // All reads first
                val pDoc = tx.get(purRef)
                if (!pDoc.exists()) {
                    throw IllegalStateException("Purchase bill was already deleted.")
                }
                val prodSnaps = groupedItems.map { (pid, lines) ->
                    Triple(lines.first().name.ifBlank { "Item" }, lines.sumOf { it.qty }, tx.get(bizRef.collection("products").document(pid)))
                }
                val supSnap = supRef?.let { tx.get(it) }
                val accSnap = accRef?.let { tx.get(it) }
                val existingLedgerRefs = ledgerRefsToDelete.filter { tx.get(it).exists() }

                // Writes — all reversed and deleted atomically
                for ((prodName, qtyRemove, pSnap) in prodSnaps) {
                    if (pSnap.exists() && qtyRemove > 0.0) {
                        val curStock = (pSnap.get("stockQty") as? Number)?.toDouble() ?: 0.0
                        val newStock = (curStock - qtyRemove).coerceAtLeast(0.0)
                        tx.update(
                            pSnap.reference,
                            mapOf("stockQty" to newStock, "updatedAt" to FieldValue.serverTimestamp())
                        )
                        tx.set(
                            bizRef.collection("stockMovements").document(),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to members,
                                "productId" to pSnap.id,
                                "productName" to prodName.take(140),
                                "movementType" to "OUT",
                                "quantity" to qtyRemove,
                                "previousQty" to curStock,
                                "newQty" to newStock,
                                "reason" to "Deleted Purchase ${purchase.purchaseNumber}".take(200),
                                "referenceId" to purchase.id,
                                "userId" to user.uid,
                                "userName" to (user.displayName?.ifBlank { null } ?: "Owner").take(120),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (accRef != null && accSnap != null && accSnap.exists()) {
                    val curAcc = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curAcc + purchase.paidAmount), "updatedAt" to FieldValue.serverTimestamp()))
                }

                if (supRef != null && supSnap != null && supSnap.exists()) {
                    val curBal = (supSnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                    val newBal = (curBal - purchase.dueAmount).coerceAtLeast(0.0)
                    tx.update(supRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                }

                existingLedgerRefs.forEach { tx.delete(it) }
                tx.delete(purRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, purRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteLedgerEntry(business: Business, entry: LedgerEntry, allowAdmin: Boolean = false): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!allowAdmin && business.ownerId != user.uid) {
            return Result.failure(IllegalStateException("Only the business owner can delete ledger entries."))
        }
        val bizRef = db.collection("businesses").document(business.id)
        val entryRef = bizRef.collection("ledgerEntries").document(entry.id)
        val partyCollection = if (entry.partyType == "SUPPLIER") "suppliers" else "customers"
        val partyRef = if (entry.partyId.isNotBlank()) {
            bizRef.collection(partyCollection).document(entry.partyId)
        } else null
        val reverseAccount = entry.entryType in listOf("PAYMENT_RECEIVED", "PAYMENT_MADE")
        val accRef = if (reverseAccount) {
            val isCash = entry.paymentMethod.equals("CASH", ignoreCase = true)
            bizRef.collection("accounts").document(if (isCash) "cash_main" else "bank_main")
        } else null

        return try {
            db.runTransaction { tx ->
                // All reads first
                val eSnap = tx.get(entryRef)
                if (!eSnap.exists()) {
                    throw IllegalStateException("Ledger entry was already deleted.")
                }
                val partySnap = partyRef?.let { tx.get(it) }
                val accSnap = accRef?.let { tx.get(it) }

                // Writes: reverse party balance
                if (partyRef != null && partySnap != null && partySnap.exists()) {
                    val curBal = (partySnap.get("currentBalance") as? Number)?.toDouble() ?: 0.0
                    val newBal = if (entry.partyType == "SUPPLIER") {
                        (curBal - entry.credit + entry.debit).coerceAtLeast(0.0)
                    } else {
                        (curBal - entry.debit + entry.credit).coerceAtLeast(0.0)
                    }
                    tx.update(partyRef, mapOf("currentBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                }

                // Reverse cash/bank balance for payment entries
                if (accRef != null && accSnap != null && accSnap.exists()) {
                    val curAcc = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    val updatedAcc = when (entry.entryType) {
                        "PAYMENT_RECEIVED" -> curAcc - entry.credit
                        "PAYMENT_MADE" -> curAcc + entry.debit
                        else -> curAcc
                    }
                    tx.update(accRef, mapOf("balance" to updatedAcc, "updatedAt" to FieldValue.serverTimestamp()))
                }

                tx.delete(entryRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, entryRef.path)
            Result.failure(e)
        }
    }
}
