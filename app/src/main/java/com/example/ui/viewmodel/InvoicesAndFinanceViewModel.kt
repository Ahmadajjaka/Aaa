package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.WorkerPermissions
import com.google.firebase.auth.FirebaseUser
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
import javax.inject.Inject

data class BackofficeUiState(
    val salesInvoices: List<SalesInvoiceEntity> = emptyList(),
    val purchaseInvoices: List<PurchaseInvoiceEntity> = emptyList(),
    val returns: List<ReturnEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val withdrawals: List<OwnerWithdrawalEntity> = emptyList(),
    val capitalEntries: List<CapitalEntity> = emptyList(),
    val cashClosings: List<CashClosingEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val unreadNotifications: Int = 0,
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val currentExchangeRate: Double = 13500.0
)

@HiltViewModel
class InvoicesAndFinanceViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val inventoryRepository: InventoryRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val pdfGenerator: PdfInvoiceGenerator,
    private val printerManager: EscPosPrinterManager
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pdfToShare = MutableStateFlow<File?>(null)
    val pdfToShare: StateFlow<File?> = _pdfToShare.asStateFlow()

    private val _selectedSaleItems = MutableStateFlow<List<SalesInvoiceItemEntity>>(emptyList())
    val selectedSaleItems: StateFlow<List<SalesInvoiceItemEntity>> = _selectedSaleItems.asStateFlow()

    private val invoicesFlow = combine(
        transactionRepository.salesInvoices,
        transactionRepository.purchaseInvoices,
        transactionRepository.returns,
        inventoryRepository.products,
        inventoryRepository.latestRate
    ) { sales, pur, rets, prods, rate ->
        Triple(sales to pur, rets to prods, rate?.usdToSypRate ?: 13500.0)
    }

    private val partyDebtFlow = combine(
        transactionRepository.customers,
        transactionRepository.suppliers,
        transactionRepository.debts,
        transactionRepository.payments,
        transactionRepository.expenses
    ) { c, s, d, p, e ->
        Triple(c to s, d to p, e)
    }

    private val ledgerAdminFlow = combine(
        transactionRepository.withdrawals,
        transactionRepository.capitalEntries,
        transactionRepository.cashClosings,
        transactionRepository.notifications,
        combine(transactionRepository.auditLogs, authRepository.allUsers) { a, u -> a to u }
    ) { w, cap, close, notifs, auditUsers ->
        Triple(w to cap, close to notifs, auditUsers)
    }

    val uiState: StateFlow<BackofficeUiState> = combine(
        invoicesFlow,
        partyDebtFlow,
        ledgerAdminFlow
    ) { inv, party, admin ->
        val unread = admin.second.second.count { !it.isRead }
        BackofficeUiState(
            salesInvoices = inv.first.first,
            purchaseInvoices = inv.first.second,
            returns = inv.second.first,
            products = inv.second.second,
            currentExchangeRate = inv.third,
            customers = party.first.first,
            suppliers = party.first.second,
            debts = party.second.first,
            payments = party.second.second,
            expenses = party.third,
            withdrawals = admin.first.first,
            capitalEntries = admin.first.second,
            cashClosings = admin.second.first,
            notifications = admin.second.second,
            unreadNotifications = unread,
            auditLogs = admin.third.first,
            users = admin.third.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackofficeUiState())

    fun clearMessage() { _statusMessage.value = null }
    fun clearPdf() { _pdfToShare.value = null }

    fun loadSaleItems(invoiceId: String) {
        viewModelScope.launch {
            _selectedSaleItems.value = transactionRepository.getSalesInvoiceItems(invoiceId)
        }
    }

    fun printThermalSale(invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalInvoice(invoice, items, prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة الفاتورة #${invoice.invoiceNumber}" }
                .onFailure { _statusMessage.value = "تعذر الطباعة الحرارية: ${it.localizedMessage}" }
        }
    }

    fun printA4Sale(context: Context, invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val customer = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            val prefs = preferencesRepository.preferences.first()
            printerManager.printA4ViaAndroidPrintService(
                context,
                invoice,
                items,
                prefs,
                customerPhone = customer?.phone,
                customerAddress = customer?.address
            )
        }
    }

    fun shareSalePdf(invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val customer = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            val prefs = preferencesRepository.preferences.first()
            _pdfToShare.value = pdfGenerator.generateSalesInvoicePdf(
                invoice,
                items,
                prefs,
                customerPhone = customer?.phone,
                customerAddress = customer?.address
            )
        }
    }

    fun sharePurchasePdf(invoice: PurchaseInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getPurchaseInvoiceItems(invoice.id)
            val prefs = preferencesRepository.preferences.first()
            _pdfToShare.value = pdfGenerator.generatePurchaseInvoicePdf(invoice, items, prefs)
        }
    }

    fun cancelSaleInvoice(invoiceId: String) {
        viewModelScope.launch {
            val session = authRepository.activeSession.value ?: return@launch
            if (!session.permissions.canCancelInvoice) {
                _statusMessage.value = "إلغاء الفواتير محصور بالمدير أو المخوّلين فقط"
                return@launch
            }
            transactionRepository.cancelSalesInvoice(invoiceId, session.user.id, session.user.name)
                .onSuccess { _statusMessage.value = "تم إلغاء الفاتورة وإرجاع المخزون" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun createPurchaseInvoice(
        lines: List<PurchaseLineInput>,
        supplierId: String?,
        supplierName: String,
        displayCurrency: CurrencyCode,
        paymentMethod: PaymentMethodType,
        paidAmount: Double,
        discount: Double,
        notes: String?
    ) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.completePurchase(
                lines, supplierId, supplierName, displayCurrency, paymentMethod, paidAmount, discount, notes, user.id, user.name
            ).onSuccess {
                _statusMessage.value = "تم تسجيل فاتورة الشراء #${it.invoiceNumber} وتحديث المخزون ومتوسط التكلفة ✓"
            }.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun processReturn(isSaleReturn: Boolean, invoiceId: String, productId: String, qty: Double, reason: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.processReturn(isSaleReturn, invoiceId, productId, qty, reason, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل المرتجع #${it.returnNumber} وتحديث المخزون ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addCustomer(name: String, phone: String?, address: String?, creditLimitUsd: Double?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.saveCustomer(name, phone, address, creditLimitUsd, user.id)
                .onSuccess { _statusMessage.value = "تمت إضافة الزبون: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addSupplier(name: String, phone: String?, address: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.saveSupplier(name, phone, address, user.id)
                .onSuccess { _statusMessage.value = "تمت إضافة المورّد: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun payDebt(debtId: String, amount: Double, currency: CurrencyCode, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.recordDebtPayment(debtId, amount, currency, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل الدفعة وتحديث الرصيد ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun sharePartyStatementPdf(partyId: String, partyName: String, isCustomer: Boolean, balanceUsd: Double) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val partyDebts = uiState.value.debts.filter { it.partyId == partyId }
            _pdfToShare.value = pdfGenerator.generateDebtStatementPdf(
                partyName, isCustomer, balanceUsd, partyDebts, uiState.value.currentExchangeRate, prefs
            )
        }
    }

    fun addExpense(category: String, amount: Double, currency: CurrencyCode, isLoss: Boolean, receiptUri: String?, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.addExpense(category, amount, currency, isLoss, receiptUri, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل المصروف بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addWithdrawal(amount: Double, currency: CurrencyCode, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.addOwnerWithdrawal(amount, currency, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل السحب الشخصي (منفصل عن المصاريف)" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addCapital(type: String, amount: Double, currency: CurrencyCode, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.addCapitalEntry(type, amount, currency, note, user.id)
                .onSuccess { _statusMessage.value = "تم تسجيل حركة رأس المال" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun closeCashRegister(actualUsd: Double, actualSyp: Double, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            val today = NumberFormatter.todayDateKey()
            val todayCashSalesUsd = uiState.value.salesInvoices
                .filter { !it.isCancelled && NumberFormatter.todayDateKey(it.createdAt) == today }
                .sumOf { it.paidUsd }
            val todayExpensesUsd = uiState.value.expenses
                .filter { NumberFormatter.todayDateKey(it.expenseDateAt) == today && !it.isOperatingLoss }
                .sumOf { it.amountUsd }
            val expectedUsd = (todayCashSalesUsd - todayExpensesUsd).coerceAtLeast(0.0)

            transactionRepository.closeDailyCash(expectedUsd, actualUsd, 0.0, actualSyp, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم إغلاق الصندوق اليومي وحفظ المطابقة ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun markNotificationRead(id: String) = viewModelScope.launch { transactionRepository.markNotificationRead(id) }
    fun markAllNotificationsRead() = viewModelScope.launch { transactionRepository.markAllNotificationsRead() }

    // Workers (Admin Only)
    fun createWorker(name: String, pin: String, permissions: WorkerPermissions) {
        viewModelScope.launch {
            authRepository.createWorker(name, pin, permissions)
                .onSuccess { _statusMessage.value = "تم إنشاء حساب العامل: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateWorker(workerId: String, permissions: WorkerPermissions, newPin: String?) {
        viewModelScope.launch {
            authRepository.updateWorkerPermissions(workerId, permissions, newPin)
                .onSuccess { _statusMessage.value = "تم تحديث صلاحيات العامل" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleWorkerActive(workerId: String, active: Boolean) {
        viewModelScope.launch {
            authRepository.toggleWorkerActive(workerId, active)
                .onSuccess { _statusMessage.value = if (active) "تم تفعيل العامل" else "تم إيقاف العامل" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteWorker(workerId: String) {
        viewModelScope.launch {
            authRepository.deleteWorker(workerId)
                .onSuccess { _statusMessage.value = "تم حذف العامل" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // Settings
    fun updateStoreProfile(name: String, subtitle: String, phone: String, address: String, footer: String) {
        viewModelScope.launch {
            preferencesRepository.updateStoreProfile(name, subtitle, phone, address, footer)
            _statusMessage.value = "تم حفظ بيانات المتجر"
        }
    }

    fun updatePrinterConfig(type: PrinterConnectionType, address: String, name: String, width: PaperWidthMm) {
        viewModelScope.launch {
            preferencesRepository.updatePrinterConfig(type, address, name, width)
            _statusMessage.value = "تم حفظ إعدادات الطابعة"
        }
    }

    fun testThermalPrinter() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printTestPage(prefs)
                .onSuccess { _statusMessage.value = "تم إرسال صفحة الاختبار للطابعة بنجاح ✓" }
                .onFailure { _statusMessage.value = "فشل اختبار الطابعة: ${it.localizedMessage}" }
        }
    }

    fun updateBackupConfig(autoEnabled: Boolean, hour: Int, retention: Int) {
        viewModelScope.launch {
            preferencesRepository.updateBackupSettings(autoEnabled, hour, retention)
            _statusMessage.value = "تم تحديث جدول النسخ الاحتياطي"
        }
    }

    fun setSafBackupUri(uri: Uri) {
        viewModelScope.launch {
            preferencesRepository.setSafBackupTreeUri(uri.toString())
            _statusMessage.value = "تم تحديد مجلد النسخ الاحتياطي المحلي بنجاح"
        }
    }

    fun updateAdminSecurity(newPin: String?, biometricEnabled: Boolean, firebaseUser: FirebaseUser?) {
        viewModelScope.launch {
            authRepository.updateAdminSecurity(newPin, biometricEnabled, firebaseUser)
                .onSuccess { _statusMessage.value = "تم تحديث إعدادات الأمان" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }
}
