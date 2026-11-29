package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.CsvExcelHandler
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.RepricePreviewItem
import com.example.data.repository.TransactionRepository
import com.example.domain.model.StockStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InventoryUiState(
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val filteredProducts: List<ProductEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val statusFilter: StockStatus? = null,
    val currentExchangeRate: Double = 13500.0
)

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val csvHandler: CsvExcelHandler
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    private val _statusFilter = MutableStateFlow<StockStatus?>(null)
    private val _repricePreview = MutableStateFlow<List<RepricePreviewItem>>(emptyList())
    val repricePreview: StateFlow<List<RepricePreviewItem>> = _repricePreview.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<InventoryUiState> = combine(
        inventoryRepository.categories,
        inventoryRepository.products,
        transactionRepository.suppliers,
        inventoryRepository.latestRate,
        combine(_searchQuery, _selectedCategoryId, _statusFilter) { q, cat, st -> Triple(q, cat, st) }
    ) { cats, prods, suppliers, rate, filters ->
        val (query, catId, statusFilter) = filters
        val filtered = prods.filter { p ->
            val matchCat = catId == null || p.categoryId == catId
            val matchQuery = query.isBlank() ||
                p.name.contains(query, ignoreCase = true) ||
                p.sku.contains(query, ignoreCase = true) ||
                (p.barcode?.contains(query, ignoreCase = true) == true)
            val st = when {
                p.quantity <= 0.0 -> StockStatus.OUT_OF_STOCK
                p.quantity <= p.minAlertQuantity -> StockStatus.LOW
                else -> StockStatus.AVAILABLE
            }
            val matchStatus = statusFilter == null || st == statusFilter
            matchCat && matchQuery && matchStatus
        }
        InventoryUiState(
            categories = cats,
            products = prods,
            filteredProducts = filtered,
            suppliers = suppliers,
            searchQuery = query,
            selectedCategoryId = catId,
            statusFilter = statusFilter,
            currentExchangeRate = rate?.usdToSypRate ?: 13500.0
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InventoryUiState())

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun selectCategory(catId: String?) {
        _selectedCategoryId.value = catId
    }

    fun setStatusFilter(status: StockStatus?) {
        _statusFilter.value = status
    }

    fun observeProductMovements(productId: String): Flow<List<StockMovementEntity>> =
        inventoryRepository.observeProductMovements(productId)

    fun saveProduct(product: ProductEntity, isNew: Boolean) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.saveProduct(product, user.id, user.name, isNew)
                .onSuccess { _statusMessage.value = if (isNew) "تمت إضافة الصنف بنجاح" else "تم تحديث الصنف" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun saveMultiProducts(products: List<ProductEntity>) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            val filled = products.map { it.copy(createdBy = user.id) }
            inventoryRepository.insertBulkProducts(filled, user.id, user.name)
                .onSuccess { count -> _statusMessage.value = "تمت إضافة $count أصناف بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun importCsvUri(uri: Uri) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            csvHandler.parseProductsCsv(uri, uiState.value.categories, user.id)
                .onSuccess { parsed ->
                    inventoryRepository.insertBulkProducts(parsed, user.id, user.name)
                        .onSuccess { c -> _statusMessage.value = "تم استيراد $c صنف من الملف بنجاح" }
                        .onFailure { _statusMessage.value = it.localizedMessage }
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.softDeleteProduct(productId, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم حذف الصنف من القائمة" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addCategory(name: String, colorHex: String = "#1C377E") {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.addCategory(name, colorHex, user.id)
                .onSuccess { _statusMessage.value = "تمت إضافة التصنيف: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun loadRepricePreview(categoryId: String?, deltaPercent: Double) {
        viewModelScope.launch {
            _repricePreview.value = inventoryRepository.previewBatchReprice(categoryId, deltaPercent)
        }
    }

    fun applyBatchReprice(categoryId: String?, deltaPercent: Double) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.applyBatchReprice(categoryId, deltaPercent, user.id, user.name)
                .onSuccess { count ->
                    _repricePreview.value = emptyList()
                    _statusMessage.value = "تمت إعادة تسعير $count صنف بنجاح"
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun recordStocktake(productId: String, actualQty: Double, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.adjustStockByCount(productId, actualQty, note, user.id, user.name)
                .onSuccess { delta ->
                    val label = if (delta < 0) "تم تسجيل نقص جرد كخسارة" else "تمت مطابقة الجرد وتحديث الكمية"
                    _statusMessage.value = label
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }
}
