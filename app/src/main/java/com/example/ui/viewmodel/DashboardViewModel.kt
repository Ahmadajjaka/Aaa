package com.example.ui.viewmodel

import android.app.PendingIntent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.CsvExcelHandler
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.backup.BackupManager
import com.example.data.backup.CloudBackupItem
import com.example.data.backup.DriveAuthState
import com.example.data.backup.SqliteHealthChecker
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.AccountingAnalyticsCalculator
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DailyPriceSnapshotItem
import com.example.domain.model.PeriodProfitSummary
import com.example.domain.model.ProfitAnalyticsRow
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.WorkerPerformanceRow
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class DailyChartPoint(
    val dateKey: String,
    val label: String,
    val salesUsd: Double,
    val profitUsd: Double
)

data class DashboardUiState(
    val currentExchangeRate: Double = 13500.0,
    val isTodayRateMissing: Boolean = true,
    val rateHistory: List<ExchangeRateEntity> = emptyList(),
    val dailyPriceSnapshotsByDate: Map<String, List<DailyPriceSnapshotItem>> = emptyMap(),
    val todaySalesUsd: Double = 0.0,
    val todaySalesSyp: Double = 0.0,
    val todayInvoicesCount: Int = 0,
    val todayProfitUsd: Double = 0.0,
    val todayProfitSyp: Double = 0.0,
    val todayProfitPercent: Double = 0.0,
    val todayProfitDeltaVsYesterday: Double = 0.0,
    val monthSalesUsd: Double = 0.0,
    val monthSalesSyp: Double = 0.0,
    val monthGrossProfitUsd: Double = 0.0,
    val monthGrossProfitSyp: Double = 0.0,
    val monthExpensesUsd: Double = 0.0,
    val monthExpensesSyp: Double = 0.0,
    val monthLossesUsd: Double = 0.0,
    val monthLossesSyp: Double = 0.0,
    val monthNetProfitUsd: Double = 0.0,
    val monthNetProfitSyp: Double = 0.0,
    val monthProfitPercent: Double = 0.0,
    val monthProfitDeltaVsLastMonth: Double = 0.0,
    val monthWithdrawalsUsd: Double = 0.0,
    val weeklyProfitSummary: PeriodProfitSummary = PeriodProfitSummary(
        periodTitle = "تقرير أرباح وتكلفة الأسبوع",
        dateRangeLabel = "آخر 7 أيام"
    ),
    val monthlyProfitSummary: PeriodProfitSummary = PeriodProfitSummary(
        periodTitle = "تقرير أرباح وتكلفة الشهر",
        dateRangeLabel = "الشهر الحالي"
    ),
    val totalReceivablesUsd: Double = 0.0,
    val totalPayablesUsd: Double = 0.0,
    val chart7Days: List<DailyChartPoint> = emptyList(),
    val chart30Days: List<DailyChartPoint> = emptyList(),
    val bestSelling: List<ProfitAnalyticsRow> = emptyList(),
    val mostProfitable: List<ProfitAnalyticsRow> = emptyList(),
    val stagnantProducts: List<ProductEntity> = emptyList(),
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val stockPreviewProducts: List<ProductEntity> = emptyList(),
    val categoryNameById: Map<String, String> = emptyMap(),
    val workerPerformance: List<WorkerPerformanceRow> = emptyList(),
    val categoryProfitReport: List<ProfitAnalyticsRow> = emptyList(),
    val productProfitReport: List<ProfitAnalyticsRow> = emptyList(),
    val sqliteHealth: SqliteHealthReport? = null,
    val backupLogs: List<BackupLogEntity> = emptyList(),
    val tigrisConnected: Boolean = false,
    val tigrisStatusLabel: String = "غير مفحوص",
    val lastUploadStatusMessage: String? = null,
    val cloudBackups: List<CloudBackupItem> = emptyList(),
    val cloudBackupError: String? = null,
    val driveAuthorized: Boolean = false,
    val driveBackups: List<CloudBackupItem> = emptyList(),
    val driveError: String? = null,
    val localBackupFiles: List<File> = emptyList(),
    val isLoading: Boolean = true
)

