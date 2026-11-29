package com.example.core.printing

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EscPosPrinterManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfGenerator: PdfInvoiceGenerator
) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val cairoTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
    }

    fun renderReceiptBitmap(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences
    ): Bitmap {
        val width = prefs.printerPaperWidth.pixelWidth
        val pad = 12
        val contentWidth = width - pad * 2
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = if (prefs.printerPaperWidth == PaperWidthMm.MM_58) 22f else 28f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = if (prefs.printerPaperWidth == PaperWidthMm.MM_58) 17f else 21f
            color = Color.BLACK
        }

        val dispCurr = CurrencyCode.fromCode(invoice.displayCurrency)
        val lines = buildString {
            append("${prefs.storeName}\n")
            append("${prefs.storeSubtitle}\n")
            if (prefs.storePhone.isNotBlank()) append("هاتف: ${prefs.storePhone}\n")
            if (prefs.storeAddress.isNotBlank()) append("${prefs.storeAddress}\n")
            append("--------------------------------\n")
            append("فاتورة مبيع #${invoice.invoiceNumber}\n")
            append("${NumberFormatter.formatDateTime(invoice.createdAt, prefs.digitStyle)}\n")
            append("الزبون: ${invoice.customerName}\n")
            append("البائع: ${invoice.userName}\n")
            append("--------------------------------\n")
            items.forEach { item ->
                val lineDisp = CurrencyConverter.fromUsd(item.lineTotalUsd, dispCurr, invoice.exchangeRateAtCreation)
                append("${item.productName}\n")
                append("  ${NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle)} × " +
                    "${NumberFormatter.formatCurrency(CurrencyConverter.fromUsd(item.unitPriceUsd, dispCurr, invoice.exchangeRateAtCreation), dispCurr, prefs.digitStyle)}" +
                    " = ${NumberFormatter.formatCurrency(lineDisp, dispCurr, prefs.digitStyle)}\n")
            }
            append("--------------------------------\n")
            val totalDisp = CurrencyConverter.fromUsd(invoice.totalUsd, dispCurr, invoice.exchangeRateAtCreation)
            val paidDisp = CurrencyConverter.fromUsd(invoice.paidUsd, dispCurr, invoice.exchangeRateAtCreation)
            val remDisp = CurrencyConverter.fromUsd(invoice.remainingUsd, dispCurr, invoice.exchangeRateAtCreation)
            append("الإجمالي: ${NumberFormatter.formatCurrency(totalDisp, dispCurr, prefs.digitStyle)}\n")
            append("المدفوع: ${NumberFormatter.formatCurrency(paidDisp, dispCurr, prefs.digitStyle)}\n")
            if (invoice.remainingUsd > 0.0) {
                append("المتبقي دين: ${NumberFormatter.formatCurrency(remDisp, dispCurr, prefs.digitStyle)}\n")
            }
            append("--------------------------------\n")
            append("${prefs.invoiceFooter}\n")
        }

        val titleLayout = StaticLayout.Builder.obtain(prefs.storeName, 0, prefs.storeName.length, headerPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val bodyLayout = StaticLayout.Builder.obtain(lines, 0, lines.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.0f)
            .build()

        val totalHeight = titleLayout.height + bodyLayout.height + 40
        val bmp = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.translate(pad.toFloat(), 12f)
        titleLayout.draw(canvas)
        canvas.translate(0f, titleLayout.height.toFloat() + 6f)
        bodyLayout.draw(canvas)
        canvas.restore()
        return bmp
    }

    /**
     * Converts monochrome bitmap to ESC/POS GS v 0 raster command for crisp Arabic thermal printing.
     */
    fun buildEscPosRasterBytes(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val widthBytes = (width + 7) / 8

        val out = ByteArrayOutputStream()
        // Initialize printer: ESC @
        out.write(byteArrayOf(0x1B, 0x40))
        // GS v 0 m xL xH yL yH
        out.write(
            byteArrayOf(
                0x1D, 0x76, 0x30, 0x00,
                (widthBytes and 0xFF).toByte(),
                ((widthBytes shr 8) and 0xFF).toByte(),
                (height and 0xFF).toByte(),
                ((height shr 8) and 0xFF).toByte()
            )
        )

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        for (y in 0 until height) {
            for (xByte in 0 until widthBytes) {
                var b = 0
                for (bit in 0 until 8) {
                    val x = xByte * 8 + bit
                    if (x < width) {
                        val color = pixels[y * width + x]
                        val lum = (Color.red(color) * 30 + Color.green(color) * 59 + Color.blue(color) * 11) / 100
                        if (lum < 150) {
                            b = b or (1 shl (7 - bit))
                        }
                    }
                }
                out.write(b)
            }
        }
        // Feed & partial cut: ESC d 4 + GS V 1
        out.write(byteArrayOf(0x1B, 0x64, 0x04, 0x1D, 0x56, 0x01))
        return out.toByteArray()
    }

    suspend fun printThermalInvoice(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bitmap = renderReceiptBitmap(invoice, items, prefs)
        val payload = buildEscPosRasterBytes(bitmap)
        sendRawEscPos(payload, prefs)
    }

    suspend fun printTestPage(prefs: AppPreferences): Result<Unit> = withContext(Dispatchers.IO) {
        val width = prefs.printerPaperWidth.pixelWidth
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 22f
            color = Color.BLACK
        }
        val msg = "${prefs.storeName}\nاختبار الطابعة الحرارية (${prefs.printerPaperWidth.mm}mm)\nالعربية تعمل بنجاح ✓"
        val layout = StaticLayout.Builder.obtain(msg, 0, msg.length, paint, width - 24)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val bmp = Bitmap.createBitmap(width, layout.height + 32, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply {
            drawColor(Color.WHITE)
            translate(12f, 12f)
            layout.draw(this)
        }
        sendRawEscPos(buildEscPosRasterBytes(bmp), prefs)
    }

    @SuppressLint("MissingPermission")
    private fun sendRawEscPos(payload: ByteArray, prefs: AppPreferences): Result<Unit> = runCatching {
        when (prefs.printerType) {
            PrinterConnectionType.WIFI -> {
                val parts = prefs.printerAddress.split(":")
                val host = parts.getOrNull(0)?.trim().orEmpty()
                val port = parts.getOrNull(1)?.toIntOrNull() ?: 9100
                require(host.isNotBlank()) { "يرجى إدخال عنوان IP للطابعة في الإعدادات" }
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 4000)
                    socket.getOutputStream().use { it.write(payload); it.flush() }
                }
            }
            PrinterConnectionType.BLUETOOTH -> {
                val btManager = context.getSystemService(BluetoothManager::class.java)
                val adapter = btManager?.adapter ?: error("البلوتوث غير مدعوم على هذا الجهاز")
                require(prefs.printerAddress.isNotBlank()) { "يرجى اختيار طابعة بلوتوث من الإعدادات" }
                val device = adapter.getRemoteDevice(prefs.printerAddress)
                device.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
                    socket.connect()
                    socket.outputStream.use { it.write(payload); it.flush() }
                }
            }
            PrinterConnectionType.USB -> {
                val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                val device = usbManager.deviceList.values.firstOrNull()
                    ?: error("لا توجد طابعة USB متصلة")
                require(usbManager.hasPermission(device)) { "يرجى منح صلاحية USB للطابعة" }
                val iface = device.getInterface(0)
                val endpoint = (0 until iface.endpointCount)
                    .map { iface.getEndpoint(it) }
                    .firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
                    ?: error("تعذر العثور على منفذ الإخراج لطابعة USB")
                val conn = usbManager.openDevice(device) ?: error("تعذر فتح اتصال USB")
                try {
                    conn.claimInterface(iface, true)
                    conn.bulkTransfer(endpoint, payload, payload.size, 5000)
                } finally {
                    runCatching { conn.releaseInterface(iface) }
                    conn.close()
                }
            }
            PrinterConnectionType.ANDROID_PRINT -> {
                error("يرجى استخدام خيار طباعة A4 لطابعات النظام")
            }
        }
    }

    fun printA4ViaAndroidPrintService(
        activityContext: Context,
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = "فاتورة_${invoice.invoiceNumber}"
        var currentPdfFile: File? = null

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val media = newAttributes.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
                val targetW = ((media.widthMils * 72f) / 1000f).toInt().coerceAtLeast(300)
                val targetH = ((media.heightMils * 72f) / 1000f).toInt().coerceAtLeast(400)
                currentPdfFile = pdfGenerator.generateSalesInvoicePdf(
                    invoice = invoice,
                    items = items,
                    prefs = prefs,
                    customerPhone = customerPhone,
                    customerAddress = customerAddress,
                    pageWidth = targetW,
                    pageHeight = targetH
                )
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val pdf = currentPdfFile ?: pdfGenerator.generateSalesInvoicePdf(
                    invoice = invoice,
                    items = items,
                    prefs = prefs,
                    customerPhone = customerPhone,
                    customerAddress = customerAddress
                )
                try {
                    FileInputStream(pdf).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val defaultAttrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, defaultAttrs)
    }

    fun printPdfFile(activityContext: Context, pdfFile: File, jobName: String) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val defaultAttrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, defaultAttrs)
    }
}
