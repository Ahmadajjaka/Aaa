package com.example.core.printing

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.ArabicNumberToWords
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.ProfitAnalyticsRow
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PdfInvoiceGenerator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cairoTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
    }

    private fun exportsDir(): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun generateSalesInvoicePdf(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences,
        customerPhone: String? = null,
        customerAddress: String? = null,
        pageWidth: Int = 595,
        pageHeight: Int = 842
    ): File {
        val doc = PdfDocument()
        val logicalW = 595f
        val scale = pageWidth.toFloat() / logicalW
        val logicalH = (pageHeight.toFloat() / scale).coerceAtLeast(700f)

        val navyColor = Color.parseColor("#1A334D")
        val goldColor = Color.parseColor("#C89B4B")
        val softGoldColor = Color.parseColor("#EED484")
        val slatePillColor = Color.parseColor("#DDE3EC")
        val paperBgColor = Color.parseColor("#FAFBFD")
        val stampBlue = Color.parseColor("#1E40AF")
        val redCancel = Color.parseColor("#B91C1C")

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun preparePageCanvas(c: Canvas) {
            c.drawColor(paperBgColor)
            c.save()
            c.scale(scale, scale)
            val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F1F5F9")
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            c.drawCircle(logicalW * 0.14f, logicalH * 0.45f, 90f, watermarkPaint)
            c.drawCircle(logicalW * 0.86f, logicalH * 0.72f, 110f, watermarkPaint)
        }

        preparePageCanvas(canvas)

        // Top-left MAMO Hardware Store Emblem positioned cleanly ABOVE the header wave
        MamoInvoiceArtRenderer.drawMamoHouseLogo(canvas, 28f, 10f, 86f, navyColor, goldColor)

        val storeTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 24f
            color = navyColor
            isFakeBoldText = true
        }
        val subtitleGoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 13.5f
            color = goldColor
            isFakeBoldText = true
        }
        val pillWhitePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 9.5f
            color = Color.WHITE
            isFakeBoldText = true
        }
        val navyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.FILL
        }
        val goldFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.FILL
        }
        val navyStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val goldStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }

        drawRtlText(canvas, prefs.storeName.ifBlank { "متجر خردوات المامو" }, storeTitlePaint, 420, 140f, 12f, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }, subtitleGoldPaint, 420, 140f, 46f, Layout.Alignment.ALIGN_CENTER)

        val addressLabel = listOf(
            prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
            prefs.storePhone.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" • ")
        val pillRect = RectF(195f, 70f, 505f, 91f)
        canvas.drawRoundRect(pillRect, 10.5f, 10.5f, navyFillPaint)
        drawRtlText(canvas, addressLabel, pillWhitePaint, 300, 200f, 72.5f, Layout.Alignment.ALIGN_CENTER)

        // Sweeping Gold & Navy Header Wave (starts cleanly below MAMO logo and address pill)
        val goldWave = Path().apply {
            moveTo(0f, 99f)
            quadTo(logicalW * 0.48f, 131f, logicalW, 102f)
            lineTo(logicalW, 117f)
            quadTo(logicalW * 0.48f, 141f, 0f, 112f)
            close()
        }
        canvas.drawPath(goldWave, goldFillPaint)

        val navyWave = Path().apply {
            moveTo(0f, 107f)
            quadTo(logicalW * 0.48f, 137f, logicalW, 110f)
            lineTo(logicalW, 125f)
            quadTo(logicalW * 0.48f, 148f, 0f, 124f)
            close()
        }
        canvas.drawPath(navyWave, navyFillPaint)

        // Centered "فاتورة مبيعات" Ribbon Banner with side gold lines
        canvas.drawLine(28f, 143f, 184f, 143f, goldStrokePaint.apply { strokeWidth = 1.6f })
        canvas.drawLine(28f, 147f, 184f, 147f, goldStrokePaint.apply { strokeWidth = 0.9f })
        canvas.drawLine(411f, 143f, 567f, 143f, goldStrokePaint.apply { strokeWidth = 1.6f })
        canvas.drawLine(411f, 147f, 567f, 147f, goldStrokePaint.apply { strokeWidth = 0.9f })

        val ribbonRect = RectF(188f, 127f, 407f, 161f)
        canvas.drawRoundRect(ribbonRect, 17f, 17f, navyFillPaint)
        canvas.drawRoundRect(
            RectF(191f, 130f, 404f, 158f),
            14f,
            14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldColor
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }
        )
        val bannerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 15.5f
            color = Color.WHITE
            isFakeBoldText = true
        }
        drawRtlText(canvas, "فاتورة مبيعات", bannerPaint, 200, 197.5f, 132f, Layout.Alignment.ALIGN_CENTER)

        if (invoice.isCancelled) {
            val cancelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = cairoTypeface
                textSize = 12f
                color = redCancel
                isFakeBoldText = true
            }
            drawRtlText(canvas, "فاتورة ملغاة", cancelPaint, 160, 217f, 162f, Layout.Alignment.ALIGN_CENTER)
        }

        // Metadata (Right) & Buyer Info Box (Left)
        var y = 176f
        val yearStr = SimpleDateFormat("yyyy", Locale.US).format(Date(invoice.createdAt))
        val dateStr = formatShortDate(invoice.createdAt, prefs.digitStyle)
        val timeStr = formatArabicTime(invoice.createdAt, prefs.digitStyle)
        val invCode = "INV-$yearStr-${invoice.invoiceNumber.toString().padStart(4, '0')}"

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 10f
            color = navyColor
            isFakeBoldText = true
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 10f
            color = Color.parseColor("#0F172A")
            isFakeBoldText = true
        }
        val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 9.5f
            color = Color.parseColor("#0F172A")
        }

        // Right Column Metadata (x = 310..567)
        val metaRows = listOf(
            "رقم الفاتورة:" to invCode,
            "تاريخ الإصدار:" to dateStr,
            "وقت الإصدار:" to timeStr
        )
        val slateFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = slatePillColor }
        var metaY = y
        metaRows.forEach { (lbl, valStr) ->
            canvas.drawCircle(558f, metaY + 10f, 5.5f, navyFillPaint)
            drawRtlText(canvas, lbl, labelPaint, 82, 466f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
            val vRect = RectF(314f, metaY, 462f, metaY + 19f)
            canvas.drawRoundRect(vRect, 4f, 4f, slateFill)
            drawRtlText(canvas, valStr, valuePaint, 142, 317f, metaY + 2f, Layout.Alignment.ALIGN_CENTER)
            metaY += 23f
        }

        val isCashInvoice = invoice.paymentMethod == "CASH"
        canvas.drawCircle(558f, metaY + 10f, 5.5f, navyFillPaint)
        drawRtlText(canvas, "نوع الفاتورة:", labelPaint, 82, 466f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 444f, metaY + 4f, isCashInvoice, navyColor)
        drawRtlText(canvas, "نقدية", smallPaint, 44, 396f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 374f, metaY + 4f, !isCashInvoice, navyColor)
        drawRtlText(canvas, "آجلة", smallPaint, 44, 326f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        metaY += 22f

        val dispCurr = CurrencyCode.fromCode(invoice.displayCurrency)
        val isSyp = dispCurr == CurrencyCode.SYP
        canvas.drawCircle(558f, metaY + 10f, 5.5f, navyFillPaint)
        drawRtlText(canvas, "العملة:", labelPaint, 82, 466f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 444f, metaY + 4f, isSyp, navyColor)
        drawRtlText(canvas, "SYP", smallPaint, 40, 400f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 374f, metaY + 4f, !isSyp, navyColor)
        drawRtlText(canvas, "USD", smallPaint, 40, 330f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)

        // Left Column: Buyer Info Card (x = 28..296, y = 176..290)
        val buyerBox = RectF(28f, y, 296f, y + 114f)
        canvas.drawRoundRect(buyerBox, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(buyerBox, 8f, 8f, navyStrokePaint.apply { strokeWidth = 1.2f })
        val buyerHeader = Path().apply {
            addRoundRect(RectF(28f, y, 296f, y + 25f), floatArrayOf(8f, 8f, 8f, 8f, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
        canvas.drawPath(buyerHeader, navyFillPaint)
        val whiteHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 11f
            color = Color.WHITE
            isFakeBoldText = true
        }
        drawRtlText(canvas, "بيانات المشتري", whiteHeaderPaint, 250, 38f, y + 4.5f, Layout.Alignment.ALIGN_CENTER)

        val buyerRows = listOf(
            "اسم المشتري:" to invoice.customerName.ifBlank { "زبون نقدي" },
            "رقم الهاتف:" to (customerPhone?.takeIf { it.isNotBlank() } ?: "—"),
            "العنوان:" to (customerAddress?.takeIf { it.isNotBlank() } ?: "—")
        )
        val buyerFrameFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val buyerFrameBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        var by = y + 32f
        buyerRows.forEach { (lbl, valStr) ->
            drawRtlText(canvas, lbl, labelPaint, 76, 212f, by + 2.5f, Layout.Alignment.ALIGN_NORMAL)
            val valBox = RectF(36f, by, 206f, by + 20f)
            canvas.drawRoundRect(valBox, 3f, 3f, buyerFrameFill)
            canvas.drawRoundRect(valBox, 3f, 3f, buyerFrameBorder)
            drawRtlText(canvas, valStr, valuePaint, 162, 40f, by + 2.5f, Layout.Alignment.ALIGN_CENTER)
            by += 26f
        }

        // 7-Column RTL Table
        y = 306f
        val colBounds = floatArrayOf(567f, 513f, 333f, 275f, 227f, 157f, 97f, 28f)
        val colHeaders = listOf("الرقم التسلسلي", "اسم المادة", "الوحدة", "الكمية", "سعر الوحدة", "الخصم", "الإجمالي")

        fun drawTableHeader(topY: Float): Float {
            val h = 28f
            val hRect = RectF(28f, topY, 567f, topY + h)
            canvas.drawRoundRect(hRect, 4f, 4f, navyFillPaint)
            val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = cairoTypeface
                textSize = 9.5f
                color = Color.WHITE
                isFakeBoldText = true
            }
            val divPaint = Paint().apply { color = Color.argb(110, 255, 255, 255); strokeWidth = 0.8f }
            for (i in colHeaders.indices) {
                val rightX = colBounds[i]
                val leftX = colBounds[i + 1]
                val w = (rightX - leftX).toInt()
                drawRtlText(canvas, colHeaders[i], thPaint, w, leftX, topY + 7f, Layout.Alignment.ALIGN_CENTER)
                if (i < colHeaders.lastIndex) {
                    canvas.drawLine(leftX, topY + 3f, leftX, topY + h - 3f, divPaint)
                }
            }
            return topY + h
        }

        y = drawTableHeader(y)

        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 9.8f
            color = Color.parseColor("#0F172A")
        }
        val cellBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = 9.8f
            color = Color.parseColor("#0F172A")
            isFakeBoldText = true
        }
        val rowWhitePaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        val rowAltPaint = Paint().apply { color = Color.parseColor("#F8FAFC"); style = Paint.Style.FILL }
        val gridPaint = Paint().apply { color = navyColor; style = Paint.Style.STROKE; strokeWidth = 0.8f }

        items.forEachIndexed { idx, item ->
            val unitDisp = CurrencyConverter.fromUsd(item.unitPriceUsd, dispCurr, invoice.exchangeRateAtCreation)
            val discDisp = CurrencyConverter.fromUsd(item.discountUsd, dispCurr, invoice.exchangeRateAtCreation)
            val lineDisp = CurrencyConverter.fromUsd(item.lineTotalUsd, dispCurr, invoice.exchangeRateAtCreation)

            val nameLayout = StaticLayout.Builder.obtain(item.productName, 0, item.productName.length, cellBoldPaint, 170)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setIncludePad(false)
                .build()
            val rowH = maxOf(26f, nameLayout.height + 12f)

            if (y + rowH > logicalH - 290f) {
                canvas.restore()
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                preparePageCanvas(canvas)
                y = 32f
                y = drawTableHeader(y)
            }

            val rRect = RectF(28f, y, 567f, y + rowH)
            canvas.drawRect(rRect, if (idx % 2 == 0) rowWhitePaint else rowAltPaint)
            canvas.drawRect(rRect, gridPaint)

            for (i in 1 until colBounds.size - 1) {
                canvas.drawLine(colBounds[i], y, colBounds[i], y + rowH, gridPaint)
            }

            val cells = listOf(
                NumberFormatter.formatNumber((idx + 1).toDouble(), 0, prefs.digitStyle),
                item.productName,
                item.unitName,
                NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle),
                NumberFormatter.formatInvoiceCurrency(unitDisp, dispCurr, prefs.digitStyle),
                NumberFormatter.formatInvoiceCurrency(discDisp, dispCurr, prefs.digitStyle),
                NumberFormatter.formatInvoiceCurrency(lineDisp, dispCurr, prefs.digitStyle)
            )
            cells.forEachIndexed { cIdx, txt ->
                val rightX = colBounds[cIdx]
                val leftX = colBounds[cIdx + 1]
                val w = (rightX - leftX).toInt() - 4
                val paintToUse = if (cIdx == 1 || cIdx == 6) cellBoldPaint else cellPaint
                drawRtlText(canvas, txt, paintToUse, w.coerceAtLeast(10), leftX + 2f, y + (rowH - 13f) / 2f, Layout.Alignment.ALIGN_CENTER)
            }
            y += rowH
        }

        // Pad up to 5 ruled rows on single-page invoices so the table matches the full-page invoice geometry
        if (pageNum == 1 && items.size < 5) {
            val minRowsToDraw = 5 - items.size
            for (padIdx in 0 until minRowsToDraw) {
                val emptyRowH = 26f
                if (y + emptyRowH > logicalH - 300f) break
                val rowIdx = items.size + padIdx
                val rRect = RectF(28f, y, 567f, y + emptyRowH)
                canvas.drawRect(rRect, if (rowIdx % 2 == 0) rowWhitePaint else rowAltPaint)
                canvas.drawRect(rRect, gridPaint)
                for (i in 1 until colBounds.size - 1) {
                    canvas.drawLine(colBounds[i], y, colBounds[i], y + emptyRowH, gridPaint)
                }
                y += emptyRowH
            }
        }

        // Ensure room for Totals, Words, Stamp, Signatures, Footer
        if (y > logicalH - 295f) {
            canvas.restore()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            preparePageCanvas(canvas)
            y = 40f
        } else {
            y += 16f
        }

        // Totals (Right) + Amount in Words Box (Left)
        val subtotalDisp = CurrencyConverter.fromUsd(invoice.subtotalUsd, dispCurr, invoice.exchangeRateAtCreation)
        val totalDisp = CurrencyConverter.fromUsd(invoice.totalUsd, dispCurr, invoice.exchangeRateAtCreation)
        val paidDisp = CurrencyConverter.fromUsd(invoice.paidUsd, dispCurr, invoice.exchangeRateAtCreation)
        val remDisp = CurrencyConverter.fromUsd(invoice.remainingUsd, dispCurr, invoice.exchangeRateAtCreation)

        val totalsRows = listOf(
            Triple("إجمالي قيمة المواد:", NumberFormatter.formatInvoiceCurrency(subtotalDisp, dispCurr, prefs.digitStyle), false),
            Triple("المجموع النهائي:", NumberFormatter.formatInvoiceCurrency(totalDisp, dispCurr, prefs.digitStyle), true),
            Triple("المبلغ المدفوع:", NumberFormatter.formatInvoiceCurrency(paidDisp, dispCurr, prefs.digitStyle), false),
            Triple("المبلغ المتبقي:", NumberFormatter.formatInvoiceCurrency(remDisp, dispCurr, prefs.digitStyle), false)
        )

        val totLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 10f; color = Color.WHITE; isFakeBoldText = true
        }
        val totLabelGoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 10f; color = softGoldColor; isFakeBoldText = true
        }
        val totValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 10.5f; color = navyColor; isFakeBoldText = true
        }
        val goldRowPaint = Paint().apply { color = Color.parseColor("#E8C973"); style = Paint.Style.FILL }

        var ty = y
        totalsRows.forEach { (lbl, valStr, isHighlight) ->
            val rH = 24f
            val lblRect = RectF(445f, ty, 567f, ty + rH)
            val valRect = RectF(314f, ty, 445f, ty + rH)
            canvas.drawRect(lblRect, navyFillPaint)
            canvas.drawRect(valRect, if (isHighlight) goldRowPaint else rowWhitePaint)
            canvas.drawRect(RectF(314f, ty, 567f, ty + rH), gridPaint)
            canvas.drawLine(445f, ty, 445f, ty + rH, gridPaint)
            drawRtlText(canvas, lbl, if (isHighlight) totLabelGoldPaint else totLabelPaint, 114, 449f, ty + 5f, Layout.Alignment.ALIGN_CENTER)
            drawRtlText(canvas, valStr, totValPaint, 125, 317f, ty + 5f, Layout.Alignment.ALIGN_CENTER)
            ty += rH
        }

        // Left: "المبلغ المستحق كتابة:"
        val wordsBox = RectF(28f, y + 6f, 296f, y + 90f)
        canvas.drawRoundRect(wordsBox, 8f, 8f, rowWhitePaint)
        canvas.drawRoundRect(wordsBox, 8f, 8f, navyStrokePaint.apply { strokeWidth = 1.2f })
        val wordsHdr = Path().apply {
            addRoundRect(RectF(28f, y + 6f, 296f, y + 31f), floatArrayOf(8f, 8f, 8f, 8f, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
        canvas.drawPath(wordsHdr, navyFillPaint)
        drawRtlText(canvas, "المبلغ المستحق كتابة:", whiteHeaderPaint, 250, 38f, y + 11f, Layout.Alignment.ALIGN_CENTER)
        val tafqeet = ArabicNumberToWords.formatAmountInWords(totalDisp, dispCurr)
        drawRtlText(canvas, tafqeet, valuePaint, 252, 36f, y + 44f, Layout.Alignment.ALIGN_CENTER)

        // Anchor Signatures + Stamp + Notes + Footer cleanly to the bottom of the page
        val sigY = maxOf(ty + 18f, logicalH - 186f)

        // Right: Seller Signature + Blue Cursive Ink Flourish
        canvas.drawRoundRect(RectF(418f, sigY, 558f, sigY + 22f), 5f, 5f, navyFillPaint)
        drawRtlText(canvas, "توقيع البائع", whiteHeaderPaint, 130, 423f, sigY + 4f, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, invoice.userName, labelPaint, 140, 418f, sigY + 24f, Layout.Alignment.ALIGN_CENTER)
        MamoInvoiceArtRenderer.drawInkSignature(canvas, 442f, sigY + 38f, 92f, 28f, stampBlue)
        canvas.drawLine(418f, sigY + 68f, 558f, sigY + 68f, gridPaint)

        // Center: Curved-Text Official Circular Blue Store Stamp
        MamoInvoiceArtRenderer.drawCurvedOfficialBlueStamp(
            canvas = canvas,
            cx = 297.5f,
            cy = sigY + 40f,
            radius = 45f,
            storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" },
            subtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
            address = prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
            cairoTypeface = cairoTypeface,
            stampColor = stampBlue
        )

        // Left: Buyer Signature
        canvas.drawRoundRect(RectF(36f, sigY, 176f, sigY + 22f), 5f, 5f, navyFillPaint)
        drawRtlText(canvas, "توقيع المشتري", whiteHeaderPaint, 130, 41f, sigY + 4f, Layout.Alignment.ALIGN_CENTER)
        canvas.drawLine(36f, sigY + 68f, 176f, sigY + 68f, gridPaint)

        // Notes Ribbon + Footer anchored relative to logicalH
        val notesY = sigY + 90f
        canvas.drawLine(28f, notesY + 10f, 466f, notesY + 10f, goldStrokePaint.apply { strokeWidth = 1.2f })
        canvas.drawRoundRect(RectF(468f, notesY, 567f, notesY + 20f), 10f, 10f, navyFillPaint)
        drawRtlText(canvas, "ملاحظات إضافية:", pillWhitePaint, 95, 470f, notesY + 3f, Layout.Alignment.ALIGN_CENTER)
        if (!invoice.notes.isNullOrBlank()) {
            drawRtlText(canvas, invoice.notes, smallPaint, 430, 28f, notesY + 15f, Layout.Alignment.ALIGN_NORMAL)
        }

        val footerTextY = logicalH - 60f
        val footerMsg = prefs.invoiceFooter.ifBlank { "نشكركم على ثقتكم بمتجر خردوات المامو" }
        drawRtlText(canvas, footerMsg, labelPaint, 400, 97.5f, footerTextY, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }, labelPaint, 400, 97.5f, footerTextY + 15f, Layout.Alignment.ALIGN_CENTER)

        // Bottom Gold & Navy Ribbon Footer
        val btmLeftNavy = Path().apply {
            moveTo(0f, logicalH - 22f)
            lineTo(155f, logicalH - 22f)
            lineTo(175f, logicalH)
            lineTo(0f, logicalH)
            close()
        }
        canvas.drawPath(btmLeftNavy, navyFillPaint)
        val btmLeftGold = Path().apply {
            moveTo(155f, logicalH - 22f)
            lineTo(205f, logicalH - 22f)
            lineTo(185f, logicalH)
            lineTo(175f, logicalH)
            close()
        }
        canvas.drawPath(btmLeftGold, goldFillPaint)

        val btmRightNavy = Path().apply {
            moveTo(logicalW, logicalH - 22f)
            lineTo(logicalW - 155f, logicalH - 22f)
            lineTo(logicalW - 175f, logicalH)
            lineTo(logicalW, logicalH)
            close()
        }
        canvas.drawPath(btmRightNavy, navyFillPaint)
        val btmRightGold = Path().apply {
            moveTo(logicalW - 155f, logicalH - 22f)
            lineTo(logicalW - 205f, logicalH - 22f)
            lineTo(logicalW - 185f, logicalH)
            lineTo(logicalW - 175f, logicalH)
            close()
        }
        canvas.drawPath(btmRightGold, goldFillPaint)

        canvas.restore()
        doc.finishPage(page)
        val outFile = File(exportsDir(), "invoice_sale_${invoice.invoiceNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    private fun drawCheckbox(canvas: Canvas, x: Float, y: Float, checked: Boolean, color: Int) {
        val boxSize = 11f
        val rect = RectF(x, y, x + boxSize, y + boxSize)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        canvas.drawRoundRect(rect, 2f, 2f, stroke)
        if (checked) {
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(x + 2.5f, y + 6f, x + 5f, y + 8.5f, tickPaint)
            canvas.drawLine(x + 5f, y + 8.5f, x + 9f, y + 2.5f, tickPaint)
        }
    }

    private fun formatShortDate(timestamp: Long, digitStyle: DigitStyle): String {
        val raw = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(timestamp))
        return if (digitStyle == DigitStyle.ARABIC) NumberFormatter.toArabicDigits(raw) else raw
    }

    private fun formatArabicTime(timestamp: Long, digitStyle: DigitStyle): String {
        val hour24 = SimpleDateFormat("HH", Locale.US).format(Date(timestamp)).toIntOrNull() ?: 0
        val amPm = if (hour24 < 12) "ص" else "م"
        val raw = SimpleDateFormat("hh:mm", Locale.US).format(Date(timestamp)) + " $amPm"
        return if (digitStyle == DigitStyle.ARABIC) NumberFormatter.toArabicDigits(raw) else raw
    }

    fun generatePurchaseInvoicePdf(
        invoice: PurchaseInvoiceEntity,
        items: List<PurchaseInvoiceItemEntity>,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = 36f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 18f; color = Color.parseColor("#1A334D"); isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 11.5f; color = Color.parseColor("#0F172A")
        }

        y = drawRtlText(canvas, "${prefs.storeName} - فاتورة شراء #${invoice.invoiceNumber}", titlePaint, pageWidth - 72, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y = drawRtlText(
            canvas,
            "المورّد: ${invoice.supplierName}  |  التاريخ: ${NumberFormatter.formatDateTime(invoice.createdAt, prefs.digitStyle)}\n" +
                "سعر الصرف: ${NumberFormatter.formatNumber(invoice.exchangeRateAtCreation, 0, prefs.digitStyle)} ل.س",
            bodyPaint,
            pageWidth - 72,
            36f,
            y + 12f,
            Layout.Alignment.ALIGN_NORMAL
        )
        y += 12f
        items.forEach { item ->
            y = drawRtlText(
                canvas,
                "• ${item.productName}: ${NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle)} ${item.unitName} × " +
                    NumberFormatter.formatCurrency(item.unitCostUsd, CurrencyCode.USD, prefs.digitStyle),
                bodyPaint,
                pageWidth - 72,
                36f,
                y + 4f,
                Layout.Alignment.ALIGN_NORMAL
            )
        }
        y += 12f
        drawRtlText(
            canvas,
            "الإجمالي: ${NumberFormatter.formatDualCurrency(invoice.totalUsd, invoice.exchangeRateAtCreation, prefs.digitStyle)}\n" +
                "المدفوع: ${NumberFormatter.formatCurrency(invoice.paidUsd, CurrencyCode.USD, prefs.digitStyle)}  |  المتبقي: ${NumberFormatter.formatCurrency(invoice.remainingUsd, CurrencyCode.USD, prefs.digitStyle)}",
            bodyPaint.apply { isFakeBoldText = true },
            pageWidth - 72,
            36f,
            y,
            Layout.Alignment.ALIGN_NORMAL
        )
        doc.finishPage(page)
        val outFile = File(exportsDir(), "invoice_purchase_${invoice.invoiceNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateDebtStatementPdf(
        partyName: String,
        isCustomer: Boolean,
        balanceUsd: Double,
        debts: List<DebtEntity>,
        rate: Double,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = 36f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 18f; color = Color.parseColor("#1A334D"); isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 11.5f; color = Color.parseColor("#0F172A")
        }

        val roleLabel = if (isCustomer) "كشف حساب زبون" else "كشف حساب مورّد"
        y = drawRtlText(canvas, "${prefs.storeName}\n$roleLabel: $partyName", titlePaint, pageWidth - 72, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y = drawRtlText(
            canvas,
            "الرصيد الحالي: ${NumberFormatter.formatDualCurrency(balanceUsd, rate, prefs.digitStyle)}",
            bodyPaint.apply { isFakeBoldText = true },
            pageWidth - 72,
            36f,
            y + 12f,
            Layout.Alignment.ALIGN_NORMAL
        )
        bodyPaint.isFakeBoldText = false
        y += 10f
        debts.forEach { d ->
            val line = "${NumberFormatter.formatDateTime(d.createdAt, prefs.digitStyle)} — المتبقي: " +
                "${NumberFormatter.formatCurrency(d.remainingAmountUsd, CurrencyCode.USD, prefs.digitStyle)} " +
                "(الأصل: ${NumberFormatter.formatCurrency(d.originalAmountUsd, CurrencyCode.USD, prefs.digitStyle)})"
            y = drawRtlText(canvas, line, bodyPaint, pageWidth - 72, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL)
        }
        doc.finishPage(page)
        val outFile = File(exportsDir(), "statement_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateProfitReportPdf(
        title: String,
        rows: List<ProfitAnalyticsRow>,
        rate: Double,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 36f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 17f; color = Color.parseColor("#1A334D"); isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 11f; color = Color.parseColor("#0F172A")
        }

        y = drawRtlText(canvas, "${prefs.storeName} - $title", titlePaint, pageWidth - 72, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y += 12f
        rows.forEach { row ->
            if (y > pageHeight - 80) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 36f
            }
            val text = "${row.title} (${row.subtitle}) | مبيع: ${NumberFormatter.formatNumber(row.soldQty, 1, prefs.digitStyle)} | " +
                "مبيعات: ${NumberFormatter.formatCurrency(row.revenueUsd, CurrencyCode.USD, prefs.digitStyle)} | " +
                "ربح: ${NumberFormatter.formatCurrency(row.profitUsd, CurrencyCode.USD, prefs.digitStyle)} (${NumberFormatter.formatPercent(row.marginPercent, prefs.digitStyle)})"
            y = drawRtlText(canvas, text, bodyPaint, pageWidth - 72, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL)
        }
        doc.finishPage(page)
        val outFile = File(exportsDir(), "profit_report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun buildSharePdfIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        width: Int,
        x: Float,
        y: Float,
        alignment: Layout.Alignment
    ): Float {
        val safeW = width.coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(2f, 1.0f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }
}
