package com.example.domain.engine

import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DailyPeriodBreakdown
import com.example.domain.model.DigitStyle
import com.example.domain.model.PeriodProfitSummary
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.WorkerPerformanceRow
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object CurrencyConverter {
    fun toUsd(amount: Double, currency: CurrencyCode, usdToSypRate: Double): Double {
        if (currency == CurrencyCode.USD) return amount
        val safeRate = if (usdToSypRate > 0.0) usdToSypRate else 1.0
        return amount / safeRate
    }

    fun fromUsd(amountUsd: Double, targetCurrency: CurrencyCode, usdToSypRate: Double): Double {
        if (targetCurrency == CurrencyCode.USD) return amountUsd
        val safeRate = if (usdToSypRate > 0.0) usdToSypRate else 1.0
        return amountUsd * safeRate
    }

    fun convert(
        amount: Double,
        from: CurrencyCode,
        to: CurrencyCode,
        usdToSypRate: Double
    ): Double {
        if (from == to) return amount
        val usd = toUsd(amount, from, usdToSypRate)
        return fromUsd(usd, to, usdToSypRate)
    }
}

object NumberFormatter {
    private val enSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }

    private val arabicDigitsMap = mapOf(
        '0' to '٠', '1' to '١', '2' to '٢', '3' to '٣', '4' to '٤',
        '5' to '٥', '6' to '٦', '7' to '٧', '8' to '٨', '9' to '٩',
        ',' to '٬', '.' to '٫'
    )

    fun toArabicDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            append(arabicDigitsMap[ch] ?: ch)
        }
    }

    fun formatNumber(
        value: Double,
        decimals: Int = 2,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        val pattern = if (decimals <= 0) "#,##0" else "#,##0." + "#".repeat(decimals)
        val df = DecimalFormat(pattern, enSymbols)
        val raw = df.format(if (abs(value) < 0.0001) 0.0 else value)
        return if (digitStyle == DigitStyle.ARABIC) toArabicDigits(raw) else raw
    }

    fun formatCurrency(
        amount: Double,
        currency: CurrencyCode,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        val decimals = if (currency == CurrencyCode.SYP) 0 else 2
        val formatted = formatNumber(amount, decimals, digitStyle)
        return if (currency == CurrencyCode.USD) "$$formatted" else "$formatted ل.س"
    }

    fun formatInvoiceCurrency(
        amount: Double,
        currency: CurrencyCode,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        val safeVal = if (abs(amount) < 0.0001) 0.0 else amount
        val raw = if (currency == CurrencyCode.SYP) {
            DecimalFormat("#,##0", enSymbols).format(safeVal)
        } else {
            DecimalFormat("#,##0.00", enSymbols).format(safeVal)
        }
        val formatted = if (digitStyle == DigitStyle.ARABIC) toArabicDigits(raw) else raw
        return if (currency == CurrencyCode.USD) "$$formatted" else "$formatted ل.س"
    }

    fun formatDualCurrency(
        amountUsd: Double,
        usdToSypRate: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        val usdStr = formatCurrency(amountUsd, CurrencyCode.USD, digitStyle)
        val sypVal = CurrencyConverter.fromUsd(amountUsd, CurrencyCode.SYP, usdToSypRate)
        val sypStr = formatCurrency(sypVal, CurrencyCode.SYP, digitStyle)
        return "$usdStr • $sypStr"
    }

    fun formatDualCurrencyExact(
        amountUsd: Double,
        amountSyp: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        val usdStr = formatCurrency(amountUsd, CurrencyCode.USD, digitStyle)
        val sypStr = formatCurrency(amountSyp, CurrencyCode.SYP, digitStyle)
        return "$usdStr • $sypStr"
    }

    fun formatPercent(
        percent: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        return "${formatNumber(percent, 1, digitStyle)}%"
    }

    fun todayDateKey(timestamp: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))

    fun dateKeyFromUtcPickerMillis(utcMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(utcMillis))
    }

    fun utcPickerMillisFromDateKey(dateKey: String): Long? = runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        fmt.parse(dateKey)?.time
    }.getOrNull()

    fun monthKey(timestamp: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date(timestamp))

    fun formatDateTime(timestamp: Long, digitStyle: DigitStyle = DigitStyle.ENGLISH): String {
        val raw = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(timestamp))
        return if (digitStyle == DigitStyle.ARABIC) toArabicDigits(raw) else raw
    }

    fun normalizeArabicForSearch(input: String): String =
        input.trim()
            .lowercase(Locale.ROOT)
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("[\u064B-\u065F\u0670]"), "")
            .replace(Regex("\\s+"), " ")
}

