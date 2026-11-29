package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.PosCompletionAction
import com.example.ui.viewmodel.PosUiState

/**
 * نافذة المبيع المباشر بتدفق التصنيفات أولاً:
 * 1) يكتب المستخدم اسم التصنيف أو يختاره فتظهر جميع أدوات ذلك التصنيف.
 * 2) يدرج أكثر من أداة من أكثر من تصنيف داخل فاتورة واحدة.
 * 3) اسم الزبون اختياري (مع خيار اختيار زبون مسجل أو إضافة هاتف/عنوان).
 */
@Composable
fun QuickSaleDialog(
    uiState: PosUiState,
    prefs: AppPreferences,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onOpenFullPos: () -> Unit,
    onSubmitCartSale: (
        cartItems: List<SaleCartItem>,
        saleMode: SalePriceMode,
        currency: CurrencyCode,
        customerId: String?,
        customerName: String,
        customerPhone: String?,
        customerAddress: String?,
        paymentMethod: PaymentMethodType,
        paidAmountInCurrency: Double,
        discountInCurrency: Double,
        notes: String,
        action: PosCompletionAction,
        contextForPrint: Context?
    ) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val availableProducts = remember(uiState.products) {
        uiState.products.filter { it.quantity > 0.0 }
    }

    var categoryQuery by remember { mutableStateOf("") }
    val matchingCategories = remember(uiState.categories, categoryQuery) {
        if (categoryQuery.isBlank()) uiState.categories
        else uiState.categories.filter { it.name.contains(categoryQuery.trim(), ignoreCase = true) }
    }

    var selectedCategoryId by remember(uiState.categories, availableProducts) {
        val firstNonEmpty = uiState.categories.firstOrNull { cat ->
            availableProducts.any { it.categoryId == cat.id }
        }?.id ?: uiState.categories.firstOrNull()?.id
        mutableStateOf<String?>(firstNonEmpty)
    }

    val activeCategoryId = if (categoryQuery.isNotBlank()) {
        if (matchingCategories.any { it.id == selectedCategoryId }) selectedCategoryId
        else matchingCategories.firstOrNull()?.id
    } else {
        selectedCategoryId
    }

    val categoryTools = remember(availableProducts, activeCategoryId, categoryQuery, matchingCategories) {
        when {
            categoryQuery.isNotBlank() && matchingCategories.isEmpty() -> emptyList()
            activeCategoryId != null -> availableProducts.filter { it.categoryId == activeCategoryId }
            else -> availableProducts
        }
    }

    val activeCategoryName = remember(uiState.categories, activeCategoryId, categoryQuery, matchingCategories) {
        when {
            categoryQuery.isNotBlank() && matchingCategories.isEmpty() -> "لا يوجد تصنيف مطابق"
            activeCategoryId == null -> "جميع التصنيفات"
            else -> uiState.categories.firstOrNull { it.id == activeCategoryId }?.name ?: "التصنيف"
        }
    }

    var saleMode by remember { mutableStateOf(SalePriceMode.RETAIL) }
    var currency by remember { mutableStateOf(prefs.displayCurrency) }
    val cartItems = remember { mutableStateListOf<SaleCartItem>() }
    var editingCartItem by remember { mutableStateOf<SaleCartItem?>(null) }

    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    var customerNameInput by remember { mutableStateOf("") }
    var customerPhoneInput by remember { mutableStateOf("") }
    var customerAddressInput by remember { mutableStateOf("") }
    var showBuyerDetails by remember { mutableStateOf(false) }

    var paymentMethod by remember { mutableStateOf(PaymentMethodType.CASH) }
    var paidAmountText by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun priceInCurrency(p: ProductEntity, mode: SalePriceMode, targetCurr: CurrencyCode): Double {
        val raw = if (mode == SalePriceMode.WHOLESALE) p.wholesalePrice else p.retailPrice
        val srcCurr = CurrencyCode.fromCode(if (mode == SalePriceMode.WHOLESALE) p.wholesaleCurrency else p.retailCurrency)
        return CurrencyConverter.convert(raw, srcCurr, targetCurr, uiState.currentExchangeRate)
    }

    fun addOrIncrementTool(prod: ProductEntity) {
        validationError = null
        val existingIdx = cartItems.indexOfFirst { it.productId == prod.id }
        if (existingIdx >= 0) {
            val current = cartItems[existingIdx]
            if (current.quantity + 1.0 > prod.quantity) {
                validationError = "الحد الأقصى المتوفر من ${prod.name} هو ${NumberFormatter.formatNumber(prod.quantity, 0, prefs.digitStyle)}"
                return
            }
            cartItems[existingIdx] = current.copy(quantity = current.quantity + 1.0)
        } else {
            val isWholesale = saleMode == SalePriceMode.WHOLESALE
            val unitPrice = priceInCurrency(prod, saleMode, currency)
            val costUsd = CurrencyConverter.toUsd(
                prod.purchasePrice,
                CurrencyCode.fromCode(prod.purchaseCurrency),
                uiState.currentExchangeRate
            )
            cartItems += SaleCartItem(
                productId = prod.id,
                productName = prod.name,
                sku = prod.sku,
                unitName = if (isWholesale) prod.wholesaleUnit else prod.retailUnit,
                quantity = 1.0,
                availableQuantity = prod.quantity,
                unitPrice = unitPrice,
                priceCurrency = currency,
                costPriceInUsd = costUsd,
                costPriceOriginal = prod.purchasePrice,
                costCurrency = CurrencyCode.fromCode(prod.purchaseCurrency),
                isWholesale = isWholesale
            )
        }
    }

    fun updateSaleModeAndReprice(newMode: SalePriceMode) {
        saleMode = newMode
        val prodById = uiState.products.associateBy { it.id }
        for (i in cartItems.indices) {
            val item = cartItems[i]
            val p = prodById[item.productId] ?: continue
            val isWholesale = newMode == SalePriceMode.WHOLESALE
            cartItems[i] = item.copy(
                unitPrice = priceInCurrency(p, newMode, currency),
                priceCurrency = currency,
                unitName = if (isWholesale) p.wholesaleUnit else p.retailUnit,
                isWholesale = isWholesale
            )
        }
    }

    fun updateCurrencyAndConvert(newCurr: CurrencyCode) {
        if (newCurr == currency) return
        val oldCurr = currency
        currency = newCurr
        for (i in cartItems.indices) {
            val item = cartItems[i]
            val newUnitPrice = CurrencyConverter.convert(item.unitPrice, oldCurr, newCurr, uiState.currentExchangeRate)
            val newDisc = CurrencyConverter.convert(item.discountAmount, oldCurr, newCurr, uiState.currentExchangeRate)
            cartItems[i] = item.copy(
                unitPrice = newUnitPrice,
                discountAmount = newDisc,
                priceCurrency = newCurr
            )
        }
    }

    val subtotalVal = cartItems.sumOf { item ->
        val lineOrig = (item.unitPrice * item.quantity - item.discountAmount).coerceAtLeast(0.0)
        CurrencyConverter.convert(lineOrig, item.priceCurrency, currency, uiState.currentExchangeRate)
    }
    val discountVal = (discountText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val totalAmount = (subtotalVal - discountVal).coerceAtLeast(0.0)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .padding(vertical = 14.dp)
                .testTag("quick_sale_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "تسجيل مبيع مباشر",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                onDismiss()
                                onOpenFullPos()
                            },
                            modifier = Modifier.testTag("quick_sale_open_full_pos_btn")
                        ) {
                            Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("السلة الكاملة", color = Color.White, fontSize = 12.sp)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (availableProducts.isEmpty()) {
                        Text(
                            "لا توجد أدوات أو أصناف متوفرة في المخزون حالياً. أضف أصنافاً من تبويب المخزون أولاً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        // 1. Category Input + Category Chips
                        Text(
                            "١) اختر أو اكتب اسم التصنيف",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = categoryQuery,
                            onValueChange = { q ->
                                categoryQuery = q
                                if (q.isNotBlank()) {
                                    val firstMatch = uiState.categories.firstOrNull {
                                        it.name.contains(q.trim(), ignoreCase = true)
                                    }
                                    if (firstMatch != null) {
                                        selectedCategoryId = firstMatch.id
                                    }
                                }
                            },
                            label = { Text("اكتب اسم التصنيف...") },
                            placeholder = { Text("مثال: عدد يدوية، كهربائيات، سباكة...") },
                            leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                            trailingIcon = {
                                if (categoryQuery.isNotEmpty()) {
                                    IconButton(onClick = { categoryQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "مسح")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_sale_category_input")
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (categoryQuery.isBlank()) {
                                item {
                                    FilterChip(
                                        selected = activeCategoryId == null,
                                        onClick = { selectedCategoryId = null },
                                        label = { Text("الكل (${availableProducts.size})") },
                                        modifier = Modifier.testTag("quick_sale_category_all")
                                    )
                                }
                            }
                            items(matchingCategories, key = { it.id }) { cat ->
                                val countInCat = availableProducts.count { it.categoryId == cat.id }
                                FilterChip(
                                    selected = activeCategoryId == cat.id,
                                    onClick = { selectedCategoryId = cat.id },
                                    label = { Text("${cat.name} ($countInCat)") },
                                    modifier = Modifier.testTag("quick_sale_category_${cat.id}")
                                )
                            }
                        }

                        // 2. All Tools in Selected Category
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "٢) أدوات تصنيف: $activeCategoryName",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${categoryTools.size} متوفر",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (categoryTools.isEmpty()) {
                                    Text(
                                        "لا توجد أدوات متوفرة ضمن هذا التصنيف.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    categoryTools.forEach { prod ->
                                        val inCartQty = cartItems.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0
                                        val dispPrice = priceInCurrency(prod, saleMode, currency)
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (inCartQty > 0.0) ext.profitContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (inCartQty > 0.0) ext.profit else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { addOrIncrementTool(prod) }
                                                .testTag("quick_sale_tool_${prod.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        prod.name,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        "المتوفر: ${NumberFormatter.formatNumber(prod.quantity, 0, prefs.digitStyle)} ${if (saleMode == SalePriceMode.WHOLESALE) prod.wholesaleUnit else prod.retailUnit} • ${NumberFormatter.formatCurrency(dispPrice, currency, prefs.digitStyle)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                if (inCartQty > 0.0) {
                                                    Surface(shape = RoundedCornerShape(50), color = ext.profit) {
                                                        Text(
                                                            "مدرج × ${NumberFormatter.formatNumber(inCartQty, 0, prefs.digitStyle)}",
                                                            color = Color.White,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                } else {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            Icons.Filled.AddCircle,
                                                            contentDescription = "إدراج",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "إدراج",
                                                            color = MaterialTheme.colorScheme.primary,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Added Invoice Items (from one or multiple categories)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "٣) الأدوات المدرجة في الفاتورة (${cartItems.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (cartItems.isEmpty()) {
                                    Text(
                                        "اضغط على أي أداة أعلاه لإدراجها. يمكنك التبديل بين أكثر من تصنيف وإدراج أدوات متعددة في نفس الفاتورة.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    cartItems.forEachIndexed { idx, item ->
                                        val lineOrig = (item.unitPrice * item.quantity - item.discountAmount).coerceAtLeast(0.0)
                                        val lineDisp = CurrencyConverter.convert(lineOrig, item.priceCurrency, currency, uiState.currentExchangeRate)
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "${idx + 1}. ${item.productName} (${item.unitName})",
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                    Text(
                                                        "${NumberFormatter.formatCurrency(item.unitPrice, item.priceCurrency, prefs.digitStyle)}" +
                                                            (if (item.discountAmount > 0) " • خصم ${NumberFormatter.formatCurrency(item.discountAmount, item.priceCurrency, prefs.digitStyle)}" else "") +
                                                            " = ${NumberFormatter.formatCurrency(lineDisp, currency, prefs.digitStyle)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = { editingCartItem = item },
                                                        modifier = Modifier.size(32.dp).testTag("quick_sale_item_edit_${item.productId}")
                                                    ) {
                                                        Icon(Icons.Filled.Edit, contentDescription = "تعديل السعر", modifier = Modifier.size(16.dp))
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            if (item.quantity <= 1.0) {
                                                                cartItems.removeAt(idx)
                                                            } else {
                                                                cartItems[idx] = item.copy(quantity = item.quantity - 1.0)
                                                            }
                                                        },
                                                        modifier = Modifier.size(32.dp).testTag("quick_sale_item_dec_${item.productId}")
                                                    ) {
                                                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص", modifier = Modifier.size(16.dp))
                                                    }
                                                    Text(
                                                        NumberFormatter.formatNumber(item.quantity, 0, prefs.digitStyle),
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            if (item.quantity + 1.0 <= item.availableQuantity) {
                                                                cartItems[idx] = item.copy(quantity = item.quantity + 1.0)
                                                            } else {
                                                                validationError = "الحد الأقصى المتوفر من ${item.productName} هو ${item.availableQuantity}"
                                                            }
                                                        },
                                                        modifier = Modifier.size(32.dp).testTag("quick_sale_item_inc_${item.productId}")
                                                    ) {
                                                        Icon(Icons.Filled.Add, contentDescription = "زيادة", modifier = Modifier.size(16.dp))
                                                    }
                                                    IconButton(
                                                        onClick = { cartItems.removeAt(idx) },
                                                        modifier = Modifier.size(32.dp).testTag("quick_sale_item_remove_${item.productId}")
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                            if (idx < cartItems.lastIndex) {
                                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Optional Customer Name + Saved Customers + Phone/Address
                        Text(
                            "٤) بيانات المشتري (اختياري)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = customerNameInput,
                            onValueChange = { typed ->
                                customerNameInput = typed
                                if (selectedCustomerId != null) {
                                    val saved = uiState.customers.firstOrNull { it.id == selectedCustomerId }
                                    if (saved?.name != typed) {
                                        selectedCustomerId = null
                                    }
                                }
                            },
                            label = { Text("اسم الزبون / المشتري (اختياري)") },
                            placeholder = { Text("اتركه فارغاً لـ زبون نقدي") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_sale_customer_name_input")
                        )

                        if (uiState.customers.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedCustomerId == null && customerNameInput.isBlank(),
                                        onClick = {
                                            selectedCustomerId = null
                                            customerNameInput = ""
                                            customerPhoneInput = ""
                                            customerAddressInput = ""
                                        },
                                        label = { Text("زبون نقدي") }
                                    )
                                }
                                items(uiState.customers, key = { it.id }) { cust ->
                                    FilterChip(
                                        selected = selectedCustomerId == cust.id,
                                        onClick = {
                                            selectedCustomerId = cust.id
                                            customerNameInput = cust.name
                                            customerPhoneInput = cust.phone.orEmpty()
                                            customerAddressInput = cust.address.orEmpty()
                                            validationError = null
                                        },
                                        label = { Text(cust.name) },
                                        modifier = Modifier.testTag("quick_sale_customer_${cust.id}")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showBuyerDetails = !showBuyerDetails }
                                .testTag("quick_sale_toggle_buyer_details"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (showBuyerDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "إضافة هاتف وعنوان المشتري على الفاتورة (اختياري)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        AnimatedVisibility(visible = showBuyerDetails) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = customerPhoneInput,
                                    onValueChange = { customerPhoneInput = it },
                                    label = { Text("رقم الهاتف") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("quick_sale_customer_phone_input")
                                )
                                OutlinedTextField(
                                    value = customerAddressInput,
                                    onValueChange = { customerAddressInput = it },
                                    label = { Text("العنوان") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("quick_sale_customer_address_input")
                                )
                            }
                        }

                        // 5. Mode, Currency, Payment Method, Discount, Notes
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = saleMode == SalePriceMode.RETAIL,
                                onClick = { updateSaleModeAndReprice(SalePriceMode.RETAIL) },
                                label = { Text("مفرق") },
                                modifier = Modifier.testTag("quick_sale_retail_chip")
                            )
                            FilterChip(
                                selected = saleMode == SalePriceMode.WHOLESALE,
                                onClick = { updateSaleModeAndReprice(SalePriceMode.WHOLESALE) },
                                label = { Text("جملة") },
                                modifier = Modifier.testTag("quick_sale_wholesale_chip")
                            )
                        }

                        CurrencySwitchRow(selected = currency, onSelect = { updateCurrencyAndConvert(it) })

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = paymentMethod == PaymentMethodType.CASH,
                                onClick = { paymentMethod = PaymentMethodType.CASH },
                                label = { Text("نقدية") },
                                modifier = Modifier.testTag("quick_sale_pay_cash")
                            )
                            FilterChip(
                                selected = paymentMethod == PaymentMethodType.CREDIT,
                                onClick = { paymentMethod = PaymentMethodType.CREDIT },
                                label = { Text("آجلة (دين)") },
                                modifier = Modifier.testTag("quick_sale_pay_credit")
                            )
                            FilterChip(
                                selected = paymentMethod == PaymentMethodType.PARTIAL,
                                onClick = { paymentMethod = PaymentMethodType.PARTIAL },
                                label = { Text("دفعة جزئية") },
                                modifier = Modifier.testTag("quick_sale_pay_partial")
                            )
                        }

                        if (paymentMethod == PaymentMethodType.PARTIAL) {
                            OutlinedTextField(
                                value = paidAmountText,
                                onValueChange = { paidAmountText = it },
                                label = { Text("المبلغ المدفوع (${currency.symbolAr})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = discountText,
                                onValueChange = { discountText = it },
                                label = { Text("خصم إجمالي (${currency.symbolAr})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = noteText,
                                onValueChange = { noteText = it },
                                label = { Text("ملاحظات إضافية") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("المجموع النهائي (${cartItems.size} بند):", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = NumberFormatter.formatCurrency(totalAmount, currency, prefs.digitStyle),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (validationError != null) {
                            Text(
                                text = validationError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Bottom Action Bar
                if (availableProducts.isNotEmpty()) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) { Text("إلغاء") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !isSubmitting,
                                onClick = {
                                    if (cartItems.isEmpty()) {
                                        validationError = "أدرج أداة واحدة على الأقل من التصنيفات"
                                        return@OutlinedButton
                                    }
                                    if (paymentMethod != PaymentMethodType.CASH && selectedCustomerId == null) {
                                        validationError = "اختر زبوناً مسجلاً للدفع الآجل أو الجزئي"
                                        return@OutlinedButton
                                    }
                                    onSubmitCartSale(
                                        cartItems.toList(),
                                        saleMode,
                                        currency,
                                        selectedCustomerId,
                                        customerNameInput.trim().ifBlank { "زبون نقدي" },
                                        customerPhoneInput.trim().takeIf { it.isNotBlank() },
                                        customerAddressInput.trim().takeIf { it.isNotBlank() },
                                        paymentMethod,
                                        paidAmountText.toDoubleOrNull() ?: 0.0,
                                        discountVal,
                                        noteText,
                                        PosCompletionAction.SAVE_AND_PDF,
                                        context
                                    )
                                },
                                modifier = Modifier.testTag("quick_sale_pdf_btn")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
                            }
                            Button(
                                enabled = !isSubmitting,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                onClick = {
                                    if (cartItems.isEmpty()) {
                                        validationError = "أدرج أداة واحدة على الأقل من التصنيفات"
                                        return@Button
                                    }
                                    if (paymentMethod != PaymentMethodType.CASH && selectedCustomerId == null) {
                                        validationError = "اختر زبوناً مسجلاً للدفع الآجل أو الجزئي"
                                        return@Button
                                    }
                                    onSubmitCartSale(
                                        cartItems.toList(),
                                        saleMode,
                                        currency,
                                        selectedCustomerId,
                                        customerNameInput.trim().ifBlank { "زبون نقدي" },
                                        customerPhoneInput.trim().takeIf { it.isNotBlank() },
                                        customerAddressInput.trim().takeIf { it.isNotBlank() },
                                        paymentMethod,
                                        paidAmountText.toDoubleOrNull() ?: 0.0,
                                        discountVal,
                                        noteText,
                                        PosCompletionAction.SAVE_ONLY,
                                        context
                                    )
                                },
                                modifier = Modifier.testTag("quick_sale_confirm_btn")
                            ) {
                                Text("إتمام وعرض الفاتورة", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) { Text("إغلاق") }
                    }
                }
            }
        }
    }

    editingCartItem?.let { item ->
        var priceText by remember(item) { mutableStateOf(item.unitPrice.toString()) }
        var itemDiscText by remember(item) { mutableStateOf(item.discountAmount.toString()) }
        AlertDialog(
            onDismissRequest = { editingCartItem = null },
            title = { Text("تعديل سعر وخصم: ${item.productName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("سعر الوحدة (${item.priceCurrency.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = itemDiscText,
                        onValueChange = { itemDiscText = it },
                        label = { Text("خصم البند (${item.priceCurrency.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val idx = cartItems.indexOfFirst { it.productId == item.productId }
                    if (idx >= 0) {
                        cartItems[idx] = cartItems[idx].copy(
                            unitPrice = (priceText.toDoubleOrNull() ?: item.unitPrice).coerceAtLeast(0.0),
                            discountAmount = (itemDiscText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        )
                    }
                    editingCartItem = null
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { editingCartItem = null }) { Text("إلغاء") }
            }
        )
    }
}
