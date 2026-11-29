package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.CurrencyConverter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class PosUiState(
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val filteredProducts: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val salePriceMode: SalePriceMode = SalePriceMode.RETAIL,
    val displayCurrency: CurrencyCode = CurrencyCode.USD,
    val currentExchangeRate: Double = 13500.0,
    val cart: List<SaleCartItem> = emptyList(),
    val selectedCustomerId: String? = null,
    val selectedCustomerName: String = "زبون نقدي",
    val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
    val paidAmountText: String = "",
    val invoiceDiscountText: String = "",
    val notes: String = "",
    val subtotalInDisplayCurrency: Double = 0.0,
    val totalInDisplayCurrency: Double = 0.0,
    val belowCostWarningItems: List<String> = emptyList()
)

enum class PosCompletionAction {
    SAVE_ONLY, SAVE_AND_PRINT, SAVE_AND_PDF
}

@HiltViewModel
class PosViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val printerManager: EscPosPrinterManager,
    private val pdfGenerator: PdfInvoiceGenerator
) : ViewModel() {

    private val _selectedCat = MutableStateFlow<String?>(null)
    private val _search = MutableStateFlow("")
    private val _saleMode = MutableStateFlow(SalePriceMode.RETAIL)
    private val _displayCurrency = MutableStateFlow(CurrencyCode.USD)
    private val _cart = MutableStateFlow<List<SaleCartItem>>(emptyList())
    private val _customer = MutableStateFlow<Pair<String?, String>>(null to "زبون نقدي")
    private val _paymentMethod = MutableStateFlow(PaymentMethodType.CASH)
    private val _paidAmount = MutableStateFlow("")
    private val _discount = MutableStateFlow("")
    private val _notes = MutableStateFlow("")
    private var currentTxUuid: String = UUID.randomUUID().toString()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _generatedPdfFile = MutableStateFlow<File?>(null)
    val generatedPdfFile: StateFlow<File?> = _generatedPdfFile.asStateFlow()

    private val _lastCompletedInvoice = MutableStateFlow<Pair<SalesInvoiceEntity, List<SalesInvoiceItemEntity>>?>(null)
    val lastCompletedInvoice: StateFlow<Pair<SalesInvoiceEntity, List<SalesInvoiceItemEntity>>?> = _lastCompletedInvoice.asStateFlow()

    private val _lastCompletedCustomerInfo = MutableStateFlow<Pair<String?, String?>>(null to null)
    val lastCompletedCustomerInfo: StateFlow<Pair<String?, String?>> = _lastCompletedCustomerInfo.asStateFlow()

    private data class PosMeta(
        val selectedCat: String?,
        val search: String,
        val saleMode: SalePriceMode,
        val displayCurrency: CurrencyCode,
        val customer: Pair<String?, String>
    )

    private data class PosPaymentMeta(
        val method: PaymentMethodType,
        val paid: String,
        val discount: String,
        val notes: String
    )

    private val metaFlow = combine(_selectedCat, _search, _saleMode, _displayCurrency, _customer) { a, b, c, d, e ->
        PosMeta(a, b, c, d, e)
    }
    private val paymentMetaFlow = combine(_paymentMethod, _paidAmount, _discount, _notes) { a, b, c, d ->
        PosPaymentMeta(a, b, c, d)
    }

    val uiState: StateFlow<PosUiState> = combine(
        combine(
            inventoryRepository.categories,
            inventoryRepository.products,
            transactionRepository.customers,
            inventoryRepository.latestRate
        ) { cats, prods, custs, rate ->
            Triple(cats, prods, custs to (rate?.usdToSypRate ?: 13500.0))
        },
        metaFlow,
        paymentMetaFlow,
        _cart
    ) { dbBundle, meta, pay, cart ->
        val (cats, prods, custRate) = dbBundle
        val (custs, rate) = custRate
        val filtered = prods.filter { p ->
            val matchCat = meta.selectedCat == null || p.categoryId == meta.selectedCat
            val matchQ = meta.search.isBlank() ||
                p.name.contains(meta.search, ignoreCase = true) ||
                p.sku.contains(meta.search, ignoreCase = true) ||
                (p.barcode?.contains(meta.search, ignoreCase = true) == true)
            matchCat && matchQ
        }

        val subtotalDisp = cart.sumOf { item ->
            val lineOriginal = item.unitPrice * item.quantity - item.discountAmount
            CurrencyConverter.convert(lineOriginal, item.priceCurrency, meta.displayCurrency, rate)
        }
        val discVal = pay.discount.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val totalDisp = (subtotalDisp - discVal).coerceAtLeast(0.0)

        val belowCost = cart.filter { item ->
            val unitSellUsd = CurrencyConverter.toUsd(item.unitPrice, item.priceCurrency, rate)
            val lineNetUnitUsd = unitSellUsd - CurrencyConverter.toUsd(item.discountAmount / item.quantity.coerceAtLeast(1.0), item.priceCurrency, rate)
            lineNetUnitUsd + 0.0001 < item.costPriceInUsd
        }.map { it.productName }

        PosUiState(
            categories = cats,
            products = prods,
            filteredProducts = filtered,
            customers = custs,
            selectedCategoryId = meta.selectedCat,
            searchQuery = meta.search,
            salePriceMode = meta.saleMode,
            displayCurrency = meta.displayCurrency,
            currentExchangeRate = rate,
            cart = cart,
            selectedCustomerId = meta.customer.first,
            selectedCustomerName = meta.customer.second,
            paymentMethod = pay.method,
            paidAmountText = pay.paid,
            invoiceDiscountText = pay.discount,
            notes = pay.notes,
            subtotalInDisplayCurrency = subtotalDisp,
            totalInDisplayCurrency = totalDisp,
            belowCostWarningItems = belowCost
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PosUiState())

    fun clearMessage() { _statusMessage.value = null }
    fun clearGeneratedPdf() { _generatedPdfFile.value = null }
    fun clearLastInvoice() {
        _lastCompletedInvoice.value = null
        _lastCompletedCustomerInfo.value = null to null
    }
    fun selectCategory(id: String?) { _selectedCat.value = id }
    fun setSearchQuery(q: String) { _search.value = q }
    fun setDisplayCurrency(c: CurrencyCode) { _displayCurrency.value = c }
    fun selectCustomer(id: String?, name: String) { _customer.value = id to name }
    fun setPaymentMethod(method: PaymentMethodType) { _paymentMethod.value = method }
    fun setPaidAmountText(v: String) { _paidAmount.value = v }
    fun setDiscountText(v: String) { _discount.value = v }
    fun setNotes(v: String) { _notes.value = v }

    fun setSalePriceMode(mode: SalePriceMode) {
        _saleMode.value = mode
        val prods = uiState.value.products.associateBy { it.id }
        val rate = uiState.value.currentExchangeRate
        _cart.value = _cart.value.map { item ->
            val p = prods[item.productId] ?: return@map item
            val isWholesale = mode == SalePriceMode.WHOLESALE
            val newPrice = if (isWholesale) p.wholesalePrice else p.retailPrice
            val newCurr = CurrencyCode.fromCode(if (isWholesale) p.wholesaleCurrency else p.retailCurrency)
            val costUsd = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
            item.copy(
                unitPrice = newPrice,
                priceCurrency = newCurr,
                unitName = if (isWholesale) p.wholesaleUnit else p.retailUnit,
                costPriceInUsd = costUsd,
                isWholesale = isWholesale
            )
        }
    }

    fun addProductToCart(product: ProductEntity) {
        if (product.quantity <= 0.0) {
            _statusMessage.value = "الصنف ${product.name} غير متوفر حالياً (نفد من المخزون)"
            return
        }
        val rate = uiState.value.currentExchangeRate
        val isWholesale = _saleMode.value == SalePriceMode.WHOLESALE
        val existing = _cart.value.firstOrNull { it.productId == product.id }
        if (existing != null) {
            if (existing.quantity + 1.0 > product.quantity) {
                _statusMessage.value = "لا يمكن تجاوز الكمية المتاحة (${product.quantity})"
                return
            }
            _cart.value = _cart.value.map {
                if (it.productId == product.id) it.copy(quantity = it.quantity + 1.0) else it
            }
        } else {
            val price = if (isWholesale) product.wholesalePrice else product.retailPrice
            val curr = CurrencyCode.fromCode(if (isWholesale) product.wholesaleCurrency else product.retailCurrency)
            val costUsd = CurrencyConverter.toUsd(
                product.purchasePrice,
                CurrencyCode.fromCode(product.purchaseCurrency),
                rate
            )
            _cart.value = _cart.value + SaleCartItem(
                productId = product.id,
                productName = product.name,
                sku = product.sku,
                unitName = if (isWholesale) product.wholesaleUnit else product.retailUnit,
                quantity = 1.0,
                availableQuantity = product.quantity,
                unitPrice = price,
                priceCurrency = curr,
                costPriceInUsd = costUsd,
                costPriceOriginal = product.purchasePrice,
                costCurrency = CurrencyCode.fromCode(product.purchaseCurrency),
                isWholesale = isWholesale
            )
        }
    }

    fun addByBarcode(barcode: String) {
        val match = uiState.value.products.firstOrNull {
            it.barcode.equals(barcode.trim(), ignoreCase = true) || it.sku.equals(barcode.trim(), ignoreCase = true)
        }
        if (match != null) {
            addProductToCart(match)
        } else {
            _statusMessage.value = "لم يتم العثور على صنف بالباركود: $barcode"
        }
    }

    fun updateItemQuantity(productId: String, newQty: Double) {
        if (newQty <= 0.0) {
            _cart.value = _cart.value.filterNot { it.productId == productId }
            return
        }
        _cart.value = _cart.value.map { item ->
            if (item.productId == productId) {
                val clamped = newQty.coerceAtMost(item.availableQuantity)
                if (newQty > item.availableQuantity) {
                    _statusMessage.value = "الحد الأقصى المتوفر هو ${item.availableQuantity}"
                }
                item.copy(quantity = clamped)
            } else item
        }
    }

    fun updateItemPriceAndDiscount(productId: String, newPrice: Double, newDiscount: Double) {
        _cart.value = _cart.value.map { item ->
            if (item.productId == productId) {
                item.copy(unitPrice = newPrice.coerceAtLeast(0.0), discountAmount = newDiscount.coerceAtLeast(0.0))
            } else item
        }
    }

    fun clearCart() {
        _cart.value = emptyList()
        _paidAmount.value = ""
        _discount.value = ""
        _notes.value = ""
        _paymentMethod.value = PaymentMethodType.CASH
        _customer.value = null to "زبون نقدي"
        currentTxUuid = UUID.randomUUID().toString()
    }

    fun quickAddCustomer(name: String, phone: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.saveCustomer(name, phone, null, null, user.id)
                .onSuccess { cust ->
                    _customer.value = cust.id to cust.name
                    _statusMessage.value = "تم إضافة واختيار الزبون: ${cust.name}"
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun printThermalInvoice(invoice: SalesInvoiceEntity, items: List<SalesInvoiceItemEntity>) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalInvoice(invoice, items, prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة الفاتورة #${invoice.invoiceNumber} ✓" }
                .onFailure { _statusMessage.value = "تعذر الطباعة الحرارية: ${it.localizedMessage}" }
        }
    }

    fun printA4Invoice(
        context: Context,
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val cust = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            printerManager.printA4ViaAndroidPrintService(
                activityContext = context,
                invoice = invoice,
                items = items,
                prefs = prefs,
                customerPhone = customerPhone ?: cust?.phone,
                customerAddress = customerAddress ?: cust?.address
            )
        }
    }

    fun shareInvoicePdf(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val cust = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            _generatedPdfFile.value = pdfGenerator.generateSalesInvoicePdf(
                invoice = invoice,
                items = items,
                prefs = prefs,
                customerPhone = customerPhone ?: cust?.phone,
                customerAddress = customerAddress ?: cust?.address
            )
        }
    }

    fun completeSale(action: PosCompletionAction, contextForPrint: Context? = null) {
        val state = uiState.value
        val session = authRepository.activeSession.value ?: return
        if (state.cart.isEmpty()) {
            _statusMessage.value = "السلة فارغة، اختر أصنافاً أولاً"
            return
        }
        val perms = session.permissions
        if (!perms.canCreateSale) {
            _statusMessage.value = "لا تملك صلاحية إنشاء فواتير بيع"
            return
        }

        viewModelScope.launch {
            _isSubmitting.value = true
            val paidVal = state.paidAmountText.toDoubleOrNull() ?: 0.0
            val discVal = state.invoiceDiscountText.toDoubleOrNull() ?: 0.0
            val cust = state.selectedCustomerId?.let { transactionRepository.getCustomerById(it) }

            transactionRepository.completeSale(
                cartItems = state.cart,
                customerId = state.selectedCustomerId,
                customerName = state.selectedCustomerName.ifBlank { "زبون نقدي" },
                salePriceMode = state.salePriceMode,
                displayCurrency = state.displayCurrency,
                paymentMethod = state.paymentMethod,
                paidAmountInDisplayCurrency = paidVal,
                invoiceDiscountInDisplayCurrency = discVal,
                notes = state.notes,
                userId = session.user.id,
                userName = session.user.name,
                idempotencyUuid = currentTxUuid
            ).onSuccess { (invoice, items) ->
                _lastCompletedCustomerInfo.value = cust?.phone to cust?.address
                _lastCompletedInvoice.value = invoice to items
                val prefs: AppPreferences = preferencesRepository.preferences.first()
                when (action) {
                    PosCompletionAction.SAVE_ONLY -> {
                        _statusMessage.value = "تم إتمام فاتورة المبيع #${invoice.invoiceNumber} بنجاح ✓"
                    }
                    PosCompletionAction.SAVE_AND_PRINT -> {
                        printerManager.printThermalInvoice(invoice, items, prefs)
                            .onSuccess {
                                _statusMessage.value = "تم حفظ وطباعة الفاتورة #${invoice.invoiceNumber} ✓"
                            }
                            .onFailure {
                                if (contextForPrint != null) {
                                    printerManager.printA4ViaAndroidPrintService(
                                        contextForPrint, invoice, items, prefs, cust?.phone, cust?.address
                                    )
                                }
                                _statusMessage.value = "تم حفظ الفاتورة #${invoice.invoiceNumber} (تعذر الاتصال بالطابعة الحرارية: ${it.localizedMessage})"
                            }
                    }
                    PosCompletionAction.SAVE_AND_PDF -> {
                        val file = pdfGenerator.generateSalesInvoicePdf(invoice, items, prefs, cust?.phone, cust?.address)
                        _generatedPdfFile.value = file
                        _statusMessage.value = "تم حفظ الفاتورة #${invoice.invoiceNumber} وتوليد ملف PDF ✓"
                    }
                }
                clearCart()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "تعذر إتمام الفاتورة"
            }
            _isSubmitting.value = false
        }
    }

    fun submitQuickCartSale(
        cartItems: List<SaleCartItem>,
        saleMode: SalePriceMode,
        currency: CurrencyCode,
        customerId: String?,
        customerName: String,
        customerPhone: String? = null,
        customerAddress: String? = null,
        paymentMethod: PaymentMethodType,
        paidAmountInCurrency: Double,
        discountInCurrency: Double,
        notes: String,
        action: PosCompletionAction = PosCompletionAction.SAVE_ONLY,
        contextForPrint: Context? = null,
        onCompleted: () -> Unit = {}
    ) {
        val session = authRepository.activeSession.value ?: return
        if (!session.permissions.canCreateSale) {
            _statusMessage.value = "لا تملك صلاحية إنشاء فواتير بيع"
            return
        }
        if (cartItems.isEmpty()) {
            _statusMessage.value = "أدرج أداة واحدة على الأقل في الفاتورة"
            return
        }

        val resolvedName = customerName.trim().ifBlank { "زبون نقدي" }
        viewModelScope.launch {
            _isSubmitting.value = true
            val cust = customerId?.let { transactionRepository.getCustomerById(it) }
            val resolvedPhone = customerPhone?.trim()?.takeIf { it.isNotBlank() } ?: cust?.phone
            val resolvedAddress = customerAddress?.trim()?.takeIf { it.isNotBlank() } ?: cust?.address

            transactionRepository.completeSale(
                cartItems = cartItems,
                customerId = customerId,
                customerName = resolvedName,
                salePriceMode = saleMode,
                displayCurrency = currency,
                paymentMethod = paymentMethod,
                paidAmountInDisplayCurrency = paidAmountInCurrency,
                invoiceDiscountInDisplayCurrency = discountInCurrency,
                notes = notes,
                userId = session.user.id,
                userName = session.user.name,
                idempotencyUuid = UUID.randomUUID().toString()
            ).onSuccess { (invoice, items) ->
                _lastCompletedCustomerInfo.value = resolvedPhone to resolvedAddress
                _lastCompletedInvoice.value = invoice to items
                val prefs: AppPreferences = preferencesRepository.preferences.first()
                when (action) {
                    PosCompletionAction.SAVE_ONLY -> {
                        _statusMessage.value = "تم تسجيل فاتورة المبيع #${invoice.invoiceNumber} بنجاح ✓"
                    }
                    PosCompletionAction.SAVE_AND_PRINT -> {
                        printerManager.printThermalInvoice(invoice, items, prefs)
                            .onSuccess {
                                _statusMessage.value = "تم تسجيل وطباعة الفاتورة #${invoice.invoiceNumber} ✓"
                            }
                            .onFailure {
                                if (contextForPrint != null) {
                                    printerManager.printA4ViaAndroidPrintService(
                                        contextForPrint, invoice, items, prefs, resolvedPhone, resolvedAddress
                                    )
                                }
                                _statusMessage.value = "تم تسجيل المبيع #${invoice.invoiceNumber} (تعذر الطباعة الحرارية)"
                            }
                    }
                    PosCompletionAction.SAVE_AND_PDF -> {
                        val file = pdfGenerator.generateSalesInvoicePdf(
                            invoice, items, prefs, resolvedPhone, resolvedAddress
                        )
                        _generatedPdfFile.value = file
                        _statusMessage.value = "تم تسجيل المبيع #${invoice.invoiceNumber} وتوليد PDF ✓"
                    }
                }
                onCompleted()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "تعذر تسجيل المبيع"
            }
            _isSubmitting.value = false
        }
    }

    fun submitQuickSale(
        product: ProductEntity,
        quantity: Double,
        unitPrice: Double,
        saleMode: SalePriceMode,
        currency: CurrencyCode,
        customerId: String?,
        customerName: String,
        paymentMethod: PaymentMethodType,
        paidAmountInCurrency: Double,
        discountInCurrency: Double,
        notes: String,
        action: PosCompletionAction = PosCompletionAction.SAVE_ONLY,
        contextForPrint: Context? = null,
        onCompleted: () -> Unit = {}
    ) {
        if (quantity <= 0.0 || quantity > product.quantity) {
            _statusMessage.value = "الكمية المطلوبة غير متوفرة (المتوفر: ${product.quantity})"
            return
        }
        val rate = uiState.value.currentExchangeRate
        val costUsd = CurrencyConverter.toUsd(
            product.purchasePrice,
            CurrencyCode.fromCode(product.purchaseCurrency),
            rate
        )
        val cartItem = SaleCartItem(
            productId = product.id,
            productName = product.name,
            sku = product.sku,
            unitName = if (saleMode == SalePriceMode.WHOLESALE) product.wholesaleUnit else product.retailUnit,
            quantity = quantity,
            availableQuantity = product.quantity,
            unitPrice = unitPrice.coerceAtLeast(0.0),
            priceCurrency = currency,
            costPriceInUsd = costUsd,
            costPriceOriginal = product.purchasePrice,
            costCurrency = CurrencyCode.fromCode(product.purchaseCurrency),
            isWholesale = saleMode == SalePriceMode.WHOLESALE
        )
        submitQuickCartSale(
            cartItems = listOf(cartItem),
            saleMode = saleMode,
            currency = currency,
            customerId = customerId,
            customerName = customerName,
            paymentMethod = paymentMethod,
            paidAmountInCurrency = paidAmountInCurrency,
            discountInCurrency = discountInCurrency,
            notes = notes,
            action = action,
            contextForPrint = contextForPrint,
            onCompleted = onCompleted
        )
    }
}
