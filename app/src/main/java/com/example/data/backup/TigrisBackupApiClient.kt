package com.example.data.backup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CloudBackupItem(
    val name: String,
    val fullPath: String,
    val sizeBytes: Long,
    val updatedAt: Long,
    val sha256: String? = null
)

@Serializable
data class TigrisStatusDto(
    val connected: Boolean = false,
    val provider: String = "Tigris Object Storage",
    val bucket: String = "mamo-backups",
    val backupCount: Int = 0,
    val retentionLimit: Int = 7,
    val lastBackupAt: Long? = null,
    val lastBackupSizeBytes: Long? = null
)

@Serializable
data class TigrisListResponse(
    val provider: String = "Tigris Object Storage",
    val count: Int = 0,
    val retentionLimit: Int = 7,
    val items: List<CloudBackupItem> = emptyList()
)

@Serializable
data class PresignUploadRequest(
    val fileName: String,
    val sha256: String,
    val sizeBytes: Long
)

@Serializable
data class PresignUploadResponse(
    val alreadyExists: Boolean = false,
    val uploadUrl: String? = null,
    val key: String? = null,
    val fileName: String? = null,
    val expiresInSeconds: Int = 120,
    val requiredHeaders: Map<String, String> = emptyMap(),
    val duplicateItem: CloudBackupItem? = null
)

@Serializable
data class FinalizeUploadRequest(
    val fileName: String
)

@Serializable
data class FinalizeUploadResponse(
    val item: CloudBackupItem,
    val prunedCount: Int = 0
)

@Serializable
data class PresignDownloadResponse(
    val downloadUrl: String,
    val fileName: String,
    val fullPath: String,
    val sizeBytes: Long = 0L,
    val sha256: String? = null,
    val expiresInSeconds: Int = 120
)

@Serializable
data class DeleteBackupResponse(
    val deleted: Boolean = true,
    val fileName: String,
    val fullPath: String
)

@Serializable
private data class ApiErrorBody(
    val error: String? = null,
    val message: String? = null
)

class TigrisApiException(
    val httpCode: Int,
    val errorCode: String,
    override val message: String
) : IllegalStateException(message)

