package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.model.Business
import com.example.data.model.Sale
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong

private val PKT_TIMEZONE: TimeZone = TimeZone.getTimeZone("Asia/Karachi")
private val PK_LOCALE: Locale = Locale.forLanguageTag("en-PK")

fun formatPkr(amount: Double): String {
    val formatter = NumberFormat.getIntegerInstance(Locale.US)
    val rounded = amount.roundToLong()
    val sign = if (rounded < 0) "-" else ""
    return "${sign}Rs ${formatter.format(abs(rounded))}"
}

fun formatQty(qty: Double): String {
    return if (qty % 1.0 == 0.0) {
        qty.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", qty).trimEnd('0').trimEnd('.')
    }
}

fun todayDayKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fmt.timeZone = PKT_TIMEZONE
    return fmt.format(Date())
}

fun currentMonthKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
    fmt.timeZone = PKT_TIMEZONE
    return fmt.format(Date())
}

fun last7DayKeys(): List<Pair<String, String>> {
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = PKT_TIMEZONE }
    val labelFmt = SimpleDateFormat("EEE", Locale.US).apply { timeZone = PKT_TIMEZONE }
    val cal = Calendar.getInstance(PKT_TIMEZONE)
    val result = mutableListOf<Pair<String, String>>()
    cal.add(Calendar.DAY_OF_YEAR, -6)
    for (i in 0..6) {
        val label = if (i == 6) "Today" else labelFmt.format(cal.time)
        result.add(keyFmt.format(cal.time) to label)
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return result
}

fun formatTimestampTime(date: Date?): String {
    if (date == null) return "Just now"
    val fmt = SimpleDateFormat("hh:mm a", Locale.US)
    fmt.timeZone = PKT_TIMEZONE
    return fmt.format(date)
}

fun formatTimestampDate(date: Date?): String {
    if (date == null) return todayDayKey()
    val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
    fmt.timeZone = PKT_TIMEZONE
    return fmt.format(date)
}

fun greetingByTime(): String {
    val cal = Calendar.getInstance(PKT_TIMEZONE)
    return when (cal.get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        in 17..20 -> "Good Evening"
        else -> "Assalam o Alaikum"
    }
}

fun romanUrduPaymentReminder(customerName: String, amount: Double, businessName: String): String {
    val formatted = formatPkr(amount)
    return "Assalam o Alaikum $customerName! Aap ka $formatted ka balance $businessName ke record mein baqi hai. Meharbani farma kar payment kar dein. Shukriya."
}

fun buildZReportText(
    businessName: String,
    dayKey: String,
    cashierName: String,
    openingCash: Double,
    cashSales: Double,
    cashKhataIn: Double,
    cashOutflows: Double,
    cashExpenses: Double,
    expectedCash: Double,
    actualCash: Double,
    variance: Double,
    notes: String = ""
): String = buildString {
    appendLine("==============================")
    appendLine(businessName.uppercase(PK_LOCALE))
    appendLine("DAILY CASH Z-REPORT ($dayKey)")
    appendLine("==============================")
    if (cashierName.isNotBlank()) appendLine("Cashier        : $cashierName")
    appendLine("Opening Float  : ${formatPkr(openingCash)}")
    appendLine("+ Cash Sales   : ${formatPkr(cashSales)}")
    if (cashKhataIn > 0.0) appendLine("+ Khata Cash In: ${formatPkr(cashKhataIn)}")
    if (cashOutflows > 0.0) appendLine("- Purchases/Pay: -${formatPkr(cashOutflows)}")
    appendLine("- Cash Expenses: -${formatPkr(cashExpenses)}")
    appendLine("------------------------------")
    appendLine("Expected Cash  : ${formatPkr(expectedCash)}")
    appendLine("Actual Counted : ${formatPkr(actualCash)}")
    val vLabel = when {
        variance > 0.01 -> "+${formatPkr(variance)} (Over)"
        variance < -0.01 -> "${formatPkr(variance)} (Short)"
        else -> "Rs 0 (Balanced)"
    }
    appendLine("Variance       : $vLabel")
    if (notes.isNotBlank()) appendLine("Notes          : $notes")
    appendLine("==============================")
    appendLine("Powered by AT POS TRADER")
}

