package com.example.core

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.Business
import com.example.data.model.CashClosing
import com.example.data.model.Sale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.UUID

data class PairedPrinter(
    val name: String,
    val address: String
)

object BluetoothPrinterManager {
    private const val PREFS_NAME = "at_pos_prefs"
    private const val KEY_PRINTER_ADDR = "bt_printer_address"
    private const val KEY_PRINTER_NAME = "bt_printer_name"
    private const val KEY_PRINTER_WIDTH = "bt_printer_width" // "58mm" or "80mm"

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            emptyArray()
        }
    }

    fun hasPermissions(context: Context): Boolean {
        val perms = requiredPermissions()
        return perms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun getSavedPrinter(context: Context): PairedPrinter? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val addr = prefs.getString(KEY_PRINTER_ADDR, null)?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs.getString(KEY_PRINTER_NAME, "Thermal Printer").orEmpty().ifBlank { "Thermal Printer" }
        return PairedPrinter(name = name, address = addr)
    }

    fun getSavedWidth(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PRINTER_WIDTH, "58mm") ?: "58mm"
    }

    fun savePrinter(context: Context, printer: PairedPrinter?, width: String = getSavedWidth(context)) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRINTER_ADDR, printer?.address.orEmpty())
            .putString(KEY_PRINTER_NAME, printer?.name.orEmpty())
            .putString(KEY_PRINTER_WIDTH, if (width == "80mm") "80mm" else "58mm")
            .apply()
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): Result<List<PairedPrinter>> {
        if (!hasPermissions(context)) {
            return Result.failure(IllegalStateException("Bluetooth permission required."))
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return Result.failure(IllegalStateException("Bluetooth not available on this device."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Please turn on Bluetooth first."))
        }
        val devices = adapter.bondedDevices
            ?.map {
                PairedPrinter(
                    name = runCatching { it.name }.getOrNull().orEmpty().ifBlank { "BT Device" },
                    address = it.address
                )
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
        return Result.success(devices)
    }

    @SuppressLint("MissingPermission")
    suspend fun sendRawBytes(
        context: Context,
        address: String,
        data: ByteArray,
        maxRetries: Int = 3
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasPermissions(context)) {
            return@withContext Result.failure(IllegalStateException("Bluetooth permission required."))
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth not available."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Please turn on Bluetooth first."))
        }
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (_: Exception) {
            return@withContext Result.failure(IllegalStateException("Saved printer address is invalid. Please re-pair printer."))
        }

        var lastError: Exception? = null
        val attempts = maxRetries.coerceIn(1, 3)
        for (attempt in 1..attempts) {
            var socket: BluetoothSocket? = null
            try {
                runCatching { adapter.cancelDiscovery() }
                socket = createThermalSocket(device, attempt)
                socket.connect()
                socket.outputStream.write(data)
                socket.outputStream.flush()
                delay(120) // Allow thermal buffer to drain before closing socket
                return@withContext Result.success(Unit)
            } catch (e: Exception) {
                lastError = e
                runCatching { socket?.close() }
                if (attempt < attempts) {
                    delay(350L * attempt)
                }
            } finally {
                runCatching { socket?.close() }
            }
        }
        Result.failure(
            IllegalStateException(
                "Printer reconnect failed after $attempts tries (${lastError?.message ?: "check power, paper & pairing"})."
            )
        )
    }

    @SuppressLint("MissingPermission")
    private fun createThermalSocket(device: android.bluetooth.BluetoothDevice, attempt: Int): BluetoothSocket {
        return when (attempt) {
            1 -> device.createRfcommSocketToServiceRecord(SPP_UUID)
            2 -> device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            else -> {
                // Fallback for low-cost 58mm/80mm thermal printers whose SDP record fails to advertise SPP UUID
                runCatching {
                    val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    m.invoke(device, 1) as BluetoothSocket
                }.getOrElse {
                    device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                }
            }
        }
    }

    /** Returns true if text contains Arabic/Urdu script characters that CP437 thermal printers cannot render natively. */
    fun hasUnsupportedThermalScript(text: String): Boolean {
        return text.any { ch ->
            ch.code in 0x0600..0x06FF || ch.code in 0x0750..0x077F || ch.code in 0xFB50..0xFDFF || ch.code in 0xFE70..0xFEFF
        }
    }

    fun saleHasUrduScript(business: Business, sale: Sale): Boolean {
        return hasUnsupportedThermalScript(business.name) ||
            hasUnsupportedThermalScript(business.address) ||
            hasUnsupportedThermalScript(business.receiptFooter) ||
            hasUnsupportedThermalScript(sale.customerName) ||
            hasUnsupportedThermalScript(sale.notes) ||
            sale.items.any { hasUnsupportedThermalScript(it.name) }
    }

    /**
     * Converts Unicode punctuation, Rupee symbols, Urdu-Indic digits, and Urdu/Arabic letters
     * into safe ASCII/Roman-Urdu characters so 58mm/80mm CP437 thermal printers never output garbled bytes.
     */
    fun sanitizeForThermal(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '×' -> sb.append('x')
                '•', '·', '▪', '●' -> sb.append('|')
                '—', '–', '−' -> sb.append('-')
                '‘', '’', '‚' -> sb.append('\'')
                '“', '”', '„' -> sb.append('"')
                '…' -> sb.append("...")
                '₨', '₹' -> sb.append("Rs ")
                '۰', '٠' -> sb.append('0')
                '۱', '١' -> sb.append('1')
                '۲', '٢' -> sb.append('2')
                '۳', '٣' -> sb.append('3')
                '۴', '٤' -> sb.append('4')
                '۵', '٥' -> sb.append('5')
                '۶', '٦' -> sb.append('6')
                '۷', '٧' -> sb.append('7')
                '۸', '٨' -> sb.append('8')
                '۹', '٩' -> sb.append('9')
                '،' -> sb.append(',')
                '؛' -> sb.append(';')
                '؟' -> sb.append('?')
                '۔' -> sb.append('.')
                'ا', 'آ', 'أ', 'إ', 'ٱ', 'ع' -> sb.append('a')
                'ب' -> sb.append('b')
                'پ' -> sb.append('p')
                'ت', 'ٹ', 'ط' -> sb.append('t')
                'ث', 'س', 'ص' -> sb.append('s')
                'ج' -> sb.append('j')
                'چ' -> sb.append("ch")
                'ح', 'ہ', 'ھ', 'ه', 'ة' -> sb.append('h')
                'خ' -> sb.append("kh")
                'د', 'ڈ' -> sb.append('d')
                'ذ', 'ز', 'ض', 'ظ' -> sb.append('z')
                'ر', 'ڑ' -> sb.append('r')
                'ژ' -> sb.append("zh")
                'ش' -> sb.append("sh")
                'غ' -> sb.append("gh")
                'ف' -> sb.append('f')
                'ق', 'ک', 'ك' -> sb.append('k')
                'گ' -> sb.append('g')
                'ل' -> sb.append('l')
                'م' -> sb.append('m')
                'ن', 'ں' -> sb.append('n')
                'و', 'ؤ' -> sb.append('o')
                'ی', 'ي', 'ئ', 'ے' -> sb.append('y')
                'ء', '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652', '\u0670' -> {}
                else -> {
                    if (ch.code in 0x20..0x7E) {
                        sb.append(ch)
                    } else if (ch == '\t') {
                        sb.append(' ')
                    } else if (ch.code > 0x7E && !ch.isWhitespace()) {
                        sb.append('?')
                    } else {
                        sb.append(' ')
                    }
                }
            }
        }
        return sb.toString()
    }

    suspend fun printTestPage(context: Context, printer: PairedPrinter, width: String, businessName: String): Result<Unit> {
        val cols = if (width == "80mm") 48 else 32
        val bytes = EscPosBuilder(cols)
            .init()
            .alignCenter()
            .bold(true)
            .doubleSize(true)
            .line(businessName.ifBlank { "AT POS TRADER" })
            .doubleSize(false)
            .bold(false)
            .line("Thermal Printer Connected")
            .divider()
            .alignLeft()
            .pair("Printer:", printer.name.take(cols - 9))
            .pair("Paper Width:", width)
            .pair("Date:", todayDayKey())
            .divider()
            .alignCenter()
            .barcodeCode39("ATPOS-OK")
            .line("Ready for fast billing!")
            .feedAndCut()
            .build()
        return sendRawBytes(context, printer.address, bytes)
    }

    suspend fun printSaleReceipt(
        context: Context,
        business: Business,
        sale: Sale,
        printer: PairedPrinter? = getSavedPrinter(context),
        width: String = getSavedWidth(context)
    ): Result<Unit> {
        val target = printer
            ?: return Result.failure(IllegalStateException("No Bluetooth printer selected."))
        val cols = if (width == "80mm") 48 else 32
        val b = EscPosBuilder(cols)
            .init()
            .alignCenter()
            .bold(true)
            .doubleSize(true)
            .line(business.name.uppercase().take(cols / 2 + 6))
            .doubleSize(false)
            .bold(false)

        if (business.address.isNotBlank()) b.line(business.address)
        if (business.phone.isNotBlank() || business.city.isNotBlank()) {
            b.line(listOf(business.phone, business.city).filter { it.isNotBlank() }.joinToString(" | "))
        }
        if (business.ntnOrStrn.isNotBlank()) {
            b.line("NTN/STRN: ${business.ntnOrStrn}")
        }
        b.divider()
            .alignLeft()
            .pair("Inv:", sale.invoiceNumber)
            .pair("Date:", "${formatTimestampDate(sale.createdAt?.toDate())} ${formatTimestampTime(sale.createdAt?.toDate())}")
            .pair("Cust:", sale.customerName.take(cols - 7))
        if (sale.customerCnicOrNtn.isNotBlank()) {
            b.pair("CNIC/NTN:", sale.customerCnicOrNtn.take(cols - 10))
        }
        if (sale.cashierName.isNotBlank()) b.pair("Cashier:", sale.cashierName.take(cols - 9))
        b.divider()
            .bold(true)
            .pair("ITEM / QTY", "TOTAL")
            .bold(false)
            .divider('-')

        sale.items.forEach { item ->
            val name = item.name + if (item.wholesaleRateUsed) " (WS)" else ""
            b.line(name.take(cols))
            val qtyLine = "  ${formatQty(item.qty)} ${item.unit} x ${formatPkr(item.unitPrice)}"
            b.pair(qtyLine, formatPkr(item.lineTotal))
        }

        b.divider()
            .pair("Items: ${sale.items.size}", "Qty: ${formatQty(sale.items.sumOf { it.qty })}")
            .pair("Subtotal", formatPkr(sale.subtotal))
        if (sale.discountAmount > 0.0) b.pair("Discount", "-${formatPkr(sale.discountAmount)}")
        if (sale.taxAmount > 0.0) {
            val taxLabel = if (business.taxEnabled && business.taxRatePercent > 0.0) "Tax (${business.taxRatePercent}%)" else "Tax"
            b.pair(taxLabel, formatPkr(sale.taxAmount))
        }
        b.divider('=')
            .bold(true)
            .pair("GRAND TOTAL", formatPkr(sale.grandTotal))
            .bold(false)
            .pair("Paid (${sale.paymentMethod})", formatPkr(sale.paidAmount))
        if (sale.dueAmount > 0.0) b.pair("Balance Due", formatPkr(sale.dueAmount))
        if (sale.changeAmount > 0.0) b.pair("Change", formatPkr(sale.changeAmount))
        b.divider()
            .alignCenter()
            .barcodeCode39(sale.invoiceNumber)
            .line(business.receiptFooter.ifBlank { "Thank you for shopping with us!" })
            .line("Powered by AT POS TRADER")
            .feedAndCut()

        return sendRawBytes(context, target.address, b.build())
    }

    suspend fun printShiftZReport(
        context: Context,
        businessName: String,
        closing: CashClosing,
        cashierName: String,
        printer: PairedPrinter? = getSavedPrinter(context),
        width: String = getSavedWidth(context)
    ): Result<Unit> {
        val target = printer
            ?: return Result.failure(IllegalStateException("No Bluetooth printer selected."))
        val cols = if (width == "80mm") 48 else 32
        val bytes = EscPosBuilder(cols)
            .init()
            .alignCenter()
            .bold(true)
            .line(businessName.uppercase())
            .line("SHIFT CLOSING Z-REPORT")
            .bold(false)
            .divider()
            .alignLeft()
            .pair("Date:", closing.dayKey)
            .pair("Cashier:", cashierName.ifBlank { closing.userName }.ifBlank { "Owner" })
            .divider('-')
            .pair("Opening Cash", formatPkr(closing.openingCash))
            .pair("Cash Sales (+)", formatPkr(closing.cashSales))
            .pair("Cash Expenses (-)", formatPkr(closing.cashExpenses))
            .divider('=')
            .bold(true)
            .pair("Expected Cash", formatPkr(closing.expectedCash))
            .pair("Actual Counted", formatPkr(closing.actualCash))
            .pair("Variance", formatPkr(closing.variance))
            .bold(false)
            .divider('-')
            .apply {
                if (closing.notes.isNotBlank()) line("Note: ${closing.notes}")
            }
            .alignCenter()
            .line("Signature: _________________")
            .line("AT POS TRADER")
            .feedAndCut()
            .build()
        return sendRawBytes(context, target.address, bytes)
    }

    private class EscPosBuilder(private val cols: Int) {
        private val out = ByteArrayOutputStream()
        private val charset: Charset = Charset.forName("CP437")

        fun init(): EscPosBuilder = apply {
            out.write(byteArrayOf(0x1B, 0x40)) // ESC @
        }

        fun alignLeft(): EscPosBuilder = apply {
            out.write(byteArrayOf(0x1B, 0x61, 0x00))
        }

        fun alignCenter(): EscPosBuilder = apply {
            out.write(byteArrayOf(0x1B, 0x61, 0x01))
        }

        fun bold(enabled: Boolean): EscPosBuilder = apply {
            out.write(byteArrayOf(0x1B, 0x45, if (enabled) 0x01 else 0x00))
        }

        fun doubleSize(enabled: Boolean): EscPosBuilder = apply {
            out.write(byteArrayOf(0x1D, 0x21, if (enabled) 0x11 else 0x00))
        }

        fun line(text: String): EscPosBuilder = apply {
            val clean = sanitizeForThermal(text)
            out.write(clean.toByteArray(charset))
            out.write(0x0A)
        }

        fun divider(ch: Char = '-'): EscPosBuilder = line(ch.toString().repeat(cols))

        fun pair(left: String, right: String): EscPosBuilder {
            val l = sanitizeForThermal(left)
            val r = sanitizeForThermal(right)
            val maxLeft = (cols - r.length - 1).coerceAtLeast(1)
            val trimmedLeft = if (l.length > maxLeft) l.take(maxLeft) else l
            val spaces = (cols - trimmedLeft.length - r.length).coerceAtLeast(1)
            return line(trimmedLeft + " ".repeat(spaces) + r)
        }

        fun barcodeCode39(raw: String): EscPosBuilder = apply {
            val code = raw.uppercase().filter { it in '0'..'9' || it in 'A'..'Z' || it == '-' }.ifBlank { "ATPOS" }
            out.write(byteArrayOf(0x1D, 0x68, 52)) // height 52 dots
            out.write(byteArrayOf(0x1D, 0x77, 2))  // module width 2
            out.write(byteArrayOf(0x1D, 0x48, 2))  // HRI text below
            out.write(byteArrayOf(0x1D, 0x6B, 4))  // Code39 (NUL terminated)
            out.write(code.toByteArray(charset))
            out.write(0x00)
            out.write(0x0A)
        }

        fun feedAndCut(): EscPosBuilder = apply {
            out.write(byteArrayOf(0x1B, 0x64, 4)) // feed 4 lines
            out.write(byteArrayOf(0x1D, 0x56, 66, 0)) // partial cut (ignored cleanly by printers without cutter)
        }

        fun build(): ByteArray = out.toByteArray()
    }
}
