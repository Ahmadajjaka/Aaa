package com.example

import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.ProfitFormulaMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `currency conversion USD and SYP roundtrip is accurate`() {
        val rate = 13500.0
        val syp = CurrencyConverter.fromUsd(12.5, CurrencyCode.SYP, rate)
        assertEquals(168750.0, syp, 0.001)

        val usdBack = CurrencyConverter.toUsd(syp, CurrencyCode.SYP, rate)
        assertEquals(12.5, usdBack, 0.0001)
    }

    @Test
    fun `number formatter supports English and Arabic digits with thousands separator`() {
        val en = NumberFormatter.formatNumber(1234.5, 2, DigitStyle.ENGLISH)
        assertEquals("1,234.5", en)

        val ar = NumberFormatter.formatNumber(1234.5, 2, DigitStyle.ARABIC)
        assertEquals("١٬٢٣٤٫٥", ar)

        val usd = NumberFormatter.formatCurrency(25.0, CurrencyCode.USD, DigitStyle.ENGLISH)
        assertEquals("$25", usd)

        val syp = NumberFormatter.formatCurrency(135000.0, CurrencyCode.SYP, DigitStyle.ENGLISH)
        assertEquals("135,000 ل.س", syp)
    }

    @Test
    fun `profit engine calculates markup margin inverse and WAC accurately`() {
        // Weighted Average Cost: 10 units @ $2 + 10 units @ $4 = $3
        val wac = ProfitEngine.calculateWeightedAverageCostUsd(
            currentQty = 10.0,
            currentUnitCostUsd = 2.0,
            addedQty = 10.0,
            addedUnitCostUsd = 4.0
        )
        assertEquals(3.0, wac, 0.0001)

        // Markup on cost: cost $2, sell $3 -> 50%
        val markupPct = ProfitEngine.calculateProfitPercent(2.0, 3.0, ProfitFormulaMode.MARKUP_ON_COST)
        assertEquals(50.0, markupPct, 0.001)
        assertEquals(3.0, ProfitEngine.calculateSellFromPercent(2.0, 50.0, ProfitFormulaMode.MARKUP_ON_COST), 0.001)

        // Margin on sale: cost $2, sell $4 -> 50%
        val marginPct = ProfitEngine.calculateProfitPercent(2.0, 4.0, ProfitFormulaMode.MARGIN_ON_SALE)
        assertEquals(50.0, marginPct, 0.001)
        assertEquals(4.0, ProfitEngine.calculateSellFromPercent(2.0, 50.0, ProfitFormulaMode.MARGIN_ON_SALE), 0.001)

        // Net profit = gross - expenses - losses
        val net = ProfitEngine.calculateMonthlyNetProfit(500.0, 120.0, 30.0)
        assertEquals(350.0, net, 0.001)
    }

    @Test
    fun `arabic number to words converts USD and SYP amounts accurately`() {
        assertEquals(
            "فقط ثمانية وأربعون دولاراً أمريكياً لا غير..",
            com.example.domain.engine.ArabicNumberToWords.formatAmountInWords(48.0, CurrencyCode.USD)
        )
        assertEquals(
            "فقط ثمانية وأربعون دولاراً أمريكياً وخمسون سنتاً لا غير..",
            com.example.domain.engine.ArabicNumberToWords.formatAmountInWords(48.50, CurrencyCode.USD)
        )
        assertEquals(
            "فقط مائة وخمسة وثلاثون ألف ليرة سورية لا غير..",
            com.example.domain.engine.ArabicNumberToWords.formatAmountInWords(135000.0, CurrencyCode.SYP)
        )
        assertEquals(
            "فقط صفر دولار أمريكي لا غير..",
            com.example.domain.engine.ArabicNumberToWords.formatAmountInWords(0.0, CurrencyCode.USD)
        )
    }

    @Test
    fun `seller profit and period summary isolate daily exchange rates without mixing days`() {
        val day1Time = 1_764_320_000_000L // Day 1
        val day2Time = day1Time + 86_400_000L // Day 2 (+24h)

        val invDay1SellerA = com.example.data.local.entity.SalesInvoiceEntity(
            id = "inv-1",
            invoiceNumber = 101L,
            customerName = "زبون 1",
            exchangeRateAtCreation = 10000.0,
            subtotalUsd = 50.0,
            totalUsd = 50.0,
            paidUsd = 50.0,
            remainingUsd = 0.0,
            totalCostUsd = 30.0,
            totalProfitUsd = 20.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            userId = "seller-a",
            userName = "أحمد",
            createdAt = day1Time,
            createdBy = "seller-a"
        )
        val invDay2SellerA = com.example.data.local.entity.SalesInvoiceEntity(
            id = "inv-2",
            invoiceNumber = 102L,
            customerName = "زبون 2",
            exchangeRateAtCreation = 15000.0,
            subtotalUsd = 40.0,
            totalUsd = 40.0,
            paidUsd = 40.0,
            remainingUsd = 0.0,
            totalCostUsd = 30.0,
            totalProfitUsd = 10.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            userId = "seller-a",
            userName = "أحمد",
            createdAt = day2Time,
            createdBy = "seller-a"
        )
        val invDay2SellerB = com.example.data.local.entity.SalesInvoiceEntity(
            id = "inv-3",
            invoiceNumber = 103L,
            customerName = "زبون 3",
            exchangeRateAtCreation = 15000.0,
            subtotalUsd = 100.0,
            totalUsd = 100.0,
            paidUsd = 100.0,
            remainingUsd = 0.0,
            totalCostUsd = 60.0,
            totalProfitUsd = 40.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            userId = "seller-b",
            userName = "خالد",
            createdAt = day2Time,
            createdBy = "seller-b"
        )

        val items = listOf(
            com.example.data.local.entity.SalesInvoiceItemEntity(
                invoiceId = "inv-1", productId = "p1", productName = "مطرقة", unitName = "قطعة",
                quantity = 5.0, unitPriceOriginal = 10.0, priceCurrency = "USD",
                unitPriceUsd = 10.0, unitCostUsd = 6.0, lineTotalUsd = 50.0, lineProfitUsd = 20.0,
                createdAt = day1Time, createdBy = "seller-a"
            ),
            com.example.data.local.entity.SalesInvoiceItemEntity(
                invoiceId = "inv-2", productId = "p2", productName = "مفك", unitName = "قطعة",
                quantity = 4.0, unitPriceOriginal = 10.0, priceCurrency = "USD",
                unitPriceUsd = 10.0, unitCostUsd = 7.5, lineTotalUsd = 40.0, lineProfitUsd = 10.0,
                createdAt = day2Time, createdBy = "seller-a"
            ),
            com.example.data.local.entity.SalesInvoiceItemEntity(
                invoiceId = "inv-3", productId = "p3", productName = "مثقب", unitName = "قطعة",
                quantity = 2.0, unitPriceOriginal = 50.0, priceCurrency = "USD",
                unitPriceUsd = 50.0, unitCostUsd = 30.0, lineTotalUsd = 100.0, lineProfitUsd = 40.0,
                createdAt = day2Time, createdBy = "seller-b"
            )
        )

        val expenseDay1 = com.example.data.local.entity.ExpenseEntity(
            category = "كهرباء",
            amountOriginal = 50000.0,
            currency = "SYP",
            exchangeRateAtCreation = 10000.0,
            amountUsd = 5.0,
            expenseDateAt = day1Time,
            createdBy = "seller-a"
        )

        val summary = com.example.domain.engine.AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "تقرير الأسبوع",
            dateRangeLabel = "اختبار",
            invoicesInPeriod = listOf(invDay1SellerA, invDay2SellerA, invDay2SellerB),
            itemsForPeriodInvoices = items,
            expensesInPeriod = listOf(expenseDay1),
            rateByDate = emptyMap(),
            fallbackRate = 20000.0
        )

        // Quantity = 5 + 4 + 2 = 11
        assertEquals(11.0, summary.totalSoldQuantity, 0.001)
        // Cost USD = 30 + 30 + 60 = 120; Cost SYP = (30*10,000) + (30*15,000) + (60*15,000) = 1,650,000 (NOT 120*20,000)
        assertEquals(120.0, summary.totalCostUsd, 0.001)
        assertEquals(1_650_000.0, summary.totalCostSyp, 0.001)
        // Gross Profit USD = 20 + 10 + 40 = 70; Gross Profit SYP = (20*10,000) + (10*15,000) + (40*15,000) = 950,000
        assertEquals(70.0, summary.grossProfitUsd, 0.001)
        assertEquals(950_000.0, summary.grossProfitSyp, 0.001)
        // Net Profit USD = 70 - 5 = 65; Net Profit SYP = 950,000 - 50,000 = 900,000
        assertEquals(65.0, summary.netProfitUsd, 0.001)
        assertEquals(900_000.0, summary.netProfitSyp, 0.001)

        // Seller B profit: $40 and 600,000 SYP; Seller A profit: $30 and (200k + 150k) = 350,000 SYP
        assertEquals(2, summary.sellerBreakdown.size)
        val sellerB = summary.sellerBreakdown.first { it.userId == "seller-b" }
        val sellerA = summary.sellerBreakdown.first { it.userId == "seller-a" }
        assertEquals(40.0, sellerB.totalProfitUsd, 0.001)
        assertEquals(600_000.0, sellerB.totalProfitSyp, 0.001)
        assertEquals(30.0, sellerA.totalProfitUsd, 0.001)
        assertEquals(350_000.0, sellerA.totalProfitSyp, 0.001)
        assertEquals(2, summary.dailyBreakdown.size)
    }

    @Test
    fun `arabic normalization and UTC picker dateKey conversion work accurately`() {
        assertEquals("احمد علي", NumberFormatter.normalizeArabicForSearch("  أحمد   على "))
        val utcMillis = NumberFormatter.utcPickerMillisFromDateKey("2026-11-28")!!
        assertEquals("2026-11-28", NumberFormatter.dateKeyFromUtcPickerMillis(utcMillis))
    }
}