object ProfitEngine {
    /**
     * Weighted Average Cost (WAC) when adding new stock via purchase.
     */
    fun calculateWeightedAverageCostUsd(
        currentQty: Double,
        currentUnitCostUsd: Double,
        addedQty: Double,
        addedUnitCostUsd: Double
    ): Double {
        val safeCurrentQty = currentQty.coerceAtLeast(0.0)
        val safeAddedQty = addedQty.coerceAtLeast(0.0)
        val totalQty = safeCurrentQty + safeAddedQty
        if (totalQty <= 0.0) return addedUnitCostUsd
        return ((safeCurrentQty * currentUnitCostUsd) + (safeAddedQty * addedUnitCostUsd)) / totalQty
    }

    /**
     * Markup on cost: (sell - cost) / cost * 100
     * Gross margin on sale: (sell - cost) / sell * 100
     */
    fun calculateProfitPercent(
        costUsd: Double,
        sellUsd: Double,
        mode: ProfitFormulaMode
    ): Double {
        val profit = sellUsd - costUsd
        return when (mode) {
            ProfitFormulaMode.MARKUP_ON_COST -> {
                if (costUsd <= 0.0) 0.0 else (profit / costUsd) * 100.0
            }
            ProfitFormulaMode.MARGIN_ON_SALE -> {
                if (sellUsd <= 0.0) 0.0 else (profit / sellUsd) * 100.0
            }
        }
    }

    /**
     * Inverse calculation: given cost and desired % -> calculate sell price.
     */
    fun calculateSellFromPercent(
        cost: Double,
        percent: Double,
        mode: ProfitFormulaMode
    ): Double {
        if (cost <= 0.0) return 0.0
        return when (mode) {
            ProfitFormulaMode.MARKUP_ON_COST -> cost * (1.0 + percent / 100.0)
            ProfitFormulaMode.MARGIN_ON_SALE -> {
                val denom = 1.0 - (percent / 100.0)
                if (denom <= 0.01) cost else cost / denom
            }
        }
    }

    fun calculateMonthlyNetProfit(
        grossProfitUsd: Double,
        operatingExpensesUsd: Double,
        lossesUsd: Double
    ): Double = grossProfitUsd - operatingExpensesUsd - lossesUsd
}

object AccountingAnalyticsCalculator {

    fun buildRateLookupByDate(
        rateHistory: List<ExchangeRateEntity>,
        fallbackRate: Double
    ): Map<String, Double> {
        val map = linkedMapOf<String, Double>()
        rateHistory.sortedByDescending { it.updatedAt }.forEach { entry ->
            if (!map.containsKey(entry.dateKey) && entry.usdToSypRate > 0.0) {
                map[entry.dateKey] = entry.usdToSypRate
            }
        }
        return map
    }

    fun effectiveInvoiceRate(
        invoice: SalesInvoiceEntity,
        rateByDate: Map<String, Double>,
        fallbackRate: Double
    ): Double {
        if (invoice.exchangeRateAtCreation > 0.0) return invoice.exchangeRateAtCreation
        val dayKey = NumberFormatter.todayDateKey(invoice.createdAt)
        return rateByDate[dayKey] ?: if (fallbackRate > 0.0) fallbackRate else 13500.0
    }

