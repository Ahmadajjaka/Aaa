package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DailyPriceSnapshotItem
import com.example.domain.model.DigitStyle
import com.example.domain.model.PeriodProfitSummary
import com.example.ui.theme.LocalMamoColors
import java.util.Calendar

@Composable
fun WeeklyMonthlyProfitCalculatorCard(
    weeklySummary: PeriodProfitSummary,
    monthlySummary: PeriodProfitSummary,
    prefs: AppPreferences,
    onOpenWeeklyReport: () -> Unit,
    onOpenMonthlyReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    val digits = prefs.digitStyle
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Calculate,
                    contentDescription = null,
                    tint = ext.profit,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "حساب كمية وتكلفة وأرباح الفترة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "بالدولار وبالليرة السورية حسب سعر صرف كل يوم دون خلط",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PeriodMiniSnapshotBox(
                    title = "صافي الأسبوع (${NumberFormatter.formatNumber(weeklySummary.totalSoldQuantity, 0, digits)} قطعة)",
                    costLine = "التكلفة: ${NumberFormatter.formatDualCurrencyExact(weeklySummary.totalCostUsd, weeklySummary.totalCostSyp, digits)}",
                    profitUsd = weeklySummary.netProfitUsd,
                    profitSyp = weeklySummary.netProfitSyp,
                    digits = digits,
                    modifier = Modifier.weight(1f)
                )
                PeriodMiniSnapshotBox(
                    title = "صافي الشهر (${NumberFormatter.formatNumber(monthlySummary.totalSoldQuantity, 0, digits)} قطعة)",
                    costLine = "التكلفة: ${NumberFormatter.formatDualCurrencyExact(monthlySummary.totalCostUsd, monthlySummary.totalCostSyp, digits)}",
                    profitUsd = monthlySummary.netProfitUsd,
                    profitSyp = monthlySummary.netProfitSyp,
                    digits = digits,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenWeeklyReport,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("weekly_profit_btn")
                ) {
                    Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("أرباح وتكلفة الأسبوع", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onOpenMonthlyReport,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.forestGreen),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("monthly_profit_btn")
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("أرباح وتكلفة الشهر", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PeriodMiniSnapshotBox(
    title: String,
    costLine: String,
    profitUsd: Double,
    profitSyp: Double,
    digits: DigitStyle,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    val isPositive = profitUsd >= 0.0
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isPositive) ext.profitContainer.copy(alpha = 0.55f) else ext.lossContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, (if (isPositive) ext.profit else ext.loss).copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = NumberFormatter.formatCurrency(profitUsd, CurrencyCode.USD, digits),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isPositive) ext.profit else ext.loss
            )
            Text(
                text = NumberFormatter.formatCurrency(profitSyp, CurrencyCode.SYP, digits),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isPositive) ext.profit else ext.loss
            )
            Text(
                text = costLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PeriodProfitReportDialog(
    initialIsMonthly: Boolean,
    weeklySummary: PeriodProfitSummary,
    monthlySummary: PeriodProfitSummary,
    prefs: AppPreferences,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    val digits = prefs.digitStyle
    var isMonthly by remember(initialIsMonthly) { mutableStateOf(initialIsMonthly) }
    val summary = if (isMonthly) monthlySummary else weeklySummary

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("period_profit_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(summary.periodTitle, fontWeight = FontWeight.Bold)
                Text(
                    text = summary.dateRangeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isMonthly,
                        onClick = { isMonthly = false },
                        label = { Text("الأسبوع (7 أيام)") },
                        modifier = Modifier.testTag("period_dialog_weekly_chip")
                    )
                    FilterChip(
                        selected = isMonthly,
                        onClick = { isMonthly = true },
                        label = { Text("الشهر الحالي") },
                        modifier = Modifier.testTag("period_dialog_monthly_chip")
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (summary.netProfitUsd >= 0) ext.profitContainer else ext.lossContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "صافي الربح النهائي (بالدولار وبالسوري)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = NumberFormatter.formatCurrency(summary.netProfitUsd, CurrencyCode.USD, digits),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            color = if (summary.netProfitUsd >= 0) ext.profit else ext.loss
                        )
                        Text(
                            text = NumberFormatter.formatCurrency(summary.netProfitSyp, CurrencyCode.SYP, digits),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.netProfitUsd >= 0) ext.profit else ext.loss
                        )
                    }
                }

                PeriodSummaryLine(
                    label = "عدد الفواتير والكمية المباعة",
                    value = "${NumberFormatter.formatNumber(summary.invoiceCount.toDouble(), 0, digits)} فاتورة • ${NumberFormatter.formatNumber(summary.totalSoldQuantity, 1, digits)} قطعة"
                )
                PeriodSummaryLine(
                    label = "سعر تكلفة البضاعة المباعة",
                    value = NumberFormatter.formatDualCurrencyExact(summary.totalCostUsd, summary.totalCostSyp, digits),
                    valueColor = ext.warning
                )
                PeriodSummaryLine(
                    label = "إجمالي المبيعات",
                    value = NumberFormatter.formatDualCurrencyExact(summary.totalSalesUsd, summary.totalSalesSyp, digits),
                    valueColor = MaterialTheme.colorScheme.primary
                )
                PeriodSummaryLine(
                    label = "إجمالي الربح (قبل المصاريف)",
                    value = NumberFormatter.formatDualCurrencyExact(summary.grossProfitUsd, summary.grossProfitSyp, digits),
                    valueColor = ext.profit
                )
                PeriodSummaryLine(
                    label = "المصاريف التشغيلية والخسائر",
                    value = NumberFormatter.formatDualCurrencyExact(
                        summary.operatingExpensesUsd + summary.lossesUsd,
                        summary.operatingExpensesSyp + summary.lossesSyp,
                        digits
                    ),
                    valueColor = ext.loss
                )
                PeriodSummaryLine(
                    label = "نسبة هامش الربح",
                    value = NumberFormatter.formatPercent(summary.marginPercent, digits)
                )

                if (summary.sellerBreakdown.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "أرباح كل بائع في هذه الفترة",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    summary.sellerBreakdown.forEach { seller ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${seller.userName} (${seller.invoiceCount} فاتورة)",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        NumberFormatter.formatCurrency(seller.totalProfitUsd, CurrencyCode.USD, digits),
                                        fontWeight = FontWeight.Bold,
                                        color = ext.profit
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "كمية: ${NumberFormatter.formatNumber(seller.soldQuantity, 1, digits)} • تكلفة: ${NumberFormatter.formatCurrency(seller.totalCostUsd, CurrencyCode.USD, digits)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        NumberFormatter.formatCurrency(seller.totalProfitSyp, CurrencyCode.SYP, digits),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.profit,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (summary.dailyBreakdown.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "التفصيل اليومي (سعر صرف معزول لكل يوم)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    summary.dailyBreakdown.forEach { day ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(day.dateKey, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "صرف اليوم: ${NumberFormatter.formatNumber(day.exchangeRateForDay, 0, digits)} ل.س",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    "كمية: ${NumberFormatter.formatNumber(day.soldQuantity, 1, digits)} • التكلفة: ${NumberFormatter.formatDualCurrencyExact(day.costUsd, day.costSyp, digits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "الربح: ${NumberFormatter.formatDualCurrencyExact(day.profitUsd, day.profitSyp, digits)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (day.profitUsd >= 0) ext.profit else ext.loss
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
private fun PeriodSummaryLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.9f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyRatesAndPricesDialog(
    currentRate: Double,
    rateHistory: List<ExchangeRateEntity>,
    priceSnapshotsByDate: Map<String, List<DailyPriceSnapshotItem>>,
    digits: DigitStyle,
    canEditRates: Boolean,
    onSaveRateForDate: (dateKey: String, rate: Double, note: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    val todayKey = remember { NumberFormatter.todayDateKey() }
    val yesterdayKey = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            .let { NumberFormatter.todayDateKey(it.timeInMillis) }
    }

    var selectedDateKey by remember { mutableStateOf(todayKey) }
    val existingForSelected = remember(selectedDateKey, rateHistory) {
        rateHistory.firstOrNull { it.dateKey == selectedDateKey }
    }
    var rateText by remember(selectedDateKey, existingForSelected) {
        mutableStateOf(
            (existingForSelected?.usdToSypRate ?: if (selectedDateKey == todayKey) currentRate else currentRate)
                .toInt()
                .toString()
        )
    }
    var noteText by remember(selectedDateKey, existingForSelected) {
        mutableStateOf(existingForSelected?.note.orEmpty())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val dayPrices = priceSnapshotsByDate[selectedDateKey].orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("daily_rates_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CurrencyExchange, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("أسعار الصرف والمواد المعزولة يومياً", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "لكل يوم سعر صرفه وأسعاره الخاصة ولا يتأثر أي يوم بتاريخ آخر.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedDateKey == todayKey,
                            onClick = { selectedDateKey = todayKey },
                            label = { Text("اليوم ($todayKey)") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedDateKey == yesterdayKey,
                            onClick = { selectedDateKey = yesterdayKey },
                            label = { Text("أمس ($yesterdayKey)") }
                        )
                    }
                    item {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("daily_rate_pick_date_btn")
                        ) {
                            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (selectedDateKey != todayKey && selectedDateKey != yesterdayKey) selectedDateKey else "اختر تاريخاً")
                        }
                    }
                }

                if (canEditRates) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "سعر صرف يوم $selectedDateKey",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = rateText,
                                onValueChange = { rateText = it },
                                label = { Text("1 دولار = ؟ ليرة سورية") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("daily_rate_input")
                            )
                            OutlinedTextField(
                                value = noteText,
                                onValueChange = { noteText = it },
                                label = { Text("ملاحظة اليوم (اختياري)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val r = rateText.toDoubleOrNull()
                                    if (r != null && r > 0.0) {
                                        onSaveRateForDate(selectedDateKey, r, noteText)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("daily_rate_save_btn")
                            ) {
                                Text("تثبيت سعر صرف يوم $selectedDateKey")
                            }
                        }
                    }
                }

                if (rateHistory.isNotEmpty()) {
                    Text(
                        text = "سجل أسعار الصرف حسب اليوم",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    rateHistory.take(15).forEach { entry ->
                        val isSelected = entry.dateKey == selectedDateKey
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedDateKey = entry.dateKey }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(entry.dateKey, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    entry.note?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    "1$ = ${NumberFormatter.formatNumber(entry.usdToSypRate, 0, digits)} ل.س",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text(
                    text = "أسعار المواد المسجلة في يوم $selectedDateKey",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (dayPrices.isEmpty()) {
                    Text(
                        text = "لا توجد لقطة تسعير مسجلة لهذا اليوم بعد (تُسجَّل تلقائياً عند اعتماد سعر الصرف أو تعديل سعر صنف في ذلك اليوم).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dayPrices.forEach { snap ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(snap.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "صرف: ${NumberFormatter.formatNumber(snap.exchangeRate, 0, digits)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    "مبيع مفرق: ${NumberFormatter.formatDualCurrencyExact(snap.retailPriceUsd, snap.retailPriceSyp, digits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.profit,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "تكلفة الشراء: ${NumberFormatter.formatNumber(snap.purchasePrice, 2, digits)} ${CurrencyCode.fromCode(snap.purchaseCurrency).symbolAr} • السبب: ${snap.reason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = NumberFormatter.utcPickerMillisFromDateKey(selectedDateKey)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utcMillis ->
                        selectedDateKey = NumberFormatter.dateKeyFromUtcPickerMillis(utcMillis)
                    }
                    showDatePicker = false
                }) { Text("اختيار") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
