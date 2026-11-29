package com.example.data.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.core.security.AesCrypto
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.BackupLogEntity
import com.example.data.preferences.PreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MamoDatabase,
    private val systemDao: SystemDao,
    private val preferencesRepository: PreferencesRepository,
    private val tigrisApi: TigrisBackupApiClient,
    private val driveClient: GoogleDriveBackupClient = GoogleDriveBackupClient()
) {
    private val timeFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun isCloudLinked(): Boolean = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)

    fun isInternetAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun backupDirectory(): File {
        val externalDir = context.getExternalFilesDir("MamoBackups")
        val dir = externalDir ?: File(context.filesDir, "backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Creates a consistent WAL-safe SQLite snapshot via VACUUM INTO
     * or WAL checkpoint + transactional copy fallback.
     */
    private suspend fun createConsistentSnapshot(destFile: File): Long = withContext(Dispatchers.IO) {
        if (destFile.exists()) destFile.delete()
        val writableDb = db.openHelper.writableDatabase

        val vacuumSucceeded = try {
            val escaped = destFile.absolutePath.replace("'", "''")
            writableDb.execSQL("VACUUM INTO '$escaped'")
            destFile.exists() && destFile.length() > 0
        } catch (_: Exception) {
            false
        }

        if (!vacuumSucceeded) {
            writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            val liveDb = context.getDatabasePath(MamoDatabase.DB_NAME)
            liveDb.copyTo(destFile, overwrite = true)
        }

        val verification = verifySqliteSnapshot(destFile)
        require(verification.first) { "فشل التحقق من سلامة النسخة الاحتياطية: ${verification.second}" }
        verification.third
    }

    private fun verifySqliteSnapshot(file: File): Triple<Boolean, String, Long> {
        if (!file.exists() || file.length() == 0L) return Triple(false, "الملف فارغ", 0L)
        return try {
            val checkDb = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            checkDb.use { sdb ->
                val integrity = sdb.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (c.moveToFirst()) c.getString(0) else "error"
                }
                if (!integrity.equals("ok", ignoreCase = true)) {
                    return Triple(false, integrity, 0L)
                }
                val count = listOf(
                    "products", "customers", "suppliers",
                    "sales_invoices", "purchase_invoices", "debts", "expenses"
                ).sumOf { table ->
                    runCatching {
                        sdb.rawQuery("SELECT COUNT(*) FROM $table WHERE isDeleted = 0", null).use { c ->
                            if (c.moveToFirst()) c.getLong(0) else 0L
                        }
                    }.getOrDefault(0L)
                }
                Triple(true, "ok", count)
            }
        } catch (e: Exception) {
            Triple(false, e.localizedMessage ?: "خطأ في قراءة SQLite", 0L)
        }
    }

    private suspend fun countLiveCoreRecords(): Long {
        return systemDao.countProducts() +
            systemDao.countCustomers() +
            systemDao.countSuppliers() +
            systemDao.countSalesInvoices() +
            systemDao.countPurchaseInvoices() +
            systemDao.countDebts() +
            systemDao.countExpenses()
    }

    suspend fun createLocalBackup(
        backupType: String = "LOCAL",
        createdBy: String = "ADMIN"
    ): Result<BackupLogEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.preferences.first()
            val stamp = timeFmt.format(Date())
            val fileName = "mamo_backup_$stamp.db"
            val outFile = File(backupDirectory(), fileName)

            val snapshotCount = createConsistentSnapshot(outFile)
            val liveCount = countLiveCoreRecords()
            require(snapshotCount == liveCount) {
                "عدم تطابق عدد السجلات ($snapshotCount مقابل $liveCount)"
            }

            var savedLocation = outFile.absolutePath

            if (prefs.safBackupTreeUri.isNotBlank()) {
                runCatching {
                    val treeUri = Uri.parse(prefs.safBackupTreeUri)
                    val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                    val docFile = treeDoc?.createFile("application/octet-stream", fileName)
                    if (docFile != null) {
                        context.contentResolver.openOutputStream(docFile.uri)?.use { out ->
                            outFile.inputStream().use { inp -> inp.copyTo(out) }
                        }
                        savedLocation = docFile.uri.toString()
                    }
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val cv = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/MamoBackups")
                    }
                    val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), cv)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            outFile.inputStream().use { inp -> inp.copyTo(out) }
                        }
                        savedLocation = uri.toString()
                    }
                }
            }

            pruneLocalBackups(prefs.backupRetentionCount)

            val log = BackupLogEntity(
                backupType = backupType,
                fileName = fileName,
                filePathOrUri = savedLocation,
                sizeBytes = outFile.length(),
                recordCount = snapshotCount,
                integrityPassed = true,
                status = "SUCCESS",
                createdBy = createdBy
            )
            systemDao.insertBackupLog(log)
            log
        }.onFailure { err ->
            runCatching {
                systemDao.insertBackupLog(
                    BackupLogEntity(
                        backupType = backupType,
                        fileName = "failed_${timeFmt.format(Date())}.db",
                        filePathOrUri = "",
                        sizeBytes = 0L,
                        recordCount = 0L,
                        integrityPassed = false,
                        status = "FAILED",
                        errorMessage = err.localizedMessage,
                        createdBy = createdBy
                    )
                )
            }
        }
    }

    private fun pruneLocalBackups(keepCount: Int) {
        val files = backupDirectory()
            .listFiles { f -> f.isFile && f.name.startsWith("mamo_backup_") && f.name.endsWith(".db") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        if (files.size > keepCount) {
            files.drop(keepCount).forEach { it.delete() }
        }
    }

    fun listLocalBackupFiles(): List<File> {
        return backupDirectory()
            .listFiles { f -> f.isFile && f.name.endsWith(".db") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun buildShareBackupIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private suspend fun requireAuthAndBackendUrl(): Triple<String, String, String> {
        val firebaseUser = Firebase.auth.currentUser
            ?: error("يرجى ربط حساب Google من الإعدادات للنسخ إلى Tigris")
        val prefs = preferencesRepository.preferences.first()
        val baseUrl = prefs.tigrisBackendUrl.trim()
        require(baseUrl.isNotBlank()) {
            "يرجى إدخال رابط خادم النسخ الاحتياطي (Tigris Backend URL) أولاً"
        }
        val tokenResult = firebaseUser.getIdToken(false).await()
        val idToken = tokenResult?.token
            ?: error("تعذر الحصول على رمز التحقق من Google")
        return Triple(firebaseUser.uid, baseUrl, idToken)
    }

    suspend fun checkTigrisStatus(): Result<TigrisStatusDto> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, baseUrl, idToken) = requireAuthAndBackendUrl()
            tigrisApi.checkStatus(baseUrl, idToken)
        }
    }

    /**
     * Compresses (gzip) + encrypts (AES-256-GCM) and uploads snapshot to Tigris via secure Backend + Presigned URL.
     * Deduplicates identical snapshots by SHA-256 so retries never create duplicate objects.
     */
    suspend fun uploadEncryptedBackupToTigris(
        backupType: String = "TIGRIS",
        createdBy: String = "ADMIN"
    ): Result<BackupLogEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val (uid, baseUrl, idToken) = requireAuthAndBackendUrl()
            val prefs = preferencesRepository.preferences.first()
            val stamp = timeFmt.format(Date())
            val tempDb = File(context.cacheDir, "tigris_stage_$stamp.db")

            val snapshotCount = createConsistentSnapshot(tempDb)
            val rawBytes = tempDb.readBytes()
            tempDb.delete()

            val rawSha256 = sha256Hex(rawBytes)

            // Auto-sync retry dedup: if already uploaded and no pending flag, skip unnecessary network calls
            if (backupType == "AUTO_TIGRIS" && !prefs.pendingCloudBackup && prefs.lastUploadedBackupSha256 == rawSha256) {
                val skipLog = BackupLogEntity(
                    backupType = backupType,
                    fileName = "mamo_backup_$stamp.mamo.enc",
                    filePathOrUri = "backups/$uid/",
                    sizeBytes = rawBytes.size.toLong(),
                    recordCount = snapshotCount,
                    integrityPassed = true,
                    status = "SUCCESS",
                    createdBy = createdBy
                )
                return@runCatching skipLog
            }

            // Gzip compress
            val gzOut = ByteArrayOutputStream()
            GZIPOutputStream(gzOut).use { it.write(rawBytes) }
            val compressed = gzOut.toByteArray()

            // Encrypt using UID-derived passphrase (key never leaves device or gets stored in Tigris)
            val passphrase = "$uid:${context.packageName}"
            val encrypted = AesCrypto.encrypt(compressed, passphrase)

            val remoteFileName = "mamo_backup_$stamp.mamo.enc"
            val presign = tigrisApi.presignUpload(
                baseUrl = baseUrl,
                idToken = idToken,
                fileName = remoteFileName,
                sha256 = rawSha256,
                sizeBytes = encrypted.size.toLong()
            )

            val finalItem = if (presign.alreadyExists && presign.duplicateItem != null) {
                presign.duplicateItem
            } else {
                val uploadUrl = presign.uploadUrl ?: error("لم يتم استلام رابط الرفع من الخادم")
                tigrisApi.uploadToPresignedUrl(uploadUrl, encrypted, presign.requiredHeaders)
                tigrisApi.finalizeUpload(baseUrl, idToken, remoteFileName).item
            }

            preferencesRepository.markCloudUploadCompleted(rawSha256)

            val log = BackupLogEntity(
                backupType = backupType,
                fileName = finalItem.name,
                filePathOrUri = finalItem.fullPath,
                sizeBytes = finalItem.sizeBytes.takeIf { it > 0 } ?: encrypted.size.toLong(),
                recordCount = snapshotCount,
                integrityPassed = true,
                status = "SUCCESS",
                createdBy = createdBy
            )
            systemDao.insertBackupLog(log)
            log
        }.onFailure { err ->
            Log.w("BackupManager", "Tigris upload failed: ${err.javaClass.simpleName}")
            if (err is IOException) {
                runCatching { preferencesRepository.setPendingCloudBackup(true) }
            }
            runCatching {
                systemDao.insertBackupLog(
                    BackupLogEntity(
                        backupType = backupType,
                        fileName = "tigris_failed_${timeFmt.format(Date())}.mamo.enc",
                        filePathOrUri = "",
                        sizeBytes = 0L,
                        recordCount = 0L,
                        integrityPassed = false,
                        status = "FAILED",
                        errorMessage = mapTigrisErrorMessage(err),
                        createdBy = createdBy
                    )
                )
            }
        }
    }

    suspend fun listTigrisBackups(): Result<List<CloudBackupItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, baseUrl, idToken) = requireAuthAndBackendUrl()
            tigrisApi.listBackups(baseUrl, idToken).items
        }
    }

    suspend fun deleteTigrisBackup(item: CloudBackupItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, baseUrl, idToken) = requireAuthAndBackendUrl()
            tigrisApi.deleteBackup(baseUrl, idToken, item.name)
            Unit
        }
    }

    suspend fun requestGoogleDriveAuth(): Result<DriveAuthState> = runCatching {
        driveClient.requestDriveAuthorization(context)
    }

    private fun resolveEncryptionUid(): String {
        return Firebase.auth.currentUser?.uid
            ?: error("يرجى ربط حساب Google من الإعدادات للتحقق من هوية التشفير")
    }

    /**
     * Compresses (gzip) + encrypts (AES-256-GCM) and uploads snapshot to Google Drive (drive.file).
     */
    suspend fun uploadEncryptedBackupToGoogleDrive(
        accessToken: String,
        backupType: String = "GOOGLE_DRIVE",
        createdBy: String = "ADMIN"
    ): Result<BackupLogEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = resolveEncryptionUid()
            val prefs = preferencesRepository.preferences.first()
            val stamp = timeFmt.format(Date())
            val tempDb = File(context.cacheDir, "drive_stage_$stamp.db")

            val snapshotCount = createConsistentSnapshot(tempDb)
            val rawBytes = tempDb.readBytes()
            tempDb.delete()

            val rawSha256 = sha256Hex(rawBytes)
            val gzOut = ByteArrayOutputStream()
            GZIPOutputStream(gzOut).use { it.write(rawBytes) }
            val compressed = gzOut.toByteArray()

            val passphrase = "$uid:${context.packageName}"
            val encrypted = AesCrypto.encrypt(compressed, passphrase)
            val remoteFileName = "mamo_backup_$stamp.mamo.enc"

            val (driveItem, _) = driveClient.uploadEncryptedBackup(
                accessToken = accessToken,
                fileName = remoteFileName,
                encryptedBytes = encrypted,
                rawSha256 = rawSha256,
                retentionCount = prefs.backupRetentionCount
            )

            val log = BackupLogEntity(
                backupType = backupType,
                fileName = driveItem.name,
                filePathOrUri = "gdrive://${driveItem.fullPath}",
                sizeBytes = driveItem.sizeBytes.takeIf { it > 0 } ?: encrypted.size.toLong(),
                recordCount = snapshotCount,
                integrityPassed = true,
                status = "SUCCESS",
                createdBy = createdBy
            )
            systemDao.insertBackupLog(log)
            log
        }.onFailure { err ->
            Log.w("BackupManager", "Google Drive upload failed: ${err.javaClass.simpleName}")
            runCatching {
                systemDao.insertBackupLog(
                    BackupLogEntity(
                        backupType = backupType,
                        fileName = "drive_failed_${timeFmt.format(Date())}.mamo.enc",
                        filePathOrUri = "",
                        sizeBytes = 0L,
                        recordCount = 0L,
                        integrityPassed = false,
                        status = "FAILED",
                        errorMessage = mapTigrisErrorMessage(err),
                        createdBy = createdBy
                    )
                )
            }
        }
    }

    suspend fun listGoogleDriveBackups(accessToken: String): Result<List<CloudBackupItem>> = withContext(Dispatchers.IO) {
        runCatching {
            driveClient.listBackups(accessToken)
        }
    }

    suspend fun deleteGoogleDriveBackup(accessToken: String, item: CloudBackupItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            driveClient.deleteBackup(accessToken, item.fullPath)
        }
    }

    /**
     * Always creates a safety backup of the current database BEFORE restoring.
     */
    suspend fun restoreFromLocalFile(sourceFile: File): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val safetyFile = File(backupDirectory(), "safety_pre_restore_${timeFmt.format(Date())}.db")
            createConsistentSnapshot(safetyFile)

            val check = verifySqliteSnapshot(sourceFile)
            require(check.first) { "ملف النسخة الاحتياطية غير سليم: ${check.second}" }

            swapDatabaseFile(sourceFile)
            check.third
        }
    }

    suspend fun restoreFromSafUri(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val staged = File(context.cacheDir, "restore_saf_${System.currentTimeMillis()}.db")
            context.contentResolver.openInputStream(uri)?.use { inp ->
                staged.outputStream().use { out -> inp.copyTo(out) }
            } ?: error("تعذر قراءة الملف المختار")

            val result = restoreFromLocalFile(staged).getOrThrow()
            staged.delete()
            result
        }
    }

    suspend fun restoreFromTigrisItem(item: CloudBackupItem): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val (uid, baseUrl, idToken) = requireAuthAndBackendUrl()

            val safetyFile = File(backupDirectory(), "safety_pre_restore_${timeFmt.format(Date())}.db")
            createConsistentSnapshot(safetyFile)

            val dl = tigrisApi.getDownloadUrl(baseUrl, idToken, item.name)
            val encrypted = tigrisApi.downloadPresignedBytes(dl.downloadUrl)

            val passphrase = "$uid:${context.packageName}"
            val compressed = AesCrypto.decrypt(encrypted, passphrase)
            val plainBytes = GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }

            val expectedSha = dl.sha256 ?: item.sha256
            if (!expectedSha.isNullOrBlank()) {
                val actualSha = sha256Hex(plainBytes)
                require(actualSha.equals(expectedSha, ignoreCase = true)) {
                    "فشل التحقق من تطابق بصمة SHA-256 للنسخة المستردة"
                }
            }

            val staged = File(context.cacheDir, "restore_tigris_${System.currentTimeMillis()}.db")
            staged.writeBytes(plainBytes)

            val check = verifySqliteSnapshot(staged)
            require(check.first) { "النسخة السحابية تالفة: ${check.second}" }

            swapDatabaseFile(staged)
            staged.delete()
            check.third
        }
    }

    suspend fun restoreFromGoogleDriveItem(accessToken: String, item: CloudBackupItem): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = resolveEncryptionUid()
            val safetyFile = File(backupDirectory(), "safety_pre_restore_${timeFmt.format(Date())}.db")
            createConsistentSnapshot(safetyFile)

            val encrypted = driveClient.downloadBackupBytes(accessToken, item.fullPath)
            val passphrase = "$uid:${context.packageName}"
            val compressed = AesCrypto.decrypt(encrypted, passphrase)
            val plainBytes = GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }

            if (!item.sha256.isNullOrBlank()) {
                val actualSha = sha256Hex(plainBytes)
                require(actualSha.equals(item.sha256, ignoreCase = true)) {
                    "فشل التحقق من تطابق بصمة SHA-256 لنسخة Google Drive"
                }
            }

            val staged = File(context.cacheDir, "restore_drive_${System.currentTimeMillis()}.db")
            staged.writeBytes(plainBytes)

            val check = verifySqliteSnapshot(staged)
            require(check.first) { "نسخة Google Drive تالفة: ${check.second}" }

            swapDatabaseFile(staged)
            staged.delete()
            check.third
        }
    }

    private fun swapDatabaseFile(validSourceDb: File) {
        db.close()
        val liveDb = context.getDatabasePath(MamoDatabase.DB_NAME)
        val walFile = File("${liveDb.absolutePath}-wal")
        val shmFile = File("${liveDb.absolutePath}-shm")
        if (walFile.exists()) walFile.delete()
        if (shmFile.exists()) shmFile.delete()
        validSourceDb.copyTo(liveDb, overwrite = true)
    }

    fun restartAppAfterRestore() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        val restartIntent = Intent.makeRestartActivityTask(intent.component)
        context.startActivity(restartIntent)
        Runtime.getRuntime().exit(0)
    }

    companion object {
        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun mapTigrisErrorMessage(error: Throwable): String {
            return when (error) {
                is TigrisApiException -> error.message
                is DriveApiException -> error.message
                is IOException ->
                    "تعذر الاتصال بالخادم حالياً (وضع عدم الاتصال). النسخة المحلية محفوظة بأمان وسيتم الرفع عند توفر الإنترنت."
                else -> error.localizedMessage ?: "حدث خطأ أثناء العملية السحابية"
            }
        }
    }
}