    fun effectiveExpenseSyp(
        expense: ExpenseEntity,
        rateByDate: Map<String, Double>,
        fallbackRate: Double
    ): Double {
        if (expense.currency.equals(CurrencyCode.SYP.code, ignoreCase = true)) {
            return expense.amountOriginal
        }
        val rate = if (expense.exchangeRateAtCreation > 0.0) {
            expense.exchangeRateAtCreation
        } else {
            rateByDate[NumberFormatter.todayDateKey(expense.expenseDateAt)]
                ?: if (fallbackRate > 0.0) fallbackRate else 13500.0
        }
        return expense.amountUsd * rate
    }

    fun calculateSellerProfitRows(
        activeInvoices: List<SalesInvoiceEntity>,
        activeItems: List<SalesInvoiceItemEntity>,
        rateByDate: Map<String, Double>,
        fallbackRate: Double,
        formulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST
    ): List<WorkerPerformanceRow> {
        val qtyByInvoiceId = activeItems.groupBy { it.invoiceId }
            .mapValues { (_, list) -> list.sumOf { it.quantity } }

        return activeInvoices.groupBy { it.userId }.map { (uid, list) ->
            var salesUsd = 0.0
            var salesSyp = 0.0
            var costUsd = 0.0
            var costSyp = 0.0
            var profitUsd = 0.0
            var profitSyp = 0.0
            var soldQty = 0.0

            list.forEach { inv ->
                val dayRate = effectiveInvoiceRate(inv, rateByDate, fallbackRate)
                salesUsd += inv.totalUsd
                salesSyp += inv.totalUsd * dayRate
                costUsd += inv.totalCostUsd
                costSyp += inv.totalCostUsd * dayRate
                profitUsd += inv.totalProfitUsd
                profitSyp += inv.totalProfitUsd * dayRate
                soldQty += qtyByInvoiceId[inv.id] ?: 0.0
            }

            WorkerPerformanceRow(
                userId = uid,
                userName = list.firstOrNull()?.userName ?: "مستخدم",
                invoiceCount = list.size,
                soldQuantity = soldQty,
                totalSalesUsd = salesUsd,
                totalSalesSyp = salesSyp,
                totalCostUsd = costUsd,
                totalCostSyp = costSyp,
                totalProfitUsd = profitUsd,
                totalProfitSyp = profitSyp,
                marginPercent = ProfitEngine.calculateProfitPercent(costUsd, salesUsd, formulaMode)
            )
        }.sortedByDescending { it.totalProfitUsd }
    }

