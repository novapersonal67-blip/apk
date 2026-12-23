package com.example.data.repository

import com.example.core.OperationType
import com.example.core.currentMonthKey
import com.example.core.handleFirestoreError
import com.example.core.todayDayKey
import com.example.data.model.Business
import com.example.data.model.BusinessDocument
import com.example.data.model.CashClosing
import com.example.data.model.CashShift
import com.example.data.model.Expense
import com.example.data.model.FinanceAccount
import com.example.data.model.RecurringBill
import com.example.data.model.WarrantyRecord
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
import java.util.Calendar

class FinanceRepository(private val db: FirebaseFirestore) {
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

    fun observeExpenses(businessId: String): Flow<List<Expense>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/expenses"
        emitAll(
            db.collection("businesses").document(businessId).collection("expenses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeAccounts(businessId: String): Flow<List<FinanceAccount>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/accounts"
        emitAll(
            db.collection("businesses").document(businessId).collection("accounts")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FinanceAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeCashClosings(businessId: String): Flow<List<CashClosing>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/cashClosings"
        emitAll(
            db.collection("businesses").document(businessId).collection("cashClosings")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CashClosing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeCashShifts(businessId: String): Flow<List<CashShift>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/cashShifts"
        emitAll(
            db.collection("businesses").document(businessId).collection("cashShifts")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CashShift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dayKey }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    fun observeDocuments(businessId: String): Flow<List<BusinessDocument>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/quotations"
        emitAll(
            db.collection("businesses").document(businessId).collection("quotations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BusinessDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun addExpense(
        business: Business,
        title: String,
        category: String,
        amount: Double,
        accountType: String,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (title.trim().isEmpty() || amount <= 0.0) {
            return Result.failure(IllegalArgumentException("Enter valid expense title and amount."))
        }
        val bizRef = db.collection("businesses").document(business.id)
        val expRef = bizRef.collection("expenses").document()
        val accRef = bizRef.collection("accounts").document(if (accountType == "CASH") "cash_main" else "bank_main")
        return try {
            db.runTransaction { tx ->
                val accSnap = tx.get(accRef)
                if (accSnap.exists()) {
                    val curBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curBal - amount), "updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.set(
                    expRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "title" to title.trim().take(120),
                        "category" to category.trim().ifBlank { "General" }.take(60),
                        "amount" to amount,
                        "accountType" to accountType,
                        "paymentMethod" to when (accountType) {
                            "CASH" -> "Cash"
                            "JAZZCASH" -> "JazzCash"
                            "EASYPAISA" -> "Easypaisa"
                            else -> "Bank"
                        },
                        "notes" to notes.trim().take(300),
                        "userId" to user.uid,
                        "dayKey" to todayDayKey(),
                        "monthKey" to currentMonthKey(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, expRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(business: Business, expense: Expense, allowAdmin: Boolean = false): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!allowAdmin && business.ownerId != user.uid) {
            return Result.failure(IllegalStateException("Only the business owner can delete expenses."))
        }
        val bizRef = db.collection("businesses").document(business.id)
        val expRef = bizRef.collection("expenses").document(expense.id)
        val accRef = bizRef.collection("accounts").document(if (expense.accountType == "CASH") "cash_main" else "bank_main")
        return try {
            db.runTransaction { tx ->
                val expSnap = tx.get(expRef)
                if (!expSnap.exists()) {
                    throw IllegalStateException("Expense entry was already deleted.")
                }
                val accSnap = tx.get(accRef)
                val amt = (expSnap.get("amount") as? Number)?.toDouble() ?: expense.amount
                if (accSnap.exists() && amt > 0.0) {
                    val curBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curBal + amt), "updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.delete(expRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, expRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(business: Business, docId: String, allowAdmin: Boolean = false): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!allowAdmin && business.ownerId != user.uid) {
            return Result.failure(IllegalStateException("Only the business owner can delete documents."))
        }
        val path = "businesses/${business.id}/quotations/$docId"
        return try {
            db.collection("businesses").document(business.id).collection("quotations").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun openCashShift(
        business: Business,
        dayKey: String = todayDayKey(),
        openingCash: Double,
        notes: String = ""
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeOpening = openingCash.coerceAtLeast(0.0)
        val ref = db.collection("businesses").document(business.id)
            .collection("cashShifts").document(dayKey)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (snap.exists()) {
                    tx.update(
                        ref,
                        mapOf(
                            "openingCash" to safeOpening,
                            "status" to "OPEN",
                            "notes" to notes.trim().take(300),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        ref,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                            "dayKey" to dayKey,
                            "openingCash" to safeOpening,
                            "status" to "OPEN",
                            "openedByUid" to user.uid,
                            "openedByName" to (user.displayName ?: "Owner").take(120),
                            "notes" to notes.trim().take(300),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun recordCashClosing(
        business: Business,
        openingCash: Double,
        cashSales: Double,
        cashKhataIn: Double = 0.0,
        cashOutflows: Double = 0.0,
        cashExpenses: Double,
        actualCash: Double,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val dayKey = todayDayKey()
        val expected = openingCash + cashSales + cashKhataIn - cashOutflows - cashExpenses
        val variance = actualCash - expected
        val bizRef = db.collection("businesses").document(business.id)
        val closingRef = bizRef.collection("cashClosings").document()
        val shiftRef = bizRef.collection("cashShifts").document(dayKey)
        return try {
            db.runTransaction { tx ->
                val shiftSnap = tx.get(shiftRef)
                tx.set(
                    closingRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "dayKey" to dayKey,
                        "openingCash" to openingCash,
                        "cashSales" to cashSales,
                        "cashKhataIn" to cashKhataIn,
                        "cashOutflows" to cashOutflows,
                        "cashExpenses" to cashExpenses,
                        "expectedCash" to expected,
                        "actualCash" to actualCash,
                        "variance" to variance,
                        "notes" to notes.trim().take(300),
                        "userId" to user.uid,
                        "userName" to (user.displayName ?: "Owner").take(120),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (shiftSnap.exists()) {
                    tx.update(
                        shiftRef,
                        mapOf(
                            "openingCash" to openingCash.coerceAtLeast(0.0),
                            "status" to "CLOSED",
                            "notes" to notes.trim().take(300),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, closingRef.path)
            Result.failure(e)
        }
    }

    suspend fun createDocument(
        business: Business,
        docType: String,
        partyName: String,
        grandTotal: Double,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (partyName.trim().isEmpty()) return Result.failure(IllegalArgumentException("Party name is required."))
        val prefix = when (docType) {
            "QUOTATION" -> "QT"
            "SALE_ORDER" -> "SO"
            "DELIVERY_CHALLAN" -> "DC"
            else -> "PO"
        }
        val ref = db.collection("businesses").document(business.id).collection("quotations").document()
        return try {
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                    "docNumber" to "$prefix-${System.currentTimeMillis() % 10000}",
                    "docType" to docType,
                    "partyName" to partyName.trim().take(120),
                    "items" to emptyList<Map<String, Any>>(),
                    "grandTotal" to grandTotal.coerceAtLeast(0.0),
                    "status" to "DRAFT",
                    "notes" to notes.trim().take(300),
                    "userId" to user.uid,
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

    suspend fun updateAccountBalance(businessId: String, accountId: String, newBalance: Double): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).collection("accounts").document(accountId)
                .update(mapOf("balance" to newBalance, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/accounts/$accountId")
            Result.failure(e)
        }
    }

    // --- Recurring Bills & Expense Reminders (#9) ---
    fun observeRecurringBills(businessId: String): Flow<List<RecurringBill>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/recurringBills"
        emitAll(
            db.collection("businesses").document(businessId).collection("recurringBills")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RecurringBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dueDay }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun saveRecurringBill(
        business: Business,
        title: String,
        category: String,
        amount: Double,
        accountType: String,
        frequency: String,
        dueDay: Long,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (title.trim().isEmpty() || amount <= 0.0) {
            return Result.failure(IllegalArgumentException("Enter a valid bill title and amount."))
        }
        val ref = db.collection("businesses").document(business.id).collection("recurringBills").document()
        return try {
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                    "title" to title.trim().take(120),
                    "category" to category.trim().ifBlank { "General" }.take(60),
                    "amount" to amount,
                    "accountType" to if (accountType == "BANK") "BANK" else "CASH",
                    "frequency" to if (frequency == "WEEKLY") "WEEKLY" else "MONTHLY",
                    "dueDay" to dueDay.coerceIn(1L, 31L),
                    "lastPaidPeriod" to "",
                    "active" to true,
                    "notes" to notes.trim().take(300),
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

    suspend fun payRecurringBill(business: Business, bill: RecurringBill, periodKey: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val bizRef = db.collection("businesses").document(business.id)
        val billRef = bizRef.collection("recurringBills").document(bill.id)
        val expRef = bizRef.collection("expenses").document()
        val accRef = bizRef.collection("accounts").document(if (bill.accountType == "CASH") "cash_main" else "bank_main")
        return try {
            db.runTransaction { tx ->
                val accSnap = tx.get(accRef)
                if (accSnap.exists()) {
                    val curBal = (accSnap.get("balance") as? Number)?.toDouble() ?: 0.0
                    tx.update(accRef, mapOf("balance" to (curBal - bill.amount), "updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.update(billRef, mapOf("lastPaidPeriod" to periodKey.take(20), "updatedAt" to FieldValue.serverTimestamp()))
                tx.set(
                    expRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                        "title" to bill.title.take(120),
                        "category" to bill.category.ifBlank { "Bill" }.take(60),
                        "amount" to bill.amount,
                        "accountType" to if (bill.accountType == "BANK") "BANK" else "CASH",
                        "paymentMethod" to if (bill.accountType == "BANK") "Bank" else "Cash",
                        "notes" to "Recurring bill paid ($periodKey)".take(300),
                        "userId" to user.uid,
                        "dayKey" to todayDayKey(),
                        "monthKey" to currentMonthKey(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, billRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringBill(businessId: String, billId: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).collection("recurringBills").document(billId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/$businessId/recurringBills/$billId")
            Result.failure(e)
        }
    }

    // --- IMEI / Serial & Warranty Tracker (#10) ---
    fun observeWarrantyRecords(businessId: String): Flow<List<WarrantyRecord>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/warrantyRecords"
        emitAll(
            db.collection("businesses").document(businessId).collection("warrantyRecords")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WarrantyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, uid, path) }
        )
    }

    suspend fun saveWarrantyRecord(
        business: Business,
        productName: String,
        imeiOrSerial: String,
        customerName: String,
        customerPhone: String,
        invoiceNumber: String,
        warrantyMonths: Long,
        notes: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (productName.trim().isEmpty() || imeiOrSerial.trim().length < 2 || customerName.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("Product, IMEI/Serial, and customer name are required."))
        }
        val safeMonths = warrantyMonths.coerceIn(0L, 120L)
        val nowMs = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.MONTH, safeMonths.toInt())
        }
        val ref = db.collection("businesses").document(business.id).collection("warrantyRecords").document()
        return try {
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(user.uid) },
                    "productName" to productName.trim().take(140),
                    "imeiOrSerial" to imeiOrSerial.trim().uppercase().take(100),
                    "customerName" to customerName.trim().take(120),
                    "customerPhone" to customerPhone.trim().take(40),
                    "invoiceNumber" to invoiceNumber.trim().take(40),
                    "saleDateMillis" to nowMs,
                    "warrantyMonths" to safeMonths,
                    "expiryDateMillis" to cal.timeInMillis,
                    "status" to "ACTIVE",
                    "claimNotes" to notes.trim().take(400),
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

    suspend fun updateWarrantyStatus(
        businessId: String,
        recordId: String,
        status: String,
        claimNotes: String
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).collection("warrantyRecords").document(recordId)
                .update(
                    mapOf(
                        "status" to status.takeIf { it in listOf("ACTIVE", "CLAIMED", "REPLACED", "EXPIRED") }.orEmpty().ifBlank { "ACTIVE" },
                        "claimNotes" to claimNotes.trim().take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/warrantyRecords/$recordId")
            Result.failure(e)
        }
    }

    suspend fun deleteWarrantyRecord(businessId: String, recordId: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).collection("warrantyRecords").document(recordId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/$businessId/warrantyRecords/$recordId")
            Result.failure(e)
        }
    }
}
