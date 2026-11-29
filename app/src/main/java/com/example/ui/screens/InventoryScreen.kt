package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.RepricePreviewItem
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.StockStatus
import com.example.domain.model.UserRole
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.InventoryUiState
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Composable
fun InventoryScreen(
    uiState: InventoryUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    repricePreview: List<RepricePreviewItem>,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectStatus: (StockStatus?) -> Unit,
    onSaveProduct: (ProductEntity, Boolean) -> Unit,
    onSaveMultiProducts: (List<ProductEntity>) -> Unit,
    onImportCsv: (android.net.Uri) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onAddCategory: (String) -> Unit,
    onPreviewReprice: (String?, Double) -> Unit,
    onApplyReprice: (String?, Double) -> Unit,
    onRecordStocktake: (String, Double, String?) -> Unit,
    observeMovements: (String) -> Flow<List<StockMovementEntity>>
) {
    val canSeeCost = session.role == UserRole.ADMIN || session.permissions.canViewCostPrice
    val canEditPrices = session.role == UserRole.ADMIN || session.permissions.canEditPrices

    var showScanner by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showAddProduct by remember { mutableStateOf(false) }
    var showMultiAdd by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showRepriceDialog by remember { mutableStateOf(false) }
    var stocktakeProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var movementsProduct by remember { mutableStateOf<ProductEntity?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCsv(uri)
    }

    Scaffold(
        floatingActionButton = {
            if (canEditPrices) {
                FloatingActionButton(
                    onClick = {
                        editingProduct = null
                        showAddProduct = true
                    },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("inventory_add_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة صنف")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Search + Barcode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("بحث بالاسم أو SKU أو الباركود...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inventory_search_input")
                )
                IconButton(
                    onClick = { showScanner = true },
                    modifier = Modifier.testTag("inventory_scan_barcode_btn")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود")
                }
            }

            // Admin Quick Actions Row
            if (canEditPrices) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedButton(onClick = { showMultiAdd = true }, modifier = Modifier.testTag("inventory_multi_add_btn")) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة متعددة")
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) },
                            modifier = Modifier.testTag("inventory_import_csv_btn")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("استيراد CSV/Excel")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { showRepriceDialog = true }, modifier = Modifier.testTag("inventory_reprice_btn")) {
                            Icon(Icons.Filled.PriceChange, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة تسعير")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { showCategoryDialog = true }, modifier = Modifier.testTag("inventory_add_category_btn")) {
                            Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تصنيف جديد")
                        }
                    }
                }
            }

            // Category Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = uiState.selectedCategoryId == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("الكل (${uiState.products.size})") }
                    )
                }
                items(uiState.categories) { cat ->
                    FilterChip(
                        selected = uiState.selectedCategoryId == cat.id,
                        onClick = { onSelectCategory(cat.id) },
                        label = { Text(cat.name) }
                    )
                }
            }

            // Stock Status Filter
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = uiState.statusFilter == null,
                        onClick = { onSelectStatus(null) },
                        label = { Text("كل الحالات") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.statusFilter == StockStatus.AVAILABLE,
                        onClick = { onSelectStatus(StockStatus.AVAILABLE) },
                        label = { Text("متوفر") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.statusFilter == StockStatus.LOW,
                        onClick = { onSelectStatus(StockStatus.LOW) },
                        label = { Text("قارب على النفاد") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.statusFilter == StockStatus.OUT_OF_STOCK,
                        onClick = { onSelectStatus(StockStatus.OUT_OF_STOCK) },
                        label = { Text("نفد") }
                    )
                }
            }

            // Product List
            if (uiState.filteredProducts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Filled.Inventory2,
                        title = "المخزون فارغ حالياً",
                        subtitle = "ابدأ بإضافة أصناف المتجر يدوياً أو عبر الإضافة المتعددة أو استيراد CSV.",
                        actionLabel = if (canEditPrices) "إضافة أول صنف" else null,
                        onAction = if (canEditPrices) {
                            { editingProduct = null; showAddProduct = true }
                        } else null
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(uiState.filteredProducts, key = { it.id }) { prod ->
                        ProductInventoryCard(
                            product = prod,
                            categoryName = uiState.categories.firstOrNull { it.id == prod.categoryId }?.name ?: "عام",
                            rate = uiState.currentExchangeRate,
                            prefs = prefs,
                            canSeeCost = canSeeCost,
                            canEdit = canEditPrices,
                            onEdit = { editingProduct = prod; showAddProduct = true },
                            onDelete = { onDeleteProduct(prod.id) },
                            onStocktake = { stocktakeProduct = prod },
                            onShowMovements = { movementsProduct = prod }
                        )
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                onSearchChange(code)
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showAddProduct) {
        ProductEditorDialog(
            initial = editingProduct,
            categories = uiState.categories,
            rate = uiState.currentExchangeRate,
            prefs = prefs,
            onSave = { prod, isNew ->
                onSaveProduct(prod, isNew)
                showAddProduct = false
            },
            onDismiss = { showAddProduct = false }
        )
    }

    if (showMultiAdd) {
        MultiAddProductsDialog(
            categories = uiState.categories,
            onSaveAll = { list ->
                onSaveMultiProducts(list)
                showMultiAdd = false
            },
            onDismiss = { showMultiAdd = false }
        )
    }

    if (showCategoryDialog) {
        var catName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("إضافة تصنيف جديد") },
            text = {
                OutlinedTextField(
                    value = catName,
                    onValueChange = { catName = it },
                    label = { Text("اسم التصنيف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (catName.isNotBlank()) {
                        onAddCategory(catName)
                        showCategoryDialog = false
                    }
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showRepriceDialog) {
        BatchRepriceDialog(
            categories = uiState.categories,
            preview = repricePreview,
            onPreview = onPreviewReprice,
            onApply = { catId, pct ->
                onApplyReprice(catId, pct)
                showRepriceDialog = false
            },
            onDismiss = { showRepriceDialog = false }
        )
    }

    stocktakeProduct?.let { prod ->
        StocktakeDialog(
            product = prod,
            onConfirm = { actualQty, note ->
                onRecordStocktake(prod.id, actualQty, note)
                stocktakeProduct = null
            },
            onDismiss = { stocktakeProduct = null }
        )
    }

    movementsProduct?.let { prod ->
        val movements by observeMovements(prod.id).collectAsStateWithLifecycle(initialValue = emptyList())
        AlertDialog(
            onDismissRequest = { movementsProduct = null },
            title = { Text("سجل حركة: ${prod.name}") },
            text = {
                if (movements.isEmpty()) {
                    Text("لا توجد حركات مسجلة لهذا الصنف.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(movements) { mv ->
                            Column {
                                Text(
                                    "${mv.movementType} (${if (mv.quantityDelta >= 0) "+" else ""}${NumberFormatter.formatNumber(mv.quantityDelta, 1, prefs.digitStyle)})",
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "من ${mv.quantityBefore} إلى ${mv.quantityAfter} • ${mv.userName} • ${NumberFormatter.formatDateTime(mv.createdAt, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                mv.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movementsProduct = null }) { Text("إغلاق") } }
        )
    }
}

@Composable
private fun ProductInventoryCard(
    product: ProductEntity,
    categoryName: String,
    rate: Double,
    prefs: AppPreferences,
    canSeeCost: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStocktake: () -> Unit,
    onShowMovements: () -> Unit
) {
    val ext = LocalMamoColors.current
    val (statusLabel, bg, fg) = when {
        product.quantity <= 0.0 -> Triple("نفد", ext.lossContainer, ext.loss)
        product.quantity <= product.minAlertQuantity -> Triple("قارب على النفاد", ext.warningContainer, ext.warning)
        else -> Triple("متوفر", ext.profitContainer, ext.profit)
    }

    val retailCurr = CurrencyCode.fromCode(product.retailCurrency)
    val retailUsd = CurrencyConverter.toUsd(product.retailPrice, retailCurr, rate)
    val costUsd = CurrencyConverter.toUsd(product.purchasePrice, CurrencyCode.fromCode(product.purchaseCurrency), rate)
    val pct = ProfitEngine.calculateProfitPercent(costUsd, retailUsd, prefs.profitFormulaMode)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!product.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUri,
                        contentDescription = product.name,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "$categoryName • كود: ${product.sku}${product.barcode?.let { " • $it" } ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = statusLabel, containerColor = bg, contentColor = fg)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        "مفرق: ${NumberFormatter.formatCurrency(product.retailPrice, retailCurr, prefs.digitStyle)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        NumberFormatter.formatDualCurrency(retailUsd, rate, prefs.digitStyle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "الكمية: ${NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle)} ${product.retailUnit}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (canSeeCost) {
                        Text(
                            "شراء: ${NumberFormatter.formatCurrency(product.purchasePrice, CurrencyCode.fromCode(product.purchaseCurrency), prefs.digitStyle)} (${NumberFormatter.formatPercent(pct, prefs.digitStyle)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.profit
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onShowMovements, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Icon(Icons.Filled.History, contentDescription = "الحركة", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الحركة", style = MaterialTheme.typography.labelMedium)
                }
                if (canEdit) {
                    OutlinedButton(onClick = onStocktake, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.Filled.Rule, contentDescription = "جرد", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("جرد", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductEditorDialog(
    initial: ProductEntity?,
    categories: List<CategoryEntity>,
    rate: Double,
    prefs: AppPreferences,
    onSave: (ProductEntity, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val isNew = initial == null
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var sku by remember { mutableStateOf(initial?.sku ?: "") }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var selectedCatId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id.orEmpty()) }
    var catExpanded by remember { mutableStateOf(false) }
    var retailUnit by remember { mutableStateOf(initial?.retailUnit ?: "قطعة") }
    var wholesaleUnit by remember { mutableStateOf(initial?.wholesaleUnit ?: "كرتونة") }
    var unitsPerWholesale by remember { mutableStateOf((initial?.unitsPerWholesale ?: 1.0).toString()) }
    var purchasePrice by remember { mutableStateOf((initial?.purchasePrice ?: 0.0).toString()) }
    var purchaseCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.purchaseCurrency ?: "USD")) }
    var retailPrice by remember { mutableStateOf((initial?.retailPrice ?: 0.0).toString()) }
    var retailCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.retailCurrency ?: "USD")) }
    var wholesalePrice by remember { mutableStateOf((initial?.wholesalePrice ?: 0.0).toString()) }
    var wholesaleCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.wholesaleCurrency ?: "USD")) }
    var profitPctText by remember {
        val costUsd = CurrencyConverter.toUsd(initial?.purchasePrice ?: 0.0, purchaseCurrency, rate)
        val sellUsd = CurrencyConverter.toUsd(initial?.retailPrice ?: 0.0, retailCurrency, rate)
        val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
        mutableStateOf(if (costUsd > 0) String.format("%.1f", pct) else "25")
    }
    var qty by remember { mutableStateOf((initial?.quantity ?: 0.0).toString()) }
    var minAlert by remember { mutableStateOf((initial?.minAlertQuantity ?: 5.0).toString()) }
    var imageUri by remember { mutableStateOf(initial?.imageUri) }
    var showScanner by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) imageUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "إضافة صنف جديد" else "تعديل الصنف") },
        text = {
            Column(
                modifier = Modifier
                    .height(440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الصنف *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("الكود SKU") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("الباركود") },
                        trailingIcon = {
                            IconButton(onClick = { showScanner = true }) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = catExpanded,
                    onExpandedChange = { catExpanded = it }
                ) {
                    val catName = categories.firstOrNull { it.id == selectedCatId }?.name ?: "اختر التصنيف"
                    OutlinedTextField(
                        value = catName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("التصنيف") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = { selectedCatId = cat.id; catExpanded = false }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = retailUnit, onValueChange = { retailUnit = it }, label = { Text("وحدة المفرق") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = wholesaleUnit, onValueChange = { wholesaleUnit = it }, label = { Text("وحدة الجملة") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = unitsPerWholesale,
                    onValueChange = { unitsPerWholesale = it },
                    label = { Text("عدد القطع في وحدة الجملة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("سعر الشراء وعملته:", style = MaterialTheme.typography.labelLarge)
                CurrencySwitchRow(selected = purchaseCurrency, onSelect = { purchaseCurrency = it })
                OutlinedTextField(
                    value = purchasePrice,
                    onValueChange = {
                        purchasePrice = it
                        val cost = it.toDoubleOrNull() ?: 0.0
                        val pct = profitPctText.toDoubleOrNull() ?: 0.0
                        val costInRetail = CurrencyConverter.convert(cost, purchaseCurrency, retailCurrency, rate)
                        val calcSell = ProfitEngine.calculateSellFromPercent(costInRetail, pct, prefs.profitFormulaMode)
                        retailPrice = String.format("%.2f", calcSell)
                    },
                    label = { Text("سعر الشراء") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("product_purchase_price_input")
                )

                Text("سعر المفرق وعملته (ترابط عكسي مع نسبة الربح %):", style = MaterialTheme.typography.labelLarge)
                CurrencySwitchRow(selected = retailCurrency, onSelect = { retailCurrency = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retailPrice,
                        onValueChange = {
                            retailPrice = it
                            val sell = it.toDoubleOrNull() ?: 0.0
                            val costUsd = CurrencyConverter.toUsd(purchasePrice.toDoubleOrNull() ?: 0.0, purchaseCurrency, rate)
                            val sellUsd = CurrencyConverter.toUsd(sell, retailCurrency, rate)
                            val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
                            profitPctText = String.format("%.1f", pct)
                        },
                        label = { Text("سعر المفرق") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.2f).testTag("product_retail_price_input")
                    )
                    OutlinedTextField(
                        value = profitPctText,
                        onValueChange = {
                            profitPctText = it
                            val pct = it.toDoubleOrNull() ?: 0.0
                            val costInRetail = CurrencyConverter.convert(
                                purchasePrice.toDoubleOrNull() ?: 0.0,
                                purchaseCurrency,
                                retailCurrency,
                                rate
                            )
                            val calcSell = ProfitEngine.calculateSellFromPercent(costInRetail, pct, prefs.profitFormulaMode)
                            retailPrice = String.format("%.2f", calcSell)
                        },
                        label = { Text("نسبة الربح %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_profit_pct_input")
                    )
                }

                Text("سعر الجملة وعملته:", style = MaterialTheme.typography.labelLarge)
                CurrencySwitchRow(selected = wholesaleCurrency, onSelect = { wholesaleCurrency = it })
                OutlinedTextField(
                    value = wholesalePrice,
                    onValueChange = { wholesalePrice = it },
                    label = { Text("سعر الجملة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it },
                        label = { Text("الكمية الحالية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_qty_input")
                    )
                    OutlinedTextField(
                        value = minAlert,
                        onValueChange = { minAlert = it },
                        label = { Text("حد التنبيه") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (imageUri == null) "إضافة صورة اختيارية (Photo Picker)" else "تم اختيار صورة ✓")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entity = ProductEntity(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        name = name.trim(),
                        sku = sku.trim(),
                        barcode = barcode.trim().takeIf { it.isNotBlank() },
                        categoryId = selectedCatId,
                        imageUri = imageUri,
                        retailUnit = retailUnit.ifBlank { "قطعة" },
                        wholesaleUnit = wholesaleUnit.ifBlank { "كرتونة" },
                        unitsPerWholesale = unitsPerWholesale.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0,
                        purchasePrice = purchasePrice.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        purchaseCurrency = purchaseCurrency.code,
                        wholesalePrice = wholesalePrice.toDoubleOrNull()?.coerceAtLeast(0.0)
                            ?: (retailPrice.toDoubleOrNull() ?: 0.0),
                        wholesaleCurrency = wholesaleCurrency.code,
                        retailPrice = retailPrice.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        retailCurrency = retailCurrency.code,
                        quantity = qty.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        minAlertQuantity = minAlert.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0,
                        createdBy = initial?.createdBy ?: "ADMIN"
                    )
                    onSave(entity, isNew)
                },
                modifier = Modifier.testTag("product_save_btn")
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { barcode = it; showScanner = false },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun MultiAddProductsDialog(
    categories: List<CategoryEntity>,
    onSaveAll: (List<ProductEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultCatId = categories.firstOrNull()?.id.orEmpty()
    val rows = remember { mutableStateListOf(Triple("", "1.0", "1.5")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة متعددة سريعة (بالدولار)") },
        text = {
            Column(
                modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEachIndexed { idx, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = row.first,
                            onValueChange = { rows[idx] = row.copy(first = it) },
                            label = { Text("الاسم") },
                            modifier = Modifier.weight(1.5f)
                        )
                        OutlinedTextField(
                            value = row.second,
                            onValueChange = { rows[idx] = row.copy(second = it) },
                            label = { Text("شراء$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = row.third,
                            onValueChange = { rows[idx] = row.copy(third = it) },
                            label = { Text("بيع$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
                OutlinedButton(onClick = { rows.add(Triple("", "1.0", "1.5")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("+ سطر جديد")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val list = rows.filter { it.first.isNotBlank() }.mapIndexed { i, r ->
                    val cost = r.second.toDoubleOrNull() ?: 0.0
                    val sell = r.third.toDoubleOrNull() ?: cost
                    ProductEntity(
                        name = r.first.trim(),
                        sku = "BULK-${System.currentTimeMillis()}-$i",
                        categoryId = defaultCatId,
                        purchasePrice = cost,
                        wholesalePrice = sell,
                        retailPrice = sell,
                        quantity = 10.0,
                        createdBy = "ADMIN"
                    )
                }
                if (list.isNotEmpty()) onSaveAll(list)
            }) { Text("حفظ الكل") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchRepriceDialog(
    categories: List<CategoryEntity>,
    preview: List<RepricePreviewItem>,
    onPreview: (String?, Double) -> Unit,
    onApply: (String?, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCatId by remember { mutableStateOf<String?>(null) }
    var catExpanded by remember { mutableStateOf(false) }
    var pctText by remember { mutableStateOf("10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إعادة تسعير جماعية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    val label = if (selectedCatId == null) "كل المخزون"
                    else categories.firstOrNull { it.id == selectedCatId }?.name ?: "كل المخزون"
                    OutlinedTextField(
                        value = label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("النطاق") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        DropdownMenuItem(text = { Text("كل المخزون") }, onClick = { selectedCatId = null; catExpanded = false })
                        categories.forEach { c ->
                            DropdownMenuItem(text = { Text(c.name) }, onClick = { selectedCatId = c.id; catExpanded = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = pctText,
                    onValueChange = { pctText = it },
                    label = { Text("نسبة التعديل % (موجب للزيادة أو سالب للتخفيض)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onPreview(selectedCatId, pctText.toDoubleOrNull() ?: 0.0) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("معاينة قبل التأكيد") }

                if (preview.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.height(160.dp)) {
                        items(preview.take(25)) { item ->
                            Text(
                                "${item.name}: ${String.format("%.2f", item.oldRetailPrice)} ← ${String.format("%.2f", item.newRetailPrice)} ${item.retailCurrency}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(selectedCatId, pctText.toDoubleOrNull() ?: 0.0) }) {
                Text("تطبيق التعديل")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun StocktakeDialog(
    product: ProductEntity,
    onConfirm: (Double, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var actualQty by remember { mutableStateOf(product.quantity.toString()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جرد المخزون: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الكمية الدفترية الحالية: ${product.quantity} ${product.retailUnit}")
                OutlinedTextField(
                    value = actualQty,
                    onValueChange = { actualQty = it },
                    label = { Text("الكمية الفعلية المعدودة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ملاحظة الجرد (اختياري)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { actualQty.toDoubleOrNull()?.let { onConfirm(it, note) } },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("تثبيت الجرد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
