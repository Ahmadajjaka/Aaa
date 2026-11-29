package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.DebtEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.BackofficeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartiesAndDebtsScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onAddCustomer: (String, String?, String?, Double?) -> Unit,
    onAddSupplier: (String, String?, String?) -> Unit,
    onPayDebt: (String, Double, CurrencyCode, String?) -> Unit,
    onShareStatementPdf: (String, String, Boolean, Double) -> Unit
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    var tab by remember { mutableIntStateOf(0) }
    var showAddCustomer by remember { mutableStateOf(false) }
    var showAddSupplier by remember { mutableStateOf(false) }
    var payingDebt by remember { mutableStateOf<DebtEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الزبائن والموردون والديون") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        },
        floatingActionButton = {
            if (tab == 0 || tab == 1) {
                FloatingActionButton(
                    onClick = { if (tab == 0) showAddCustomer = true else showAddSupplier = true },
                    containerColor = MaterialTheme.colorScheme.secondary
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الزبائن (${uiState.customers.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("الموردون (${uiState.suppliers.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("الديون") })
            }

            when (tab) {
                0 -> {
                    if (uiState.customers.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.People,
                            title = "لا يوجد زبائن مسجلون",
                            subtitle = "أضف الزبائن لمتابعة مشترياتهم وديونهم وكشوف حسابهم.",
                            actionLabel = "إضافة زبون",
                            onAction = { showAddCustomer = true }
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(uiState.customers, key = { it.id }) { cust ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cust.name, fontWeight = FontWeight.Bold)
                                            cust.phone?.let { Text("هاتف: $it", style = MaterialTheme.typography.bodySmall) }
                                            Text(
                                                "الرصيد: ${NumberFormatter.formatDualCurrency(cust.currentBalanceUsd, uiState.currentExchangeRate, prefs.digitStyle)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (cust.currentBalanceUsd > 0) ext.profit else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            onShareStatementPdf(cust.id, cust.name, true, cust.currentBalanceUsd)
                                        }) {
                                            Icon(Icons.Filled.Share, contentDescription = "مشاركة كشف حساب")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (uiState.suppliers.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.People,
                            title = "لا يوجد موردون مسجلون",
                            subtitle = "أضف الموردين لمتابعة فواتير الشراء والدفعات المستحقة لهم.",
                            actionLabel = "إضافة مورّد",
                            onAction = { showAddSupplier = true }
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(uiState.suppliers, key = { it.id }) { sup ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sup.name, fontWeight = FontWeight.Bold)
                                            sup.phone?.let { Text("هاتف: $it", style = MaterialTheme.typography.bodySmall) }
                                            Text(
                                                "مستحق للمورد: ${NumberFormatter.formatDualCurrency(sup.currentBalanceUsd, uiState.currentExchangeRate, prefs.digitStyle)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (sup.currentBalanceUsd > 0) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            onShareStatementPdf(sup.id, sup.name, false, sup.currentBalanceUsd)
                                        }) {
                                            Icon(Icons.Filled.Share, contentDescription = "مشاركة كشف حساب")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val openDebts = uiState.debts.filter { it.status != "SETTLED" }
                    if (openDebts.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.Payments,
                            title = "لا توجد ديون مفتوحة",
                            subtitle = "ستظهر ديون الزبائن (لي) وديون الموردين (علي) هنا مع إمكانية السداد الجزئي."
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(openDebts, key = { it.id }) { debt ->
                                val isReceivable = debt.partyType == "CUSTOMER"
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(debt.partyName, fontWeight = FontWeight.Bold)
                                            StatusPill(
                                                label = if (isReceivable) "دين لي" else "دين عليّ",
                                                containerColor = if (isReceivable) ext.profitContainer else ext.lossContainer,
                                                contentColor = if (isReceivable) ext.profit else ext.loss
                                            )
                                        }
                                        Text(
                                            "المتبقي: ${NumberFormatter.formatDualCurrency(debt.remainingAmountUsd, uiState.currentExchangeRate, prefs.digitStyle)}",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Button(
                                            onClick = { payingDebt = debt },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                        ) {
                                            Text("تسجيل دفعة / سداد")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddCustomer) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        var limit by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomer = false },
            title = { Text("إضافة زبون") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") })
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("العنوان") })
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it },
                        label = { Text("سقف الدين بالدولار (اختياري)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddCustomer(name, phone, addr, limit.toDoubleOrNull())
                        showAddCustomer = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddCustomer = false }) { Text("إلغاء") } }
        )
    }

    if (showAddSupplier) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSupplier = false },
            title = { Text("إضافة مورّد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") })
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("العنوان") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddSupplier(name, phone, addr)
                        showAddSupplier = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddSupplier = false }) { Text("إلغاء") } }
        )
    }

    payingDebt?.let { debt ->
        var amount by remember { mutableStateOf(debt.remainingAmountUsd.toString()) }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payingDebt = null },
            title = { Text("سداد دين: ${debt.partyName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ (${curr.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onPayDebt(debt.id, it, curr, note)
                        payingDebt = null
                    }
                }) { Text("تثبيت الدفعة") }
            },
            dismissButton = { TextButton(onClick = { payingDebt = null }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashLedgerAndExpensesScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onAddExpense: (String, Double, CurrencyCode, Boolean, String?, String?) -> Unit,
    onAddWithdrawal: (Double, CurrencyCode, String?) -> Unit,
    onAddCapital: (String, Double, CurrencyCode, String?) -> Unit,
    onCloseCash: (Double, Double, String?) -> Unit
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    var tab by remember { mutableIntStateOf(0) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showWithdrawalDialog by remember { mutableStateOf(false) }
    var showCashClosingDialog by remember { mutableStateOf(false) }
    var showCapitalDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الحسابات والمصاريف والصندوق") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الصندوق والميزانية") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("المصاريف") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("السحوبات ورأس المال") })
            }

            when (tab) {
                0 -> {
                    val receivables = uiState.customers.sumOf { it.currentBalanceUsd }
                    val payables = uiState.suppliers.sumOf { it.currentBalanceUsd }
                    val inventoryValueUsd = uiState.products.sumOf { p ->
                        val c = com.example.domain.engine.CurrencyConverter.toUsd(
                            p.purchasePrice,
                            CurrencyCode.fromCode(p.purchaseCurrency),
                            uiState.currentExchangeRate
                        )
                        c * p.quantity
                    }
                    val totalCapital = uiState.capitalEntries.sumOf {
                        if (it.entryType == "REDUCTION") -it.amountUsd else it.amountUsd
                    }

                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("الميزانية المبسطة (ما لي وما علي)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("قيمة المخزون بالتكلفة: ${NumberFormatter.formatDualCurrency(inventoryValueUsd, uiState.currentExchangeRate, prefs.digitStyle)}")
                                    Text("لي عند الزبائن: ${NumberFormatter.formatCurrency(receivables, CurrencyCode.USD, prefs.digitStyle)}", color = ext.profit)
                                    Text("عليّ للموردين: ${NumberFormatter.formatCurrency(payables, CurrencyCode.USD, prefs.digitStyle)}", color = ext.loss)
                                    Text("رأس المال المسجل: ${NumberFormatter.formatCurrency(totalCapital, CurrencyCode.USD, prefs.digitStyle)}")
                                    HorizontalDivider()
                                    Text(
                                        "الصافي التقديري: ${NumberFormatter.formatCurrency(inventoryValueUsd + receivables - payables, CurrencyCode.USD, prefs.digitStyle)}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        item {
                            Button(
                                onClick = { showCashClosingDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("إغلاق الصندوق اليومي ومطابقة النقد")
                            }
                        }
                        item {
                            Text("سجل إغلاقات الصندوق", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(uiState.cashClosings, key = { it.id }) { closing ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${closing.dateKey} • ${closing.closedByUserName}", fontWeight = FontWeight.Bold)
                                    Text("المتوقع: ${NumberFormatter.formatCurrency(closing.expectedCashUsd, CurrencyCode.USD, prefs.digitStyle)} | الفعلي: ${NumberFormatter.formatCurrency(closing.actualCountedUsd, CurrencyCode.USD, prefs.digitStyle)}")
                                    Text(
                                        "الفرق: ${NumberFormatter.formatCurrency(closing.varianceUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                        color = if (closing.varianceUsd >= 0) ext.profit else ext.loss
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Button(
                                onClick = { showExpenseDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("تسجيل مصروف / خسارة")
                            }
                        }
                        items(uiState.expenses, key = { it.id }) { exp ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(exp.category, fontWeight = FontWeight.Bold)
                                        exp.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                        Text(NumberFormatter.formatDateTime(exp.expenseDateAt, prefs.digitStyle), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(
                                        NumberFormatter.formatCurrency(exp.amountUsd, CurrencyCode.USD, prefs.digitStyle),
                                        color = ext.loss,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { showWithdrawalDialog = true }, modifier = Modifier.weight(1f)) {
                                    Text("سحب شخصي للمالك")
                                }
                                OutlinedButton(onClick = { showCapitalDialog = true }, modifier = Modifier.weight(1f)) {
                                    Text("حركة رأس مال")
                                }
                            }
                        }
                        item {
                            Text("سحوبات صاحب المتجر (تظهر منفصلة عن المصاريف التشغيلية)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(uiState.withdrawals, key = { it.id }) { w ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(w.note ?: "سحب شخصي", fontWeight = FontWeight.Bold)
                                        Text(NumberFormatter.formatDateTime(w.withdrawalDateAt, prefs.digitStyle), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(NumberFormatter.formatCurrency(w.amountUsd, CurrencyCode.USD, prefs.digitStyle), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExpenseDialog) {
        val cats = listOf("إيجار", "كهرباء", "رواتب", "نقل", "صيانة", "تالف / خسائر", "أخرى")
        var selectedCat by remember { mutableStateOf(cats.first()) }
        var amount by remember { mutableStateOf("") }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var isLoss by remember { mutableStateOf(false) }
        var note by remember { mutableStateOf("") }
        var receiptUri by remember { mutableStateOf<String?>(null) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) receiptUri = uri.toString()
        }

        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("تسجيل مصروف") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        cats.take(3).forEach { c ->
                            FilterChip(selected = selectedCat == c, onClick = { selectedCat = c }, label = { Text(c) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        cats.drop(3).forEach { c ->
                            FilterChip(
                                selected = selectedCat == c,
                                onClick = { selectedCat = c; if (c.contains("تالف")) isLoss = true },
                                label = { Text(c) }
                            )
                        }
                    }
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("تصنيف كخسارة تشغيلية")
                        Switch(checked = isLoss, onCheckedChange = { isLoss = it })
                    }
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (receiptUri == null) "إرفاق صورة إيصال (اختياري)" else "تم إرفاق الإيصال ✓")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onAddExpense(selectedCat, it, curr, isLoss, receiptUri, note)
                        showExpenseDialog = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showWithdrawalDialog) {
        var amount by remember { mutableStateOf("") }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWithdrawalDialog = false },
            title = { Text("تسجيل سحب شخصي لصاحب المتجر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onAddWithdrawal(it, curr, note)
                        showWithdrawalDialog = false
                    }
                }) { Text("تسجيل") }
            },
            dismissButton = { TextButton(onClick = { showWithdrawalDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showCapitalDialog) {
        var amount by remember { mutableStateOf("") }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCapitalDialog = false },
            title = { Text("إضافة رأس مال") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("بيان") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onAddCapital("ADDITION", it, curr, note)
                        showCapitalDialog = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showCapitalDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showCashClosingDialog) {
        var usdCounted by remember { mutableStateOf("0") }
        var sypCounted by remember { mutableStateOf("0") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCashClosingDialog = false },
            title = { Text("إغلاق الصندوق اليومي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = usdCounted,
                        onValueChange = { usdCounted = it },
                        label = { Text("النقد المعدود بالدولار ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = sypCounted,
                        onValueChange = { sypCounted = it },
                        label = { Text("النقد المعدود بالليرة السورية (ل.س)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظات الإغلاق") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCloseCash(usdCounted.toDoubleOrNull() ?: 0.0, sypCounted.toDoubleOrNull() ?: 0.0, note)
                    showCashClosingDialog = false
                }) { Text("اعتماد الإغلاق") }
            },
            dismissButton = { TextButton(onClick = { showCashClosingDialog = false }) { Text("إلغاء") } }
        )
    }
}
