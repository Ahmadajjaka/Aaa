package com.example.data.backup

import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.sqlite.db.SimpleSQLiteQuery
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.SettingEntity
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.TableCountItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SqliteHealthChecker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MamoDatabase,
    private val systemDao: SystemDao
) {
    suspend fun runFullHealthCheck(): SqliteHealthReport = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var rwProbeOk = false
        var integrityMsg = "غير معروف"
        var integrityOk = false

        try {
            // 1. Real read/write probe into SQLite
            val probeValue = "ok_$now"
            systemDao.upsertSetting(
                SettingEntity(
                    id = "sqlite_health_probe",
                    settingKey = "_sqlite_health_probe",
                    settingValue = probeValue,
                    updatedAt = now
                )
            )
            val readBack = systemDao.getSetting("_sqlite_health_probe")?.settingValue
            rwProbeOk = (readBack == probeValue)

            // 2. Real PRAGMA integrity_check
            val pragmaRes = systemDao.runRawStringQuery(SimpleSQLiteQuery("PRAGMA integrity_check"))
            integrityMsg = pragmaRes ?: "error"
            integrityOk = integrityMsg.equals("ok", ignoreCase = true)
        } catch (e: Exception) {
            integrityMsg = e.localizedMessage ?: "فشل فحص قاعدة البيانات"
            integrityOk = false
        }

        // 3. Real table row counts from SQLite
        val counts = listOf(
            TableCountItem("products", "الأصناف", runCatching { systemDao.countProducts() }.getOrDefault(0L)),
            TableCountItem("customers", "العملاء", runCatching { systemDao.countCustomers() }.getOrDefault(0L)),
            TableCountItem("suppliers", "الموردون", runCatching { systemDao.countSuppliers() }.getOrDefault(0L)),
            TableCountItem("sales_invoices", "فواتير البيع", runCatching { systemDao.countSalesInvoices() }.getOrDefault(0L)),
            TableCountItem("purchase_invoices", "فواتير الشراء", runCatching { systemDao.countPurchaseInvoices() }.getOrDefault(0L)),
            TableCountItem("stock_movements", "حركات المخزون", runCatching { systemDao.countStockMovements() }.getOrDefault(0L)),
            TableCountItem("debts", "الديون", runCatching { systemDao.countDebts() }.getOrDefault(0L)),
            TableCountItem("notifications", "الإشعارات", runCatching { systemDao.countNotifications() }.getOrDefault(0L)),
            TableCountItem("expenses", "المصاريف", runCatching { systemDao.countExpenses() }.getOrDefault(0L))
        )
        val totalRecords = counts.sumOf { it.rowCount }

        // 4. Real DB file size (.db + -wal + -shm)
        val dbFile = context.getDatabasePath(MamoDatabase.DB_NAME)
        val walFile = File("${dbFile.absolutePath}-wal")
        val shmFile = File("${dbFile.absolutePath}-shm")
        val totalBytes = listOf(dbFile, walFile, shmFile)
            .filter { it.exists() }
            .sumOf { it.length() }
        val dbSizeMb = totalBytes.toDouble() / (1024.0 * 1024.0)

        // 5. Real device free storage
        val freeBytes = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(0L)
        val freeStorageMb = freeBytes.toDouble() / (1024.0 * 1024.0)

        // 6. Last backup timestamps
        val lastLocal = runCatching { systemDao.getLastSuccessfulLocalBackup() }.getOrNull()
        val lastCloud = runCatching { systemDao.getLastSuccessfulCloudBackup() }.getOrNull()

        val latestBackupTime = maxOf(lastLocal?.createdAt ?: 0L, lastCloud?.createdAt ?: 0L)
        val overdueThresholdMs = 48L * 60L * 60L * 1000L
        val overdue = latestBackupTime == 0L || (now - latestBackupTime) > overdueThresholdMs

        SqliteHealthReport(
            isHealthy = rwProbeOk && integrityOk && db.isOpen,
            integrityMessage = if (rwProbeOk && integrityOk) "متصل وسليم (WAL + FK)" else integrityMsg,
            readWriteProbePassed = rwProbeOk,
            dbSizeMb = dbSizeMb,
            freeStorageMb = freeStorageMb,
            tableCounts = counts,
            totalRecords = totalRecords,
            lastLocalBackupAt = lastLocal?.createdAt,
            lastLocalBackupSizeBytes = lastLocal?.sizeBytes,
            lastLocalBackupStatus = lastLocal?.status,
            lastCloudBackupAt = lastCloud?.createdAt,
            lastCloudBackupSizeBytes = lastCloud?.sizeBytes,
            lastCloudBackupStatus = lastCloud?.status,
            backupOverdueWarning = overdue,
            checkedAt = now
        )
    }
}
