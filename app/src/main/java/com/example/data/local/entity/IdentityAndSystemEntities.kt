package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "users",
    indices = [Index("role"), Index("isActive"), Index("isDeleted")]
)
data class UserEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val role: String, // "ADMIN" or "WORKER" (Single admin enforced in repo & DB check)
    val pinHash: String,
    val pinSalt: String,
    val permissionsJson: String,
    val firebaseUid: String? = null,
    val firebaseEmail: String? = null,
    val biometricEnabled: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String = "SYSTEM",
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "settings",
    indices = [Index("settingKey", unique = true)]
)
data class SettingEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val settingKey: String,
    val settingValue: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String = "SYSTEM",
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "audit_log",
    indices = [Index("userId"), Index("actionType"), Index("createdAt")]
)
data class AuditLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val userName: String,
    val actionType: String,
    val entityType: String,
    val entityId: String?,
    val details: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "notifications",
    indices = [Index("type"), Index("isRead"), Index("createdAt")]
)
data class NotificationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val type: String, // LOW_STOCK, EXCHANGE_RATE, DEBT_DUE, BACKUP, SYSTEM
    val referenceId: String? = null,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String = "SYSTEM",
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "backups_log",
    indices = [Index("backupType"), Index("status"), Index("createdAt")]
)
data class BackupLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val backupType: String, // LOCAL, FIREBASE, AUTO_LOCAL, AUTO_FIREBASE, SAFETY_PRE_RESTORE
    val fileName: String,
    val filePathOrUri: String,
    val sizeBytes: Long,
    val recordCount: Long,
    val integrityPassed: Boolean,
    val status: String, // SUCCESS, FAILED
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)
