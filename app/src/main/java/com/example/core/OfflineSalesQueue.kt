package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.model.Sale
import com.example.data.model.SaleLineItem
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Date

data class PendingOfflineSale(
    val idempotencyKey: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val items: List<SaleLineItem>,
    val discountAmount: Double,
    val taxAmount: Double,
    val paymentMethod: String,
    val amountReceivedInput: Double,
    val wholesaleApplied: Boolean,
    val notes: String,
    val grandTotal: Double,
    val createdAtMillis: Long,
    val lastError: String = "",
    val customerCnicOrNtn: String = "",
    val conflictReason: String = ""
) {
    fun toSyntheticSale(): Sale {
        val subtotal = items.sumOf { it.lineTotal }
        val paid = if (paymentMethod == "CREDIT") amountReceivedInput.coerceIn(0.0, grandTotal) else grandTotal
        val due = (grandTotal - paid).coerceAtLeast(0.0)
        val status = when {
            due <= 0.01 -> "PAID"
            paid > 0.01 -> "PARTIAL"
            else -> "UNPAID"
        }
        val shortRef = idempotencyKey.takeLast(5).uppercase()
        return Sale(
            id = "offline_$idempotencyKey",
            businessId = businessId,
            invoiceNumber = "OFFLINE-$shortRef",
            customerId = customerId,
            customerName = customerName,
            customerCnicOrNtn = customerCnicOrNtn,
            items = items,
            subtotal = subtotal,
            discountAmount = discountAmount,
            taxAmount = taxAmount,
            grandTotal = grandTotal,
            paidAmount = paid,
            dueAmount = due,
            changeAmount = (amountReceivedInput - grandTotal).coerceAtLeast(0.0),
            paymentMethod = paymentMethod,
            paymentStatus = status,
            wholesaleApplied = wholesaleApplied,
            notes = if (notes.isBlank()) "Pending offline sync" else "$notes • Pending offline sync",
            idempotencyKey = idempotencyKey,
            dayKey = todayDayKey(),
            monthKey = currentMonthKey(),
            createdAt = Timestamp(Date(createdAtMillis))
        )
    }
}

object OfflineSalesQueue {
    private const val PREFS_NAME = "atpos_offline_sales_queue"
    private const val KEY_QUEUE = "pending_sales_json"

    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    fun isTransientNetworkError(error: Throwable): Boolean {
        val seq = generateSequence(error) { it.cause }
        return seq.any { t ->
            when (t) {
                is FirebaseFirestoreException -> {
                    t.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                        t.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                }
                is IOException -> true
                else -> {
                    val msg = t.message?.lowercase().orEmpty()
                    msg.contains("offline") ||
                        msg.contains("unavailable") ||
                        msg.contains("network") ||
                        msg.contains("failed to resolve host") ||
                        msg.contains("timeout")
                }
            }
        }
    }

