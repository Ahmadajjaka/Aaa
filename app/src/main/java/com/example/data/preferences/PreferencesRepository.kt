package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.ProfitFormulaMode
import com.example.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.mamoDataStore by preferencesDataStore(name = "mamo_preferences")

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val digitStyle: DigitStyle = DigitStyle.ENGLISH,
    val profitFormulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST,
    val displayCurrency: CurrencyCode = CurrencyCode.USD,
    val storeName: String = "متجر خردوات المامو",
    val storeSubtitle: String = "إدارة أحمد نوار المامو",
    val storePhone: String = "",
    val storeAddress: String = "حلب - الميسر - مقابل شارع السلطان",
    val invoiceFooter: String = "نشكركم على ثقتكم بمتجر خردوات المامو",
    val printerType: PrinterConnectionType = PrinterConnectionType.BLUETOOTH,
    val printerAddress: String = "",
    val printerName: String = "",
    val printerPaperWidth: PaperWidthMm = PaperWidthMm.MM_80,
    val autoBackupEnabled: Boolean = true,
    val autoBackupHour: Int = 22,
    val backupRetentionCount: Int = 7,
    val safBackupTreeUri: String = "",
    val sqlCipherEnabled: Boolean = false,
    val tigrisBackendUrl: String = BuildConfig.TIGRIS_BACKEND_URL,
    val lastUploadedBackupSha256: String = "",
    val pendingCloudBackup: Boolean = false
)

