package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.PurchaseLineInput
import com.example.domain.engine.AccountingAnalyticsCalculator
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.UserRole
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormattedSalesInvoiceDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.BackofficeUiState

private enum class InvoiceDateFilterMode {
    ALL,
    TODAY,
    WEEK,
    CUSTOM_FROM,
    CUSTOM_EXACT
}

private fun matchesInvoiceDate(
    timestamp: Long,
    mode: InvoiceDateFilterMode,
    selectedDateKey: String?,
    todayKey: String,
    weekKeys: Set<String>
): Boolean {
    val itemKey = NumberFormatter.todayDateKey(timestamp)
    return when (mode) {
        InvoiceDateFilterMode.ALL -> true
        InvoiceDateFilterMode.TODAY -> itemKey == todayKey
        InvoiceDateFilterMode.WEEK -> itemKey in weekKeys
        InvoiceDateFilterMode.CUSTOM_FROM -> selectedDateKey == null || itemKey >= selectedDateKey
        InvoiceDateFilterMode.CUSTOM_EXACT -> selectedDateKey == null || itemKey == selectedDateKey
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoicesScreen(
    uiState: BackofficeUiState,
    selectedSaleItems: List<SalesInvoiceItemEntity>,
    session: ActiveSession,
    prefs: AppPreferences,
    onLoadSaleItems: (String) -> Unit,
    onPrintThermalSale: (SalesInvoiceEntity) -> Unit,
    onPrintA4Sale: (android.content.Context, SalesInvoiceEntity) -> Unit,
    onShareSalePdf: (SalesInvoiceEntity) -> Unit,
    onSharePurchasePdf: (PurchaseInvoiceEntity) -> Unit,
    onCancelSaleInvoice: (String) -> Unit,
    onCreatePurchase: (List<PurchaseLineInput>, String?, String, CurrencyCode, PaymentMethodType, Double, Double, String?) -> Unit,
    onProcessReturn: (Boolean, String, String, Double, String?) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canCancel = session.role == UserRole.ADMIN || session.permissions.canCancelInvoice
    val canSeeProfit = session.role == UserRole.ADMIN || session.permissions.canViewProfits

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PAID, DEBT
    var dateFilterMode by remember { mutableStateOf(InvoiceDateFilterMode.ALL) }
    var selectedDateKey by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var inspectingSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var showNewPurchase by remember { mutableStateOf(false) }
    var returnTargetSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }

    val todayKey = remember { NumberFormatter.todayDateKey() }
    val weekKeys = remember { AccountingAnalyticsCalculator.lastSevenDaysKeys() }
    val normalizedQuery = remember(searchQuery) { NumberFormatter.normalizeArabicForSearch(searchQuery) }
    val customerById = remember(uiState.customers) { uiState.customers.associateBy { it.id } }
    val supplierById = remember(uiState.suppliers) { uiState.suppliers.associateBy { it.id } }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 1 && session.role == UserRole.ADMIN) {
                FloatingActionButton(
                    onClick = { showNewPurchase = true },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("new_purchase_invoice_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "فاتورة شراء جديدة")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("المبيعات") },
                    modifier = Modifier.testTag("invoices_tab_sales")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("المشتريات") },
                    modifier = Modifier.testTag("invoices_tab_purchases")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("المرتجعات") },
                    modifier = Modifier.testTag("invoices_tab_returns")
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            when (selectedTab) {
                                0 -> "ابحث باسم الزبون أو رقم الفاتورة أو البائع..."
                                1 -> "ابحث باسم المورّد أو رقم الفاتورة..."
                                else -> "ابحث باسم الزبون/المورّد أو الصنف..."
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("invoices_search_clear_btn")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoices_search_input")
                )

                // Quick party chips (customers on Sales tab, suppliers on Purchases tab)
                if (selectedTab == 0 && uiState.customers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(uiState.customers.take(10), key = { it.id }) { cust ->
                            val isSelected = normalizedQuery.isNotBlank() &&
                                NumberFormatter.normalizeArabicForSearch(cust.name) == normalizedQuery
                            FilterChip(
                                selected = isSelected,
                                onClick = { searchQuery = if (isSelected) "" else cust.name },
                                label = { Text(cust.name) }
                            )
                        }
                    }
                } else if (selectedTab == 1 && uiState.suppliers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(uiState.suppliers.take(10), key = { it.id }) { sup ->
                            val isSelected = normalizedQuery.isNotBlank() &&
                                NumberFormatter.normalizeArabicForSearch(sup.name) == normalizedQuery
                            FilterChip(
                                selected = isSelected,
                                onClick = { searchQuery = if (isSelected) "" else sup.name },
                                label = { Text(sup.name) }
                            )
                        }
                    }
                }

                // Date filters ("من تاريخ محدد" / "اليوم" / "آخر 7 أيام")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = dateFilterMode == InvoiceDateFilterMode.ALL,
                            onClick = {
                                dateFilterMode = InvoiceDateFilterMode.ALL
                                selectedDateKey = null
                            },
                            label = { Text("كل التواريخ") },
                            modifier = Modifier.testTag("invoices_date_all_chip")
                        )
                    }
                    item {
                        FilterChip(
                            selected = dateFilterMode == InvoiceDateFilterMode.TODAY,
                            onClick = {
                                dateFilterMode = InvoiceDateFilterMode.TODAY
                                selectedDateKey = todayKey
                            },
                            label = { Text("اليوم") },
                            modifier = Modifier.testTag("invoices_date_today_chip")
                        )
                    }
                    item {
                        FilterChip(
                            selected = dateFilterMode == InvoiceDateFilterMode.WEEK,
                            onClick = {
                                dateFilterMode = InvoiceDateFilterMode.WEEK
                                selectedDateKey = null
                            },
                            label = { Text("آخر 7 أيام") },
                            modifier = Modifier.testTag("invoices_date_week_chip")
                        )
                    }
                    item {
                        FilterChip(
                            selected = dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM ||
                                dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT,
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    if (selectedDateKey != null && (dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM || dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT)) {
                                        "تاريخ: $selectedDateKey"
                                    } else {
                                        "من تاريخ محدد"
                                    }
                                )
                            },
                            modifier = Modifier.testTag("invoices_date_filter_btn")
                        )
                    }
                }

                if (selectedDateKey != null &&
                    (dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM || dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM,
                                onClick = { dateFilterMode = InvoiceDateFilterMode.CUSTOM_FROM },
                                label = { Text("من $selectedDateKey فصاعداً") },
                                modifier = Modifier.testTag("invoices_date_mode_from")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT,
                                onClick = { dateFilterMode = InvoiceDateFilterMode.CUSTOM_EXACT },
                                label = { Text("يوم $selectedDateKey فقط") },
                                modifier = Modifier.testTag("invoices_date_mode_exact")
                            )
                        }
                        item {
                            TextButton(
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.ALL
                                    selectedDateKey = null
                                },
                                modifier = Modifier.testTag("invoices_date_clear_btn")
                            ) {
                                Text("مسح التاريخ")
                            }
                        }
                    }
                }

                if (selectedTab != 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("الكل") })
                        FilterChip(selected = statusFilter == "PAID", onClick = { statusFilter = "PAID" }, label = { Text("مدفوعة") })
                        FilterChip(selected = statusFilter == "DEBT", onClick = { statusFilter = "DEBT" }, label = { Text("غير مدفوعة/جزئي") })
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    val list = uiState.salesInvoices.filter { inv ->
                        val custPhone = inv.customerId?.let { customerById[it]?.phone }.orEmpty()
                        val matchQ = normalizedQuery.isBlank() ||
                            inv.invoiceNumber.toString().contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(inv.customerName).contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(inv.userName).contains(normalizedQuery) ||
                            custPhone.contains(normalizedQuery)
                        val matchSt = when (statusFilter) {
                            "PAID" -> inv.paymentStatus == "PAID"
                            "DEBT" -> inv.paymentStatus != "PAID"
                            else -> true
                        }
                        val matchDate = matchesInvoiceDate(
                            timestamp = inv.createdAt,
                            mode = dateFilterMode,
                            selectedDateKey = selectedDateKey,
                            todayKey = todayKey,
                            weekKeys = weekKeys
                        )
                        matchQ && matchSt && matchDate
                    }
                    val activeFiltered = list.filter { !it.isCancelled }
                    val sumUsd = activeFiltered.sumOf { it.totalUsd }
                    val sumSyp = activeFiltered.sumOf { it.totalUsd * it.exchangeRateAtCreation }
                    val profitUsd = activeFiltered.sumOf { it.totalProfitUsd }
                    val profitSyp = activeFiltered.sumOf { it.totalProfitUsd * it.exchangeRateAtCreation }

                    if (list.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.ReceiptLong,
                            title = "لا توجد فواتير مبيع مطابقة",
                            subtitle = "جرّب تغيير اسم الزبون أو مسح فلتر التاريخ لعرض باقي الفواتير."
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("sales_filter_summary_bar")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = "عدد الفواتير: ${list.size} • الإجمالي: ${NumberFormatter.formatDualCurrencyExact(sumUsd, sumSyp, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (canSeeProfit && activeFiltered.isNotEmpty()) {
                                    Text(
                                        text = "الربح الصافي للفواتير الظاهرة: ${NumberFormatter.formatDualCurrencyExact(profitUsd, profitSyp, prefs.digitStyle)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.profit,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { inv ->
                                val (lbl, bg, fg) = when {
                                    inv.isCancelled -> Triple("ملغاة", ext.lossContainer, ext.loss)
                                    inv.paymentStatus == "PAID" -> Triple("مدفوعة", ext.profitContainer, ext.profit)
                                    inv.paymentStatus == "PARTIAL" -> Triple("جزئية", ext.warningContainer, ext.warning)
                                    else -> Triple("دين", ext.lossContainer, ext.loss)
                                }
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onLoadSaleItems(inv.id)
                                            inspectingSale = inv
                                        }
                                        .testTag("sale_invoice_${inv.invoiceNumber}"),
                                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("فاتورة #${inv.invoiceNumber} • ${inv.customerName}", fontWeight = FontWeight.Bold)
                                            StatusPill(lbl, bg, fg)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "${inv.userName} • ${NumberFormatter.formatDateTime(inv.createdAt, prefs.digitStyle)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                NumberFormatter.formatDualCurrency(inv.totalUsd, inv.exchangeRateAtCreation, prefs.digitStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (canSeeProfit && !inv.isCancelled) {
                                            val invProfitSyp = inv.totalProfitUsd * inv.exchangeRateAtCreation
                                            Text(
                                                "الربح: ${NumberFormatter.formatDualCurrencyExact(inv.totalProfitUsd, invProfitSyp, prefs.digitStyle)} (صرف اليوم: ${NumberFormatter.formatNumber(inv.exchangeRateAtCreation, 0, prefs.digitStyle)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.profit
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val list = uiState.purchaseInvoices.filter { inv ->
                        val supPhone = inv.supplierId?.let { supplierById[it]?.phone }.orEmpty()
                        val matchQ = normalizedQuery.isBlank() ||
                            inv.invoiceNumber.toString().contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(inv.supplierName).contains(normalizedQuery) ||
                            supPhone.contains(normalizedQuery)
                        val matchSt = when (statusFilter) {
                            "PAID" -> inv.paymentStatus == "PAID"
                            "DEBT" -> inv.paymentStatus != "PAID"
                            else -> true
                        }
                        val matchDate = matchesInvoiceDate(
                            timestamp = inv.createdAt,
                            mode = dateFilterMode,
                            selectedDateKey = selectedDateKey,
                            todayKey = todayKey,
                            weekKeys = weekKeys
                        )
                        matchQ && matchSt && matchDate
                    }
                    if (list.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.ReceiptLong,
                            title = "لا توجد فواتير شراء مطابقة",
                            subtitle = "سجّل فواتير الشراء من الموردين أو عدّل معايير البحث والتاريخ.",
                            actionLabel = if (session.role == UserRole.ADMIN) "إنشاء فاتورة شراء" else null,
                            onAction = if (session.role == UserRole.ADMIN) { { showNewPurchase = true } } else null
                        )
                    } else {
                        val totalPurUsd = list.sumOf { it.totalUsd }
                        val totalPurSyp = list.sumOf { it.totalUsd * it.exchangeRateAtCreation }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("purchases_filter_summary_bar")
                        ) {
                            Text(
                                text = "فواتير الشراء: ${list.size} • الإجمالي: ${NumberFormatter.formatDualCurrencyExact(totalPurUsd, totalPurSyp, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { inv ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("purchase_invoice_${inv.invoiceNumber}"),
                                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("شراء #${inv.invoiceNumber} • ${inv.supplierName}", fontWeight = FontWeight.Bold)
                                            Text(
                                                NumberFormatter.formatDualCurrency(inv.totalUsd, inv.exchangeRateAtCreation, prefs.digitStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            "${NumberFormatter.formatDateTime(inv.createdAt, prefs.digitStyle)} • صرف اليوم: ${NumberFormatter.formatNumber(inv.exchangeRateAtCreation, 0, prefs.digitStyle)} ل.س",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD, prefs.digitStyle)} • المتبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        OutlinedButton(onClick = { onSharePurchasePdf(inv) }) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("مشاركة PDF")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val list = uiState.returns.filter { ret ->
                        val matchQ = normalizedQuery.isBlank() ||
                            ret.returnNumber.toString().contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(ret.partyName).contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(ret.productName).contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(ret.userName).contains(normalizedQuery)
                        val matchDate = matchesInvoiceDate(
                            timestamp = ret.createdAt,
                            mode = dateFilterMode,
                            selectedDateKey = selectedDateKey,
                            todayKey = todayKey,
                            weekKeys = weekKeys
                        )
                        matchQ && matchDate
                    }
                    if (list.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.AssignmentReturn,
                            title = "لا توجد مرتجعات مطابقة",
                            subtitle = "يمكنك تسجيل مرتجع من تفاصيل أي فاتورة مبيع."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { ret ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                "${if (ret.returnType == "SALE_RETURN") "مرتجع مبيع" else "مرتجع شراء"} #${ret.returnNumber}",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                NumberFormatter.formatDateTime(ret.createdAt, prefs.digitStyle),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text("${ret.productName} • الكمية: ${ret.quantity} • الطرف: ${ret.partyName}")
                                        Text(
                                            "المبلغ: ${NumberFormatter.formatDualCurrency(ret.totalAmountUsd, ret.exchangeRateAtCreation, prefs.digitStyle)}",
                                            color = ext.warning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateKey?.let { NumberFormatter.utcPickerMillisFromDateKey(it) }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utcMillis ->
                        selectedDateKey = NumberFormatter.dateKeyFromUtcPickerMillis(utcMillis)
                        if (dateFilterMode != InvoiceDateFilterMode.CUSTOM_EXACT) {
                            dateFilterMode = InvoiceDateFilterMode.CUSTOM_FROM
                        }
                    }
                    showDatePicker = false
                }) { Text("تطبيق التاريخ") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    inspectingSale?.let { inv ->
        val matchedCustomer = remember(inv.customerId, uiState.customers) {
            inv.customerId?.let { cid -> uiState.customers.firstOrNull { it.id == cid } }
        }
        FormattedSalesInvoiceDialog(
            invoice = inv,
            items = selectedSaleItems,
            prefs = prefs,
            customerPhone = matchedCustomer?.phone,
            customerAddress = matchedCustomer?.address,
            canReturn = !inv.isCancelled && selectedSaleItems.isNotEmpty(),
            canCancel = canCancel && !inv.isCancelled,
            onPrintThermal = { onPrintThermalSale(inv) },
            onPrintA4 = { onPrintA4Sale(context, inv) },
            onSharePdf = { onShareSalePdf(inv) },
            onRequestReturn = { returnTargetSale = inv; inspectingSale = null },
            onCancelInvoice = { onCancelSaleInvoice(inv.id); inspectingSale = null },
            onDismiss = { inspectingSale = null }
        )
    }

    if (showNewPurchase) {
        NewPurchaseInvoiceDialog(
            products = uiState.products,
            suppliers = uiState.suppliers,
            onConfirm = { lines, supId, supName, curr, method, paid, disc, notes ->
                onCreatePurchase(lines, supId, supName, curr, method, paid, disc, notes)
                showNewPurchase = false
            },
            onDismiss = { showNewPurchase = false }
        )
    }

    returnTargetSale?.let { inv ->
        val firstItem = selectedSaleItems.firstOrNull()
        if (firstItem != null) {
            var qtyText by remember { mutableStateOf("1") }
            var reasonText by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { returnTargetSale = null },
                title = { Text("مرتجع من فاتورة #${inv.invoiceNumber}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الصنف: ${firstItem.productName} (المباع: ${firstItem.quantity})")
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("الكمية المرتجعة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        OutlinedTextField(
                            value = reasonText,
                            onValueChange = { reasonText = it },
                            label = { Text("سبب الإرجاع") }
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val q = qtyText.toDoubleOrNull() ?: 0.0
                        if (q > 0) {
                            onProcessReturn(true, inv.id, firstItem.productId, q, reasonText)
                            returnTargetSale = null
                        }
                    }) { Text("تثبيت المرتجع") }
                },
                dismissButton = { TextButton(onClick = { returnTargetSale = null }) { Text("إلغاء") } }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewPurchaseInvoiceDialog(
    products: List<ProductEntity>,
    suppliers: List<SupplierEntity>,
    onConfirm: (List<PurchaseLineInput>, String?, String, CurrencyCode, PaymentMethodType, Double, Double, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedProdId by remember { mutableStateOf(products.firstOrNull()?.id.orEmpty()) }
    var prodExpanded by remember { mutableStateOf(false) }
    var selectedSupId by remember { mutableStateOf<String?>(suppliers.firstOrNull()?.id) }
    var supExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("10") }
    var costText by remember { mutableStateOf("1.0") }
    var curr by remember { mutableStateOf(CurrencyCode.USD) }
    var method by remember { mutableStateOf(PaymentMethodType.CASH) }
    var paidText by remember { mutableStateOf("0") }
    val lines = remember { mutableStateListOf<PurchaseLineInput>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فاتورة شراء جديدة") },
        text = {
            Column(
                modifier = Modifier.height(380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(expanded = supExpanded, onExpandedChange = { supExpanded = it }) {
                    val sName = suppliers.firstOrNull { it.id == selectedSupId }?.name ?: "مورد عام"
                    OutlinedTextField(
                        value = sName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("المورّد") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                        DropdownMenuItem(text = { Text("مورد عام") }, onClick = { selectedSupId = null; supExpanded = false })
                        suppliers.forEach { s ->
                            DropdownMenuItem(text = { Text(s.name) }, onClick = { selectedSupId = s.id; supExpanded = false })
                        }
                    }
                }

                if (products.isNotEmpty()) {
                    ExposedDropdownMenuBox(expanded = prodExpanded, onExpandedChange = { prodExpanded = it }) {
                        val pName = products.firstOrNull { it.id == selectedProdId }?.name ?: "اختر الصنف"
                        OutlinedTextField(
                            value = pName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("الصنف") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prodExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = prodExpanded, onDismissRequest = { prodExpanded = false }) {
                            products.forEach { p ->
                                DropdownMenuItem(text = { Text(p.name) }, onClick = { selectedProdId = p.id; prodExpanded = false })
                            }
                        }
                    }

                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("الكمية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it },
                            label = { Text("سعر الشراء") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val q = qtyText.toDoubleOrNull() ?: 0.0
                            val c = costText.toDoubleOrNull() ?: 0.0
                            if (selectedProdId.isNotBlank() && q > 0) {
                                lines += PurchaseLineInput(selectedProdId, q, c, curr)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("+ إضافة البند للفاتورة (${lines.size})") }
                } else {
                    Text("يرجى إضافة أصناف في المخزون أولاً.", color = MaterialTheme.colorScheme.error)
                }

                lines.forEach { l ->
                    val name = products.firstOrNull { it.id == l.productId }?.name ?: ""
                    Text("• $name: ${l.quantity} × ${l.unitCostOriginal} ${l.costCurrency.symbolAr}", style = MaterialTheme.typography.bodySmall)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = method == PaymentMethodType.CASH, onClick = { method = PaymentMethodType.CASH }, label = { Text("نقد") })
                    FilterChip(selected = method == PaymentMethodType.CREDIT, onClick = { method = PaymentMethodType.CREDIT }, label = { Text("آجل") })
                    FilterChip(selected = method == PaymentMethodType.PARTIAL, onClick = { method = PaymentMethodType.PARTIAL }, label = { Text("جزئي") })
                }
                if (method == PaymentMethodType.PARTIAL) {
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("المدفوع (${curr.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (lines.isNotEmpty()) {
                        val supName = suppliers.firstOrNull { it.id == selectedSupId }?.name ?: "مورد عام"
                        onConfirm(lines.toList(), selectedSupId, supName, curr, method, paidText.toDoubleOrNull() ?: 0.0, 0.0, null)
                    }
                },
                enabled = lines.isNotEmpty()
            ) { Text("حفظ الفاتورة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
