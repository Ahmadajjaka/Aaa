package com.example.domain.engine

import com.example.domain.model.CurrencyCode
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * محوّل الأرقام إلى كلمات عربية (التفقيط) للفواتير المحاسبية.
 * يدعم الدولار الأمريكي (USD) والليرة السورية (SYP) حتى المليارات مع الكسور.
 */
object ArabicNumberToWords {

    private val onesMale = arrayOf(
        "", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة",
        "ستة", "سبعة", "ثمانية", "تسعة", "عشرة",
        "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر",
        "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر"
    )

    private val onesFemale = arrayOf(
        "", "واحدة", "اثنتان", "ثلاث", "أربع", "خمس",
        "ست", "سبع", "ثمان", "تسع", "عشر",
        "إحدى عشرة", "اثنتا عشرة", "ثلاث عشرة", "أربع عشرة", "خمس عشرة",
        "ست عشرة", "سبع عشرة", "ثماني عشرة", "تسع عشرة"
    )

    private val tens = arrayOf(
        "", "", "عشرون", "ثلاثون", "أربعون", "خمسون",
        "ستون", "سبعون", "ثمانون", "تسعون"
    )

    private val hundreds = arrayOf(
        "", "مائة", "مائتان", "ثلاثمائة", "أربعمائة", "خمسمائة",
        "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة"
    )

    fun formatAmountInWords(amount: Double, currency: CurrencyCode): String {
        val safeAmount = abs(amount)
        return when (currency) {
            CurrencyCode.USD -> {
                val totalCents = (safeAmount * 100.0).roundToLong()
                val whole = totalCents / 100L
                val cents = (totalCents % 100L).toInt()
                val mainPart = formatCurrencyUnit(
                    value = whole,
                    singular = "دولار أمريكي",
                    dual = "دولاران أمريكيان",
                    plural3To10 = "دولارات أمريكية",
                    accusative11Plus = "دولاراً أمريكياً",
                    isFeminine = false
                )
                if (cents > 0) {
                    val centPart = formatCurrencyUnit(
                        value = cents.toLong(),
                        singular = "سنت",
                        dual = "سنتان",
                        plural3To10 = "سنتات",
                        accusative11Plus = "سنتاً",
                        isFeminine = false
                    )
                    "فقط $mainPart و$centPart لا غير.."
                } else {
                    "فقط $mainPart لا غير.."
                }
            }
            CurrencyCode.SYP -> {
                val whole = safeAmount.roundToLong()
                val mainPart = formatCurrencyUnit(
                    value = whole,
                    singular = "ليرة سورية",
                    dual = "ليرتان سوريتان",
                    plural3To10 = "ليرات سورية",
                    accusative11Plus = "ليرة سورية",
                    isFeminine = true
                )
                "فقط $mainPart لا غير.."
            }
        }
    }

    private fun formatCurrencyUnit(
        value: Long,
        singular: String,
        dual: String,
        plural3To10: String,
        accusative11Plus: String,
        isFeminine: Boolean
    ): String {
        if (value == 0L) return "صفر $singular"
        val words = integerToArabicWords(value, isFeminine)
        val rem100 = (value % 100L).toInt()
        return when {
            value == 1L -> singular
            value == 2L -> dual
            rem100 in 3..10 -> "$words $plural3To10"
            rem100 in 11..99 -> "$words $accusative11Plus"
            else -> "$words $singular"
        }
    }

    fun integerToArabicWords(number: Long, isFeminine: Boolean = false): String {
        if (number == 0L) return "صفر"
        if (number < 0L) return "سالب ${integerToArabicWords(-number, isFeminine)}"

        val billions = (number / 1_000_000_000L).toInt()
        val millions = ((number % 1_000_000_000L) / 1_000_000L).toInt()
        val thousands = ((number % 1_000_000L) / 1_000L).toInt()
        val remainder = (number % 1_000L).toInt()

        val parts = mutableListOf<String>()

        if (billions > 0) {
            parts += scaleGroupToWords(
                count = billions,
                singular = "مليار",
                dual = "ملياران",
                plural3To10 = "مليارات",
                accusative11Plus = "مليار",
                isFeminine = false
            )
        }
        if (millions > 0) {
            parts += scaleGroupToWords(
                count = millions,
                singular = "مليون",
                dual = "مليونان",
                plural3To10 = "ملايين",
                accusative11Plus = "مليون",
                isFeminine = false
            )
        }
        if (thousands > 0) {
            parts += scaleGroupToWords(
                count = thousands,
                singular = "ألف",
                dual = "ألفان",
                plural3To10 = "آلاف",
                accusative11Plus = "ألف",
                isFeminine = false
            )
        }
        if (remainder > 0) {
            parts += underThousandToWords(remainder, isFeminine)
        }

        return parts.joinToString(" و")
    }

    private fun scaleGroupToWords(
        count: Int,
        singular: String,
        dual: String,
        plural3To10: String,
        accusative11Plus: String,
        isFeminine: Boolean
    ): String {
        val rem100 = count % 100
        return when {
            count == 1 -> singular
            count == 2 -> dual
            rem100 in 3..10 -> "${underThousandToWords(count, isFeminine)} $plural3To10"
            rem100 in 11..99 -> "${underThousandToWords(count, isFeminine)} $accusative11Plus"
            else -> "${underThousandToWords(count, isFeminine)} $singular"
        }
    }

    private fun underThousandToWords(number: Int, isFeminine: Boolean): String {
        val h = number / 100
        val rem = number % 100
        val onesArr = if (isFeminine) onesFemale else onesMale

        val parts = mutableListOf<String>()
        if (h > 0) {
            parts += hundreds[h]
        }
        if (rem > 0) {
            if (rem < 20) {
                parts += onesArr[rem]
            } else {
                val u = rem % 10
                val t = rem / 10
                if (u > 0) {
                    parts += "${onesArr[u]} و${tens[t]}"
                } else {
                    parts += tens[t]
                }
            }
        }
        return parts.joinToString(" و")
    }
}