    @Synchronized
    fun loadAll(context: Context): List<PendingOfflineSale> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_QUEUE, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                parseSale(obj)
            }.sortedByDescending { it.createdAtMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun loadForBusiness(context: Context, businessId: String): List<PendingOfflineSale> {
        return loadAll(context).filter { it.businessId == businessId }
    }

    @Synchronized
    fun enqueue(context: Context, sale: PendingOfflineSale): List<PendingOfflineSale> {
        val current = loadAll(context).filterNot { it.idempotencyKey == sale.idempotencyKey }
        val updated = listOf(sale) + current
        saveAll(context, updated)
        return updated.filter { it.businessId == sale.businessId }
    }

    @Synchronized
    fun remove(context: Context, idempotencyKey: String): List<PendingOfflineSale> {
        val updated = loadAll(context).filterNot { it.idempotencyKey == idempotencyKey }
        saveAll(context, updated)
        return updated
    }

    @Synchronized
    fun updateError(
        context: Context,
        idempotencyKey: String,
        errorMsg: String,
        conflictReason: String = ""
    ): List<PendingOfflineSale> {
        val updated = loadAll(context).map {
            if (it.idempotencyKey == idempotencyKey) {
                it.copy(lastError = errorMsg.take(240), conflictReason = conflictReason.take(120))
            } else it
        }
        saveAll(context, updated)
        return updated
    }

    @Synchronized
    fun updateItems(
        context: Context,
        idempotencyKey: String,
        newItems: List<SaleLineItem>,
        taxRatePercent: Double = 0.0,
        taxEnabled: Boolean = false
    ): List<PendingOfflineSale> {
        val updated = loadAll(context).map { sale ->
            if (sale.idempotencyKey == idempotencyKey) {
                val safeItems = newItems.filter { it.qty > 0.0 }.map {
                    it.copy(lineTotal = (it.qty * it.unitPrice) - it.itemDiscount)
                }
                val subtotal = safeItems.sumOf { it.lineTotal }
                val discount = sale.discountAmount.coerceAtMost(subtotal)
                val taxable = (subtotal - discount).coerceAtLeast(0.0)
                val tax = if (taxEnabled) taxable * (taxRatePercent / 100.0) else 0.0
                val grandTotal = taxable + tax
                sale.copy(
                    items = safeItems,
                    discountAmount = discount,
                    taxAmount = tax,
                    grandTotal = grandTotal,
                    lastError = "",
                    conflictReason = ""
                )
            } else sale
        }.filter { it.items.isNotEmpty() }
        saveAll(context, updated)
        return updated
    }

    private fun saveAll(context: Context, list: List<PendingOfflineSale>) {
        val arr = JSONArray()
        list.forEach { s ->
            val obj = JSONObject().apply {
                put("idempotencyKey", s.idempotencyKey)
                put("businessId", s.businessId)
                put("customerId", s.customerId)
                put("customerName", s.customerName)
                put("customerCnicOrNtn", s.customerCnicOrNtn)
                put("discountAmount", s.discountAmount)
                put("taxAmount", s.taxAmount)
                put("paymentMethod", s.paymentMethod)
                put("amountReceivedInput", s.amountReceivedInput)
                put("wholesaleApplied", s.wholesaleApplied)
                put("notes", s.notes)
                put("grandTotal", s.grandTotal)
                put("createdAtMillis", s.createdAtMillis)
                put("lastError", s.lastError)
                put("conflictReason", s.conflictReason)
                val itemsArr = JSONArray()
                s.items.forEach { line ->
                    itemsArr.put(JSONObject().apply {
                        put("productId", line.productId)
                        put("name", line.name)
                        put("unit", line.unit)
                        put("qty", line.qty)
                        put("unitPrice", line.unitPrice)
                        put("costPrice", line.costPrice)
                        put("itemDiscount", line.itemDiscount)
                        put("wholesaleRateUsed", line.wholesaleRateUsed)
                        put("lineTotal", line.lineTotal)
                    })
                }
                put("items", itemsArr)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUEUE, arr.toString())
            .apply()
    }

    private fun parseSale(obj: JSONObject): PendingOfflineSale? {
        val key = obj.optString("idempotencyKey")
        val bizId = obj.optString("businessId")
        if (key.isBlank() || bizId.isBlank()) return null
        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val items = (0 until itemsArr.length()).mapNotNull { i ->
            val l = itemsArr.optJSONObject(i) ?: return@mapNotNull null
            SaleLineItem(
                productId = l.optString("productId"),
                name = l.optString("name"),
                unit = l.optString("unit"),
                qty = l.optDouble("qty", 0.0),
                unitPrice = l.optDouble("unitPrice", 0.0),
                costPrice = l.optDouble("costPrice", 0.0),
                itemDiscount = l.optDouble("itemDiscount", 0.0),
                wholesaleRateUsed = l.optBoolean("wholesaleRateUsed", false),
                lineTotal = l.optDouble("lineTotal", 0.0)
            )
        }
        if (items.isEmpty()) return null
        return PendingOfflineSale(
            idempotencyKey = key,
            businessId = bizId,
            customerId = obj.optString("customerId"),
            customerName = obj.optString("customerName", "Walk-in Customer"),
            items = items,
            discountAmount = obj.optDouble("discountAmount", 0.0),
            taxAmount = obj.optDouble("taxAmount", 0.0),
            paymentMethod = obj.optString("paymentMethod", "CASH"),
            amountReceivedInput = obj.optDouble("amountReceivedInput", 0.0),
            wholesaleApplied = obj.optBoolean("wholesaleApplied", false),
            notes = obj.optString("notes"),
            grandTotal = obj.optDouble("grandTotal", 0.0),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
            lastError = obj.optString("lastError"),
            customerCnicOrNtn = obj.optString("customerCnicOrNtn"),
            conflictReason = obj.optString("conflictReason")
        )
    }
}
