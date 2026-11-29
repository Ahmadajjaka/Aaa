package com.example.core.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.cos
import kotlin.math.sin

/**
 * رسّام مشترك لشعار متجر خردوات المامو، الختم الدائري الأزرق بنص مقوّس، وتوقيع البائع الحبري
 * لضمان تطابق الفاتورة داخل التطبيق وفي ملفات PDF وطباعة A4 مع النموذج المعتمد تماماً.
 */
object MamoInvoiceArtRenderer {

    fun drawMamoHouseLogo(
        canvas: Canvas,
        left: Float,
        top: Float,
        size: Float,
        navyColor: Int = Color.parseColor("#1A334D"),
        goldColor: Int = Color.parseColor("#C89B4B")
    ) {
        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.FILL
        }
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.FILL
        }
        val cx = left + size * 0.5f
        val roofPeakY = top + size * 0.04f
        val roofEaveY = top + size * 0.42f

        // Left gold vertical pillar + left angled gold roof slope
        val goldPath = Path().apply {
            moveTo(cx, roofPeakY)
            lineTo(left + size * 0.06f, roofEaveY)
            lineTo(left + size * 0.16f, roofEaveY)
            lineTo(left + size * 0.16f, top + size * 0.72f)
            lineTo(left + size * 0.25f, top + size * 0.72f)
            lineTo(left + size * 0.25f, top + size * 0.37f)
            lineTo(cx, roofPeakY + size * 0.09f)
            close()
        }
        canvas.drawPath(goldPath, goldPaint)

        // Right navy pitched roof + chimney
        val navyRoof = Path().apply {
            moveTo(cx, roofPeakY)
            lineTo(left + size * 0.94f, roofEaveY)
            lineTo(left + size * 0.83f, roofEaveY)
            lineTo(cx, roofPeakY + size * 0.10f)
            close()
        }
        canvas.drawPath(navyRoof, navyPaint)
        canvas.drawRect(
            left + size * 0.69f,
            top + size * 0.12f,
            left + size * 0.78f,
            top + size * 0.30f,
            navyPaint
        )

        // 4-pane small square window under the peak
        val winSize = size * 0.042f
        val winGap = size * 0.015f
        val winTop = top + size * 0.17f
        canvas.drawRect(cx - winGap * 0.5f - winSize, winTop, cx - winGap * 0.5f, winTop + winSize, navyPaint)
        canvas.drawRect(cx + winGap * 0.5f, winTop, cx + winGap * 0.5f + winSize, winTop + winSize, navyPaint)
        canvas.drawRect(cx - winGap * 0.5f - winSize, winTop + winSize + winGap, cx - winGap * 0.5f, winTop + winSize * 2f + winGap, navyPaint)
        canvas.drawRect(cx + winGap * 0.5f, winTop + winSize + winGap, cx + winGap * 0.5f + winSize, winTop + winSize * 2f + winGap, navyPaint)

        // Crossed detailed wrench (top-left jaw -> bottom-right) & claw hammer (bottom-left -> top-right)
        val toolShaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.STROKE
            strokeWidth = size * 0.068f
            strokeCap = Paint.Cap.ROUND
        }
        // Wrench shaft
        val wStartX = cx - size * 0.15f
        val wStartY = top + size * 0.35f
        val wEndX = cx + size * 0.17f
        val wEndY = top + size * 0.64f
        canvas.drawLine(wStartX, wStartY, wEndX, wEndY, toolShaftPaint)
        // Wrench open C-jaw head
        val jawCenterX = wStartX - size * 0.02f
        val jawCenterY = wStartY - size * 0.015f
        canvas.drawCircle(jawCenterX, jawCenterY, size * 0.078f, navyPaint)
        val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FAFBFD")
            style = Paint.Style.FILL
        }
        val jawCut = Path().apply {
            moveTo(jawCenterX - size * 0.09f, jawCenterY - size * 0.04f)
            lineTo(jawCenterX - size * 0.01f, jawCenterY - size * 0.01f)
            lineTo(jawCenterX - size * 0.04f, jawCenterY + size * 0.05f)
            lineTo(jawCenterX - size * 0.10f, jawCenterY + size * 0.02f)
            close()
        }
        canvas.drawPath(jawCut, cutoutPaint)

        // Hammer shaft
        val hStartX = cx - size * 0.16f
        val hStartY = top + size * 0.64f
        val hEndX = cx + size * 0.12f
        val hEndY = top + size * 0.34f
        canvas.drawLine(hStartX, hStartY, hEndX, hEndY, toolShaftPaint)
        // Hammer head (angled block + claw)
        canvas.save()
        canvas.rotate(42f, hEndX, hEndY)
        val headRect = RectF(hEndX - size * 0.04f, hEndY - size * 0.07f, hEndX + size * 0.13f, hEndY + size * 0.03f)
        canvas.drawRoundRect(headRect, size * 0.02f, size * 0.02f, navyPaint)
        canvas.restore()

        // Bold "MAMO" wordmark below house
        val wordPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = size * 0.21f
            color = navyColor
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
        }
        canvas.drawText("MAMO", cx, top + size * 0.93f, wordPaint)
    }

    fun drawCurvedOfficialBlueStamp(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        storeName: String,
        subtitle: String,
        address: String,
        cairoTypeface: Typeface,
        stampColor: Int = Color.parseColor("#1E40AF")
    ) {
        val ringOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.048f
        }
        val ringMid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.018f
        }
        val ringInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.022f
        }

        canvas.drawCircle(cx, cy, radius, ringOuter)
        canvas.drawCircle(cx, cy, radius * 0.91f, ringMid)
        canvas.drawCircle(cx, cy, radius * 0.62f, ringInner)

        // Curved Top Arc Text (storeName)
        val topArcRadius = radius * 0.72f
        val topArcRect = RectF(cx - topArcRadius, cy - topArcRadius, cx + topArcRadius, cy + topArcRadius)
        val topPath = Path().apply {
            addArc(topArcRect, 200f, 140f)
        }
        val arcTopPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = radius * 0.175f
            color = stampColor
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawTextOnPath(storeName, topPath, 0f, 0f, arcTopPaint)

        // Curved Bottom Arc Text (address)
        val botArcRadius = radius * 0.79f
        val botArcRect = RectF(cx - botArcRadius, cy - botArcRadius, cx + botArcRadius, cy + botArcRadius)
        val botPath = Path().apply {
            addArc(botArcRect, 165f, -150f)
        }
        val arcBotPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = radius * 0.145f
            color = stampColor
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawTextOnPath(address, botPath, 0f, 0f, arcBotPaint)

        // Left & Right 5-point stars on the middle ring band
        drawFivePointStar(canvas, cx - radius * 0.76f, cy + radius * 0.02f, radius * 0.105f, stampColor)
        drawFivePointStar(canvas, cx + radius * 0.76f, cy + radius * 0.02f, radius * 0.105f, stampColor)

        // Mini house + tools emblem inside top half of inner circle
        val miniPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.032f
            strokeCap = Paint.Cap.ROUND
        }
        val roofP = Path().apply {
            moveTo(cx - radius * 0.22f, cy - radius * 0.28f)
            lineTo(cx, cy - radius * 0.44f)
            lineTo(cx + radius * 0.22f, cy - radius * 0.28f)
        }
        canvas.drawPath(roofP, miniPaint)
        canvas.drawLine(cx - radius * 0.08f, cy - radius * 0.22f, cx + radius * 0.08f, cy - radius * 0.34f, miniPaint)
        canvas.drawLine(cx + radius * 0.08f, cy - radius * 0.22f, cx - radius * 0.08f, cy - radius * 0.34f, miniPaint)

        // Horizontal framing bars & bold MAMO center text
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            strokeWidth = radius * 0.022f
        }
        canvas.drawLine(cx - radius * 0.36f, cy - radius * 0.18f, cx - radius * 0.18f, cy - radius * 0.18f, barPaint)
        canvas.drawLine(cx + radius * 0.18f, cy - radius * 0.18f, cx + radius * 0.36f, cy - radius * 0.18f, barPaint)

        val mamoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = radius * 0.29f
            color = stampColor
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.05f
        }
        canvas.drawText("MAMO", cx, cy + radius * 0.10f, mamoPaint)

        canvas.drawLine(cx - radius * 0.36f, cy + radius * 0.16f, cx - radius * 0.16f, cy + radius * 0.16f, barPaint)
        canvas.drawLine(cx + radius * 0.16f, cy + radius * 0.16f, cx + radius * 0.36f, cy + radius * 0.16f, barPaint)

        // Subtitle below MAMO
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = radius * 0.135f
            color = stampColor
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(subtitle, cx, cy + radius * 0.32f, subPaint)
    }

    fun drawInkSignature(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, inkColor: Int = Color.parseColor("#1D4ED8")) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            style = Paint.Style.STROKE
            strokeWidth = (height * 0.075f).coerceAtLeast(1.4f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val sig = Path().apply {
            moveTo(left + width * 0.10f, top + height * 0.65f)
            cubicTo(
                left + width * 0.25f, top + height * 0.10f,
                left + width * 0.38f, top + height * 0.90f,
                left + width * 0.42f, top + height * 0.25f
            )
            cubicTo(
                left + width * 0.45f, top + height * 0.05f,
                left + width * 0.22f, top + height * 0.72f,
                left + width * 0.14f, top + height * 0.85f
            )
            moveTo(left + width * 0.32f, top + height * 0.56f)
            cubicTo(
                left + width * 0.48f, top + height * 0.42f,
                left + width * 0.54f, top + height * 0.68f,
                left + width * 0.63f, top + height * 0.46f
            )
            cubicTo(
                left + width * 0.68f, top + height * 0.62f,
                left + width * 0.78f, top + height * 0.48f,
                left + width * 0.90f, top + height * 0.52f
            )
        }
        canvas.drawPath(sig, paint)
    }

    fun renderLogoBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawMamoHouseLogo(c, 0f, 0f, sizePx.toFloat())
        return bmp
    }

    fun renderStampBitmap(
        sizePx: Int,
        storeName: String,
        subtitle: String,
        address: String,
        cairoTypeface: Typeface
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawCurvedOfficialBlueStamp(
            canvas = c,
            cx = sizePx / 2f,
            cy = sizePx / 2f,
            radius = sizePx * 0.46f,
            storeName = storeName,
            subtitle = subtitle,
            address = address,
            cairoTypeface = cairoTypeface
        )
        return bmp
    }

    private fun drawFivePointStar(canvas: Canvas, cx: Float, cy: Float, outerR: Float, color: Int) {
        val innerR = outerR * 0.42f
        val path = Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians((-90 + i * 36).toDouble())
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        })
    }
}
