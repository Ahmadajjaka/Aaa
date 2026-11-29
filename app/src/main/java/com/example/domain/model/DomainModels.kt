package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CurrencyCode(val code: String, val symbolAr: String, val symbolEn: String) {
    USD("USD", "$", "$"),
    SYP("SYP", "ل.س", "SYP");

    companion object {
        fun fromCode(code: String?): CurrencyCode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: USD
    }
}

@Serializable
enum class UserRole {
    ADMIN, WORKER
}

@Serializable
data class WorkerPermissions(
    val canCreateSale: Boolean = true,
    val canViewCostPrice: Boolean = false,
    val canViewProfits: Boolean = false,
    val canEditPrices: Boolean = false,
    val canCancelInvoice: Boolean = false,
    val canViewReports: Boolean = false
) {
    companion object {
        val ADMIN_ALL = WorkerPermissions(
            canCreateSale = true,
            canViewCostPrice = true,
            canViewProfits = true,
            canEditPrices = true,
            canCancelInvoice = true,
            canViewReports = true
        )
        val DEFAULT_WORKER = WorkerPermissions()
    }
}

enum class ProfitFormulaMode {
    MARKUP_ON_COST, // (profit / cost) * 100  — Default confirmed by user
    MARGIN_ON_SALE  // (profit / sell) * 100
}

enum class DigitStyle {
    ENGLISH, // 1,234.50 — Default confirmed by user
    ARABIC   // ١٬٢٣٤٫٥٠
}

enum class SalePriceMode {
    RETAIL, WHOLESALE
}

enum class PaymentMethodType {
    CASH, CREDIT, PARTIAL
}

enum class StockStatus {
    AVAILABLE, LOW, OUT_OF_STOCK
}

enum class PrinterConnectionType {
    BLUETOOTH, USB, WIFI, ANDROID_PRINT
}

enum class PaperWidthMm(val mm: Int, val pixelWidth: Int) {
    MM_58(58, 384),
    MM_80(80, 576)
}

data class SaleCartItem(
    val productId: String,
    val productName: String,
    val sku: String,
    val unitName: String,
    val quantity: Double,
    val availableQuantity: Double,
    val unitPrice: Double,
    val priceCurrency: CurrencyCode,
    val costPriceInUsd: Double,
    val costPriceOriginal: Double,
    val costCurrency: CurrencyCode,
    val isWholesale: Boolean,
    val discountAmount: Double = 0.0
)

data class TableCountItem(
    val tableName: String,
    val arabicLabel: String,
    val rowCount: Long
)

data class SqliteHealthReport(
    val isHealthy: Boolean,
    val integrityMessage: String,
    val readWriteProbePassed: Boolean,
    val dbSizeMb: Double,
    val freeStorageMb: Double,
    val tableCounts: List<TableCountItem>,
    val totalRecords: Long,
    val lastLocalBackupAt: Long?,
    val lastLocalBackupSizeBytes: Long?,
    val lastLocalBackupStatus: String?,
    val lastCloudBackupAt: Long?,
    val lastCloudBackupSizeBytes: Long?,
    val lastCloudBackupStatus: String?,
    val backupOverdueWarning: Boolean,
    val checkedAt: Long
)

data class ProfitAnalyticsRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val soldQty: Double,
    val revenueUsd: Double,
    val costUsd: Double,
    val profitUsd: Double,
    val marginPercent: Double
)

data class WorkerPerformanceRow(
    val userId: String,
    val userName: String,
    val invoiceCount: Int,
    val soldQuantity: Double = 0.0,
    val totalSalesUsd: Double,
    val totalSalesSyp: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val totalCostSyp: Double = 0.0,
    val totalProfitUsd: Double,
    val totalProfitSyp: Double = 0.0,
    val marginPercent: Double = 0.0
)

data class DailyPeriodBreakdown(
    val dateKey: String,
    val exchangeRateForDay: Double,
    val invoiceCount: Int,
    val soldQuantity: Double,
    val salesUsd: Double,
    val salesSyp: Double,
    val costUsd: Double,
    val costSyp: Double,
    val profitUsd: Double,
    val profitSyp: Double
)

data class PeriodProfitSummary(
    val periodTitle: String,
    val dateRangeLabel: String,
    val invoiceCount: Int = 0,
    val totalSoldQuantity: Double = 0.0,
    val totalSalesUsd: Double = 0.0,
    val totalSalesSyp: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val totalCostSyp: Double = 0.0,
    val grossProfitUsd: Double = 0.0,
    val grossProfitSyp: Double = 0.0,
    val operatingExpensesUsd: Double = 0.0,
    val operatingExpensesSyp: Double = 0.0,
    val lossesUsd: Double = 0.0,
    val lossesSyp: Double = 0.0,
    val netProfitUsd: Double = 0.0,
    val netProfitSyp: Double = 0.0,
    val marginPercent: Double = 0.0,
    val dailyBreakdown: List<DailyPeriodBreakdown> = emptyList(),
    val sellerBreakdown: List<WorkerPerformanceRow> = emptyList()
)

data class DailyPriceSnapshotItem(
    val productId: String,
    val productName: String,
    val dateKey: String,
    val exchangeRate: Double,
    val purchasePrice: Double,
    val purchaseCurrency: String,
    val wholesalePrice: Double,
    val wholesaleCurrency: String,
    val retailPrice: Double,
    val retailCurrency: String,
    val retailPriceUsd: Double,
    val retailPriceSyp: Double,
    val reason: String,
    val timestamp: Long
)
