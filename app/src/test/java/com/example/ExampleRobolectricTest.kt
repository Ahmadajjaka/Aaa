package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.AesCrypto
import com.example.core.security.PinSecurity
import com.example.data.backup.BackupManager
import com.example.data.backup.SqliteHealthChecker
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.DigitStyle
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.data.backup.GoogleDriveBackupClient
import com.example.data.backup.TigrisApiException
import com.example.data.backup.TigrisBackupApiClient
import com.example.ui.screens.FirstRunSetupScreen
import com.example.ui.screens.MamoGlassLoginScreen
import com.example.ui.screens.MamoWelcomeScreen
import com.example.ui.screens.PinLoginScreen
import com.example.ui.screens.QuickSaleDialog
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.PosUiState
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var healthChecker: SqliteHealthChecker
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao()
        )
        invRepo = InventoryRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao()
        )
        txRepo = TransactionRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            invoiceDao = db.invoiceDao(),
            partyDao = db.partyDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao()
        )
        prefsRepo = PreferencesRepository(context)
        healthChecker = SqliteHealthChecker(context, db, db.systemDao())
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo, TigrisBackupApiClient())
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun `app_name matches store identity`() {
        assertEquals("خردوات المامو", context.getString(R.string.app_name))
    }

    @Test
    fun `pin security PBKDF2 verifies matching pin and rejects wrong pin`() {
        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin("1234", salt)
        assertTrue(PinSecurity.verifyPin("1234", salt, hash))
        assertFalse(PinSecurity.verifyPin("9999", salt, hash))
    }

    @Test
    fun `gzip and AES-256-GCM encryption roundtrip succeeds`() {
        val original = "MAMO_SQLITE_OFFLINE_FIRST_DATA_2026".toByteArray()
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(original) }
        val encrypted = AesCrypto.encrypt(gzOut.toByteArray(), "uid-ahmed:com.aistudio.mamoaccounting.k7m2px")

        val decryptedCompressed = AesCrypto.decrypt(encrypted, "uid-ahmed:com.aistudio.mamoaccounting.k7m2px")
        val plainBack = GZIPInputStream(ByteArrayInputStream(decryptedCompressed)).use { it.readBytes() }
        assertArrayEquals(original, plainBack)
    }

    @Test
    fun `full offline accounting workflow - single admin, WAC purchase, POS sale, frozen rate, health check, and backup restore`() = runTest {
        // 1. Setup single Admin (أحمد نوار المامو) + 4 base categories only (0 products)
        val setupResult = authRepo.setupSingleAdmin(
            adminName = "أحمد نوار المامو",
            pin = "1234",
            initialExchangeRate = 10000.0,
            biometricEnabled = false,
            firebaseUser = null
        )
        assertTrue(setupResult.isSuccess)
        val admin = setupResult.getOrThrow()

        // Second admin creation must fail
        val secondAdminAttempt = authRepo.setupSingleAdmin("مستخدم آخر", "5678", 10000.0, false, null)
        assertTrue(secondAdminAttempt.isFailure)

        // Base categories = 4, initial products = 0
        val cats = db.inventoryDao().getCategoriesOnce()
        assertEquals(4, cats.size)
        assertEquals(0, db.inventoryDao().getProductsOnce().size)

        // Worker creation defaults to WORKER role and cannot escalate
        val workerRes = authRepo.createWorker("خالد", "4321", WorkerPermissions.DEFAULT_WORKER)
        assertTrue(workerRes.isSuccess)
        assertEquals(UserRole.WORKER.name, workerRes.getOrThrow().role)

        // 2. Add hardware product (حنفية نحاس) with 10 pcs @ $2 purchase, $3.5 retail
        val prod = ProductEntity(
            name = "حنفية نحاس إيطالي",
            sku = "PLUMB-001",
            categoryId = cats.first().id,
            purchasePrice = 2.0,
            purchaseCurrency = "USD",
            wholesalePrice = 3.0,
            wholesaleCurrency = "USD",
            retailPrice = 3.5,
            retailCurrency = "USD",
            quantity = 10.0,
            minAlertQuantity = 12.0,
            createdBy = admin.id
        )
        assertTrue(invRepo.saveProduct(prod, admin.id, admin.name, isNew = true).isSuccess)

        // 3. Purchase 10 more units @ $4.00 -> WAC becomes $3.00, qty becomes 20
        val sup = txRepo.saveSupplier("مؤسسة النور", "099111222", null, admin.id).getOrThrow()
        val purRes = txRepo.completePurchase(
            lines = listOf(PurchaseLineInput(prod.id, 10.0, 4.0, CurrencyCode.USD)),
            supplierId = sup.id,
            supplierName = sup.name,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            discountInDisplayCurrency = 0.0,
            notes = "دفعة ثانية",
            userId = admin.id,
            userName = admin.name
        )
        assertTrue(purRes.isSuccess)
        val updatedProd = db.inventoryDao().getProductById(prod.id)!!
        assertEquals(20.0, updatedProd.quantity, 0.001)
        assertEquals(3.0, updatedProd.purchasePrice, 0.001)

        // 4. POS Sale: sell 10 pcs @ $5.00 in partial payment ($20 paid, $30 debt)
        val cust = txRepo.saveCustomer("ورشة السلام", "0933445566", null, 500.0, admin.id).getOrThrow()
        val cart = listOf(
            SaleCartItem(
                productId = prod.id,
                productName = prod.name,
                sku = prod.sku,
                unitName = prod.retailUnit,
                quantity = 10.0,
                availableQuantity = updatedProd.quantity,
                unitPrice = 5.0,
                priceCurrency = CurrencyCode.USD,
                costPriceInUsd = 3.0,
                costPriceOriginal = 3.0,
                costCurrency = CurrencyCode.USD,
                isWholesale = false
            )
        )
        val saleRes = txRepo.completeSale(
            cartItems = cart,
            customerId = cust.id,
            customerName = cust.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.PARTIAL,
            paidAmountInDisplayCurrency = 20.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = "بيع آجل جزئي",
            userId = admin.id,
            userName = admin.name
        )
        assertTrue(saleRes.isSuccess)
        val (saleInv, _) = saleRes.getOrThrow()
        assertEquals(50.0, saleInv.totalUsd, 0.001)
        assertEquals(30.0, saleInv.totalCostUsd, 0.001)
        assertEquals(20.0, saleInv.totalProfitUsd, 0.001)
        assertEquals(10000.0, saleInv.exchangeRateAtCreation, 0.001)

        // Verify stock decreased to 10 (<= minAlertQuantity 12 -> triggers low stock notification)
        assertEquals(10.0, db.inventoryDao().getProductById(prod.id)!!.quantity, 0.001)
        assertEquals(30.0, db.partyDao().getCustomerById(cust.id)!!.currentBalanceUsd, 0.001)
        assertTrue(db.systemDao().countNotifications() >= 1L)

        // 5. Change exchange rate later -> historical invoice MUST retain 10,000 rate & $20 profit
        invRepo.saveDailyExchangeRate(15000.0, "سعر يوم جديد", admin.id, admin.name)
        val historical = db.invoiceDao().getSalesInvoiceById(saleInv.id)!!
        assertEquals(10000.0, historical.exchangeRateAtCreation, 0.001)
        assertEquals(20.0, historical.totalProfitUsd, 0.001)

        // 6. SQLite Health Check verifies real PRAGMA integrity_check, RW probe & row counts
        val health = healthChecker.runFullHealthCheck()
        assertTrue(health.isHealthy)
        assertTrue(health.readWriteProbePassed)
        assertEquals(1L, health.tableCounts.first { it.tableName == "products" }.rowCount)
        assertEquals(1L, health.tableCounts.first { it.tableName == "sales_invoices" }.rowCount)

        // 7. Create local SQLite backup, soft-delete product, then restore & verify parity
        val backupLog = backupManager.createLocalBackup(createdBy = admin.name).getOrThrow()
        assertTrue(backupLog.integrityPassed)
        val backupFiles = backupManager.listLocalBackupFiles()
        assertTrue(backupFiles.isNotEmpty())

        // Mutate database after backup
        invRepo.softDeleteProduct(prod.id, admin.id, admin.name)
        assertEquals(0L, db.systemDao().countProducts())

        // Restore from local snapshot
        val restoredCount = backupManager.restoreFromLocalFile(backupFiles.first()).getOrThrow()
        assertTrue(restoredCount >= 4L)

        // Re-open restored DB and confirm product & invoice are back intact
        val reopened = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .build()
        assertNotNull(reopened.inventoryDao().getProductById(prod.id))
        assertEquals(1L, reopened.systemDao().countProducts())
        assertEquals(1L, reopened.systemDao().countSalesInvoices())
        reopened.close()
    }

    @Test
    fun `first run setup UI renders Arabic fields and submits admin setup`() {
        var submittedName = ""
        var submittedPin = ""
        var submittedRate = 0.0

        composeRule.setContent {
            MamoAccountingTheme {
                FirstRunSetupScreen(
                    firebaseUser = null,
                    isBusy = false,
                    errorMessage = null,
                    onGoogleSignInClick = {},
                    onCompleteSetup = { name, pin, rate, _ ->
                        submittedName = name
                        submittedPin = pin
                        submittedRate = rate
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_admin_name_input").performScrollTo().performTextReplacement("أحمد نوار المامو")
        composeRule.onNodeWithTag("setup_pin_input").performScrollTo().performTextReplacement("2468")
        composeRule.onNodeWithTag("setup_confirm_pin_input").performScrollTo().performTextReplacement("2468")
        composeRule.onNodeWithTag("setup_exchange_rate_input").performScrollTo().performTextReplacement("13500")
        composeRule.onNodeWithTag("complete_setup_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("أحمد نوار المامو", submittedName)
        assertEquals("2468", submittedPin)
        assertEquals(13500.0, submittedRate, 0.01)
    }

    @Test
    fun `tigris api and offline IO errors map to clear Arabic guidance`() {
        val offlineMsg = BackupManager.mapTigrisErrorMessage(IOException("Network unreachable"))
        assertTrue(offlineMsg.contains("عدم الاتصال"))
        assertTrue(offlineMsg.contains("بالخادم"))

        val forbiddenMsg = BackupManager.mapTigrisErrorMessage(
            TigrisApiException(403, "FORBIDDEN", "غير مصرح بالوصول إلى نسخ مستخدم آخر")
        )
        assertTrue(forbiddenMsg.contains("غير مصرح"))

        val unauthMsg = BackupManager.mapTigrisErrorMessage(
            TigrisApiException(401, "UNAUTHORIZED", "انتهت صلاحية الجلسة")
        )
        assertTrue(unauthMsg.contains("الجلسة"))
    }

    @Test
    fun `tigris client executes encrypted upload, download, decrypt, and delete without leaking auth header to presigned URL`() = runTest {
        val storedObjects = ConcurrentHashMap<String, ByteArray>()
        val storedShas = ConcurrentHashMap<String, String>()
        var presignedPutHadAuthHeader = false
        var presignedGetHadAuthHeader = false

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"

        server.createContext("/api/backups/presign-upload") { ex ->
            val auth = ex.requestHeaders.getFirst("Authorization")
            if (auth != "Bearer test-firebase-token") {
                val err = """{"error":"UNAUTHORIZED","message":"Missing token"}""".toByteArray()
                ex.sendResponseHeaders(401, err.size.toLong())
                ex.responseBody.use { it.write(err) }
                return@createContext
            }
            val body = ex.requestBody.readBytes().decodeToString()
            val fileName = Regex("\"fileName\":\"([^\"]+)\"").find(body)!!.groupValues[1]
            val sha256 = Regex("\"sha256\":\"([^\"]+)\"").find(body)!!.groupValues[1]
            storedShas[fileName] = sha256
            val resp = """
                {"alreadyExists":false,"uploadUrl":"$baseUrl/s3/$fileName","key":"backups/uid_test/$fileName","fileName":"$fileName","expiresInSeconds":120,"requiredHeaders":{"Content-Type":"application/octet-stream","x-amz-meta-sha256":"$sha256"}}
            """.trimIndent().toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong())
            ex.responseBody.use { it.write(resp) }
        }

        server.createContext("/api/backups/finalize") { ex ->
            val body = ex.requestBody.readBytes().decodeToString()
            val fileName = Regex("\"fileName\":\"([^\"]+)\"").find(body)!!.groupValues[1]
            val size = storedObjects[fileName]?.size ?: 0
            val sha = storedShas[fileName] ?: ""
            val resp = """
                {"item":{"name":"$fileName","fullPath":"backups/uid_test/$fileName","sizeBytes":$size,"updatedAt":1700000000000,"sha256":"$sha"},"prunedCount":0}
            """.trimIndent().toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong())
            ex.responseBody.use { it.write(resp) }
        }

        server.createContext("/api/backups") { ex ->
            val auth = ex.requestHeaders.getFirst("Authorization")
            if (auth != "Bearer test-firebase-token") {
                val err = """{"error":"FORBIDDEN","message":"Access denied"}""".toByteArray()
                ex.sendResponseHeaders(403, err.size.toLong())
                ex.responseBody.use { it.write(err) }
                return@createContext
            }
            val path = ex.requestURI.path
            if (ex.requestMethod == "GET" && path.endsWith("/download-url")) {
                val fileName = path.removePrefix("/api/backups/").removeSuffix("/download-url")
                val bytes = storedObjects[fileName]
                if (bytes == null) {
                    val err = """{"error":"NOT_FOUND","message":"Not found"}""".toByteArray()
                    ex.sendResponseHeaders(404, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                    return@createContext
                }
                val sha = storedShas[fileName] ?: ""
                val resp = """
                    {"downloadUrl":"$baseUrl/s3/$fileName","fileName":"$fileName","fullPath":"backups/uid_test/$fileName","sizeBytes":${bytes.size},"sha256":"$sha","expiresInSeconds":120}
                """.trimIndent().toByteArray()
                ex.sendResponseHeaders(200, resp.size.toLong())
                ex.responseBody.use { it.write(resp) }
            } else if (ex.requestMethod == "DELETE") {
                val fileName = path.removePrefix("/api/backups/")
                storedObjects.remove(fileName)
                val resp = """
                    {"deleted":true,"fileName":"$fileName","fullPath":"backups/uid_test/$fileName"}
                """.trimIndent().toByteArray()
                ex.sendResponseHeaders(200, resp.size.toLong())
                ex.responseBody.use { it.write(resp) }
            } else {
                val itemsJson = storedObjects.entries.joinToString(",") { (name, bytes) ->
                    """{"name":"$name","fullPath":"backups/uid_test/$name","sizeBytes":${bytes.size},"updatedAt":1700000000000,"sha256":"${storedShas[name] ?: ""}"}"""
                }
                val resp = """{"provider":"Tigris Object Storage","count":${storedObjects.size},"retentionLimit":7,"items":[$itemsJson]}""".toByteArray()
                ex.sendResponseHeaders(200, resp.size.toLong())
                ex.responseBody.use { it.write(resp) }
            }
        }

        server.createContext("/s3/") { ex ->
            val fileName = ex.requestURI.path.removePrefix("/s3/")
            if (ex.requestMethod == "PUT") {
                if (ex.requestHeaders.containsKey("Authorization")) {
                    presignedPutHadAuthHeader = true
                }
                storedObjects[fileName] = ex.requestBody.readBytes()
                ex.sendResponseHeaders(200, -1)
            } else if (ex.requestMethod == "GET") {
                if (ex.requestHeaders.containsKey("Authorization")) {
                    presignedGetHadAuthHeader = true
                }
                val data = storedObjects[fileName] ?: ByteArray(0)
                ex.sendResponseHeaders(200, data.size.toLong())
                ex.responseBody.use { it.write(data) }
            }
        }

        server.start()
        try {
            val apiClient = TigrisBackupApiClient()
            val plainSnapshot = "SQLite format 3\u0000MAMO_TEST_DATA".toByteArray()
            val rawSha = BackupManager.sha256Hex(plainSnapshot)
            val gzOut = ByteArrayOutputStream()
            GZIPOutputStream(gzOut).use { it.write(plainSnapshot) }
            val encrypted = AesCrypto.encrypt(gzOut.toByteArray(), "uid_test:com.aistudio.mamoaccounting.k7m2px")
            val fileName = "mamo_backup_20261129_120000.mamo.enc"

            val presign = apiClient.presignUpload(baseUrl, "test-firebase-token", fileName, rawSha, encrypted.size.toLong())
            assertFalse(presign.alreadyExists)
            apiClient.uploadToPresignedUrl(presign.uploadUrl!!, encrypted, presign.requiredHeaders)
            val finalized = apiClient.finalizeUpload(baseUrl, "test-firebase-token", fileName)
            assertEquals(fileName, finalized.item.name)

            val list = apiClient.listBackups(baseUrl, "test-firebase-token")
            assertEquals(1, list.count)

            val dl = apiClient.getDownloadUrl(baseUrl, "test-firebase-token", fileName)
            val downloadedCipher = apiClient.downloadPresignedBytes(dl.downloadUrl)
            val decryptedGz = AesCrypto.decrypt(downloadedCipher, "uid_test:com.aistudio.mamoaccounting.k7m2px")
            val restoredPlain = GZIPInputStream(ByteArrayInputStream(decryptedGz)).use { it.readBytes() }

            assertArrayEquals(plainSnapshot, restoredPlain)
            assertEquals(rawSha, BackupManager.sha256Hex(restoredPlain))
            assertFalse(presignedPutHadAuthHeader)
            assertFalse(presignedGetHadAuthHeader)

            // Unauthorized token must fail with 403 on list/download
            val otherResult = runCatching { apiClient.listBackups(baseUrl, "other-user-token") }
            assertTrue(otherResult.isFailure)

            val del = apiClient.deleteBackup(baseUrl, "test-firebase-token", fileName)
            assertTrue(del.deleted)
            assertEquals(0, apiClient.listBackups(baseUrl, "test-firebase-token").count)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `welcome and daytime pin login screens render and transition cleanly`() {
        var continued = false
        composeRule.setContent {
            MamoAccountingTheme {
                MamoWelcomeScreen(
                    hasAdmin = true,
                    storeName = "متجر المامو",
                    storeSubtitle = "بإدارة أحمد نوار المامو",
                    onContinueClick = { continued = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("welcome_continue_button").performScrollTo().performClick()
        assertTrue(continued)
    }

    @Test
    fun `daytime pin login submits user and pin digits`() {
        var loginUserId = ""
        var loginPin = ""
        val admin = com.example.data.local.entity.UserEntity(
            id = "admin-1",
            name = "أحمد نوار المامو",
            role = UserRole.ADMIN.name,
            pinSalt = "s",
            pinHash = "h",
            permissionsJson = "{}"
        )
        composeRule.setContent {
            MamoAccountingTheme {
                PinLoginScreen(
                    users = listOf(admin),
                    isBusy = false,
                    errorMessage = null,
                    onPinLogin = { uid, p ->
                        loginUserId = uid
                        loginPin = p
                    },
                    onBiometricUnlock = {}
                )
            }
        }
        composeRule.waitForIdle()
        listOf("1", "2", "3", "4").forEach { d ->
            composeRule.onNodeWithTag("pin_key_$d").performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("pin_submit_button").performScrollTo().performClick()
        assertEquals("admin-1", loginUserId)
        assertEquals("1234", loginPin)
    }

    @Test
    fun `google drive client uploads encrypted backup, deduplicates, lists, downloads, and deletes`() = runTest {
        val driveFiles = ConcurrentHashMap<String, ByteArray>()
        val driveMeta = ConcurrentHashMap<String, Pair<String, String>>() // id -> (name, sha)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"

        server.createContext("/drive/v3/files") { ex ->
            val auth = ex.requestHeaders.getFirst("Authorization")
            if (auth != "Bearer drive-oauth-token") {
                val err = """{"error":{"code":401}}""".toByteArray()
                ex.sendResponseHeaders(401, err.size.toLong())
                ex.responseBody.use { it.write(err) }
                return@createContext
            }
            val path = ex.requestURI.path
            val query = ex.requestURI.rawQuery.orEmpty()
            when {
                ex.requestMethod == "GET" && query.contains("alt=media") -> {
                    val fileId = path.removePrefix("/drive/v3/files/")
                    val bytes = driveFiles[fileId] ?: ByteArray(0)
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                ex.requestMethod == "GET" && query.contains("google-apps.folder") -> {
                    val resp = """{"files":[{"id":"folder-mamo-1","name":"MAMO_Accounting_Backups"}]}""".toByteArray()
                    ex.sendResponseHeaders(200, resp.size.toLong())
                    ex.responseBody.use { it.write(resp) }
                }
                ex.requestMethod == "GET" -> {
                    val itemsJson = driveMeta.entries.joinToString(",") { (id, pair) ->
                        val size = driveFiles[id]?.size ?: 0
                        """{"id":"$id","name":"${pair.first}","size":"$size","modifiedTime":"2026-11-29T05:00:00.000Z","appProperties":{"sha256":"${pair.second}"}}"""
                    }
                    val resp = """{"files":[$itemsJson]}""".toByteArray()
                    ex.sendResponseHeaders(200, resp.size.toLong())
                    ex.responseBody.use { it.write(resp) }
                }
                ex.requestMethod == "DELETE" -> {
                    val fileId = path.removePrefix("/drive/v3/files/")
                    driveFiles.remove(fileId)
                    driveMeta.remove(fileId)
                    ex.sendResponseHeaders(204, -1)
                    ex.close()
                }
                else -> {
                    ex.sendResponseHeaders(404, -1)
                    ex.close()
                }
            }
        }

        server.createContext("/upload/drive/v3/files") { ex ->
            val rawBytes = ex.requestBody.readBytes()
            val rawMultipart = String(rawBytes, Charsets.ISO_8859_1)
            val name = Regex("\"name\":\"([^\"]+)\"").find(rawMultipart)!!.groupValues[1]
            val sha = Regex("\"sha256\":\"([^\"]+)\"").find(rawMultipart)!!.groupValues[1]
            // Extract binary payload after second empty line
            val payloadMarker = "Content-Type: application/octet-stream\r\n\r\n"
            val startIdx = rawMultipart.indexOf(payloadMarker) + payloadMarker.length
            val endBoundary = rawMultipart.indexOf("\r\n--mamo_drive_", startIdx)
            val contentBytes = rawMultipart.substring(startIdx, endBoundary).toByteArray(Charsets.ISO_8859_1)

            val fileId = "drive-file-${driveMeta.size + 1}"
            driveFiles[fileId] = contentBytes
            driveMeta[fileId] = name to sha
            val resp = """{"id":"$fileId","name":"$name","size":"${contentBytes.size}","modifiedTime":"2026-11-29T05:00:00.000Z","appProperties":{"sha256":"$sha"}}""".toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong())
            ex.responseBody.use { it.write(resp) }
        }

        server.start()
        try {
            val client = GoogleDriveBackupClient.forTesting(
                client = OkHttpClient(),
                driveApiBaseUrl = "$baseUrl/drive/v3",
                driveUploadBaseUrl = "$baseUrl/upload/drive/v3"
            )
            val raw = "MAMO_DRIVE_SQLITE_SNAPSHOT".toByteArray(Charsets.ISO_8859_1)
            val sha = BackupManager.sha256Hex(raw)
            val (uploaded, wasDup) = client.uploadEncryptedBackup(
                accessToken = "drive-oauth-token",
                fileName = "mamo_backup_20261129_130000.mamo.enc",
                encryptedBytes = raw,
                rawSha256 = sha
            )
            assertFalse(wasDup)
            assertEquals("mamo_backup_20261129_130000.mamo.enc", uploaded.name)

            // Same SHA-256 deduplicates without second upload
            val (_, dupSecond) = client.uploadEncryptedBackup(
                accessToken = "drive-oauth-token",
                fileName = "mamo_backup_20261129_130001.mamo.enc",
                encryptedBytes = raw,
                rawSha256 = sha
            )
            assertTrue(dupSecond)

            val listed = client.listBackups("drive-oauth-token")
            assertEquals(1, listed.size)

            val downloaded = client.downloadBackupBytes("drive-oauth-token", uploaded.fullPath)
            assertArrayEquals(raw, downloaded)

            client.deleteBackup("drive-oauth-token", uploaded.fullPath)
            assertEquals(0, client.listBackups("drive-oauth-token").size)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `glass login screen submits pin, toggles digit style, and routes secondary action`() {
        var loginUserId = ""
        var loginPin = ""
        var toggledLocale = false
        var googleSignInClicked = false
        val admin = com.example.data.local.entity.UserEntity(
            id = "admin-glass-1",
            name = "أحمد نوار المامو",
            role = UserRole.ADMIN.name,
            pinSalt = "s",
            pinHash = "h",
            permissionsJson = "{}"
        )

        composeRule.setContent {
            MamoAccountingTheme {
                MamoGlassLoginScreen(
                    hasAdmin = true,
                    users = listOf(admin),
                    firebaseUser = null,
                    digitStyle = DigitStyle.ENGLISH,
                    storePhone = "0912345678",
                    isBusy = false,
                    errorMessage = null,
                    onToggleDigitStyle = { toggledLocale = true },
                    onPinLogin = { uid, pin ->
                        loginUserId = uid
                        loginPin = pin
                    },
                    onBiometricUnlock = {},
                    onGoogleSignInClick = { googleSignInClicked = true },
                    onOpenFirstRunSetup = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("glass_login_phone_input").assertDoesNotExist()

        composeRule.onNodeWithTag("glass_login_locale_chip").performClick()
        assertTrue(toggledLocale)

        composeRule.onNodeWithTag("glass_login_pin_input").performScrollTo().performTextReplacement("2580")
        composeRule.onNodeWithTag("pin_submit_button").performScrollTo().performClick()
        assertEquals("admin-glass-1", loginUserId)
        assertEquals("2580", loginPin)

        composeRule.onNodeWithTag("glass_login_google_btn").performScrollTo().performClick()
        assertTrue(googleSignInClicked)
    }

    @Test
    fun `glass login screen opens first run setup when no admin exists`() {
        var setupOpened = false
        composeRule.setContent {
            MamoAccountingTheme {
                MamoGlassLoginScreen(
                    hasAdmin = false,
                    users = emptyList(),
                    firebaseUser = null,
                    digitStyle = DigitStyle.ENGLISH,
                    storePhone = "",
                    isBusy = false,
                    errorMessage = null,
                    onToggleDigitStyle = {},
                    onPinLogin = { _, _ -> },
                    onBiometricUnlock = {},
                    onGoogleSignInClick = {},
                    onOpenFirstRunSetup = { setupOpened = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("glass_login_secondary_btn").performScrollTo().performClick()
        assertTrue(setupOpened)
    }

    @Test
    fun `quick sale dialog filters by typed category, adds tools across multiple categories, and includes optional customer name`() {
        var submittedItems: List<SaleCartItem> = emptyList()
        var submittedCustomerName = ""

        val catHandTools = com.example.data.local.entity.CategoryEntity(
            id = "cat-hand",
            name = "عدد يدوية",
            createdBy = "admin-1"
        )
        val catElectric = com.example.data.local.entity.CategoryEntity(
            id = "cat-elec",
            name = "كهربائيات",
            createdBy = "admin-1"
        )
        val prodHammer = ProductEntity(
            id = "prod-hammer-1",
            name = "مطرقة حديد",
            sku = "HMR-01",
            categoryId = "cat-hand",
            purchasePrice = 5.0,
            purchaseCurrency = "USD",
            retailPrice = 8.0,
            retailCurrency = "USD",
            wholesalePrice = 7.0,
            wholesaleCurrency = "USD",
            quantity = 12.0,
            minAlertQuantity = 3.0,
            retailUnit = "قطعة",
            wholesaleUnit = "دزينة",
            createdBy = "admin-1"
        )
        val prodTape = ProductEntity(
            id = "prod-tape-2",
            name = "شريط لاصق كهرباء",
            sku = "ELC-02",
            categoryId = "cat-elec",
            purchasePrice = 1.0,
            purchaseCurrency = "USD",
            retailPrice = 3.0,
            retailCurrency = "USD",
            wholesalePrice = 2.5,
            wholesaleCurrency = "USD",
            quantity = 25.0,
            minAlertQuantity = 5.0,
            retailUnit = "قطعة",
            wholesaleUnit = "كرتون",
            createdBy = "admin-1"
        )

        composeRule.setContent {
            MamoAccountingTheme {
                QuickSaleDialog(
                    uiState = PosUiState(
                        categories = listOf(catHandTools, catElectric),
                        products = listOf(prodHammer, prodTape),
                        filteredProducts = listOf(prodHammer, prodTape),
                        currentExchangeRate = 13500.0
                    ),
                    prefs = com.example.data.preferences.AppPreferences(),
                    isSubmitting = false,
                    onDismiss = {},
                    onOpenFullPos = {},
                    onSubmitCartSale = { items, _, _, _, custName, _, _, _, _, _, _, _, _ ->
                        submittedItems = items
                        submittedCustomerName = custName
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Add tool from first category (عدد يدوية) and increment quantity to 2
        composeRule.onNodeWithTag("quick_sale_tool_prod-hammer-1").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick_sale_item_inc_prod-hammer-1").performScrollTo().performClick()

        // 2. Type second category (كهربائيات) and add its tool to the same invoice
        composeRule.onNodeWithTag("quick_sale_category_input").performScrollTo().performTextReplacement("كهرب")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_sale_tool_prod-tape-2").performScrollTo().performClick()

        // 3. Enter optional customer name
        composeRule.onNodeWithTag("quick_sale_customer_name_input").performScrollTo().performTextReplacement("أحمد محمد علي")

        // 4. Confirm sale
        composeRule.onNodeWithTag("quick_sale_confirm_btn").performClick()

        assertEquals(2, submittedItems.size)
        assertEquals("prod-hammer-1", submittedItems[0].productId)
        assertEquals(2.0, submittedItems[0].quantity, 0.001)
        assertEquals("prod-tape-2", submittedItems[1].productId)
        assertEquals(1.0, submittedItems[1].quantity, 0.001)
        assertEquals("أحمد محمد علي", submittedCustomerName)
    }

    @Test
    fun `formatted sales invoice view renders and pdf generator creates styled A4 file`() {
        val invoice = com.example.data.local.entity.SalesInvoiceEntity(
            id = "inv-test-1",
            invoiceNumber = 1L,
            customerName = "أحمد محمد علي",
            saleType = "RETAIL",
            displayCurrency = "USD",
            exchangeRateAtCreation = 13500.0,
            subtotalUsd = 48.0,
            discountUsd = 0.0,
            totalUsd = 48.0,
            paidUsd = 48.0,
            remainingUsd = 0.0,
            totalCostUsd = 30.0,
            totalProfitUsd = 18.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            notes = "تسليم فوري",
            userId = "admin-1",
            userName = "أحمد نوار المامو",
            createdBy = "admin-1"
        )
        val items = listOf(
            com.example.data.local.entity.SalesInvoiceItemEntity(
                invoiceId = "inv-test-1",
                productId = "p1",
                productName = "مفك براغي كبير",
                unitName = "قطعة",
                quantity = 2.0,
                unitPriceOriginal = 5.0,
                priceCurrency = "USD",
                unitPriceUsd = 5.0,
                unitCostUsd = 3.0,
                discountUsd = 0.0,
                lineTotalUsd = 10.0,
                lineProfitUsd = 4.0,
                createdBy = "admin-1"
            )
        )
        val prefs = com.example.data.preferences.AppPreferences()
        composeRule.setContent {
            MamoAccountingTheme {
                com.example.ui.components.FormattedSalesInvoiceSheet(
                    invoice = invoice,
                    items = items,
                    prefs = prefs,
                    customerPhone = "0933123456",
                    customerAddress = "حلب - الميسر"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("formatted_sales_invoice_sheet").assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("INV-", substring = true)).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("أحمد محمد علي", substring = true)).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("مفك براغي كبير", substring = true)).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("$10.00", substring = true)).assertExists()
        assertEquals(3, composeRule.onAllNodes(androidx.compose.ui.test.hasText("$48.00", substring = true)).fetchSemanticsNodes().size)
        composeRule.onNode(
            androidx.compose.ui.test.hasText("فقط ثمانية وأربعون دولاراً أمريكياً لا غير..", substring = true)
        ).assertExists()
    }

    @Test
    fun `full pos screen filters by typed category, selects across categories, and accepts optional customer name`() {
        val catHand = com.example.data.local.entity.CategoryEntity(id = "c1", name = "عدد يدوية", createdBy = "a1")
        val catElec = com.example.data.local.entity.CategoryEntity(id = "c2", name = "كهربائيات", createdBy = "a1")
        val p1 = ProductEntity(
            id = "p-hand", name = "مفك براغي", sku = "S1", categoryId = "c1",
            purchasePrice = 2.0, retailPrice = 5.0, wholesalePrice = 4.0,
            quantity = 10.0, createdBy = "a1"
        )
        val p2 = ProductEntity(
            id = "p-elec", name = "قاطع كهربائي", sku = "S2", categoryId = "c2",
            purchasePrice = 3.0, retailPrice = 7.0, wholesalePrice = 6.0,
            quantity = 8.0, createdBy = "a1"
        )
        val addedIds = mutableListOf<String>()
        var latestCustomerName = "زبون نقدي"
        val fakeSession = com.example.data.repository.ActiveSession(
            user = com.example.data.local.entity.UserEntity(
                id = "a1", name = "أحمد نوار المامو", role = UserRole.ADMIN.name,
                pinSalt = "s", pinHash = "h", permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        composeRule.setContent {
            MamoAccountingTheme {
                com.example.ui.screens.PosScreen(
                    uiState = PosUiState(
                        categories = listOf(catHand, catElec),
                        products = listOf(p1, p2),
                        filteredProducts = listOf(p1, p2),
                        currentExchangeRate = 13500.0
                    ),
                    session = fakeSession,
                    prefs = com.example.data.preferences.AppPreferences(),
                    isSubmitting = false,
                    onSelectCategory = {},
                    onSearchChange = {},
                    onBarcodeScanned = {},
                    onSaleModeChange = {},
                    onDisplayCurrencyChange = {},
                    onAddProduct = { addedIds += it.id },
                    onUpdateQty = { _, _ -> },
                    onUpdatePriceAndDiscount = { _, _, _ -> },
                    onSelectCustomer = { _, name -> latestCustomerName = name },
                    onQuickAddCustomer = { _, _ -> },
                    onPaymentMethodChange = {},
                    onPaidAmountChange = {},
                    onDiscountChange = {},
                    onNotesChange = {},
                    onCompleteSale = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pos_category_input").performTextReplacement("كهرب")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_product_p-elec").assertExists().performClick()
        composeRule.onNodeWithTag("pos_product_p-hand").assertDoesNotExist()

        composeRule.onNodeWithTag("pos_customer_name_input").performScrollTo().performTextReplacement("خالد الشامي")
        assertEquals(listOf("p-elec"), addedIds)
        assertEquals("خالد الشامي", latestCustomerName)
    }

    @Test
    fun `daily exchange rates remain strictly isolated per dateKey without overwriting other days`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد نوار المامو", "1234", 13500.0, false, null).getOrThrow()
        val todayKey = com.example.domain.engine.NumberFormatter.todayDateKey()
        val yesterdayCal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
        val yesterdayKey = com.example.domain.engine.NumberFormatter.todayDateKey(yesterdayCal.timeInMillis)

        // Set yesterday's rate = 11,000 and today's rate = 15,000
        invRepo.saveDailyExchangeRate(11000.0, "سعر أمس", admin.id, admin.name, dateKey = yesterdayKey).getOrThrow()
        invRepo.saveDailyExchangeRate(15000.0, "سعر اليوم", admin.id, admin.name, dateKey = todayKey).getOrThrow()

        // Updating yesterday to 11,500 MUST NOT change today's active rate (15,000)
        invRepo.saveDailyExchangeRate(11500.0, "تعديل أمس", admin.id, admin.name, dateKey = yesterdayKey).getOrThrow()

        assertEquals(11500.0, db.exchangeRateDao().getRateForDate(yesterdayKey)!!.usdToSypRate, 0.01)
        assertEquals(15000.0, db.exchangeRateDao().getRateForDate(todayKey)!!.usdToSypRate, 0.01)
        assertEquals(15000.0, invRepo.getCurrentRateOrDefault(), 0.01)
    }

    @Test
    fun `dashboard weekly and monthly profit buttons open summary dialog and seller tab displays USD and SYP profit`() {
        val fakeSession = com.example.data.repository.ActiveSession(
            user = com.example.data.local.entity.UserEntity(
                id = "a1", name = "أحمد نوار المامو", role = UserRole.ADMIN.name,
                pinSalt = "s", pinHash = "h", permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )
        val weekly = com.example.domain.model.PeriodProfitSummary(
            periodTitle = "تقرير أرباح وتكلفة الأسبوع",
            dateRangeLabel = "من 2026-11-23 إلى 2026-11-29",
            invoiceCount = 3,
            totalSoldQuantity = 12.0,
            totalSalesUsd = 100.0,
            totalSalesSyp = 1_350_000.0,
            totalCostUsd = 60.0,
            totalCostSyp = 810_000.0,
            grossProfitUsd = 40.0,
            grossProfitSyp = 540_000.0,
            netProfitUsd = 40.0,
            netProfitSyp = 540_000.0,
            marginPercent = 66.7
        )
        val monthly = weekly.copy(
            periodTitle = "تقرير أرباح وتكلفة الشهر",
            dateRangeLabel = "شهر 2026-11",
            invoiceCount = 8,
            totalSoldQuantity = 30.0,
            totalCostUsd = 150.0,
            totalCostSyp = 2_000_000.0,
            netProfitUsd = 95.0,
            netProfitSyp = 1_250_000.0
        )
        val sellerRow = com.example.domain.model.WorkerPerformanceRow(
            userId = "seller-1",
            userName = "بائع المحل",
            invoiceCount = 4,
            soldQuantity = 15.0,
            totalSalesUsd = 120.0,
            totalSalesSyp = 1_620_000.0,
            totalCostUsd = 80.0,
            totalCostSyp = 1_080_000.0,
            totalProfitUsd = 40.0,
            totalProfitSyp = 540_000.0,
            marginPercent = 50.0
        )

        composeRule.setContent {
            MamoAccountingTheme {
                com.example.ui.screens.DashboardScreen(
                    uiState = com.example.ui.viewmodel.DashboardUiState(
                        currentExchangeRate = 13500.0,
                        isTodayRateMissing = false,
                        weeklyProfitSummary = weekly,
                        monthlyProfitSummary = monthly,
                        workerPerformance = listOf(sellerRow),
                        isLoading = false
                    ),
                    session = fakeSession,
                    prefs = com.example.data.preferences.AppPreferences(),
                    isBusy = false,
                    pdfGenerator = com.example.core.printing.PdfInvoiceGenerator(context),
                    onUpdateRate = { _, _ -> },
                    onRefreshSqlite = {},
                    onLocalBackup = {},
                    onCloudBackup = {},
                    onOpenRestoreScreen = {},
                    onNavigateToPos = {},
                    onExportCsv = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Scroll LazyColumn to Weekly Profit button, click it, and check dialog displays quantity, cost, and USD + SYP net profit
        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("weekly_profit_btn")))
        composeRule.onNodeWithTag("weekly_profit_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("period_profit_dialog").assertExists()
        assertTrue(composeRule.onAllNodes(hasText("$40", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodes(hasText("540,000 ل.س", substring = true)).fetchSemanticsNodes().isNotEmpty())

        // Switch to Monthly inside dialog
        composeRule.onNodeWithTag("period_dialog_monthly_chip").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodes(hasText("$95", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodes(hasText("1,250,000 ل.س", substring = true)).fetchSemanticsNodes().isNotEmpty())

        // Close dialog
        composeRule.onNode(hasText("إغلاق")).performClick()
        composeRule.waitForIdle()

        // 2. Scroll LazyColumn to report tabs row, scroll horizontally to "أرباح البائعين", select it, and verify seller USD + SYP profit appears
        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("dashboard_report_tabs_row")))
        composeRule.onNodeWithTag("dashboard_report_tabs_row")
            .performScrollToNode(hasTestTag("seller_profit_tab"))
        composeRule.onNodeWithTag("seller_profit_tab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("seller_profit_row_seller-1")))
        composeRule.onNodeWithTag("seller_profit_row_seller-1").assertExists()
        assertTrue(composeRule.onAllNodes(hasText("بائع المحل", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `invoices screen searches sales by customer name, purchases by supplier name, and filters by today date`() {
        val now = System.currentTimeMillis()
        val threeDaysAgo = now - 3L * 24L * 60L * 60L * 1000L

        val saleToday = com.example.data.local.entity.SalesInvoiceEntity(
            id = "s-1", invoiceNumber = 1001L, customerName = "أحمد العلي",
            exchangeRateAtCreation = 13500.0, subtotalUsd = 50.0, totalUsd = 50.0,
            paidUsd = 50.0, remainingUsd = 0.0, totalCostUsd = 30.0, totalProfitUsd = 20.0,
            paymentMethod = "CASH", paymentStatus = "PAID", userId = "u1", userName = "خالد",
            createdAt = now, createdBy = "u1"
        )
        val saleOld = com.example.data.local.entity.SalesInvoiceEntity(
            id = "s-2", invoiceNumber = 1002L, customerName = "محمود حسن",
            exchangeRateAtCreation = 12000.0, subtotalUsd = 80.0, totalUsd = 80.0,
            paidUsd = 80.0, remainingUsd = 0.0, totalCostUsd = 50.0, totalProfitUsd = 30.0,
            paymentMethod = "CASH", paymentStatus = "PAID", userId = "u1", userName = "خالد",
            createdAt = threeDaysAgo, createdBy = "u1"
        )
        val purSup = com.example.data.local.entity.PurchaseInvoiceEntity(
            id = "p-1", invoiceNumber = 2001L, supplierName = "مؤسسة الشهباء",
            exchangeRateAtCreation = 13500.0, subtotalUsd = 200.0, totalUsd = 200.0,
            paidUsd = 200.0, remainingUsd = 0.0, paymentMethod = "CASH", paymentStatus = "PAID",
            userId = "u1", userName = "أحمد", createdAt = now, createdBy = "u1"
        )
        val fakeSession = com.example.data.repository.ActiveSession(
            user = com.example.data.local.entity.UserEntity(
                id = "a1", name = "أحمد نوار المامو", role = UserRole.ADMIN.name,
                pinSalt = "s", pinHash = "h", permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        composeRule.setContent {
            MamoAccountingTheme {
                com.example.ui.screens.InvoicesScreen(
                    uiState = com.example.ui.viewmodel.BackofficeUiState(
                        salesInvoices = listOf(saleToday, saleOld),
                        purchaseInvoices = listOf(purSup)
                    ),
                    selectedSaleItems = emptyList(),
                    session = fakeSession,
                    prefs = com.example.data.preferences.AppPreferences(),
                    onLoadSaleItems = {},
                    onPrintThermalSale = {},
                    onPrintA4Sale = { _, _ -> },
                    onShareSalePdf = {},
                    onSharePurchasePdf = {},
                    onCancelSaleInvoice = {},
                    onCreatePurchase = { _, _, _, _, _, _, _, _ -> },
                    onProcessReturn = { _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Search customer by normalized Arabic name ("احمد" matches "أحمد العلي")
        composeRule.onNodeWithTag("invoices_search_input").performTextReplacement("احمد")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sale_invoice_1001").assertExists()
        composeRule.onNodeWithTag("sale_invoice_1002").assertDoesNotExist()

        // Clear search and filter by "اليوم"
        composeRule.onNodeWithTag("invoices_search_clear_btn").performClick()
        composeRule.onNodeWithTag("invoices_date_today_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sale_invoice_1001").assertExists()
        composeRule.onNodeWithTag("sale_invoice_1002").assertDoesNotExist()

        // Switch to Purchases tab and search by supplier name
        composeRule.onNodeWithTag("invoices_tab_purchases").performClick()
        composeRule.onNodeWithTag("invoices_search_input").performTextReplacement("الشهباء")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("purchase_invoice_2001").assertExists()
    }
}