    fun calculatePeriodSummary(
        periodTitle: String,
        dateRangeLabel: String,
        invoicesInPeriod: List<SalesInvoiceEntity>,
        itemsForPeriodInvoices: List<SalesInvoiceItemEntity>,
        expensesInPeriod: List<ExpenseEntity>,
        rateByDate: Map<String, Double>,
        fallbackRate: Double,
        formulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST
    ): PeriodProfitSummary {
        val activeInvoices = invoicesInPeriod.filter { !it.isCancelled && !it.isDeleted }
        val activeInvoiceIds = activeInvoices.map { it.id }.toSet()
        val validItems = itemsForPeriodInvoices.filter { it.invoiceId in activeInvoiceIds }
        val qtyByInvoice = validItems.groupBy { it.invoiceId }
            .mapValues { (_, list) -> list.sumOf { it.quantity } }

        var salesUsd = 0.0
        var salesSyp = 0.0
        var costUsd = 0.0
        var costSyp = 0.0
        var grossProfitUsd = 0.0
        var grossProfitSyp = 0.0
        var totalQty = 0.0

        activeInvoices.forEach { inv ->
            val rate = effectiveInvoiceRate(inv, rateByDate, fallbackRate)
            salesUsd += inv.totalUsd
            salesSyp += inv.totalUsd * rate
            costUsd += inv.totalCostUsd
            costSyp += inv.totalCostUsd * rate
            grossProfitUsd += inv.totalProfitUsd
            grossProfitSyp += inv.totalProfitUsd * rate
            totalQty += qtyByInvoice[inv.id] ?: 0.0
        }

        val opExpenses = expensesInPeriod.filter { !it.isOperatingLoss && !it.isDeleted }
        val losses = expensesInPeriod.filter { it.isOperatingLoss && !it.isDeleted }

        val opExpUsd = opExpenses.sumOf { it.amountUsd }
        val opExpSyp = opExpenses.sumOf { effectiveExpenseSyp(it, rateByDate, fallbackRate) }
        val lossUsd = losses.sumOf { it.amountUsd }
        val lossSyp = losses.sumOf { effectiveExpenseSyp(it, rateByDate, fallbackRate) }

        val netUsd = ProfitEngine.calculateMonthlyNetProfit(grossProfitUsd, opExpUsd, lossUsd)
        val netSyp = grossProfitSyp - opExpSyp - lossSyp
        val marginPct = ProfitEngine.calculateProfitPercent(costUsd, salesUsd, formulaMode)

        val dailyBreakdown = activeInvoices
            .groupBy { NumberFormatter.todayDateKey(it.createdAt) }
            .entries
            .sortedByDescending { it.key }
            .map { (dayKey, dayInvoices) ->
                val dayRate = rateByDate[dayKey]
                    ?: dayInvoices.firstOrNull()?.exchangeRateAtCreation?.takeIf { it > 0.0 }
                    ?: fallbackRate
                DailyPeriodBreakdown(
                    dateKey = dayKey,
                    exchangeRateForDay = dayRate,
                    invoiceCount = dayInvoices.size,
                    soldQuantity = dayInvoices.sumOf { qtyByInvoice[it.id] ?: 0.0 },
                    salesUsd = dayInvoices.sumOf { it.totalUsd },
                    salesSyp = dayInvoices.sumOf { it.totalUsd * effectiveInvoiceRate(it, rateByDate, fallbackRate) },
                    costUsd = dayInvoices.sumOf { it.totalCostUsd },
                    costSyp = dayInvoices.sumOf { it.totalCostUsd * effectiveInvoiceRate(it, rateByDate, fallbackRate) },
                    profitUsd = dayInvoices.sumOf { it.totalProfitUsd },
                    profitSyp = dayInvoices.sumOf { it.totalProfitUsd * effectiveInvoiceRate(it, rateByDate, fallbackRate) }
                )
            }

        val sellerRows = calculateSellerProfitRows(
            activeInvoices = activeInvoices,
            activeItems = validItems,
            rateByDate = rateByDate,
            fallbackRate = fallbackRate,
            formulaMode = formulaMode
        )

        return PeriodProfitSummary(
            periodTitle = periodTitle,
            dateRangeLabel = dateRangeLabel,
            invoiceCount = activeInvoices.size,
            totalSoldQuantity = totalQty,
            totalSalesUsd = salesUsd,
            totalSalesSyp = salesSyp,
            totalCostUsd = costUsd,
            totalCostSyp = costSyp,
            grossProfitUsd = grossProfitUsd,
            grossProfitSyp = grossProfitSyp,
            operatingExpensesUsd = opExpUsd,
            operatingExpensesSyp = opExpSyp,
            lossesUsd = lossUsd,
            lossesSyp = lossSyp,
            netProfitUsd = netUsd,
            netProfitSyp = netSyp,
            marginPercent = marginPct,
            dailyBreakdown = dailyBreakdown,
            sellerBreakdown = sellerRows
        )
    }

    fun lastSevenDaysKeys(referenceMillis: Long = System.currentTimeMillis()): Set<String> =
        (0..6).map { daysAgo ->
            Calendar.getInstance().apply {
                timeInMillis = referenceMillis
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }.let { NumberFormatter.todayDateKey(it.timeInMillis) }
        }.toSet()
}
