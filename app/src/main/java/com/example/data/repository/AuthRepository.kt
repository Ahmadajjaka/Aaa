package com.example.data.repository

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.room.withTransaction
import com.example.R
import com.example.core.security.PinSecurity
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.UserEntity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveSession(
    val user: UserEntity,
    val role: UserRole,
    val permissions: WorkerPermissions
)

@Singleton
class AuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MamoDatabase,
    private val userDao: UserDao,
    private val inventoryDao: InventoryDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val systemDao: SystemDao
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _activeSession = MutableStateFlow<ActiveSession?>(null)
    val activeSession: StateFlow<ActiveSession?> = _activeSession.asStateFlow()

    val allUsers: Flow<List<UserEntity>> = userDao.observeAllUsers()
    val activeUsers: Flow<List<UserEntity>> = userDao.observeActiveUsers()

    suspend fun hasAdminAccount(): Boolean = userDao.countAdmins() > 0

    suspend fun getAdminUser(): UserEntity? = userDao.getAdminUser()

    fun getCurrentFirebaseUser(): FirebaseUser? = runCatching { Firebase.auth.currentUser }.getOrNull()

    /**
     * One-time initial setup for the single Admin (أحمد نوار المامو) + 4 base hardware categories.
     * No sample products are seeded, matching user preference.
     */
    suspend fun setupSingleAdmin(
        adminName: String,
        pin: String,
        initialExchangeRate: Double,
        biometricEnabled: Boolean,
        firebaseUser: FirebaseUser?
    ): Result<UserEntity> = runCatching {
        require(pin.length >= 4) { "رمز PIN يجب أن يكون 4 أرقام على الأقل" }
        require(initialExchangeRate > 0.0) { "يرجى إدخال سعر صرف صحيح" }

        val existingAdmins = userDao.countAdmins()
        require(existingAdmins == 0) { "حساب المدير موجود مسبقاً ولا يمكن إنشاء مدير ثانٍ" }

        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin(pin, salt)
        val adminId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val admin = UserEntity(
            id = adminId,
            name = adminName.ifBlank { "أحمد نوار المامو" },
            role = UserRole.ADMIN.name,
            pinHash = hash,
            pinSalt = salt,
            permissionsJson = json.encodeToString(WorkerPermissions.serializer(), WorkerPermissions.ADMIN_ALL),
            firebaseUid = firebaseUser?.uid,
            firebaseEmail = firebaseUser?.email,
            biometricEnabled = biometricEnabled,
            isActive = true,
            createdAt = now,
            updatedAt = now,
            createdBy = adminId
        )

        val baseCategories = listOf(
            CategoryEntity(name = "أدوات صحية", iconKey = "plumbing", colorHex = "#0284C7", sortOrder = 1, createdBy = adminId),
            CategoryEntity(name = "مواد بناء", iconKey = "construction", colorHex = "#EA580C", sortOrder = 2, createdBy = adminId),
            CategoryEntity(name = "أدوات كهربائية", iconKey = "electrical", colorHex = "#D97706", sortOrder = 3, createdBy = adminId),
            CategoryEntity(name = "خردوات صغيرة", iconKey = "hardware", colorHex = "#1C377E", sortOrder = 4, createdBy = adminId)
        )

        val initialRate = ExchangeRateEntity(
            dateKey = NumberFormatter.todayDateKey(now),
            usdToSypRate = initialExchangeRate,
            note = "سعر الصرف الافتتاحي",
            createdAt = now,
            updatedAt = now,
            createdBy = adminId
        )

        db.withTransaction {
            userDao.insertUser(admin)
            if (inventoryDao.getCategoriesOnce().isEmpty()) {
                inventoryDao.insertCategories(baseCategories)
            }
            exchangeRateDao.insertRate(initialRate)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = adminId,
                    userName = admin.name,
                    actionType = "ADMIN_INITIAL_SETUP",
                    entityType = "users",
                    entityId = adminId,
                    details = "تم تأسيس حساب المدير الوحيد وتصنيفات المتجر الأساسية",
                    createdBy = adminId
                )
            )
        }

        _activeSession.value = ActiveSession(
            user = admin,
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )
        admin
    }

    suspend fun loginWithPin(userId: String, pin: String): Result<ActiveSession> = runCatching {
        val user = userDao.getUserById(userId) ?: error("المستخدم غير موجود")
        require(user.isActive && !user.isDeleted) { "هذا الحساب موقوف حالياً" }
        val ok = PinSecurity.verifyPin(pin, user.pinSalt, user.pinHash)
        require(ok) { "رمز PIN غير صحيح" }

        val role = if (user.role == UserRole.ADMIN.name) UserRole.ADMIN else UserRole.WORKER
        val perms = if (role == UserRole.ADMIN) {
            WorkerPermissions.ADMIN_ALL
        } else {
            runCatching { json.decodeFromString(WorkerPermissions.serializer(), user.permissionsJson) }
                .getOrDefault(WorkerPermissions.DEFAULT_WORKER)
        }

        val session = ActiveSession(user = user, role = role, permissions = perms)
        _activeSession.value = session
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = user.id,
                userName = user.name,
                actionType = "USER_LOGIN",
                entityType = "users",
                entityId = user.id,
                details = "تسجيل دخول محلي عبر رمز PIN",
                createdBy = user.id
            )
        )
        session
    }

    suspend fun unlockAdminWithBiometric(): Result<ActiveSession> = runCatching {
        val admin = userDao.getAdminUser() ?: error("حساب المدير غير مهيأ")
        require(admin.biometricEnabled) { "البصمة غير مفعلة لحساب المدير" }
        val session = ActiveSession(
            user = admin,
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )
        _activeSession.value = session
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = admin.id,
                userName = admin.name,
                actionType = "BIOMETRIC_LOGIN",
                entityType = "users",
                entityId = admin.id,
                details = "فتح التطبيق عبر بصمة المدير",
                createdBy = admin.id
            )
        )
        session
    }

    fun lockSession() {
        _activeSession.value = null
    }

    // Admin-only worker management (strictly forbids creating or escalating to ADMIN)
    suspend fun createWorker(
        name: String,
        pin: String,
        permissions: WorkerPermissions
    ): Result<UserEntity> = runCatching {
        val current = _activeSession.value ?: error("يجب تسجيل الدخول أولاً")
        require(current.role == UserRole.ADMIN) { "صلاحية إنشاء العمال محصورة بالمدير فقط" }
        require(name.isNotBlank()) { "يرجى إدخال اسم العامل" }
        require(pin.length >= 4) { "رمز PIN يجب أن يكون 4 أرقام على الأقل" }

        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin(pin, salt)
        val worker = UserEntity(
            name = name.trim(),
            role = UserRole.WORKER.name, // Never ADMIN
            pinHash = hash,
            pinSalt = salt,
            permissionsJson = json.encodeToString(WorkerPermissions.serializer(), permissions),
            isActive = true,
            createdBy = current.user.id
        )
        userDao.insertUser(worker)
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = "CREATE_WORKER",
                entityType = "users",
                entityId = worker.id,
                details = "إضافة عامل جديد: ${worker.name}",
                createdBy = current.user.id
            )
        )
        worker
    }

    suspend fun updateWorkerPermissions(
        workerId: String,
        permissions: WorkerPermissions,
        newPin: String? = null
    ): Result<Unit> = runCatching {
        val current = _activeSession.value ?: error("يجب تسجيل الدخول")
        require(current.role == UserRole.ADMIN) { "تعديل الصلاحيات محصور بالمدير فقط" }
        val target = userDao.getUserById(workerId) ?: error("العامل غير موجود")
        require(target.role != UserRole.ADMIN.name) { "لا يمكن تعديل دور المدير من هذه الشاشة" }

        val (salt, hash) = if (!newPin.isNullOrBlank()) {
            require(newPin.length >= 4) { "رمز PIN يجب أن يكون 4 أرقام على الأقل" }
            val s = PinSecurity.generateSalt()
            s to PinSecurity.hashPin(newPin, s)
        } else {
            target.pinSalt to target.pinHash
        }

        val updated = target.copy(
            role = UserRole.WORKER.name, // Enforce worker role invariant
            pinSalt = salt,
            pinHash = hash,
            permissionsJson = json.encodeToString(WorkerPermissions.serializer(), permissions),
            updatedAt = System.currentTimeMillis()
        )
        userDao.updateUser(updated)
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = "UPDATE_WORKER_PERMISSIONS",
                entityType = "users",
                entityId = workerId,
                details = "تحديث صلاحيات العامل: ${target.name}",
                createdBy = current.user.id
            )
        )
    }

    suspend fun toggleWorkerActive(workerId: String, active: Boolean): Result<Unit> = runCatching {
        val current = _activeSession.value ?: error("يجب تسجيل الدخول")
        require(current.role == UserRole.ADMIN) { "هذا الإجراء محصور بالمدير فقط" }
        val target = userDao.getUserById(workerId) ?: error("العامل غير موجود")
        require(target.role != UserRole.ADMIN.name) { "لا يمكن إيقاف حساب المدير" }

        userDao.setWorkerActive(workerId, active)
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = if (active) "ACTIVATE_WORKER" else "SUSPEND_WORKER",
                entityType = "users",
                entityId = workerId,
                details = "${if (active) "تفعيل" else "إيقاف"} العامل: ${target.name}",
                createdBy = current.user.id
            )
        )
    }

    suspend fun deleteWorker(workerId: String): Result<Unit> = runCatching {
        val current = _activeSession.value ?: error("يجب تسجيل الدخول")
        require(current.role == UserRole.ADMIN) { "حذف العمال محصور بالمدير فقط" }
        val target = userDao.getUserById(workerId) ?: error("العامل غير موجود")
        require(target.role != UserRole.ADMIN.name) { "لا يمكن حذف حساب المدير" }

        userDao.softDeleteWorker(workerId)
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = "DELETE_WORKER",
                entityType = "users",
                entityId = workerId,
                details = "حذف حساب العامل: ${target.name}",
                createdBy = current.user.id
            )
        )
    }

    suspend fun updateAdminSecurity(
        newPin: String?,
        biometricEnabled: Boolean,
        firebaseUser: FirebaseUser?
    ): Result<Unit> = runCatching {
        val current = _activeSession.value ?: error("يجب تسجيل الدخول")
        require(current.role == UserRole.ADMIN) { "تحديث أمان المدير محصور بالمدير فقط" }
        val admin = userDao.getAdminUser() ?: error("حساب المدير غير موجود")

        val (salt, hash) = if (!newPin.isNullOrBlank()) {
            require(newPin.length >= 4) { "رمز PIN يجب أن يكون 4 أرقام على الأقل" }
            val s = PinSecurity.generateSalt()
            s to PinSecurity.hashPin(newPin, s)
        } else {
            admin.pinSalt to admin.pinHash
        }

        val updated = admin.copy(
            pinSalt = salt,
            pinHash = hash,
            biometricEnabled = biometricEnabled,
            firebaseUid = firebaseUser?.uid ?: admin.firebaseUid,
            firebaseEmail = firebaseUser?.email ?: admin.firebaseEmail,
            updatedAt = System.currentTimeMillis()
        )
        userDao.updateUser(updated)
        _activeSession.value = current.copy(user = updated)
    }

    // Google Sign-In via Jetpack Credential Manager (Initial Verification for Tigris Encrypted Backup Only)
    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        val credentialManager = CredentialManager.create(activityContext)
        return try {
            val webClientId = activityContext.getString(R.string.default_web_client_id)
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
                val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
                val user = authResult.user ?: error("فشل استلام بيانات حساب Google")

                // Link to Admin row if already exists
                userDao.getAdminUser()?.let { admin ->
                    userDao.updateUser(
                        admin.copy(
                            firebaseUid = user.uid,
                            firebaseEmail = user.email,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("نوع بيانات اعتماد غير مدعوم"))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled by user or config mismatch", e)
            Result.failure(IllegalStateException("تم إلغاء تسجيل الدخول بحساب Google"))
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun attemptSilentGoogleSignIn(): FirebaseUser? {
        Firebase.auth.currentUser?.let { return it }
        return try {
            val credentialManager = CredentialManager.create(context)
            val webClientId = context.getString(R.string.default_web_client_id)
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val result = credentialManager.getCredential(context, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
                Firebase.auth.signInWithCredential(firebaseCred).await().user
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun signOutFirebase() {
        withContext(NonCancellable) {
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
            runCatching { Firebase.auth.signOut() }
        }
    }
}
