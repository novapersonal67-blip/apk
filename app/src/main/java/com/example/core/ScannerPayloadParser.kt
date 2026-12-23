package com.example.core

import com.google.mlkit.vision.barcode.common.Barcode
import org.json.JSONObject

/**
 * Result of classifying and parsing a raw scanned barcode or QR payload.
 * Ensures product barcodes route to SKU lookup while structured QR payloads,
 * stock-transfer slips, payment QRs, and URLs are handled safely without crashing.
 */
sealed interface ParsedScanPayload {
    val raw: String

    data class ProductBarcode(
        val code: String,
        val formatLabel: String,
        override val raw: String
    ) : ParsedScanPayload

    data class StructuredProductQr(
        val code: String,
        val sku: String = "",
        val batchNumber: String = "",
        val expiryDate: String = "",
        val serialOrImei: String = "",
        val formatLabel: String = "QR Structured",
        override val raw: String
    ) : ParsedScanPayload

    data class StockTransferSlip(
        val slipId: String,
        val fromBranch: String = "",
        val toBranch: String = "",
        val itemCount: Int = 0,
        val itemsSummary: String = "",
        override val raw: String
    ) : ParsedScanPayload

    data class PaymentOrUrl(
        val kind: String,
        val summary: String,
        override val raw: String
    ) : ParsedScanPayload

    data class UnknownQr(
        val summary: String,
        override val raw: String
    ) : ParsedScanPayload
}

object ScannerPayloadParser {
    private const val MAX_PAYLOAD_LENGTH = 2048
    private const val GS_SEPARATOR = '\u001D'

    fun parse(rawValue: String, mlKitFormat: Int = Barcode.FORMAT_UNKNOWN): ParsedScanPayload {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            return ParsedScanPayload.UnknownQr("Empty scan payload", "")
        }

        val capped = if (trimmed.length > MAX_PAYLOAD_LENGTH) {
            trimmed.take(MAX_PAYLOAD_LENGTH)
        } else {
            trimmed
        }

        val formatLabel = formatName(mlKitFormat)
        val is2dCode = mlKitFormat == Barcode.FORMAT_QR_CODE ||
            mlKitFormat == Barcode.FORMAT_DATA_MATRIX ||
            mlKitFormat == Barcode.FORMAT_AZTEC ||
            mlKitFormat == Barcode.FORMAT_PDF417

        // 1. Payment QRs (EMVCo / Raast / UPI / JazzCash / EasyPaisa / SadaPay / NayaPay)
        detectPaymentQr(capped)?.let { return it }

        // 2. Web / deep-link URLs
        detectUrl(capped)?.let { return it }

        // 3. Internal AT POS stock-transfer slips (ATPOS:TRANSFER:... or JSON type=TRANSFER)
        detectTransferSlipPrefix(capped)?.let { return it }

        // 4. Structured JSON payloads
        if (capped.startsWith("{") && capped.endsWith("}")) {
            parseJsonPayload(capped)?.let { return it }
            return ParsedScanPayload.UnknownQr("Unrecognized JSON QR code", capped)
        }

        // 5. GS1 batch / expiry / GTIN / serial strings (e.g. (01)01234567890128(17)261231(10)B42)
        parseGs1Payload(capped, formatLabel)?.let { return it }

        // 6. Standard retail 1D product barcodes (EAN-13, EAN-8, UPC-A/E, Code-128/39/93, ITF, Codabar)
        if (isStandardRetailBarcodeFormat(mlKitFormat)) {
            return ParsedScanPayload.ProductBarcode(
                code = capped,
                formatLabel = formatLabel,
                raw = capped
            )
        }

        // 7. If unknown format (e.g., manual/gallery/DataMatrix/QR), check if it looks like a clean SKU/barcode
        if (is2dCode) {
            return if (isLikelyProductCode(capped)) {
                ParsedScanPayload.ProductBarcode(
                    code = capped,
                    formatLabel = formatLabel,
                    raw = capped
                )
            } else {
                val preview = capped.replace('\n', ' ').take(48)
                ParsedScanPayload.UnknownQr(
                    summary = if (preview.length < capped.length) "$preview…" else preview,
                    raw = capped
                )
            }
        }

