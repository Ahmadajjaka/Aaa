package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class RepricePreviewItem(
    val productId: String,
    val name: String,
    val oldRetailPrice: Double,
    val newRetailPrice: Double,
    val oldWholesalePrice: Double,
    val newWholesalePrice: Double,
    val retailCurrency: String
)

@Singleton
class InventoryRepository @Inject constructor(
    private val db: MamoDatabase,
    private val inventoryDao: InventoryDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val financeDao: FinanceDao,
    private val systemDao: SystemDao
) {
    val categories: Flow<List<CategoryEntity>> = inventoryDao.observeCategories()
    val products: Flow<List<ProductEntity>> = inventoryDao.observeProducts()
    val latestRate: Flow<ExchangeRateEntity?> = exchangeRateDao.observeLatestRate()
    val rateHistory: Flow<List<ExchangeRateEntity>> = exchangeRateDao.observeRateHistory()
    val allPriceHistory: Flow<List<ProductPriceEntity>> = inventoryDao.observeAllPriceHistory()
    val allMovements: Flow<List<StockMovementEntity>> = inventoryDao.observeAllMovements()

    fun observeProductMovements(productId: String): Flow<List<StockMovementEntity>> =
        inventoryDao.observeMovementsForProduct(productId)

    suspend fun getCurrentRateOrDefault(): Double {
        val today = NumberFormatter.todayDateKey()
        return exchangeRateDao.getRateForDate(today)?.usdToSypRate
            ?: exchangeRateDao.getLatestRate()?.usdToSypRate
            ?: 13500.0
    }

    suspend fun isTodayRateSet(): Boolean {
        val today = NumberFormatter.todayDateKey()
        return exchangeRateDao.getRateForDate(today) != null
    }

    suspend fun saveDailyExchangeRate(
        usdToSypRate: Double,
        note: String?,
        userId: String,
        userName: String,
        dateKey: String = NumberFormatter.todayDateKey()
    ): Result<ExchangeRateEntity> = runCatching {
        require(usdToSypRate > 0.0) { "سعر الصرف يجب أن يكون أكبر من صفر" }
        val now = System.currentTimeMillis()
        val todayKey = NumberFormatter.todayDateKey(now)
        val cleanNote = note?.trim()?.takeIf { it.isNotBlank() }

        db.withTransaction {
            val existingForDate = exchangeRateDao.getRateForDate(dateKey)
            val entry = if (existingForDate != null) {
                existingForDate.copy(
                    usdToSypRate = usdToSypRate,
                    note = cleanNote ?: existingForDate.note,
                    updatedAt = now
                )
            } else {
                ExchangeRateEntity(
                    dateKey = dateKey,
                    usdToSypRate = usdToSypRate,
                    note = cleanNote,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )
            }
            exchangeRateDao.insertRate(entry)

            // Snapshot today's active product prices only on todayKey so past days stay completely isolated
            if (dateKey == todayKey) {
                val activeProducts = inventoryDao.getProductsOnce()
                activeProducts.forEach { product ->
                    val latestHist = inventoryDao.getLatestPriceHistoryForProduct(product.id)
                    val sameDaySameRate = latestHist != null &&
                        NumberFormatter.todayDateKey(latestHist.createdAt) == todayKey &&
                        abs(latestHist.exchangeRateAtChange - usdToSypRate) < 0.01 &&
                        abs(latestHist.retailPrice - product.retailPrice) < 0.0001
                    if (!sameDaySameRate) {
                        inventoryDao.insertPriceHistory(
                            ProductPriceEntity(
                                productId = product.id,
                                purchasePrice = product.purchasePrice,
                                purchaseCurrency = product.purchaseCurrency,
                                wholesalePrice = product.wholesalePrice,
                                wholesaleCurrency = product.wholesaleCurrency,
                                retailPrice = product.retailPrice,
                                retailCurrency = product.retailCurrency,
                                exchangeRateAtChange = usdToSypRate,
                                reason = "اعتماد سعر صرف اليوم ($dateKey)",
                                createdAt = now,
                                updatedAt = now,
                                createdBy = userId
                            )
                        )
                    }
                }
            }

            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "UPDATE_EXCHANGE_RATE",
                    entityType = "exchange_rates",
                    entityId = entry.id,
                    details = "اعتماد سعر صرف يوم $dateKey: $usdToSypRate ل.س",
                    createdBy = userId
                )
            )
            entry
        }
    }

    suspend fun addCategory(
        name: String,
        colorHex: String,
        userId: String
    ): Result<CategoryEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم التصنيف" }
        val existing = inventoryDao.getCategoriesOnce()
        val cat = CategoryEntity(
            name = name.trim(),
            colorHex = colorHex,
            sortOrder = existing.size + 1,
            createdBy = userId
        )
        inventoryDao.insertCategory(cat)
        cat
    }

    suspend fun saveProduct(
        product: ProductEntity,
        userId: String,
        userName: String,
        isNew: Boolean
    ): Result<ProductEntity> = runCatching {
        require(product.name.isNotBlank()) { "يرجى إدخال اسم الصنف" }
        val rate = getCurrentRateOrDefault()
        val now = System.currentTimeMillis()
        val cleanSku = product.sku.ifBlank { "MAMO-${now.toString().takeLast(6)}" }
        val target = product.copy(
            sku = cleanSku,
            updatedAt = now,
            createdBy = if (isNew) userId else product.createdBy
        )

        db.withTransaction {
            val previous = if (isNew) null else inventoryDao.getProductById(target.id)
            if (isNew) {
                inventoryDao.insertProduct(target)
                if (target.quantity > 0.0) {
                    val costUsd = CurrencyConverter.toUsd(
                        target.purchasePrice,
                        CurrencyCode.fromCode(target.purchaseCurrency),
                        rate
                    )
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = target.id,
                            productName = target.name,
                            movementType = "INITIAL",
                            quantityDelta = target.quantity,
                            quantityBefore = 0.0,
                            quantityAfter = target.quantity,
                            unitCostUsd = costUsd,
                            note = "رصيد افتتاحي عند الإضافة",
                            userId = userId,
                            userName = userName,
                            createdBy = userId
                        )
                    )
                }
            } else {
                inventoryDao.updateProduct(target)
                if (previous != null && abs(previous.quantity - target.quantity) > 0.0001) {
                    val costUsd = CurrencyConverter.toUsd(
                        target.purchasePrice,
                        CurrencyCode.fromCode(target.purchaseCurrency),
                        rate
                    )
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = target.id,
                            productName = target.name,
                            movementType = "STOCKTAKE_ADJUST",
                            quantityDelta = target.quantity - previous.quantity,
                            quantityBefore = previous.quantity,
                            quantityAfter = target.quantity,
                            unitCostUsd = costUsd,
                            note = "تعديل كمية من بطاقة الصنف",
                            userId = userId,
                            userName = userName,
                            createdBy = userId
                        )
                    )
                }
            }

            if (isNew || previous?.retailPrice != target.retailPrice || previous.purchasePrice != target.purchasePrice) {
                inventoryDao.insertPriceHistory(
                    ProductPriceEntity(
                        productId = target.id,
                        purchasePrice = target.purchasePrice,
                        purchaseCurrency = target.purchaseCurrency,
                        wholesalePrice = target.wholesalePrice,
                        wholesaleCurrency = target.wholesaleCurrency,
                        retailPrice = target.retailPrice,
                        retailCurrency = target.retailCurrency,
                        exchangeRateAtChange = rate,
                        reason = if (isNew) "تسعير أولي" else "تعديل سعر",
                        createdBy = userId
                    )
                )
            }

            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = if (isNew) "CREATE_PRODUCT" else "UPDATE_PRODUCT",
                    entityType = "products",
                    entityId = target.id,
                    details = "${if (isNew) "إضافة" else "تعديل"} الصنف: ${target.name}",
                    createdBy = userId
                )
            )
        }
        target
    }

    suspend fun insertBulkProducts(
        products: List<ProductEntity>,
        userId: String,
        userName: String
    ): Result<Int> = runCatching {
        require(products.isNotEmpty()) { "لا توجد أصناف صالحة للإضافة" }
        val rate = getCurrentRateOrDefault()
        db.withTransaction {
            inventoryDao.insertProducts(products)
            products.forEach { p ->
                if (p.quantity > 0.0) {
                    val costUsd = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = p.id,
                            productName = p.name,
                            movementType = "INITIAL",
                            quantityDelta = p.quantity,
                            quantityBefore = 0.0,
                            quantityAfter = p.quantity,
                            unitCostUsd = costUsd,
                            note = "إضافة جماعية / استيراد",
                            userId = userId,
                            userName = userName,
                            createdBy = userId
                        )
                    )
                }
            }
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "BULK_IMPORT_PRODUCTS",
                    entityType = "products",
                    entityId = null,
                    details = "إضافة/استيراد ${products.size} صنف إلى المخزون",
                    createdBy = userId
                )
            )
        }
        products.size
    }

    suspend fun softDeleteProduct(productId: String, userId: String, userName: String): Result<Unit> = runCatching {
        val p = inventoryDao.getProductById(productId) ?: error("الصنف غير موجود")
        db.withTransaction {
            inventoryDao.softDeleteProduct(productId)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DELETE_PRODUCT",
                    entityType = "products",
                    entityId = productId,
                    details = "حذف الصنف: ${p.name}",
                    createdBy = userId
                )
            )
        }
    }

    suspend fun previewBatchReprice(
        categoryId: String?,
        percentageDelta: Double
    ): List<RepricePreviewItem> {
        val list = if (categoryId == null) inventoryDao.getProductsOnce()
        else inventoryDao.getProductsByCategoryOnce(categoryId)
        val factor = 1.0 + (percentageDelta / 100.0)
        return list.map { p ->
            RepricePreviewItem(
                productId = p.id,
                name = p.name,
                oldRetailPrice = p.retailPrice,
                newRetailPrice = (p.retailPrice * factor).coerceAtLeast(0.0),
                oldWholesalePrice = p.wholesalePrice,
                newWholesalePrice = (p.wholesalePrice * factor).coerceAtLeast(0.0),
                retailCurrency = p.retailCurrency
            )
        }
    }

    suspend fun applyBatchReprice(
        categoryId: String?,
        percentageDelta: Double,
        userId: String,
        userName: String
    ): Result<Int> = runCatching {
        val items = if (categoryId == null) inventoryDao.getProductsOnce()
        else inventoryDao.getProductsByCategoryOnce(categoryId)
        require(items.isNotEmpty()) { "لا توجد أصناف لإعادة تسعيرها" }
        val factor = 1.0 + (percentageDelta / 100.0)
        val rate = getCurrentRateOrDefault()
        val now = System.currentTimeMillis()

        db.withTransaction {
            items.forEach { p ->
                val newRetail = (p.retailPrice * factor).coerceAtLeast(0.0)
                val newWholesale = (p.wholesalePrice * factor).coerceAtLeast(0.0)
                val updated = p.copy(
                    retailPrice = newRetail,
                    wholesalePrice = newWholesale,
                    updatedAt = now
                )
                inventoryDao.updateProduct(updated)
                inventoryDao.insertPriceHistory(
                    ProductPriceEntity(
                        productId = p.id,
                        purchasePrice = p.purchasePrice,
                        purchaseCurrency = p.purchaseCurrency,
                        wholesalePrice = newWholesale,
                        wholesaleCurrency = p.wholesaleCurrency,
                        retailPrice = newRetail,
                        retailCurrency = p.retailCurrency,
                        exchangeRateAtChange = rate,
                        reason = "إعادة تسعير جماعية (${percentageDelta}%)",
                        createdBy = userId
                    )
                )
            }
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "BATCH_REPRICE",
                    entityType = "products",
                    entityId = categoryId,
                    details = "إعادة تسعير ${items.size} صنف بنسبة $percentageDelta%",
                    createdBy = userId
                )
            )
        }
        items.size
    }

    /**
     * Physical Stocktake: records actual counted quantity and logs deficit as operating loss or surplus.
     */
    suspend fun adjustStockByCount(
        productId: String,
        actualQty: Double,
        note: String?,
        userId: String,
        userName: String
    ): Result<Double> = runCatching {
        require(actualQty >= 0.0) { "الكمية الفعلية لا يمكن أن تكون سالبة" }
        val p = inventoryDao.getProductById(productId) ?: error("الصنف غير موجود")
        val rate = getCurrentRateOrDefault()
        val delta = actualQty - p.quantity
        val unitCostUsd = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
        val now = System.currentTimeMillis()

        db.withTransaction {
            inventoryDao.updateProduct(p.copy(quantity = actualQty, updatedAt = now))
            inventoryDao.insertMovement(
                StockMovementEntity(
                    productId = p.id,
                    productName = p.name,
                    movementType = "STOCKTAKE_ADJUST",
                    quantityDelta = delta,
                    quantityBefore = p.quantity,
                    quantityAfter = actualQty,
                    unitCostUsd = unitCostUsd,
                    note = note?.takeIf { it.isNotBlank() } ?: "جرد مخزون فعلي",
                    userId = userId,
                    userName = userName,
                    createdBy = userId
                )
            )
            if (delta < -0.0001) {
                val lossUsd = abs(delta) * unitCostUsd
                financeDao.insertExpense(
                    ExpenseEntity(
                        id = UUID.randomUUID().toString(),
                        category = "فروقات جرد / تالف",
                        amountOriginal = lossUsd,
                        currency = "USD",
                        exchangeRateAtCreation = rate,
                        amountUsd = lossUsd,
                        isOperatingLoss = true,
                        note = "نقص جرد للصنف ${p.name}: ${abs(delta)} ${p.retailUnit}",
                        expenseDateAt = now,
                        createdBy = userId
                    )
                )
            }
            if (actualQty <= p.minAlertQuantity) {
                systemDao.insertNotification(
                    NotificationEntity(
                        title = if (actualQty <= 0.0) "نفاد صنف" else "قرب نفاد صنف",
                        message = "الصنف ${p.name} المتبقي منه $actualQty ${p.retailUnit}",
                        type = "LOW_STOCK",
                        referenceId = p.id,
                        createdBy = userId
                    )
                )
            }
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "STOCKTAKE",
                    entityType = "products",
                    entityId = p.id,
                    details = "جرد ${p.name}: من ${p.quantity} إلى $actualQty (فرق $delta)",
                    createdBy = userId
                )
            )
        }
        delta
    }
}