@Singleton
class TigrisBackupApiClient private constructor(
    private val client: OkHttpClient
) {
    @Inject
    constructor() : this(
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    )

    companion object {
        fun forTesting(client: OkHttpClient): TigrisBackupApiClient = TigrisBackupApiClient(client)
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val octetStreamMediaType = "application/octet-stream".toMediaType()

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        val parsed = trimmed.toHttpUrlOrNull()
            ?: throw TigrisApiException(0, "INVALID_URL", "يرجى إدخال رابط خادم النسخ الاحتياطي (http/https) بشكل صحيح")
        require(parsed.scheme == "http" || parsed.scheme == "https") {
            "رابط الخادم يجب أن يبدأ بـ https:// أو http://"
        }
        return trimmed
    }

    private fun parseError(httpCode: Int, bodyText: String?): TigrisApiException {
        val parsed = bodyText?.let {
            runCatching { json.decodeFromString(ApiErrorBody.serializer(), it) }.getOrNull()
        }
        val code = parsed?.error ?: "HTTP_$httpCode"
        val msg = when {
            !parsed?.message.isNullOrBlank() -> parsed!!.message!!
            httpCode == 401 -> "انتهت صلاحية جلسة Google، يرجى إعادة الربط من الإعدادات"
            httpCode == 403 -> "غير مصرح بالوصول إلى نسخ مستخدم آخر"
            httpCode == 404 -> "النسخة المطلوبة غير موجودة في Tigris"
            httpCode == 503 -> "خادم Tigris غير مهيأ بعد (يرجى ضبط متغيرات البيئة على الخادم)"
            else -> "تعذر الاتصال بخادم Tigris (رمز $httpCode)"
        }
        return TigrisApiException(httpCode, code, msg)
    }

    suspend fun checkStatus(baseUrl: String, idToken: String): TigrisStatusDto = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        val req = Request.Builder()
            .url("$base/api/backups/status")
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        executeJson(req, TigrisStatusDto.serializer())
    }

    suspend fun listBackups(baseUrl: String, idToken: String): TigrisListResponse = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        val req = Request.Builder()
            .url("$base/api/backups")
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        executeJson(req, TigrisListResponse.serializer())
    }

    suspend fun presignUpload(
        baseUrl: String,
        idToken: String,
        fileName: String,
        sha256: String,
        sizeBytes: Long
    ): PresignUploadResponse = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        val payload = json.encodeToString(
            PresignUploadRequest.serializer(),
            PresignUploadRequest(fileName = fileName, sha256 = sha256, sizeBytes = sizeBytes)
        )
        val req = Request.Builder()
            .url("$base/api/backups/presign-upload")
            .header("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        executeJson(req, PresignUploadResponse.serializer())
    }

    suspend fun uploadToPresignedUrl(
        presignedUrl: String,
        encryptedBytes: ByteArray,
        requiredHeaders: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        val parsed = presignedUrl.toHttpUrlOrNull()
            ?: throw TigrisApiException(0, "INVALID_PRESIGNED_URL", "رابط الرفع الموقع غير صالح")
        if (parsed.scheme != "https" && parsed.scheme != "http") {
            throw TigrisApiException(0, "INVALID_SCHEME", "بروتوكول رابط الرفع غير مدعوم")
        }

        val contentType = requiredHeaders["Content-Type"]?.toMediaType() ?: octetStreamMediaType
        val builder = Request.Builder()
            .url(parsed)
            .put(encryptedBytes.toRequestBody(contentType))

        requiredHeaders.forEach { (k, v) ->
            if (!k.equals("Content-Type", ignoreCase = true) && !k.equals("Authorization", ignoreCase = true)) {
                builder.header(k, v)
            }
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw TigrisApiException(
                    resp.code,
                    "S3_PUT_FAILED",
                    "فشل رفع الملف المشفر إلى Tigris (رمز ${resp.code})"
                )
            }
        }
    }

    suspend fun finalizeUpload(
        baseUrl: String,
        idToken: String,
        fileName: String
    ): FinalizeUploadResponse = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        val payload = json.encodeToString(FinalizeUploadRequest.serializer(), FinalizeUploadRequest(fileName))
        val req = Request.Builder()
            .url("$base/api/backups/finalize")
            .header("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        executeJson(req, FinalizeUploadResponse.serializer())
    }

    suspend fun getDownloadUrl(
        baseUrl: String,
        idToken: String,
        fileName: String
    ): PresignDownloadResponse = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        val encodedName = URLEncoder.encode(fileName, "UTF-8")
        val req = Request.Builder()
            .url("$base/api/backups/$encodedName/download-url")
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        executeJson(req, PresignDownloadResponse.serializer())
    }

    suspend fun downloadPresignedBytes(downloadUrl: String): ByteArray = withContext(Dispatchers.IO) {
        val parsed = downloadUrl.toHttpUrlOrNull()
            ?: throw TigrisApiException(0, "INVALID_DOWNLOAD_URL", "رابط التنزيل الموقع غير صالح")
        val req = Request.Builder().url(parsed).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw TigrisApiException(resp.code, "S3_GET_FAILED", "فشل تنزيل النسخة من Tigris (رمز ${resp.code})")
            }
            resp.body?.bytes() ?: throw IOException("الاستجابة من Tigris فارغة")
        }
    }

    suspend fun deleteBackup(
        baseUrl: String,
        idToken: String,
        fileName: String
    ): DeleteBackupResponse = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrl)
        val encodedName = URLEncoder.encode(fileName, "UTF-8")
        val req = Request.Builder()
            .url("$base/api/backups/$encodedName")
            .header("Authorization", "Bearer $idToken")
            .delete()
            .build()
        executeJson(req, DeleteBackupResponse.serializer())
    }

    private fun <T> executeJson(request: Request, serializer: kotlinx.serialization.KSerializer<T>): T {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string()
            if (!resp.isSuccessful) {
                throw parseError(resp.code, raw)
            }
            if (raw.isNullOrBlank()) {
                throw TigrisApiException(resp.code, "EMPTY_BODY", "استجابة فارغة من خادم النسخ الاحتياطي")
            }
            return json.decodeFromString(serializer, raw)
        }
    }
}