        // Fallback for non-2D unknown format
        return if (isLikelyProductCode(capped)) {
            ParsedScanPayload.ProductBarcode(
                code = capped,
                formatLabel = formatLabel,
                raw = capped
            )
        } else {
            val preview = capped.replace('\n', ' ').take(48)
            ParsedScanPayload.UnknownQr(
                summary = if (preview.length < capped.length) "$preview…" else preview,
                raw = capped
            )
        }
    }

    fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_UPC_A -> "UPC-A"
        Barcode.FORMAT_UPC_E -> "UPC-E"
        Barcode.FORMAT_CODE_128 -> "Code-128"
        Barcode.FORMAT_CODE_39 -> "Code-39"
        Barcode.FORMAT_CODE_93 -> "Code-93"
        Barcode.FORMAT_ITF -> "ITF"
        Barcode.FORMAT_CODABAR -> "Codabar"
        Barcode.FORMAT_QR_CODE -> "QR"
        Barcode.FORMAT_DATA_MATRIX -> "DataMatrix"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_AZTEC -> "Aztec"
        else -> "Barcode"
    }

    private fun isStandardRetailBarcodeFormat(format: Int): Boolean = when (format) {
        Barcode.FORMAT_EAN_13,
        Barcode.FORMAT_EAN_8,
        Barcode.FORMAT_UPC_A,
        Barcode.FORMAT_UPC_E,
        Barcode.FORMAT_CODE_128,
        Barcode.FORMAT_CODE_39,
        Barcode.FORMAT_CODE_93,
        Barcode.FORMAT_ITF,
        Barcode.FORMAT_CODABAR -> true
        else -> false
    }

    private fun isLikelyProductCode(value: String): Boolean {
        if (value.isEmpty() || value.length > 64) return false
        if (value.any { it.isWhitespace() || it == '\n' || it == '\r' || it == '/' || it == '?' }) {
            return false
        }
        return value.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }
    }

    private fun detectPaymentQr(value: String): ParsedScanPayload.PaymentOrUrl? {
        val lower = value.lowercase()
        return when {
            lower.startsWith("000201") && value.length >= 24 && (lower.contains("5303586") || lower.contains("pk.raast") || lower.contains("6304")) -> {
                ParsedScanPayload.PaymentOrUrl("Payment QR (EMVCo / Raast)", "Payment QR detected — scan a product barcode instead.", value)
            }
            lower.startsWith("upi://") -> {
                ParsedScanPayload.PaymentOrUrl("UPI Payment QR", "Payment QR detected — scan a product barcode instead.", value)
            }
            lower.startsWith("jazzcash://") || lower.startsWith("jc://") -> {
                ParsedScanPayload.PaymentOrUrl("JazzCash Payment QR", "JazzCash QR detected — scan a product barcode instead.", value)
            }
            lower.startsWith("easypaisa://") || lower.startsWith("ep://") -> {
                ParsedScanPayload.PaymentOrUrl("Easypaisa Payment QR", "Easypaisa QR detected — scan a product barcode instead.", value)
            }
            lower.startsWith("raast://") || lower.startsWith("sadapay://") || lower.startsWith("nayapay://") -> {
                ParsedScanPayload.PaymentOrUrl("Wallet Payment QR", "Payment QR detected — scan a product barcode instead.", value)
            }
            lower.startsWith("mailto:") || lower.startsWith("tel:") || lower.startsWith("smsto:") || lower.startsWith("sms:") ||
                lower.startsWith("wifi:") || lower.startsWith("begin:vcard") -> {
                val label = when {
                    lower.startsWith("wifi:") -> "Wi-Fi QR"
                    lower.startsWith("begin:vcard") -> "Contact Card QR"
                    lower.startsWith("tel:") -> "Phone Number QR"
                    else -> "Non-Product QR"
                }
                ParsedScanPayload.PaymentOrUrl(label, "$label ignored — not a product barcode.", value)
            }
            else -> null
        }
    }

    private fun detectUrl(value: String): ParsedScanPayload.PaymentOrUrl? {
        val lower = value.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) {
            val host = lower
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore('?')
                .take(40)
            return ParsedScanPayload.PaymentOrUrl(
                kind = "Website URL",
                summary = if (host.isNotBlank()) "URL ($host) ignored — scan a product barcode." else "Website URL ignored — scan a product barcode.",
                raw = value
            )
        }
        return null
    }

    private fun detectTransferSlipPrefix(value: String): ParsedScanPayload.StockTransferSlip? {
        if (!value.startsWith("ATPOS:TRANSFER", ignoreCase = true) &&
            !value.startsWith("ATPOS|TRANSFER", ignoreCase = true)
        ) {
            return null
        }
        val delimiter = if (value.contains('|')) '|' else ':'
        val parts = value.split(delimiter)
        val slipId = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "TRF"
        var fromBranch = ""
        var toBranch = ""
        var itemCount = 0
        parts.drop(3).forEach { token ->
            when {
                token.startsWith("FROM=", true) -> fromBranch = token.substringAfter('=')
                token.startsWith("TO=", true) -> toBranch = token.substringAfter('=')
                token.startsWith("COUNT=", true) -> itemCount = token.substringAfter('=').toIntOrNull() ?: 0
            }
        }
        return ParsedScanPayload.StockTransferSlip(
            slipId = slipId,
            fromBranch = fromBranch,
            toBranch = toBranch,
            itemCount = itemCount,
            itemsSummary = if (itemCount > 0) "$itemCount item(s)" else "Stock transfer slip",
            raw = value
        )
    }

    private fun parseJsonPayload(value: String): ParsedScanPayload? {
        return try {
            val obj = JSONObject(value)
            val type = obj.optString("type", "").trim().uppercase()

            // Internal stock transfer slip JSON
            if (type == "TRANSFER" || type == "STOCK_TRANSFER" || obj.has("slipId") || obj.has("transferId")) {
                val slipId = obj.optString("slipId", obj.optString("transferId", "TRF")).trim().ifBlank { "TRF" }
                val from = obj.optString("from", obj.optString("fromBranch", "")).trim()
                val to = obj.optString("to", obj.optString("toBranch", "")).trim()
                val itemsArr = obj.optJSONArray("items")
                val count = itemsArr?.length() ?: obj.optInt("itemCount", 0)
                val summary = buildString {
                    if (itemsArr != null && itemsArr.length() > 0) {
                        val preview = (0 until minOf(itemsArr.length(), 3)).mapNotNull { i ->
                            val item = itemsArr.optJSONObject(i) ?: return@mapNotNull null
                            val sku = item.optString("sku", item.optString("code", item.optString("name", "")))
                            val qty = item.optDouble("qty", 0.0)
                            if (sku.isBlank()) null else "$sku x ${if (qty % 1.0 == 0.0) qty.toInt() else qty}"
                        }.joinToString(", ")
                        append(preview)
                        if (itemsArr.length() > 3) append(" +${itemsArr.length() - 3} more")
                    } else if (count > 0) {
                        append("$count item(s)")
                    } else {
                        append("Stock transfer slip")
                    }
                }
                return ParsedScanPayload.StockTransferSlip(
                    slipId = slipId,
                    fromBranch = from,
                    toBranch = to,
                    itemCount = count,
                    itemsSummary = summary,
                    raw = value
                )
            }

            // Structured product JSON (barcode / sku / gtin + optional batch / expiry / serial)
            val code = listOf("barcode", "gtin", "code", "ean", "upc", "sku")
                .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
            val sku = obj.optString("sku", "").trim()
            val batch = obj.optString("batch", obj.optString("batchNumber", obj.optString("lot", ""))).trim()
            val expiry = obj.optString("expiry", obj.optString("expiryDate", obj.optString("exp", ""))).trim()
            val serial = obj.optString("serial", obj.optString("imei", obj.optString("sn", ""))).trim()

            if (!code.isNullOrBlank()) {
                ParsedScanPayload.StructuredProductQr(
                    code = code,
                    sku = sku,
                    batchNumber = batch,
                    expiryDate = expiry,
                    serialOrImei = serial,
                    formatLabel = "JSON QR",
                    raw = value
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseGs1Payload(value: String, formatLabel: String): ParsedScanPayload.StructuredProductQr? {
        val cleaned = value.trimStart(']', 'd', 'C', 'e')
        val hasParenAi = value.contains("(01)") || value.contains("(10)") || value.contains("(17)") || value.contains("(21)")
        val hasFnc1 = value.contains(GS_SEPARATOR)
        val looksLikeRawGs1 = !hasParenAi && !hasFnc1 && value.startsWith("01") && value.length >= 22 &&
            value.substring(2, 16).all { it.isDigit() } &&
            (value.substring(16).startsWith("17") || value.substring(16).startsWith("10") || value.substring(16).startsWith("21"))

        if (!hasParenAi && !hasFnc1 && !looksLikeRawGs1) return null

        var gtin = ""
        var batch = ""
        var expiry = ""
        var serial = ""

        if (hasParenAi) {
            val aiRegex = Regex("\\((\\d{2,4})\\)([^()]+)")
            aiRegex.findAll(value).forEach { match ->
                val ai = match.groupValues[1]
                val data = match.groupValues[2].trim()
                when (ai) {
                    "01", "02" -> if (gtin.isBlank()) gtin = data
                    "10" -> if (batch.isBlank()) batch = data
                    "17" -> if (expiry.isBlank()) expiry = formatGs1Date(data)
                    "21" -> if (serial.isBlank()) serial = data
                }
            }
        } else {
            val source = if (hasFnc1) value else cleaned
            val segments = source.split(GS_SEPARATOR).filter { it.isNotEmpty() }
            segments.forEach { seg ->
                var idx = 0
                while (idx < seg.length) {
                    val remaining = seg.length - idx
                    when {
                        remaining >= 16 && seg.startsWith("01", idx) && seg.substring(idx + 2, idx + 16).all { it.isDigit() } -> {
                            gtin = seg.substring(idx + 2, idx + 16)
                            idx += 16
                        }
                        remaining >= 8 && seg.startsWith("17", idx) && seg.substring(idx + 2, idx + 8).all { it.isDigit() } -> {
                            expiry = formatGs1Date(seg.substring(idx + 2, idx + 8))
                            idx += 8
                        }
                        remaining >= 3 && seg.startsWith("10", idx) -> {
                            batch = seg.substring(idx + 2)
                            idx = seg.length
                        }
                        remaining >= 3 && seg.startsWith("21", idx) -> {
                            serial = seg.substring(idx + 2)
                            idx = seg.length
                        }
                        else -> idx = seg.length
                    }
                }
            }
        }

        if (gtin.isBlank()) return null
        return ParsedScanPayload.StructuredProductQr(
            code = gtin.trimStart('0').ifBlank { gtin }.let { if (gtin.length == 14 && gtin.startsWith("0")) gtin.drop(1) else gtin },
            batchNumber = batch,
            expiryDate = expiry,
            serialOrImei = serial,
            formatLabel = "GS1 $formatLabel",
            raw = value
        )
    }

    private fun formatGs1Date(yyMmDd: String): String {
        if (yyMmDd.length != 6 || !yyMmDd.all { it.isDigit() }) return yyMmDd
        val yy = yyMmDd.substring(0, 2)
        val mm = yyMmDd.substring(2, 4)
        val dd = yyMmDd.substring(4, 6).let { if (it == "00") "28" else it }
        return "20$yy-$mm-$dd"
    }
}