fun buildReorderWhatsAppMessage(
    businessName: String,
    supplierName: String,
    items: List<Triple<String, Double, String>> // (name, qty, unit)
): String = buildString {
    appendLine("Assalam o Alaikum $supplierName!")
    appendLine("$businessName ke liye neeche diye gaye items ka order chahiye:")
    appendLine()
    items.forEachIndexed { idx, (name, qty, unit) ->
        appendLine("${idx + 1}. $name — ${formatQty(qty)} $unit")
    }
    appendLine()
    appendLine("Meharbani farma kar rate aur delivery time confirm kar dein. Shukriya.")
}

fun shareText(context: Context, title: String, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(sendIntent, title))
}

fun shareViaWhatsApp(context: Context, phone: String, message: String) {
    val digits = phone.filter { it.isDigit() }
    val normalized = when {
        digits.startsWith("0") && digits.length == 11 -> "92${digits.drop(1)}"
        digits.startsWith("92") -> digits
        else -> digits
    }
    if (normalized.length >= 10) {
        val uri = Uri.parse("https://wa.me/$normalized?text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            return
        }
    }
    shareText(context, "Share via WhatsApp", message)
}

fun buildReceiptText(business: Business, sale: Sale, paperLabel: String = "58mm"): String {
    val sb = StringBuilder()
    val width = if (paperLabel == "58mm") 32 else 42
    val eq = "=".repeat(width)
    val dash = "-".repeat(width)
    val totalItems = sale.items.sumOf { it.qty }
    sb.appendLine(eq)
    sb.appendLine(business.name.uppercase(PK_LOCALE))
    if (business.address.isNotBlank()) sb.appendLine(business.address)
    if (business.phone.isNotBlank() || business.city.isNotBlank()) {
        sb.appendLine(listOf(business.phone, business.city).filter { it.isNotBlank() }.joinToString(" • "))
    }
    if (business.ntnOrStrn.isNotBlank()) sb.appendLine("NTN/STRN: ${business.ntnOrStrn}")
    sb.appendLine(eq)
    sb.appendLine("Invoice : ${sale.invoiceNumber}")
    sb.appendLine("Date    : ${formatTimestampDate(sale.createdAt?.toDate())} ${formatTimestampTime(sale.createdAt?.toDate())}")
    sb.appendLine("Customer: ${sale.customerName}")
    if (sale.customerCnicOrNtn.isNotBlank()) sb.appendLine("CNIC/NTN: ${sale.customerCnicOrNtn}")
    if (sale.cashierName.isNotBlank()) sb.appendLine("Cashier : ${sale.cashierName}")
    sb.appendLine("Status  : ${sale.paymentStatus} (${sale.paymentMethod})")
    sb.appendLine(dash)
    sale.items.forEachIndexed { i, item ->
        val wsTag = if (item.wholesaleRateUsed) " [WS]" else ""
        sb.appendLine("${i + 1}. ${item.name}$wsTag")
        sb.appendLine("   ${formatQty(item.qty)} ${item.unit} x ${formatPkr(item.unitPrice)}  =  ${formatPkr(item.lineTotal)}")
    }
    sb.appendLine(dash)
    sb.appendLine("Total Qty  : ${formatQty(totalItems)} (${sale.items.size} lines)")
    sb.appendLine("Subtotal   : ${formatPkr(sale.subtotal)}")
    if (sale.discountAmount > 0.0) sb.appendLine("Discount   : -${formatPkr(sale.discountAmount)}")
    if (sale.taxAmount > 0.0) {
        val taxLabel = if (business.taxEnabled && business.taxRatePercent > 0) "Tax (${business.taxRatePercent}%)" else "Tax"
        sb.appendLine("$taxLabel : ${formatPkr(sale.taxAmount)}")
    }
    sb.appendLine(eq)
    sb.appendLine("GRAND TOTAL: ${formatPkr(sale.grandTotal)}")
    sb.appendLine(eq)
    sb.appendLine("Paid (${sale.paymentMethod}): ${formatPkr(sale.paidAmount)}")
    if (sale.dueAmount > 0.0) sb.appendLine("Balance Due: ${formatPkr(sale.dueAmount)}")
    if (sale.changeAmount > 0.0) sb.appendLine("Change     : ${formatPkr(sale.changeAmount)}")
    if (sale.notes.isNotBlank()) sb.appendLine("Note       : ${sale.notes}")
    sb.appendLine(dash)
    sb.appendLine(business.receiptFooter.ifBlank { "Thank you for shopping with us!" })
    sb.appendLine("Powered by AT POS TRADER")
    return sb.toString()
}

