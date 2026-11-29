package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.SettingEntity
import com.example.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE isDeleted = 0 ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, name ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE isDeleted = 0 AND isActive = 1 ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, name ASC")
    fun observeActiveUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE role = 'ADMIN' AND isDeleted = 0 LIMIT 1")
    suspend fun getAdminUser(): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND isDeleted = 0")
    suspend fun countAdmins(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("UPDATE users SET isActive = :active, updatedAt = :updatedAt WHERE id = :id AND role != 'ADMIN'")
    suspend fun setWorkerActive(id: String, active: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE users SET isDeleted = 1, isActive = 0, updatedAt = :updatedAt WHERE id = :id AND role != 'ADMIN'")
    suspend fun softDeleteWorker(id: String, updatedAt: Long = System.currentTimeMillis())
}

@Dao
interface SystemDao {
    // Settings
    @Query("SELECT * FROM settings WHERE isDeleted = 0")
    fun observeSettings(): Flow<List<SettingEntity>>

    @Query("SELECT * FROM settings WHERE settingKey = :key AND isDeleted = 0 LIMIT 1")
    suspend fun getSetting(key: String): SettingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: SettingEntity)

    // Audit Log
    @Query("SELECT * FROM audit_log WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 400")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    // Notifications
    @Query("SELECT * FROM notifications WHERE isDeleted = 0 ORDER BY isRead ASC, createdAt DESC LIMIT 200")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isDeleted = 0 AND isRead = 0")
    fun observeUnreadNotificationCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1, updatedAt = :now WHERE id = :id")
    suspend fun markNotificationRead(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE notifications SET isRead = 1, updatedAt = :now WHERE isRead = 0")
    suspend fun markAllNotificationsRead(now: Long = System.currentTimeMillis())

    // Backups Log
    @Query("SELECT * FROM backups_log WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 100")
    fun observeBackups(): Flow<List<BackupLogEntity>>

    @Query("SELECT * FROM backups_log WHERE isDeleted = 0 AND backupType IN ('LOCAL', 'AUTO_LOCAL') AND status = 'SUCCESS' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastSuccessfulLocalBackup(): BackupLogEntity?

    @Query("SELECT * FROM backups_log WHERE isDeleted = 0 AND backupType IN ('TIGRIS', 'AUTO_TIGRIS', 'GOOGLE_DRIVE', 'AUTO_DRIVE', 'FIREBASE', 'AUTO_FIREBASE') AND status = 'SUCCESS' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastSuccessfulCloudBackup(): BackupLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackupLog(log: BackupLogEntity)

    // SQLite Diagnostics & Counts
    @RawQuery
    suspend fun runRawIntQuery(query: SupportSQLiteQuery): Int

    @RawQuery
    suspend fun runRawLongQuery(query: SupportSQLiteQuery): Long

    @RawQuery
    suspend fun runRawStringQuery(query: SupportSQLiteQuery): String?

    @Query("SELECT COUNT(*) FROM products WHERE isDeleted = 0")
    suspend fun countProducts(): Long

    @Query("SELECT COUNT(*) FROM customers WHERE isDeleted = 0")
    suspend fun countCustomers(): Long

    @Query("SELECT COUNT(*) FROM suppliers WHERE isDeleted = 0")
    suspend fun countSuppliers(): Long

    @Query("SELECT COUNT(*) FROM sales_invoices WHERE isDeleted = 0")
    suspend fun countSalesInvoices(): Long

    @Query("SELECT COUNT(*) FROM purchase_invoices WHERE isDeleted = 0")
    suspend fun countPurchaseInvoices(): Long

    @Query("SELECT COUNT(*) FROM stock_movements WHERE isDeleted = 0")
    suspend fun countStockMovements(): Long

    @Query("SELECT COUNT(*) FROM debts WHERE isDeleted = 0")
    suspend fun countDebts(): Long

    @Query("SELECT COUNT(*) FROM notifications WHERE isDeleted = 0")
    suspend fun countNotifications(): Long

    @Query("SELECT COUNT(*) FROM expenses WHERE isDeleted = 0")
    suspend fun countExpenses(): Long
}