sealed interface PendingDriveAction {
    data object Load : PendingDriveAction
    data object Upload : PendingDriveAction
    data class Restore(val item: CloudBackupItem) : PendingDriveAction
    data class Delete(val item: CloudBackupItem) : PendingDriveAction
}

private data class BaseStreams(
    val invoices: List<SalesInvoiceEntity>,
    val items: List<SalesInvoiceItemEntity>,
    val products: List<ProductEntity>,
    val categories: List<CategoryEntity>,
    val rate: ExchangeRateEntity?
)

private data class FinanceStreams(
    val expenses: List<ExpenseEntity>,
    val withdrawals: List<OwnerWithdrawalEntity>,
    val rateHistory: List<ExchangeRateEntity>,
    val priceHistory: List<ProductPriceEntity>,
    val backups: List<BackupLogEntity>,
    val prefs: AppPreferences
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val sqliteHealthChecker: SqliteHealthChecker,
    private val backupManager: BackupManager,
    private val pdfGenerator: PdfInvoiceGenerator,
    private val csvHandler: CsvExcelHandler,
    private val systemDao: SystemDao
) : ViewModel() {

    private val _sqliteHealth = MutableStateFlow<SqliteHealthReport?>(null)
    private val _cloudBackups = MutableStateFlow<List<CloudBackupItem>>(emptyList())
    private val _cloudBackupError = MutableStateFlow<String?>(null)
    private val _tigrisConnected = MutableStateFlow(false)
    private val _tigrisStatusLabel = MutableStateFlow("غير مفحوص")
    private val _lastUploadStatus = MutableStateFlow<String?>(null)
    private val _driveAuthorized = MutableStateFlow(false)
    private val _driveBackups = MutableStateFlow<List<CloudBackupItem>>(emptyList())
    private val _driveError = MutableStateFlow<String?>(null)
    private val _pendingDriveConsent = MutableStateFlow<PendingIntent?>(null)
    val pendingDriveConsent: StateFlow<PendingIntent?> = _pendingDriveConsent.asStateFlow()
    private var queuedDriveAction: PendingDriveAction = PendingDriveAction.Load

    private val _localFiles = MutableStateFlow<List<File>>(emptyList())
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val baseFlow = combine(
        transactionRepository.salesInvoices,
        transactionRepository.allSalesItems,
        inventoryRepository.products,
        inventoryRepository.categories,
        inventoryRepository.latestRate
    ) { invoices, items, products, categories, rate ->
        BaseStreams(invoices, items, products, categories, rate)
    }

    private val financeFlow = combine(
        transactionRepository.expenses,
        transactionRepository.withdrawals,
        combine(inventoryRepository.rateHistory, inventoryRepository.allPriceHistory) { rh, ph -> rh to ph },
        systemDao.observeBackups(),
        preferencesRepository.preferences
    ) { expenses, withdrawals, rateAndPrices, backups, prefs ->
        FinanceStreams(expenses, withdrawals, rateAndPrices.first, rateAndPrices.second, backups, prefs)
    }

    private val tigrisMetaFlow = combine(
        _tigrisConnected,
        _tigrisStatusLabel,
        _lastUploadStatus
    ) { connected, label, uploadMsg ->
        Triple(connected, label, uploadMsg)
    }

    private val driveMetaFlow = combine(
        _driveAuthorized,
        _driveBackups,
        _driveError
    ) { auth, list, err ->
        Triple(auth, list, err)
    }

    private val partyAndHealthFlow = combine(
        transactionRepository.customers,
        transactionRepository.suppliers,
        _sqliteHealth,
        combine(_cloudBackups, _cloudBackupError, _localFiles, tigrisMetaFlow, driveMetaFlow) { cloud, cloudErr, local, tigrisMeta, driveMeta ->
            Triple(Triple(cloud, cloudErr, local), tigrisMeta, driveMeta)
        }
    ) { customers, suppliers, health, backupStreams ->
        Triple(
            customers.sumOf { it.currentBalanceUsd },
            suppliers.sumOf { it.currentBalanceUsd },
            Pair(health, backupStreams)
        )
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        baseFlow,
        financeFlow,
        partyAndHealthFlow
    ) { base, fin, partyHealth ->
        computeDashboardState(base, fin, partyHealth.first, partyHealth.second, partyHealth.third)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

    init {
        refreshSqliteHealthAndBackups()
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun refreshSqliteHealthAndBackups() {
        viewModelScope.launch {
            _sqliteHealth.value = sqliteHealthChecker.runFullHealthCheck()
            _localFiles.value = backupManager.listLocalBackupFiles()
        }
    }

    fun saveTigrisBackendUrl(url: String) {
        viewModelScope.launch {
            preferencesRepository.setTigrisBackendUrl(url)
            _statusMessage.value = "تم حفظ رابط خادم Tigris بنجاح"
            if (url.isNotBlank() && backupManager.isCloudLinked()) {
                loadCloudBackups(showErrorSnackbar = false)
            }
        }
    }

    fun loadCloudBackups(showErrorSnackbar: Boolean = false) {
        viewModelScope.launch {
            if (!backupManager.isCloudLinked()) {
                _cloudBackups.value = emptyList()
                _tigrisConnected.value = false
                _tigrisStatusLabel.value = "بانتظار ربط حساب Google"
                _cloudBackupError.value = "يرجى ربط حساب Google لتفعيل النسخ المشفر إلى Tigris Object Storage."
                if (showErrorSnackbar) _statusMessage.value = _cloudBackupError.value
                return@launch
            }
            val prefs = preferencesRepository.preferences.first()
            if (prefs.tigrisBackendUrl.isBlank()) {
                _cloudBackups.value = emptyList()
                _tigrisConnected.value = false
                _tigrisStatusLabel.value = "رابط الخادم غير مضبوط"
                _cloudBackupError.value = "أدخل رابط خادم النسخ الاحتياطي (Backend API) للاتصال بـ Tigris."
                if (showErrorSnackbar) _statusMessage.value = _cloudBackupError.value
                return@launch
            }
            _isBusy.value = true
            val statusRes = backupManager.checkTigrisStatus()
            val listRes = backupManager.listTigrisBackups()
            statusRes.onSuccess { st ->
                _tigrisConnected.value = st.connected
                _tigrisStatusLabel.value = if (st.connected) "متصل بـ Tigris (${st.bucket})" else "غير متصل"
            }.onFailure {
                _tigrisConnected.value = false
                _tigrisStatusLabel.value = "غير متصل"
            }

            listRes.onSuccess {
                _cloudBackups.value = it
                _cloudBackupError.value = null
                if (statusRes.isFailure) {
                    _tigrisConnected.value = true
                    _tigrisStatusLabel.value = "متصل بـ Tigris (mamo-backups)"
                }
            }.onFailure {
                val msg = BackupManager.mapTigrisErrorMessage(it)
                _tigrisConnected.value = false
                _tigrisStatusLabel.value = "تعذر الاتصال"
                _cloudBackupError.value = msg
                if (showErrorSnackbar) _statusMessage.value = msg
            }
            _isBusy.value = false
        }
    }

    fun updateDailyRate(rate: Double, note: String? = null) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.saveDailyExchangeRate(rate, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تحديث سعر الصرف اليومي بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateRateForDate(dateKey: String, rate: Double, note: String? = null) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.saveDailyExchangeRate(rate, note, user.id, user.name, dateKey = dateKey)
                .onSuccess { _statusMessage.value = "تم تثبيت سعر الصرف ليوم $dateKey بنجاح ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun runLocalBackup() {
        viewModelScope.launch {
            _isBusy.value = true
            val user = authRepository.activeSession.value?.user
            backupManager.createLocalBackup(createdBy = user?.name ?: "ADMIN")
                .onSuccess {
                    _statusMessage.value = "تم حفظ النسخة الاحتياطية المحلية والتحقق من سلامتها ✓"
                    refreshSqliteHealthAndBackups()
                }
                .onFailure { _statusMessage.value = "فشل النسخ المحلي: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun runCloudBackup() {
        viewModelScope.launch {
            _isBusy.value = true
            val user = authRepository.activeSession.value?.user
            backupManager.uploadEncryptedBackupToTigris(createdBy = user?.name ?: "ADMIN")
                .onSuccess {
                    _cloudBackupError.value = null
                    val msg = "تم ضغط وتشفير ورفع النسخة إلى Tigris بنجاح ✓"
                    _lastUploadStatus.value = msg
                    _statusMessage.value = msg
                    refreshSqliteHealthAndBackups()
                    loadCloudBackups(showErrorSnackbar = false)
                }
                .onFailure {
                    val msg = BackupManager.mapTigrisErrorMessage(it)
                    _lastUploadStatus.value = "فشل الرفع: $msg"
                    _cloudBackupError.value = msg
                    _statusMessage.value = msg
                }
            _isBusy.value = false
        }
    }

    fun restoreLocalBackup(file: File) {
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.restoreFromLocalFile(file)
                .onSuccess {
                    _statusMessage.value = "تمت الاستعادة بنجاح، جاري إعادة تشغيل التطبيق..."
                    backupManager.restartAppAfterRestore()
                }
                .onFailure { _statusMessage.value = "فشل الاستعادة: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun restoreFromSafUri(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.restoreFromSafUri(uri)
                .onSuccess {
                    _statusMessage.value = "تمت الاستعادة بنجاح، جاري إعادة تشغيل التطبيق..."
                    backupManager.restartAppAfterRestore()
                }
                .onFailure { _statusMessage.value = "فشل الاستعادة: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun restoreCloudBackup(item: CloudBackupItem) {
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.restoreFromTigrisItem(item)
                .onSuccess {
                    _statusMessage.value = "تمت الاستعادة من Tigris بنجاح، جاري إعادة تشغيل التطبيق..."
                    backupManager.restartAppAfterRestore()
                }
                .onFailure { _statusMessage.value = "فشل الاستعادة من Tigris: ${BackupManager.mapTigrisErrorMessage(it)}" }
            _isBusy.value = false
        }
    }

    fun deleteCloudBackup(item: CloudBackupItem) {
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.deleteTigrisBackup(item)
                .onSuccess {
                    _statusMessage.value = "تم حذف النسخة من Tigris ✓"
                    loadCloudBackups(showErrorSnackbar = false)
                }
                .onFailure {
                    _statusMessage.value = "فشل حذف النسخة: ${BackupManager.mapTigrisErrorMessage(it)}"
                }
            _isBusy.value = false
        }
    }

    fun triggerDriveAction(action: PendingDriveAction, allowConsentPrompt: Boolean = true) {
        viewModelScope.launch {
            if (!backupManager.isCloudLinked()) {
                _driveAuthorized.value = false
                _driveError.value = "يرجى ربط حساب Google أولاً لتشفير ورفع نسخ Google Drive."
                if (allowConsentPrompt) _statusMessage.value = _driveError.value
                return@launch
            }
            queuedDriveAction = action
            _isBusy.value = true
            backupManager.requestGoogleDriveAuth()
                .onSuccess { state ->
                    when (state) {
                        is DriveAuthState.Authorized -> {
                            _driveAuthorized.value = true
                            executeDriveAction(state.accessToken, action)
                        }
                        is DriveAuthState.NeedsConsent -> {
                            if (allowConsentPrompt) {
                                _pendingDriveConsent.value = state.pendingIntent
                            } else {
                                _driveAuthorized.value = false
                            }
                            _isBusy.value = false
                        }
                    }
                }
                .onFailure { err ->
                    _driveAuthorized.value = false
                    _driveError.value = BackupManager.mapTigrisErrorMessage(err)
                    if (allowConsentPrompt) _statusMessage.value = _driveError.value
                    _isBusy.value = false
                }
        }
    }

    fun onDriveConsentResult(accessToken: String?, errorMessage: String?) {
        _pendingDriveConsent.value = null
        if (accessToken.isNullOrBlank()) {
            _driveAuthorized.value = false
            _driveError.value = errorMessage ?: "تم إلغاء منح صلاحية Google Drive"
            _statusMessage.value = _driveError.value
            return
        }
        viewModelScope.launch {
            _driveAuthorized.value = true
            _isBusy.value = true
            executeDriveAction(accessToken, queuedDriveAction)
        }
    }

    private suspend fun executeDriveAction(accessToken: String, action: PendingDriveAction) {
        when (action) {
            PendingDriveAction.Load -> {
                backupManager.listGoogleDriveBackups(accessToken)
                    .onSuccess { list ->
                        _driveBackups.value = list
                        _driveError.value = null
                    }
                    .onFailure { err ->
                        _driveError.value = BackupManager.mapTigrisErrorMessage(err)
                    }
            }
            PendingDriveAction.Upload -> {
                val user = authRepository.activeSession.value?.user
                backupManager.uploadEncryptedBackupToGoogleDrive(
                    accessToken = accessToken,
                    createdBy = user?.name ?: "ADMIN"
                ).onSuccess {
                    _driveError.value = null
                    _statusMessage.value = "تم تشفير ورفع النسخة إلى Google Drive بنجاح ✓"
                    refreshSqliteHealthAndBackups()
                    backupManager.listGoogleDriveBackups(accessToken).onSuccess { _driveBackups.value = it }
                }.onFailure { err ->
                    val msg = BackupManager.mapTigrisErrorMessage(err)
                    _driveError.value = msg
                    _statusMessage.value = msg
                }
            }
            is PendingDriveAction.Restore -> {
                backupManager.restoreFromGoogleDriveItem(accessToken, action.item)
                    .onSuccess {
                        _statusMessage.value = "تمت الاستعادة من Google Drive بنجاح، جاري إعادة التشغيل..."
                        backupManager.restartAppAfterRestore()
                    }
                    .onFailure { err ->
                        _statusMessage.value = "فشل الاستعادة من Google Drive: ${BackupManager.mapTigrisErrorMessage(err)}"
                    }
            }
            is PendingDriveAction.Delete -> {
                backupManager.deleteGoogleDriveBackup(accessToken, action.item)
                    .onSuccess {
                        _statusMessage.value = "تم حذف النسخة من Google Drive ✓"
                        backupManager.listGoogleDriveBackups(accessToken).onSuccess { _driveBackups.value = it }
                    }
                    .onFailure { err ->
                        _statusMessage.value = "فشل الحذف من Google Drive: ${BackupManager.mapTigrisErrorMessage(err)}"
                    }
            }
        }
        _isBusy.value = false
    }

    fun exportReportPdf(title: String, rows: List<ProfitAnalyticsRow>): File {
        val state = uiState.value
        val prefs = preferencesRepository.preferences.let { AppPreferences() }
        return pdfGenerator.generateProfitReportPdf(title, rows, state.currentExchangeRate, prefs)
    }

    fun exportReportCsv(uri: Uri, rows: List<ProfitAnalyticsRow>) {
        viewModelScope.launch {
            csvHandler.exportProfitReportCsv(uri, rows)
                .onSuccess { _statusMessage.value = "تم تصدير التقرير بصيغة Excel/CSV بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    private fun computeDashboardState(
        base: BaseStreams,
        fin: FinanceStreams,
        receivablesUsd: Double,
        payablesUsd: Double,
        healthPair: Pair<SqliteHealthReport?, Triple<Triple<List<CloudBackupItem>, String?, List<File>>, Triple<Boolean, String, String?>, Triple<Boolean, List<CloudBackupItem>, String?>>>
    ): DashboardUiState {
        val now = System.currentTimeMillis()
        val todayKey = NumberFormatter.todayDateKey(now)
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayKey = NumberFormatter.todayDateKey(cal.timeInMillis)

        val currentMonthKey = NumberFormatter.monthKey(now)
        val prevMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val lastMonthKey = NumberFormatter.monthKey(prevMonthCal.timeInMillis)

        val latestRate = fin.rateHistory.firstOrNull { it.dateKey == todayKey }?.usdToSypRate
            ?: base.rate?.usdToSypRate
            ?: 13500.0
        val isTodayMissing = fin.rateHistory.none { it.dateKey == todayKey }
        val rateByDate = AccountingAnalyticsCalculator.buildRateLookupByDate(fin.rateHistory, latestRate)

        val activeInvoices = base.invoices.filter { !it.isCancelled && !it.isDeleted }
        val todayInvoices = activeInvoices.filter { NumberFormatter.todayDateKey(it.createdAt) == todayKey }
        val yesterdayInvoices = activeInvoices.filter { NumberFormatter.todayDateKey(it.createdAt) == yesterdayKey }
        val monthInvoices = activeInvoices.filter { NumberFormatter.monthKey(it.createdAt) == currentMonthKey }
        val lastMonthInvoices = activeInvoices.filter { NumberFormatter.monthKey(it.createdAt) == lastMonthKey }

        val todaySales = todayInvoices.sumOf { it.totalUsd }
        val todaySalesSyp = todayInvoices.sumOf {
            it.totalUsd * AccountingAnalyticsCalculator.effectiveInvoiceRate(it, rateByDate, latestRate)
        }
        val todayCost = todayInvoices.sumOf { it.totalCostUsd }
        val todayProfit = todayInvoices.sumOf { it.totalProfitUsd }
        val todayProfitSyp = todayInvoices.sumOf {
            it.totalProfitUsd * AccountingAnalyticsCalculator.effectiveInvoiceRate(it, rateByDate, latestRate)
        }
        val todayPct = if (todayCost > 0.0) (todayProfit / todayCost) * 100.0 else 0.0
        val yesterdayProfit = yesterdayInvoices.sumOf { it.totalProfitUsd }

        val monthSales = monthInvoices.sumOf { it.totalUsd }
        val monthSalesSyp = monthInvoices.sumOf {
            it.totalUsd * AccountingAnalyticsCalculator.effectiveInvoiceRate(it, rateByDate, latestRate)
        }
        val monthCost = monthInvoices.sumOf { it.totalCostUsd }
        val monthGross = monthInvoices.sumOf { it.totalProfitUsd }
        val monthGrossSyp = monthInvoices.sumOf {
            it.totalProfitUsd * AccountingAnalyticsCalculator.effectiveInvoiceRate(it, rateByDate, latestRate)
        }

        val monthExpensesList = fin.expenses.filter { NumberFormatter.monthKey(it.expenseDateAt) == currentMonthKey }
        val monthOpExpensesList = monthExpensesList.filter { !it.isOperatingLoss }
        val monthLossList = monthExpensesList.filter { it.isOperatingLoss }
        val monthOpExpenses = monthOpExpensesList.sumOf { it.amountUsd }
        val monthOpExpensesSyp = monthOpExpensesList.sumOf {
            AccountingAnalyticsCalculator.effectiveExpenseSyp(it, rateByDate, latestRate)
        }
        val monthLosses = monthLossList.sumOf { it.amountUsd }
        val monthLossesSyp = monthLossList.sumOf {
            AccountingAnalyticsCalculator.effectiveExpenseSyp(it, rateByDate, latestRate)
        }
        val monthNet = ProfitEngine.calculateMonthlyNetProfit(monthGross, monthOpExpenses, monthLosses)
        val monthNetSyp = monthGrossSyp - monthOpExpensesSyp - monthLossesSyp
        val monthPct = if (monthCost > 0.0) (monthNet / monthCost) * 100.0 else 0.0
        val lastMonthProfit = lastMonthInvoices.sumOf { it.totalProfitUsd }
        val monthWithdrawals = fin.withdrawals
            .filter { NumberFormatter.monthKey(it.withdrawalDateAt) == currentMonthKey }
            .sumOf { it.amountUsd }

        // 7-day and 30-day charts
        val dayFmt = SimpleDateFormat("MM/dd", Locale.US)
        val invoicesByDate = activeInvoices.groupBy { NumberFormatter.todayDateKey(it.createdAt) }
        val chart30 = (29 downTo 0).map { daysAgo ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val dk = NumberFormatter.todayDateKey(c.timeInMillis)
            val list = invoicesByDate[dk].orEmpty()
            DailyChartPoint(
                dateKey = dk,
                label = dayFmt.format(Date(c.timeInMillis)),
                salesUsd = list.sumOf { it.totalUsd },
                profitUsd = list.sumOf { it.totalProfitUsd }
            )
        }
        val chart7 = chart30.takeLast(7)

        // Product & Category Profit Analytics
        val validInvoiceIds = activeInvoices.map { it.id }.toSet()
        val validItems = base.items.filter { it.invoiceId in validInvoiceIds }
        val prodMap = base.products.associateBy { it.id }
        val catMap = base.categories.associateBy { it.id }
        val mode = fin.prefs.profitFormulaMode

        val productRows = validItems.groupBy { it.productId }.map { (pid, lines) ->
            val p = prodMap[pid]
            val catName = p?.let { catMap[it.categoryId]?.name } ?: "عام"
            val qty = lines.sumOf { it.quantity }
            val rev = lines.sumOf { it.lineTotalUsd }
            val cost = lines.sumOf { it.unitCostUsd * it.quantity }
            val profit = lines.sumOf { it.lineProfitUsd }
            val pct = when (mode) {
                ProfitFormulaMode.MARKUP_ON_COST -> if (cost > 0) (profit / cost) * 100.0 else 0.0
                ProfitFormulaMode.MARGIN_ON_SALE -> if (rev > 0) (profit / rev) * 100.0 else 0.0
            }
            ProfitAnalyticsRow(
                key = pid,
                title = p?.name ?: lines.firstOrNull()?.productName.orEmpty(),
                subtitle = catName,
                soldQty = qty,
                revenueUsd = rev,
                costUsd = cost,
                profitUsd = profit,
                marginPercent = pct
            )
        }

        val categoryRows = validItems.groupBy { item ->
            prodMap[item.productId]?.categoryId ?: "other"
        }.map { (cid, lines) ->
            val catName = catMap[cid]?.name ?: "أخرى"
            val qty = lines.sumOf { it.quantity }
            val rev = lines.sumOf { it.lineTotalUsd }
            val cost = lines.sumOf { it.unitCostUsd * it.quantity }
            val profit = lines.sumOf { it.lineProfitUsd }
            val pct = if (cost > 0) (profit / cost) * 100.0 else 0.0
            ProfitAnalyticsRow(
                key = cid,
                title = catName,
                subtitle = "${lines.map { it.productId }.distinct().size} صنف",
                soldQty = qty,
                revenueUsd = rev,
                costUsd = cost,
                profitUsd = profit,
                marginPercent = pct
            )
        }.sortedByDescending { it.profitUsd }

        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val stagnant = base.products.filter { p ->
            p.quantity > 0.0 && ((p.lastSoldAt == null && (now - p.createdAt) > thirtyDaysMs) ||
                (p.lastSoldAt != null && (now - p.lastSoldAt) > thirtyDaysMs))
        }
        val lowStock = base.products.filter { it.quantity <= it.minAlertQuantity }
        val stockPreview = base.products
            .sortedWith(compareBy<ProductEntity> { it.quantity > it.minAlertQuantity }.thenBy { it.quantity })
            .take(4)
        val catNames = catMap.mapValues { it.value.name }

        // Per-Seller Profit (USD & per-invoice frozen SYP)
        val workersPerf = AccountingAnalyticsCalculator.calculateSellerProfitRows(
            activeInvoices = activeInvoices,
            activeItems = validItems,
            rateByDate = rateByDate,
            fallbackRate = latestRate,
            formulaMode = mode
        )

        // Weekly (last 7 days) & Monthly Profit + Cost Summaries (isolated per day's rate)
        val weekKeys = AccountingAnalyticsCalculator.lastSevenDaysKeys(now)
        val weekStartKey = weekKeys.minOrNull() ?: todayKey
        val weekInvoices = activeInvoices.filter { NumberFormatter.todayDateKey(it.createdAt) in weekKeys }
        val weekExpenses = fin.expenses.filter { NumberFormatter.todayDateKey(it.expenseDateAt) in weekKeys }
        val weeklySummary = AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "تقرير أرباح وتكلفة الأسبوع",
            dateRangeLabel = "من $weekStartKey إلى $todayKey",
            invoicesInPeriod = weekInvoices,
            itemsForPeriodInvoices = validItems,
            expensesInPeriod = weekExpenses,
            rateByDate = rateByDate,
            fallbackRate = latestRate,
            formulaMode = mode
        )

        val monthlySummary = AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "تقرير أرباح وتكلفة الشهر",
            dateRangeLabel = "شهر $currentMonthKey",
            invoicesInPeriod = monthInvoices,
            itemsForPeriodInvoices = validItems,
            expensesInPeriod = monthExpensesList,
            rateByDate = rateByDate,
            fallbackRate = latestRate,
            formulaMode = mode
        )

        // Isolated per-date product price snapshots
        val priceSnapshotsByDate = fin.priceHistory
            .groupBy { NumberFormatter.todayDateKey(it.createdAt) }
            .mapValues { (dk, entries) ->
                val dayRate = rateByDate[dk] ?: entries.firstOrNull()?.exchangeRateAtChange ?: latestRate
                entries.groupBy { it.productId }.values.mapNotNull { productEntries ->
                    val latestForProductOnDay = productEntries.maxByOrNull { it.createdAt } ?: return@mapNotNull null
                    val effectiveRate = latestForProductOnDay.exchangeRateAtChange.takeIf { it > 0.0 } ?: dayRate
                    val retailCurr = CurrencyCode.fromCode(latestForProductOnDay.retailCurrency)
                    val retailUsd = CurrencyConverter.toUsd(latestForProductOnDay.retailPrice, retailCurr, effectiveRate)
                    val retailSyp = CurrencyConverter.fromUsd(retailUsd, CurrencyCode.SYP, effectiveRate)
                    DailyPriceSnapshotItem(
                        productId = latestForProductOnDay.productId,
                        productName = prodMap[latestForProductOnDay.productId]?.name ?: "صنف",
                        dateKey = dk,
                        exchangeRate = effectiveRate,
                        purchasePrice = latestForProductOnDay.purchasePrice,
                        purchaseCurrency = latestForProductOnDay.purchaseCurrency,
                        wholesalePrice = latestForProductOnDay.wholesalePrice,
                        wholesaleCurrency = latestForProductOnDay.wholesaleCurrency,
                        retailPrice = latestForProductOnDay.retailPrice,
                        retailCurrency = latestForProductOnDay.retailCurrency,
                        retailPriceUsd = retailUsd,
                        retailPriceSyp = retailSyp,
                        reason = latestForProductOnDay.reason,
                        timestamp = latestForProductOnDay.createdAt
                    )
                }
            }

        val backupsTuple = healthPair.second.first
        val tigrisMeta = healthPair.second.second
        val driveMeta = healthPair.second.third
        return DashboardUiState(
            currentExchangeRate = latestRate,
            isTodayRateMissing = isTodayMissing,
            rateHistory = fin.rateHistory,
            dailyPriceSnapshotsByDate = priceSnapshotsByDate,
            todaySalesUsd = todaySales,
            todaySalesSyp = todaySalesSyp,
            todayInvoicesCount = todayInvoices.size,
            todayProfitUsd = todayProfit,
            todayProfitSyp = todayProfitSyp,
            todayProfitPercent = todayPct,
            todayProfitDeltaVsYesterday = todayProfit - yesterdayProfit,
            monthSalesUsd = monthSales,
            monthSalesSyp = monthSalesSyp,
            monthGrossProfitUsd = monthGross,
            monthGrossProfitSyp = monthGrossSyp,
            monthExpensesUsd = monthOpExpenses,
            monthExpensesSyp = monthOpExpensesSyp,
            monthLossesUsd = monthLosses,
            monthLossesSyp = monthLossesSyp,
            monthNetProfitUsd = monthNet,
            monthNetProfitSyp = monthNetSyp,
            monthProfitPercent = monthPct,
            monthProfitDeltaVsLastMonth = monthNet - lastMonthProfit,
            monthWithdrawalsUsd = monthWithdrawals,
            weeklyProfitSummary = weeklySummary,
            monthlyProfitSummary = monthlySummary,
            totalReceivablesUsd = receivablesUsd,
            totalPayablesUsd = payablesUsd,
            chart7Days = chart7,
            chart30Days = chart30,
            bestSelling = productRows.sortedByDescending { it.soldQty }.take(10),
            mostProfitable = productRows.sortedByDescending { it.profitUsd }.take(10),
            stagnantProducts = stagnant,
            lowStockProducts = lowStock,
            stockPreviewProducts = stockPreview,
            categoryNameById = catNames,
            workerPerformance = workersPerf,
            categoryProfitReport = categoryRows,
            productProfitReport = productRows.sortedByDescending { it.profitUsd },
            sqliteHealth = healthPair.first,
            backupLogs = fin.backups,
            tigrisConnected = tigrisMeta.first,
            tigrisStatusLabel = tigrisMeta.second,
            lastUploadStatusMessage = tigrisMeta.third,
            cloudBackups = backupsTuple.first,
            cloudBackupError = backupsTuple.second,
            driveAuthorized = driveMeta.first,
            driveBackups = driveMeta.second,
            driveError = driveMeta.third,
            localBackupFiles = backupsTuple.third,
            isLoading = false
        )
    }
}