fun printInvoicePdf(context: Context, business: Business, sale: Sale, format: String = "80mm") {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val jobName = "Invoice_${sale.invoiceNumber}_$format"
    val adapter = object : PrintDocumentAdapter() {
        private var pdfDocument: PdfDocument? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: android.os.Bundle?
        ) {
            pdfDocument = PdfDocument()
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder("$jobName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val doc = pdfDocument ?: return
            if (format == "A4") {
                drawA4InvoicePage(doc, business, sale)
            } else {
                drawThermalReceiptPage(doc, business, sale, format)
            }
            try {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                doc.close()
                pdfDocument = null
            }
        }
    }
    printManager.print(jobName, adapter, null)
}

private fun drawA4InvoicePage(doc: PdfDocument, business: Business, sale: Sale) {
    val pageWidth = 595
    val pageHeight = (842).coerceAtLeast(360 + sale.items.size * 26 + 220)
    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
    val page = doc.startPage(pageInfo)
    val c = page.canvas

    val darkTeal = android.graphics.Color.parseColor("#123B43")
    val primaryTeal = android.graphics.Color.parseColor("#087F8C")
    val lightTeal = android.graphics.Color.parseColor("#E7F5F5")
    val textDark = android.graphics.Color.parseColor("#182B32")
    val textMuted = android.graphics.Color.parseColor("#515F74")
    val border = android.graphics.Color.parseColor("#DCE5E9")
    val successGreen = android.graphics.Color.parseColor("#15966B")
    val errorRed = android.graphics.Color.parseColor("#D64B4B")
    val warnAmber = android.graphics.Color.parseColor("#C57B00")

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Header Banner
    paint.color = darkTeal
    c.drawRect(0f, 0f, pageWidth.toFloat(), 112f, paint)

    paint.color = android.graphics.Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 22f
    c.drawText(business.name.uppercase(PK_LOCALE), 32f, 44f, paint)

    paint.typeface = Typeface.DEFAULT
    paint.textSize = 10f
    paint.color = android.graphics.Color.parseColor("#D5ECEF")
    var infoY = 64f
    if (business.address.isNotBlank()) {
        c.drawText(business.address, 32f, infoY, paint)
        infoY += 14f
    }
    val contact = listOf(business.phone, business.city).filter { it.isNotBlank() }.joinToString("  •  ")
    if (contact.isNotBlank()) {
        c.drawText(contact, 32f, infoY, paint)
        infoY += 14f
    }
    if (business.ntnOrStrn.isNotBlank()) {
        c.drawText("NTN/STRN: ${business.ntnOrStrn}", 32f, infoY, paint)
    }

    // Right side INVOICE title
    paint.textAlign = Paint.Align.RIGHT
    paint.color = android.graphics.Color.parseColor("#9DF8CC")
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 24f
    c.drawText("INVOICE", pageWidth - 32f, 48f, paint)
    paint.color = android.graphics.Color.WHITE
    paint.textSize = 11f
    paint.typeface = Typeface.MONOSPACE
    c.drawText(sale.invoiceNumber, pageWidth - 32f, 68f, paint)
    paint.textAlign = Paint.Align.LEFT

    // Metadata box
    var y = 132f
    paint.color = lightTeal
    c.drawRoundRect(RectF(32f, y, pageWidth - 32f, y + 66f), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    paint.color = border
    c.drawRoundRect(RectF(32f, y, pageWidth - 32f, y + 66f), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    paint.textSize = 9.5f
    paint.color = textMuted
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    c.drawText("BILLED TO", 46f, y + 20f, paint)
    c.drawText("INVOICE DATE", 230f, y + 20f, paint)
    c.drawText("PAYMENT", 390f, y + 20f, paint)

    paint.textSize = 11f
    paint.color = textDark
    c.drawText(sale.customerName, 46f, y + 38f, paint)
    c.drawText("${formatTimestampDate(sale.createdAt?.toDate())} ${formatTimestampTime(sale.createdAt?.toDate())}", 230f, y + 38f, paint)
    c.drawText(sale.paymentMethod, 390f, y + 38f, paint)

    paint.typeface = Typeface.DEFAULT
    paint.textSize = 9.5f
    paint.color = textMuted
    if (sale.customerCnicOrNtn.isNotBlank()) {
        c.drawText("CNIC/NTN: ${sale.customerCnicOrNtn}", 46f, y + 54f, paint)
    } else if (sale.cashierName.isNotBlank()) {
        c.drawText("Cashier: ${sale.cashierName}", 46f, y + 54f, paint)
    }
    c.drawText("Total Items: ${formatQty(sale.items.sumOf { it.qty })} (${sale.items.size} lines)", 230f, y + 54f, paint)

    // Status Badge
    val statusColor = when (sale.paymentStatus) {
        "PAID" -> successGreen
        "PARTIAL" -> warnAmber
        else -> errorRed
    }
    paint.color = statusColor
    c.drawRoundRect(RectF(476f, y + 22f, 548f, y + 44f), 11f, 11f, paint)
    paint.color = android.graphics.Color.WHITE
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 9.5f
    c.drawText(sale.paymentStatus, 512f, y + 36.5f, paint)
    paint.textAlign = Paint.Align.LEFT

    // Table Header
    y += 88f
    paint.color = primaryTeal
    c.drawRoundRect(RectF(32f, y, pageWidth - 32f, y + 26f), 4f, 4f, paint)
    paint.color = android.graphics.Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 10f
    c.drawText("#", 42f, y + 17f, paint)
    c.drawText("ITEM DESCRIPTION", 68f, y + 17f, paint)
    paint.textAlign = Paint.Align.RIGHT
    c.drawText("QTY", 365f, y + 17f, paint)
    c.drawText("RATE", 455f, y + 17f, paint)
    c.drawText("TOTAL", 550f, y + 17f, paint)
    paint.textAlign = Paint.Align.LEFT

    // Table Rows
    y += 26f
    sale.items.forEachIndexed { idx, item ->
        val rowH = 26f
        if (idx % 2 == 1) {
            paint.color = android.graphics.Color.parseColor("#F5F8FA")
            c.drawRect(32f, y, pageWidth - 32f, y + rowH, paint)
        }
        paint.color = border
        c.drawLine(32f, y + rowH, pageWidth - 32f, y + rowH, paint)

        paint.typeface = Typeface.DEFAULT
        paint.textSize = 10f
        paint.color = textMuted
        c.drawText("${idx + 1}", 42f, y + 17f, paint)

        paint.color = textDark
        val label = item.name.take(36) + if (item.wholesaleRateUsed) " (WS)" else ""
        c.drawText(label, 68f, y + 17f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.typeface = Typeface.MONOSPACE
        c.drawText("${formatQty(item.qty)} ${item.unit}", 365f, y + 17f, paint)
        c.drawText(formatPkr(item.unitPrice), 455f, y + 17f, paint)
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        c.drawText(formatPkr(item.lineTotal), 550f, y + 17f, paint)
        paint.textAlign = Paint.Align.LEFT
        y += rowH
    }

    // Totals Box
    y += 18f
    val boxLeft = 335f
    val labelX = boxLeft + 12f
    val valX = 550f
    fun drawTotalRow(label: String, value: String, color: Int = textDark, bold: Boolean = false) {
        paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        paint.textSize = if (bold) 11f else 10f
        paint.color = if (bold) color else textMuted
        c.drawText(label, labelX, y + 14f, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        paint.color = color
        c.drawText(value, valX, y + 14f, paint)
        paint.textAlign = Paint.Align.LEFT
        y += 20f
    }

    drawTotalRow("Subtotal", formatPkr(sale.subtotal))
    if (sale.discountAmount > 0.0) drawTotalRow("Discount", "-${formatPkr(sale.discountAmount)}", primaryTeal)
    if (sale.taxAmount > 0.0) {
        val taxLbl = if (business.taxEnabled && business.taxRatePercent > 0) "Tax (${business.taxRatePercent}%)" else "Tax"
        drawTotalRow(taxLbl, formatPkr(sale.taxAmount))
    }

    paint.color = darkTeal
    c.drawRoundRect(RectF(boxLeft, y + 2f, pageWidth - 32f, y + 32f), 6f, 6f, paint)
    paint.color = android.graphics.Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 12f
    c.drawText("GRAND TOTAL", labelX, y + 21f, paint)
    paint.textAlign = Paint.Align.RIGHT
    paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    c.drawText(formatPkr(sale.grandTotal), valX, y + 21f, paint)
    paint.textAlign = Paint.Align.LEFT
    y += 40f

    drawTotalRow("Paid (${sale.paymentMethod})", formatPkr(sale.paidAmount), successGreen, bold = true)
    if (sale.dueAmount > 0.0) drawTotalRow("Balance Due", formatPkr(sale.dueAmount), errorRed, bold = true)
    if (sale.changeAmount > 0.0) drawTotalRow("Change", formatPkr(sale.changeAmount), textDark)

    // Real scannable QR code + Code 128 barcode on left bottom of summary
    val barcodeY = (y - 72f).coerceAtLeast(132f + 88f + sale.items.size * 26f + 46f)
    val qrPayload = "INV:${sale.invoiceNumber}|TOT:${sale.grandTotal}|DATE:${formatTimestampDate(sale.createdAt?.toDate())}|STORE:${business.name.take(24)}"
    CodeGenerator.drawRealQrCode(
        canvas = c,
        content = qrPayload,
        left = 32f,
        top = barcodeY - 6f,
        size = 58f,
        fgColor = textDark
    )
    drawPdfBarcode(c, sale.invoiceNumber, 102f, barcodeY + 4f, 162f, 32f)
    paint.typeface = Typeface.MONOSPACE
    paint.textSize = 8.5f
    paint.color = textMuted
    c.drawText(sale.invoiceNumber, 102f, barcodeY + 47f, paint)

    if (sale.notes.isNotBlank()) {
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 9.5f
        paint.color = textMuted
        c.drawText("Note: ${sale.notes.take(55)}", 32f, barcodeY + 68f, paint)
    }

    // Footer
    val footerY = pageHeight - 48f
    paint.color = border
    c.drawLine(32f, footerY - 12f, pageWidth - 32f, footerY - 12f, paint)
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 10f
    paint.color = textDark
    c.drawText(business.receiptFooter.ifBlank { "Thank you for shopping with us!" }, pageWidth / 2f, footerY + 4f, paint)
    paint.typeface = Typeface.DEFAULT
    paint.textSize = 8.5f
    paint.color = textMuted
    c.drawText("Powered by AT POS TRADER • Smart POS, Smart Business", pageWidth / 2f, footerY + 18f, paint)

    doc.finishPage(page)
}

private fun drawThermalReceiptPage(doc: PdfDocument, business: Business, sale: Sale, format: String) {
    val is58 = format == "58mm"
    val pageWidth = if (is58) 216 else 296
    val margin = 12f
    val contentW = pageWidth - margin * 2
    val centerX = pageWidth / 2f
    val baseLines = 18 + sale.items.size * 2
    val pageHeight = (baseLines * 14 + 195).coerceAtLeast(430)

    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
    val page = doc.startPage(pageInfo)
    val c = page.canvas
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val black = android.graphics.Color.parseColor("#182B32")
    val muted = android.graphics.Color.parseColor("#515F74")

    var y = 24f
    p.color = black
    p.textAlign = Paint.Align.CENTER
    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    p.textSize = if (is58) 12f else 14f
    c.drawText(business.name.uppercase(PK_LOCALE), centerX, y, p)
    y += 14f

    p.typeface = Typeface.DEFAULT
    p.textSize = if (is58) 7.5f else 8.5f
    p.color = muted
    if (business.address.isNotBlank()) {
        c.drawText(business.address.take(if (is58) 34 else 46), centerX, y, p)
        y += 11f
    }
    val contact = listOf(business.phone, business.city).filter { it.isNotBlank() }.joinToString(" • ")
    if (contact.isNotBlank()) {
        c.drawText(contact, centerX, y, p)
        y += 11f
    }
    if (business.ntnOrStrn.isNotBlank()) {
        c.drawText("NTN/STRN: ${business.ntnOrStrn}", centerX, y, p)
        y += 11f
    }

    p.color = black
    c.drawLine(margin, y, pageWidth - margin, y, p)
    y += 13f

    p.typeface = Typeface.MONOSPACE
    p.textSize = if (is58) 7.5f else 8.5f
    fun pairLine(left: String, right: String, bold: Boolean = false) {
        p.typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        p.textAlign = Paint.Align.LEFT
        c.drawText(left, margin, y, p)
        p.textAlign = Paint.Align.RIGHT
        c.drawText(right, pageWidth - margin, y, p)
        y += 12f
    }

    pairLine("Inv: ${sale.invoiceNumber}", formatTimestampDate(sale.createdAt?.toDate()))
    pairLine("Cust: ${sale.customerName.take(if (is58) 15 else 22)}", formatTimestampTime(sale.createdAt?.toDate()))
    if (sale.customerCnicOrNtn.isNotBlank()) pairLine("CNIC/NTN", sale.customerCnicOrNtn.take(if (is58) 16 else 24))
    if (sale.cashierName.isNotBlank()) pairLine("Cashier: ${sale.cashierName.take(18)}", sale.paymentStatus)

    c.drawLine(margin, y - 5f, pageWidth - margin, y - 5f, p)
    y += 6f

    sale.items.forEach { item ->
        p.textAlign = Paint.Align.LEFT
        p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        c.drawText(item.name.take(if (is58) 26 else 36), margin, y, p)
        y += 11f
        pairLine(
            "  ${formatQty(item.qty)} ${item.unit} x ${formatPkr(item.unitPrice)}",
            formatPkr(item.lineTotal)
        )
    }

    c.drawLine(margin, y - 5f, pageWidth - margin, y - 5f, p)
    y += 6f

    pairLine("Subtotal", formatPkr(sale.subtotal))
    if (sale.discountAmount > 0.0) pairLine("Discount", "-${formatPkr(sale.discountAmount)}")
    if (sale.taxAmount > 0.0) pairLine("Tax", formatPkr(sale.taxAmount))
    p.textSize = if (is58) 9.5f else 11f
    pairLine("GRAND TOTAL", formatPkr(sale.grandTotal), bold = true)
    p.textSize = if (is58) 7.5f else 8.5f
    pairLine("Paid (${sale.paymentMethod})", formatPkr(sale.paidAmount))
    if (sale.dueAmount > 0.0) pairLine("Balance Due", formatPkr(sale.dueAmount), bold = true)
    if (sale.changeAmount > 0.0) pairLine("Change", formatPkr(sale.changeAmount))

    y += 8f
    drawPdfBarcode(c, sale.invoiceNumber, margin + 6f, y, contentW - 12f, 28f)
    y += 34f
    val thermalQrSize = if (is58) 54f else 64f
    val thermalQrPayload = "INV:${sale.invoiceNumber}|TOT:${sale.grandTotal}|STORE:${business.name.take(20)}"
    CodeGenerator.drawRealQrCode(
        canvas = c,
        content = thermalQrPayload,
        left = centerX - thermalQrSize / 2f,
        top = y,
        size = thermalQrSize,
        fgColor = black
    )
    y += thermalQrSize + 10f

    p.textAlign = Paint.Align.CENTER
    p.typeface = Typeface.DEFAULT
    p.textSize = if (is58) 7.5f else 8.5f
    p.color = black
    c.drawText(business.receiptFooter.ifBlank { "Thank you for shopping!" }, centerX, y, p)
    y += 11f
    p.color = muted
    c.drawText("Powered by AT POS TRADER", centerX, y, p)

    doc.finishPage(page)
}

private fun drawPdfBarcode(canvas: Canvas, code: String, x: Float, y: Float, width: Float, height: Float) {
    CodeGenerator.drawRealCode128Barcode(
        canvas = canvas,
        content = code.ifBlank { "INV-0001" },
        left = x,
        top = y,
        width = width,
        height = height,
        fgColor = android.graphics.Color.parseColor("#182B32")
    )
}
