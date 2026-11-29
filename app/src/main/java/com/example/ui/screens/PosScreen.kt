package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.UserRole
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.PosCompletionAction
import com.example.ui.viewmodel.PosUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    uiState: PosUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    isSubmitting: Boolean,
    onSelectCategory: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onSaleModeChange: (SalePriceMode) -> Unit,
    onDisplayCurrencyChange: (CurrencyCode) -> Unit,
    onAddProduct: (ProductEntity) -> Unit,
    onUpdateQty: (String, Double) -> Unit,
    onUpdatePriceAndDiscount: (String, Double, Double) -> Unit,
    onSelectCustomer: (String?, String) -> Unit,
    onQuickAddCustomer: (String, String?) -> Unit,
    onPaymentMethodChange: (PaymentMethodType) -> Unit,
    onPaidAmountChange: (String) -> Unit,
    onDiscountChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onCompleteSale: (PosCompletionAction, android.content.Context) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canEditPrice = session.role == UserRole.ADMIN || session.permissions.canEditPrices

    var showScanner by remember { mutableStateOf(false) }
    var showCartSheet by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showQuickAddCustomer by remember { mutableStateOf(false) }
    var editingCartItem by remember { mutableStateOf<SaleCartItem?>(null) }
    var categoryQuery by remember { mutableStateOf("") }
    var customCustomerName by remember(uiState.selectedCustomerId, uiState.selectedCustomerName) {
        mutableStateOf(
            if (uiState.selectedCustomerId != null || uiState.selectedCustomerName != "زبون نقدي") {
                uiState.selectedCustomerName
            } else {
                ""
            }
        )
    }

    val matchingCategories = remember(uiState.categories, categoryQuery) {
        if (categoryQuery.isBlank()) uiState.categories
        else uiState.categories.filter { it.name.contains(categoryQuery.trim(), ignoreCase = true) }
    }

    val displayedProducts = remember(uiState.filteredProducts, matchingCategories, categoryQuery, uiState.selectedCategoryId) {
        if (categoryQuery.isBlank()) {
            uiState.filteredProducts
        } else {
            val matchingIds = matchingCategories.map { it.id }.toSet()
            if (matchingIds.isEmpty()) emptyList()
            else uiState.filteredProducts.filter { p ->
                val catOk = if (uiState.selectedCategoryId != null && uiState.selectedCategoryId in matchingIds) {
                    p.categoryId == uiState.selectedCategoryId
                } else {
                    p.categoryId in matchingIds
                }
                catOk
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top POS Controls (Category Typing First)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = categoryQuery,
                    onValueChange = { q ->
                        categoryQuery = q
                        if (q.isNotBlank()) {
                            val firstMatch = uiState.categories.firstOrNull {
                                it.name.contains(q.trim(), ignoreCase = true)
                            }
                            onSelectCategory(firstMatch?.id)
                        } else {
                            onSelectCategory(null)
                        }
                    },
                    placeholder = { Text("اكتب اسم التصنيف (مثال: عدد يدوية، كهربائيات)...") },
                    leadingIcon = { Icon(Icons.Filled.Category, contentDescription = "التصنيف") },
                    trailingIcon = {
                        if (categoryQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                categoryQuery = ""
                                onSelectCategory(null)
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "مسح")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("pos_category_input")
                )
                IconButton(
                    onClick = { showScanner = true },
                    modifier = Modifier.testTag("pos_barcode_btn")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود")
                }
            }

            // Wholesale/Retail & Currency toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = uiState.salePriceMode == SalePriceMode.RETAIL,
                        onClick = { onSaleModeChange(SalePriceMode.RETAIL) },
                        label = { Text("مفرق") },
                        modifier = Modifier.testTag("pos_retail_chip")
                    )
                    FilterChip(
                        selected = uiState.salePriceMode == SalePriceMode.WHOLESALE,
                        onClick = { onSaleModeChange(SalePriceMode.WHOLESALE) },
                        label = { Text("جملة") },
                        modifier = Modifier.testTag("pos_wholesale_chip")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = uiState.displayCurrency == CurrencyCode.USD,
                        onClick = { onDisplayCurrencyChange(CurrencyCode.USD) },
                        label = { Text("$") }
                    )
                    FilterChip(
                        selected = uiState.displayCurrency == CurrencyCode.SYP,
                        onClick = { onDisplayCurrencyChange(CurrencyCode.SYP) },
                        label = { Text("ل.س") }
                    )
                }
            }

            // Categories Strip
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (categoryQuery.isBlank()) {
                    item {
                        FilterChip(
                            selected = uiState.selectedCategoryId == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("كل التصنيفات") },
                            modifier = Modifier.testTag("pos_category_all")
                        )
                    }
                }
                items(matchingCategories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = uiState.selectedCategoryId == cat.id,
                        onClick = { onSelectCategory(cat.id) },
                        label = { Text(cat.name) },
                        modifier = Modifier.testTag("pos_category_${cat.id}")
                    )
                }
            }
        }

        // Main Scrollable POS Content: Products + Customer Section + Payment Section
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (displayedProducts.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Filled.ShoppingCart,
                        title = "لا توجد أدوات ضمن هذا التصنيف",
                        subtitle = "اكتب اسم تصنيف آخر أو اختر تصنيفاً من الأعلى لعرض أدواته."
                    )
                }
            } else {
                items(displayedProducts, key = { it.id }) { prod ->
                    val outOfStock = prod.quantity <= 0.0
                    val inCartQty = uiState.cart.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0
                    val isWholesale = uiState.salePriceMode == SalePriceMode.WHOLESALE
                    val price = if (isWholesale) prod.wholesalePrice else prod.retailPrice
                    val priceCurr = CurrencyCode.fromCode(if (isWholesale) prod.wholesaleCurrency else prod.retailCurrency)
                    val dispPrice = CurrencyConverter.convert(price, priceCurr, uiState.displayCurrency, uiState.currentExchangeRate)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (outOfStock) 0.45f else 1f)
                            .clickable(enabled = !outOfStock) { onAddProduct(prod) }
                            .testTag("pos_product_${prod.id}"),
                        shape = MaterialTheme.shapes.medium,
                        border = if (inCartQty > 0.0) BorderStroke(2.dp, MaterialTheme.colorScheme.secondary) else null,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (outOfStock) "نفد من المخزون" else "المتوفر: ${NumberFormatter.formatNumber(prod.quantity, 1, prefs.digitStyle)} ${prod.retailUnit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (outOfStock) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    NumberFormatter.formatCurrency(dispPrice, uiState.displayCurrency, prefs.digitStyle),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (inCartQty > 0.0) {
                                    Text(
                                        "في السلة: ${NumberFormatter.formatNumber(inCartQty, 1, prefs.digitStyle)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Customer & Payment Section directly below selected items
            item {
                Spacer(Modifier.height(4.dp))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("الزبون وطريقة الدفع", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                        OutlinedTextField(
                            value = customCustomerName,
                            onValueChange = { typed ->
                                customCustomerName = typed
                                onSelectCustomer(null, typed.ifBlank { "زبون نقدي" })
                            },
                            label = { Text("اسم الزبون (اختياري)") },
                            placeholder = { Text("اتركه فارغاً لـ زبون نقدي") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("pos_customer_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showCustomerPicker = true },
                                modifier = Modifier.weight(1f).testTag("pos_customer_picker_btn")
                            ) {
                                Text("اختيار من القائمة: ${uiState.selectedCustomerName}")
                            }
                            IconButton(
                                onClick = { showQuickAddCustomer = true },
                                modifier = Modifier.testTag("pos_quick_add_customer_btn")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = "زبون جديد")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = uiState.paymentMethod == PaymentMethodType.CASH,
                                onClick = { onPaymentMethodChange(PaymentMethodType.CASH) },
                                label = { Text("نقد") },
                                modifier = Modifier.testTag("pos_pay_cash")
                            )
                            FilterChip(
                                selected = uiState.paymentMethod == PaymentMethodType.CREDIT,
                                onClick = { onPaymentMethodChange(PaymentMethodType.CREDIT) },
                                label = { Text("دين") },
                                modifier = Modifier.testTag("pos_pay_credit")
                            )
                            FilterChip(
                                selected = uiState.paymentMethod == PaymentMethodType.PARTIAL,
                                onClick = { onPaymentMethodChange(PaymentMethodType.PARTIAL) },
                                label = { Text("دفعة جزئية") },
                                modifier = Modifier.testTag("pos_pay_partial")
                            )
                        }

                        if (uiState.paymentMethod == PaymentMethodType.PARTIAL) {
                            OutlinedTextField(
                                value = uiState.paidAmountText,
                                onValueChange = onPaidAmountChange,
                                label = { Text("المبلغ المدفوع (${uiState.displayCurrency.symbolAr})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("pos_partial_paid_input")
                            )
                        }

                        if (canEditPrice) {
                            OutlinedTextField(
                                value = uiState.invoiceDiscountText,
                                onValueChange = onDiscountChange,
                                label = { Text("خصم الفاتورة (${uiState.displayCurrency.symbolAr})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("pos_discount_input")
                            )
                        }

                        OutlinedTextField(
                            value = uiState.notes,
                            onValueChange = onNotesChange,
                            label = { Text("ملاحظات الفاتورة (اختياري)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Below-cost alert
        AnimatedVisibility(visible = uiState.belowCostWarningItems.isNotEmpty()) {
            Surface(color = ext.lossContainer, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.loss, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "تنبيه: سعر البيع أقل من سعر الشراء لـ: ${uiState.belowCostWarningItems.joinToString("، ")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.loss
                    )
                }
            }
        }

        // Sticky Bottom Cart & Completion Bar
        Surface(
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCartSheet = true }
                        .testTag("pos_cart_summary_bar"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = "السلة", tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "السلة (${uiState.cart.size} أصناف) — اضغط للتفاصيل",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        NumberFormatter.formatCurrency(uiState.totalInDisplayCurrency, uiState.displayCurrency, prefs.digitStyle),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onCompleteSale(PosCompletionAction.SAVE_ONLY, context) },
                        enabled = !isSubmitting && uiState.cart.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("pos_complete_btn")
                    ) {
                        Text("إتمام", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onCompleteSale(PosCompletionAction.SAVE_AND_PRINT, context) },
                        enabled = !isSubmitting && uiState.cart.isNotEmpty(),
                        modifier = Modifier.weight(1.2f).height(48.dp).testTag("pos_complete_print_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إتمام وطباعة", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onCompleteSale(PosCompletionAction.SAVE_AND_PDF, context) },
                        enabled = !isSubmitting && uiState.cart.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("pos_save_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = {
                onBarcodeScanned(it)
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showCartSheet) {
        ModalBottomSheet(onDismissRequest = { showCartSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("محتويات السلة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (uiState.cart.isEmpty()) {
                    Text("السلة فارغة.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.cart, key = { it.productId }) { item ->
                            val lineTotal = item.unitPrice * item.quantity - item.discountAmount
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.productName, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${NumberFormatter.formatCurrency(item.unitPrice, item.priceCurrency, prefs.digitStyle)} × ${NumberFormatter.formatNumber(item.quantity, 1, prefs.digitStyle)} = ${NumberFormatter.formatCurrency(lineTotal, item.priceCurrency, prefs.digitStyle)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onUpdateQty(item.productId, item.quantity - 1.0) }) {
                                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص")
                                    }
                                    Text(NumberFormatter.formatNumber(item.quantity, 1, prefs.digitStyle), fontWeight = FontWeight.Bold)
                                    IconButton(onClick = { onUpdateQty(item.productId, item.quantity + 1.0) }) {
                                        Icon(Icons.Filled.Add, contentDescription = "زيادة")
                                    }
                                    if (canEditPrice) {
                                        IconButton(onClick = { editingCartItem = item }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "تعديل السعر")
                                        }
                                    }
                                    IconButton(onClick = { onUpdateQty(item.productId, 0.0) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss)
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editingCartItem?.let { item ->
        var priceText by remember { mutableStateOf(item.unitPrice.toString()) }
        var discText by remember { mutableStateOf(item.discountAmount.toString()) }
        var qtyText by remember { mutableStateOf(item.quantity.toString()) }
        AlertDialog(
            onDismissRequest = { editingCartItem = null },
            title = { Text("تعديل البند: ${item.productName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("الكمية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("السعر (${item.priceCurrency.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = discText,
                        onValueChange = { discText = it },
                        label = { Text("خصم البند") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    qtyText.toDoubleOrNull()?.let { onUpdateQty(item.productId, it) }
                    onUpdatePriceAndDiscount(
                        item.productId,
                        priceText.toDoubleOrNull() ?: item.unitPrice,
                        discText.toDoubleOrNull() ?: 0.0
                    )
                    editingCartItem = null
                }) { Text("تطبيق") }
            },
            dismissButton = { TextButton(onClick = { editingCartItem = null }) { Text("إلغاء") } }
        )
    }

    if (showCustomerPicker) {
        var custQuery by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text("اختيار الزبون") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = custQuery,
                        onValueChange = { custQuery = it },
                        label = { Text("بحث عن زبون...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        item {
                            TextButton(
                                onClick = { onSelectCustomer(null, "زبون نقدي"); showCustomerPicker = false },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("زبون نقدي (افتراضي)") }
                            HorizontalDivider()
                        }
                        val filteredCusts = uiState.customers.filter {
                            custQuery.isBlank() || it.name.contains(custQuery, ignoreCase = true)
                        }
                        items(filteredCusts) { cust ->
                            TextButton(
                                onClick = { onSelectCustomer(cust.id, cust.name); showCustomerPicker = false },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${cust.name} (رصيد: ${NumberFormatter.formatCurrency(cust.currentBalanceUsd, CurrencyCode.USD, prefs.digitStyle)})")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomerPicker = false }) { Text("إغلاق") } }
        )
    }

    if (showQuickAddCustomer) {
        var cname by remember { mutableStateOf("") }
        var cphone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickAddCustomer = false },
            title = { Text("إضافة زبون سريع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cname, onValueChange = { cname = it }, label = { Text("اسم الزبون *") })
                    OutlinedTextField(value = cphone, onValueChange = { cphone = it }, label = { Text("رقم الهاتف") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (cname.isNotBlank()) {
                        onQuickAddCustomer(cname, cphone)
                        showQuickAddCustomer = false
                    }
                }) { Text("إضافة واختيار") }
            },
            dismissButton = { TextButton(onClick = { showQuickAddCustomer = false }) { Text("إلغاء") } }
        )
    }
}
