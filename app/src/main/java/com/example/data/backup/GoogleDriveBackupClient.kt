package com.example.data.backup

import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface DriveAuthState {
    data class Authorized(val accessToken: String) : DriveAuthState
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthState
}

class DriveApiException(
    val httpCode: Int,
    override val message: String
) : IllegalStateException(message)

@Serializable
private data class DriveFilesListResponse(
    val files: List<DriveFileMetadata> = emptyList()
)

@Serializable
private data class DriveFileMetadata(
    val id: String,
    val name: String,
    val size: String? = null,
    val modifiedTime: String? = null,
    val appProperties: Map<String, String> = emptyMap()
)

@Serializable
private data class CreateFolderRequest(
    val name: String,
    val mimeType: String = "application/vnd.google-apps.folder"
)

@Serializable
private data class UploadFileMetadata(
    val name: String,
    val parents: List<String>,
    val appProperties: Map<String, String> = emptyMap()
)

@Singleton
class GoogleDriveBackupClient private constructor(
    private val client: OkHttpClient,
    private val driveApiBaseUrl: String,
    private val driveUploadBaseUrl: String
) {
    @Inject
    constructor() : this(
        client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build(),
        driveApiBaseUrl = "https://www.googleapis.com/drive/v3",
        driveUploadBaseUrl = "https://www.googleapis.com/upload/drive/v3"
    )

    companion object {
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val BACKUP_FOLDER_NAME = "MAMO_Accounting_Backups"

        fun forTesting(
            client: OkHttpClient,
            driveApiBaseUrl: String,
            driveUploadBaseUrl: String
        ): GoogleDriveBackupClient = GoogleDriveBackupClient(client, driveApiBaseUrl, driveUploadBaseUrl)
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun requestDriveAuthorization(context: Context): DriveAuthState = withContext(Dispatchers.Main) {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_FILE)))
            .build()
        val result = Identity.getAuthorizationClient(context)
            .authorize(request)
            .awaitTask()
        if (result.hasResolution()) {
            val pi = result.pendingIntent
                ?: throw DriveApiException(401, "يتطلب Google Drive موافقة المستخدم للمتابعة")
            DriveAuthState.NeedsConsent(pi)
        } else {
            val token = result.accessToken
                ?: throw DriveApiException(401, "تعذر الحصول على رمز وصول Google Drive")
            DriveAuthState.Authorized(token)
        }
    }

    suspend fun ensureBackupFolder(accessToken: String): String = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(
            "name='$BACKUP_FOLDER_NAME' and mimeType='application/vnd.google-apps.folder' and trashed=false",
            "UTF-8"
        )
        val searchReq = Request.Builder()
            .url("${driveApiBaseUrl.trimEnd('/')}/files?q=$q&fields=files(id,name)&spaces=drive")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val searchRes = executeJson(searchReq, DriveFilesListResponse.serializer())
        searchRes.files.firstOrNull()?.id?.let { return@withContext it }

        val createBody = json.encodeToString(
            CreateFolderRequest.serializer(),
            CreateFolderRequest(name = BACKUP_FOLDER_NAME)
        )
        val createReq = Request.Builder()
            .url("${driveApiBaseUrl.trimEnd('/')}/files?fields=id,name")
            .header("Authorization", "Bearer $accessToken")
            .post(createBody.toRequestBody(jsonMediaType))
            .build()
        executeJson(createReq, DriveFileMetadata.serializer()).id
    }

    suspend fun listBackups(accessToken: String): List<CloudBackupItem> = withContext(Dispatchers.IO) {
        val folderId = ensureBackupFolder(accessToken)
        listBackupsInFolder(accessToken, folderId)
    }

    private fun listBackupsInFolder(accessToken: String, folderId: String): List<CloudBackupItem> {
        val q = URLEncoder.encode("'$folderId' in parents and trashed=false", "UTF-8")
        val req = Request.Builder()
            .url(
                "${driveApiBaseUrl.trimEnd('/')}/files?q=$q&orderBy=modifiedTime%20desc" +
                    "&fields=files(id,name,size,modifiedTime,appProperties)&pageSize=30"
            )
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val res = executeJson(req, DriveFilesListResponse.serializer())
        return res.files
            .filter { it.name.endsWith(".mamo.enc") }
            .map { file ->
                CloudBackupItem(
                    name = file.name,
                    fullPath = file.id,
                    sizeBytes = file.size?.toLongOrNull() ?: 0L,
                    updatedAt = parseRfc3339Millis(file.modifiedTime),
                    sha256 = file.appProperties["sha256"]
                )
            }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun uploadEncryptedBackup(
        accessToken: String,
        fileName: String,
        encryptedBytes: ByteArray,
        rawSha256: String,
        retentionCount: Int = 7
    ): Pair<CloudBackupItem, Boolean> = withContext(Dispatchers.IO) {
        val folderId = ensureBackupFolder(accessToken)
        val existing = listBackupsInFolder(accessToken, folderId)
        existing.firstOrNull { it.sha256?.equals(rawSha256, ignoreCase = true) == true }?.let { dup ->
            return@withContext dup to true
        }

        val metadataJson = json.encodeToString(
            UploadFileMetadata.serializer(),
            UploadFileMetadata(
                name = fileName,
                parents = listOf(folderId),
                appProperties = mapOf("sha256" to rawSha256)
            )
        )
        val boundary = "mamo_drive_${UUID.randomUUID().toString().replace("-", "")}"
        val bodyBytes = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray())
            write(metadataJson.toByteArray(Charsets.UTF_8))
            write("\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
            write(encryptedBytes)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()

        val uploadReq = Request.Builder()
            .url("${driveUploadBaseUrl.trimEnd('/')}/files?uploadType=multipart&fields=id,name,size,modifiedTime,appProperties")
            .header("Authorization", "Bearer $accessToken")
            .post(bodyBytes.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()

        val uploaded = executeJson(uploadReq, DriveFileMetadata.serializer())
        val item = CloudBackupItem(
            name = uploaded.name,
            fullPath = uploaded.id,
            sizeBytes = uploaded.size?.toLongOrNull() ?: encryptedBytes.size.toLong(),
            updatedAt = parseRfc3339Millis(uploaded.modifiedTime).takeIf { it > 0 } ?: System.currentTimeMillis(),
            sha256 = uploaded.appProperties["sha256"] ?: rawSha256
        )

        // Enforce retention limit cleanly (keep latest 7)
        val updatedList = listBackupsInFolder(accessToken, folderId)
        if (updatedList.size > retentionCount) {
            updatedList.drop(retentionCount).forEach { old ->
                runCatching { deleteBackupInternal(accessToken, old.fullPath) }
            }
        }

        item to false
    }

    suspend fun downloadBackupBytes(accessToken: String, fileId: String): ByteArray = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val req = Request.Builder()
            .url("${driveApiBaseUrl.trimEnd('/')}/files/$encodedId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw mapDriveHttpError(resp.code)
            }
            resp.body?.bytes() ?: throw IOException("استجابة فارغة من Google Drive")
        }
    }

    suspend fun deleteBackup(accessToken: String, fileId: String) = withContext(Dispatchers.IO) {
        deleteBackupInternal(accessToken, fileId)
    }

    private fun deleteBackupInternal(accessToken: String, fileId: String) {
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val req = Request.Builder()
            .url("${driveApiBaseUrl.trimEnd('/')}/files/$encodedId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw mapDriveHttpError(resp.code)
            }
        }
    }

    private fun <T> executeJson(request: Request, serializer: kotlinx.serialization.KSerializer<T>): T {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string()
            if (!resp.isSuccessful) {
                throw mapDriveHttpError(resp.code)
            }
            if (raw.isNullOrBlank()) {
                throw DriveApiException(resp.code, "استجابة فارغة من Google Drive")
            }
            return json.decodeFromString(serializer, raw)
        }
    }

    private fun mapDriveHttpError(code: Int): DriveApiException = when (code) {
        401 -> DriveApiException(401, "انتهت صلاحية تصريح Google Drive، يرجى إعادة الربط")
        403 -> DriveApiException(403, "صلاحية Google Drive غير كافية أو تم رفض الوصول")
        404 -> DriveApiException(404, "النسخة المطلوبة غير موجودة في Google Drive")
        else -> DriveApiException(code, "تعذر الاتصال بـ Google Drive (رمز $code)")
    }

    private fun parseRfc3339Millis(value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (p in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                return fmt.parse(value)?.time ?: 0L
            }
        }
        return 0L
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { err ->
        if (cont.isActive) cont.resumeWithException(err)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