@Singleton
class PreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DIGIT_STYLE = stringPreferencesKey("digit_style")
        val PROFIT_FORMULA = stringPreferencesKey("profit_formula")
        val DISPLAY_CURRENCY = stringPreferencesKey("display_currency")
        val STORE_NAME = stringPreferencesKey("store_name")
        val STORE_SUBTITLE = stringPreferencesKey("store_subtitle")
        val STORE_PHONE = stringPreferencesKey("store_phone")
        val STORE_ADDRESS = stringPreferencesKey("store_address")
        val INVOICE_FOOTER = stringPreferencesKey("invoice_footer")
        val PRINTER_TYPE = stringPreferencesKey("printer_type")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_PAPER_MM = intPreferencesKey("printer_paper_mm")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_HOUR = intPreferencesKey("auto_backup_hour")
        val BACKUP_RETENTION = intPreferencesKey("backup_retention")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val SQLCIPHER_ENABLED = booleanPreferencesKey("sqlcipher_enabled")
        val TIGRIS_BACKEND_URL = stringPreferencesKey("tigris_backend_url")
        val LAST_UPLOADED_SHA256 = stringPreferencesKey("last_uploaded_backup_sha256")
        val PENDING_CLOUD_BACKUP = booleanPreferencesKey("pending_cloud_backup")
    }

    val preferences: Flow<AppPreferences> = context.mamoDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name)
            }.getOrDefault(ThemeMode.LIGHT),
            digitStyle = runCatching {
                DigitStyle.valueOf(prefs[Keys.DIGIT_STYLE] ?: DigitStyle.ENGLISH.name)
            }.getOrDefault(DigitStyle.ENGLISH),
            profitFormulaMode = runCatching {
                ProfitFormulaMode.valueOf(prefs[Keys.PROFIT_FORMULA] ?: ProfitFormulaMode.MARKUP_ON_COST.name)
            }.getOrDefault(ProfitFormulaMode.MARKUP_ON_COST),
            displayCurrency = CurrencyCode.fromCode(prefs[Keys.DISPLAY_CURRENCY] ?: "USD"),
            storeName = prefs[Keys.STORE_NAME] ?: "متجر خردوات المامو",
            storeSubtitle = prefs[Keys.STORE_SUBTITLE] ?: "إدارة أحمد نوار المامو",
            storePhone = prefs[Keys.STORE_PHONE] ?: "",
            storeAddress = prefs[Keys.STORE_ADDRESS] ?: "حلب - الميسر - مقابل شارع السلطان",
            invoiceFooter = prefs[Keys.INVOICE_FOOTER] ?: "نشكركم على ثقتكم بمتجر خردوات المامو",
            printerType = runCatching {
                PrinterConnectionType.valueOf(prefs[Keys.PRINTER_TYPE] ?: PrinterConnectionType.BLUETOOTH.name)
            }.getOrDefault(PrinterConnectionType.BLUETOOTH),
            printerAddress = prefs[Keys.PRINTER_ADDRESS] ?: "",
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            printerPaperWidth = if ((prefs[Keys.PRINTER_PAPER_MM] ?: 80) == 58) PaperWidthMm.MM_58 else PaperWidthMm.MM_80,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            autoBackupHour = prefs[Keys.AUTO_BACKUP_HOUR] ?: 22,
            backupRetentionCount = prefs[Keys.BACKUP_RETENTION] ?: 7,
            safBackupTreeUri = prefs[Keys.SAF_TREE_URI] ?: "",
            sqlCipherEnabled = prefs[Keys.SQLCIPHER_ENABLED] ?: false,
            tigrisBackendUrl = (prefs[Keys.TIGRIS_BACKEND_URL] ?: BuildConfig.TIGRIS_BACKEND_URL).trim(),
            lastUploadedBackupSha256 = prefs[Keys.LAST_UPLOADED_SHA256] ?: "",
            pendingCloudBackup = prefs[Keys.PENDING_CLOUD_BACKUP] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.mamoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDigitStyle(style: DigitStyle) {
        context.mamoDataStore.edit { it[Keys.DIGIT_STYLE] = style.name }
    }

    suspend fun setProfitFormulaMode(mode: ProfitFormulaMode) {
        context.mamoDataStore.edit { it[Keys.PROFIT_FORMULA] = mode.name }
    }

    suspend fun setDisplayCurrency(currency: CurrencyCode) {
        context.mamoDataStore.edit { it[Keys.DISPLAY_CURRENCY] = currency.code }
    }

    suspend fun updateStoreProfile(name: String, subtitle: String, phone: String, address: String, footer: String) {
        context.mamoDataStore.edit {
            it[Keys.STORE_NAME] = name.ifBlank { "متجر خردوات المامو" }
            it[Keys.STORE_SUBTITLE] = subtitle.ifBlank { "بإدارة أحمد نوار المامو" }
            it[Keys.STORE_PHONE] = phone
            it[Keys.STORE_ADDRESS] = address
            it[Keys.INVOICE_FOOTER] = footer
        }
    }

    suspend fun updatePrinterConfig(
        type: PrinterConnectionType,
        address: String,
        name: String,
        paperWidth: PaperWidthMm
    ) {
        context.mamoDataStore.edit {
            it[Keys.PRINTER_TYPE] = type.name
            it[Keys.PRINTER_ADDRESS] = address
            it[Keys.PRINTER_NAME] = name
            it[Keys.PRINTER_PAPER_MM] = paperWidth.mm
        }
    }

    suspend fun updateBackupSettings(
        autoEnabled: Boolean,
        hour: Int,
        retention: Int
    ) {
        context.mamoDataStore.edit {
            it[Keys.AUTO_BACKUP_ENABLED] = autoEnabled
            it[Keys.AUTO_BACKUP_HOUR] = hour.coerceIn(0, 23)
            it[Keys.BACKUP_RETENTION] = retention.coerceIn(3, 30)
        }
    }

    suspend fun setSafBackupTreeUri(uriString: String) {
        context.mamoDataStore.edit { it[Keys.SAF_TREE_URI] = uriString }
    }

    suspend fun setSqlCipherEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { it[Keys.SQLCIPHER_ENABLED] = enabled }
    }

    suspend fun setTigrisBackendUrl(url: String) {
        context.mamoDataStore.edit { it[Keys.TIGRIS_BACKEND_URL] = url.trim().trimEnd('/') }
    }

    suspend fun markCloudUploadCompleted(sha256: String) {
        context.mamoDataStore.edit {
            it[Keys.LAST_UPLOADED_SHA256] = sha256
            it[Keys.PENDING_CLOUD_BACKUP] = false
        }
    }

    suspend fun setPendingCloudBackup(pending: Boolean) {
        context.mamoDataStore.edit { it[Keys.PENDING_CLOUD_BACKUP] = pending }
    }
}
