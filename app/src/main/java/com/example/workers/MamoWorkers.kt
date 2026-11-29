package com.example.workers

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.backup.BackupManager
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.NotificationEntity
import com.example.data.preferences.PreferencesRepository
import com.example.domain.engine.NumberFormatter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val backupManager: BackupManager,
    private val preferencesRepository: PreferencesRepository,
    private val systemDao: SystemDao
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = preferencesRepository.preferences.first()
        if (!prefs.autoBackupEnabled) return Result.success()

        val localResult = backupManager.createLocalBackup(backupType = "AUTO_LOCAL", createdBy = "WORK_MANAGER")
        val canSyncTigris = backupManager.isCloudLinked() &&
            prefs.tigrisBackendUrl.isNotBlank() &&
            backupManager.isInternetAvailable()

        val cloudResult = if (canSyncTigris) {
            backupManager.uploadEncryptedBackupToTigris(backupType = "AUTO_TIGRIS", createdBy = "WORK_MANAGER")
        } else {
            if (backupManager.isCloudLinked() && prefs.tigrisBackendUrl.isNotBlank()) {
                preferencesRepository.setPendingCloudBackup(true)
            }
            null
        }

        val driveSynced = if (backupManager.isCloudLinked() && backupManager.isInternetAvailable()) {
            val authState = backupManager.requestGoogleDriveAuth().getOrNull()
            if (authState is com.example.data.backup.DriveAuthState.Authorized) {
                backupManager.uploadEncryptedBackupToGoogleDrive(
                    accessToken = authState.accessToken,
                    backupType = "AUTO_DRIVE",
                    createdBy = "WORK_MANAGER"
                ).isSuccess
            } else {
                false
            }
        } else {
            false
        }

        if (localResult.isSuccess) {
            val msg = when {
                cloudResult?.isSuccess == true && driveSynced ->
                    "تم حفظ نسخة محلية ونسختين مشفرتين على Render و Google Drive بنجاح."
                cloudResult?.isSuccess == true ->
                    "تم حفظ نسخة محلية وسحابية مشفرة على Render بنجاح."
                driveSynced ->
                    "تم حفظ نسخة محلية وسحابية مشفرة على Google Drive بنجاح."
                else ->
                    "تم حفظ نسخة احتياطية محلية بنجاح."
            }
            systemDao.insertNotification(
                NotificationEntity(
                    title = "نسخ احتياطي تلقائي",
                    message = msg,
                    type = "BACKUP"
                )
            )
            return Result.success()
        }
        return Result.retry()
    }
}

@HiltWorker
class DailyCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val exchangeRateDao: ExchangeRateDao,
    private val inventoryDao: InventoryDao,
    private val systemDao: SystemDao
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val today = NumberFormatter.todayDateKey()
        val todayRate = exchangeRateDao.getRateForDate(today)
        if (todayRate == null) {
            val msg = "لم يتم تحديد سعر صرف الدولار اليوم ($today). يرجى تحديثه من الشاشة الرئيسية."
            systemDao.insertNotification(
                NotificationEntity(
                    title = "تنبيه سعر الصرف اليومي",
                    message = msg,
                    type = "EXCHANGE_RATE"
                )
            )
            postSystemNotification(applicationContext, 1001, "تنبيه سعر الصرف اليومي", msg)
        }

        val lowProducts = inventoryDao.getProductsOnce().filter { it.quantity <= it.minAlertQuantity }
        if (lowProducts.isNotEmpty()) {
            val msg = "يوجد ${lowProducts.size} أصناف وصلت لحد التنبيه أو نفدت من المخزون."
            systemDao.insertNotification(
                NotificationEntity(
                    title = "تنبيه المخزون المنخفض",
                    message = msg,
                    type = "LOW_STOCK"
                )
            )
            postSystemNotification(applicationContext, 1002, "تنبيه المخزون المنخفض", msg)
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "mamo_alerts_channel"

        fun postSystemNotification(context: Context, id: Int, title: String, message: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تنبيهات متجر خردوات المامو",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                context.getSystemService(NotificationManager::class.java)
                    ?.createNotificationChannel(channel)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(id, notif)
        }
    }
}

object WorkScheduler {
    fun schedulePeriodicJobs(context: Context) {
        val wm = WorkManager.getInstance(context)

        val backupRequest = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            "mamo_auto_backup",
            ExistingPeriodicWorkPolicy.KEEP,
            backupRequest
        )

        val dailyCheckRequest = PeriodicWorkRequestBuilder<DailyCheckWorker>(12, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            "mamo_daily_checks",
            ExistingPeriodicWorkPolicy.KEEP,
            dailyCheckRequest
        )
    }
}
