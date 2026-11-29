package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PurchaseLineInput(
    val productId: String,
    val quantity: Double,
    val unitCostOriginal: Double,
    val costCurrency: CurrencyCode
)

@Singleton
class TransactionRepository @Inject constructor(
    private val db: MamoDatabase,
    private val inventoryDao: InventoryDao,
    private val invoiceDao: InvoiceDao,
    private val partyDao: PartyDao,
    private val financeDao: FinanceDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val systemDao: SystemDao
) {
    val salesInvoices: Flow<List<SalesInvoiceEntity>> = invoiceDao.observeSalesInvoices()
    val allSalesItems: Flow<List<SalesInvoiceItemEntity>> = invoiceDao.observeAllSalesInvoiceItems()
    val purchaseInvoices: Flow<List<PurchaseInvoiceEntity>> = invoiceDao.observePurchaseInvoices()
    val returns: Flow<List<ReturnEntity>> = invoiceDao.observeReturns()
    val customers: Flow<List<CustomerEntity>> = partyDao.observeCustomers()
    val suppliers: Flow<List<SupplierEntity>> = partyDao.observeSuppliers()
    val debts: Flow<List<DebtEntity>> = financeDao.observeDebts()
    val payments: Flow<List<PaymentEntity>> = financeDao.observePayments()
    val expenses: Flow<List<ExpenseEntity>> = financeDao.observeExpenses()
    val withdrawals: Flow<List<OwnerWithdrawalEntity>> = financeDao.observeWithdrawals()
    val capitalEntries: Flow<List<CapitalEntity>> = financeDao.observeCapital()
    val cashClosings: Flow<List<CashClosingEntity>> = financeDao.observeCashClosings()
    val notifications: Flow<List<NotificationEntity>> = systemDao.observeNotifications()
    val unreadNotificationCount: Flow<Int> = systemDao.observeUnreadNotificationCount()
    val auditLogs: Flow<List<AuditLogEntity>> = systemDao.observeAuditLogs()

    suspend fun getSalesInvoiceItems(invoiceId: String): List<SalesInvoiceItemEntity> =
        invoiceDao.getSalesInvoiceItems(invoiceId)

    suspend fun getPurchaseInvoiceItems(invoiceId: String): List<PurchaseInvoiceItemEntity> =
        invoiceDao.getPurchaseInvoiceItems(invoiceId)

    suspend fun getCustomerById(customerId: String): CustomerEntity? =
        partyDao.getCustomerById(customerId)

    suspend fun markNotificationRead(id: String) = systemDao.markNotificationRead(id)
    suspend fun markAllNotificationsRead() = systemDao.markAllNotificationsRead()

    private suspend fun resolveRateForDate(timestamp: Long = System.currentTimeMillis()): Double {
        val dateKey = NumberFormatter.todayDateKey(timestamp)
        return exchangeRateDao.getRateForDate(dateKey)?.usdToSypRate
            ?: exchangeRateDao.getLatestRate()?.usdToSypRate
            ?: 13500.0
    }

    /**
     * Atomic POS Sale inside a single SQLite Transaction:
     * validates stock, creates invoice + items with frozen exchange rate, deducts stock,
     * logs stock movements, updates customer debt, records payment, writes audit log, triggers low-stock alerts.
     */
    suspend fun completeSale(
        cartItems: List<SaleCartItem>,
        customerId: String?,
        customerName: String,
        salePriceMode: SalePriceMode,
        displayCurrency: CurrencyCode,
        paymentMethod: PaymentMethodType,
        paidAmountInDisplayCurrency: Double,
        invoiceDiscountInDisplayCurrency: Double,
        notes: String?,
        userId: String,
        userName: String,
        idempotencyUuid: String = UUID.randomUUID().toString()
    ): Result<Pair<SalesInvoiceEntity, List<SalesInvoiceItemEntity>>> = runCatching {
        require(cartItems.isNotEmpty()) { "السلة فارغة، أضف أصنافاً أولاً" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()

        db.withTransaction {
            // Prevent duplicate execution for same UUID
            invoiceDao.getSalesInvoiceById(idempotencyUuid)?.let { existing ->
                return@withTransaction existing to invoiceDao.getSalesInvoiceItems(existing.id)
            }

            val nextNumber = invoiceDao.getMaxSalesInvoiceNumber() + 1L
            var subtotalUsd = 0.0
            var totalCostUsd = 0.0
            val itemEntities = mutableListOf<SalesInvoiceItemEntity>()

            for (cart in cartItems) {
                require(cart.quantity > 0.0) { "الكمية يجب أن تكون أكبر من صفر (${cart.productName})" }
                val product = inventoryDao.getProductById(cart.productId)
                    ?: error("الصنف غير موجود: ${cart.productName}")
                require(product.quantity + 0.0001 >= cart.quantity) {
                    "الكمية المتوفرة غير كافية للصنف ${product.name} (المتاح: ${product.quantity})"
                }

                val unitPriceUsd = CurrencyConverter.toUsd(cart.unitPrice, cart.priceCurrency, rate)
                val unitCostUsd = CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val lineDiscUsd = CurrencyConverter.toUsd(cart.discountAmount, cart.priceCurrency, rate)
                val lineTotalUsd = (unitPriceUsd * cart.quantity - lineDiscUsd).coerceAtLeast(0.0)
                val lineCostUsd = unitCostUsd * cart.quantity
                val lineProfitUsd = lineTotalUsd - lineCostUsd

                subtotalUsd += lineTotalUsd
                totalCostUsd += lineCostUsd

                itemEntities += SalesInvoiceItemEntity(
                    invoiceId = idempotencyUuid,
                    productId = product.id,
                    productName = product.name,
                    unitName = cart.unitName,
                    quantity = cart.quantity,
                    unitPriceOriginal = cart.unitPrice,
                    priceCurrency = cart.priceCurrency.code,
                    unitPriceUsd = unitPriceUsd,
                    unitCostUsd = unitCostUsd,
                    discountUsd = lineDiscUsd,
                    lineTotalUsd = lineTotalUsd,
                    lineProfitUsd = lineProfitUsd,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )

                val newQty = (product.quantity - cart.quantity).coerceAtLeast(0.0)
                inventoryDao.updateProduct(
                    product.copy(
                        quantity = newQty,
                        lastSoldAt = now,
                        updatedAt = now
                    )
                )
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "SALE",
                        quantityDelta = -cart.quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = unitCostUsd,
                        referenceInvoiceId = idempotencyUuid,
                        note = "فاتورة بيع #$nextNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )

                if (newQty <= product.minAlertQuantity) {
                    systemDao.insertNotification(
                        NotificationEntity(
                            title = if (newQty <= 0.0) "نفد الصنف: ${product.name}" else "قرب نفاد: ${product.name}",
                            message = "الكمية المتبقية: $newQty ${product.retailUnit}",
                            type = "LOW_STOCK",
                            referenceId = product.id,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                }
            }

            val discountUsd = CurrencyConverter.toUsd(invoiceDiscountInDisplayCurrency, displayCurrency, rate)
                .coerceIn(0.0, subtotalUsd)
            val totalUsd = (subtotalUsd - discountUsd).coerceAtLeast(0.0)
            val totalProfitUsd = totalUsd - totalCostUsd

            val paidUsd = when (paymentMethod) {
                PaymentMethodType.CASH -> totalUsd
                PaymentMethodType.CREDIT -> 0.0
                PaymentMethodType.PARTIAL -> CurrencyConverter.toUsd(paidAmountInDisplayCurrency, displayCurrency, rate)
                    .coerceIn(0.0, totalUsd)
            }
            val remainingUsd = (totalUsd - paidUsd).coerceAtLeast(0.0)
            val paymentStatus = when {
                remainingUsd <= 0.005 -> "PAID"
                paidUsd > 0.0 -> "PARTIAL"
                else -> "UNPAID"
            }

            if (remainingUsd > 0.005 && customerId == null) {
                error("يرجى اختيار زبون مسجل لتسجيل مبلغ الدين المتبقي")
            }

            if (customerId != null && remainingUsd > 0.005) {
                val cust = partyDao.getCustomerById(customerId) ?: error("الزبون غير موجود")
                val newBalance = cust.currentBalanceUsd + remainingUsd
                if (cust.creditLimitUsd != null && newBalance > cust.creditLimitUsd) {
                    error("تجاوز الزبون ${cust.name} سقف الدين المسموح (${cust.creditLimitUsd}$)")
                }
                partyDao.updateCustomer(cust.copy(currentBalanceUsd = newBalance, updatedAt = now))
                financeDao.insertDebt(
                    DebtEntity(
                        partyType = "CUSTOMER",
                        partyId = cust.id,
                        partyName = cust.name,
                        invoiceId = idempotencyUuid,
                        originalAmountUsd = remainingUsd,
                        paidAmountUsd = 0.0,
                        remainingAmountUsd = remainingUsd,
                        exchangeRateAtCreation = rate,
                        status = "OPEN",
                        note = "متبقي فاتورة مبيع #$nextNumber",
                        createdAt = now,
                        createdBy = userId
                    )
                )
            }

            if (customerId != null && paidUsd > 0.005) {
                financeDao.insertPayment(
                    PaymentEntity(
                        partyType = "CUSTOMER",
                        partyId = customerId,
                        partyName = customerName,
                        direction = "IN",
                        amountOriginal = CurrencyConverter.fromUsd(paidUsd, displayCurrency, rate),
                        currency = displayCurrency.code,
                        exchangeRateAtCreation = rate,
                        amountUsd = paidUsd,
                        invoiceId = idempotencyUuid,
                        note = "دفعة فاتورة مبيع #$nextNumber",
                        userId = userId,
                        createdAt = now,
                        createdBy = userId
                    )
                )
            }

            val invoice = SalesInvoiceEntity(
                id = idempotencyUuid,
                invoiceNumber = nextNumber,
                customerId = customerId,
                customerName = customerName.ifBlank { "زبون نقدي" },
                saleType = salePriceMode.name,
                displayCurrency = displayCurrency.code,
                exchangeRateAtCreation = rate,
                subtotalUsd = subtotalUsd,
                discountUsd = discountUsd,
                totalUsd = totalUsd,
                paidUsd = paidUsd,
                remainingUsd = remainingUsd,
                totalCostUsd = totalCostUsd,
                totalProfitUsd = totalProfitUsd,
                paymentMethod = paymentMethod.name,
                paymentStatus = paymentStatus,
                notes = notes?.takeIf { it.isNotBlank() },
                userId = userId,
                userName = userName,
                createdAt = now,
                updatedAt = now,
                createdBy = userId
            )

            invoiceDao.insertSalesInvoice(invoice)
            invoiceDao.insertSalesInvoiceItems(itemEntities)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CREATE_SALE_INVOICE",
                    entityType = "sales_invoices",
                    entityId = invoice.id,
                    details = "فاتورة بيع #$nextNumber بمبلغ ${NumberFormatter.formatNumber(totalUsd, 2)}$ (${invoice.customerName})",
                    createdAt = now,
                    createdBy = userId
                )
            )
            invoice to itemEntities
        }
    }

    /**
     * Atomic Purchase Invoice: increases stock, updates Weighted Average Cost (WAC),
     * logs stock movements, and records supplier balance/debt.
     */
    suspend fun completePurchase(
        lines: List<PurchaseLineInput>,
        supplierId: String?,
        supplierName: String,
        displayCurrency: CurrencyCode,
        paymentMethod: PaymentMethodType,
        paidAmountInDisplayCurrency: Double,
        discountInDisplayCurrency: Double,
        notes: String?,
        userId: String,
        userName: String
    ): Result<PurchaseInvoiceEntity> = runCatching {
        require(lines.isNotEmpty()) { "أضف صنفاً واحداً على الأقل لفاتورة الشراء" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()
        val invoiceId = UUID.randomUUID().toString()

        db.withTransaction {
            val nextNumber = invoiceDao.getMaxPurchaseInvoiceNumber() + 1L
            var subtotalUsd = 0.0
            val itemEntities = mutableListOf<PurchaseInvoiceItemEntity>()

            for (line in lines) {
                require(line.quantity > 0.0) { "الكمية المشتراة يجب أن تكون أكبر من صفر" }
                val product = inventoryDao.getProductById(line.productId) ?: error("الصنف غير موجود")
                val incomingUnitCostUsd = CurrencyConverter.toUsd(line.unitCostOriginal, line.costCurrency, rate)
                val existingUnitCostUsd = CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )

                val newWacUsd = ProfitEngine.calculateWeightedAverageCostUsd(
                    currentQty = product.quantity,
                    currentUnitCostUsd = existingUnitCostUsd,
                    addedQty = line.quantity,
                    addedUnitCostUsd = incomingUnitCostUsd
                )
                val newWacInProductCurr = CurrencyConverter.fromUsd(
                    newWacUsd,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val newQty = product.quantity + line.quantity
                val lineTotalUsd = incomingUnitCostUsd * line.quantity
                subtotalUsd += lineTotalUsd

                inventoryDao.updateProduct(
                    product.copy(
                        quantity = newQty,
                        purchasePrice = newWacInProductCurr,
                        defaultSupplierId = supplierId ?: product.defaultSupplierId,
                        updatedAt = now
                    )
                )
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "PURCHASE",
                        quantityDelta = line.quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = incomingUnitCostUsd,
                        referenceInvoiceId = invoiceId,
                        note = "فاتورة شراء #$nextNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )
                itemEntities += PurchaseInvoiceItemEntity(
                    invoiceId = invoiceId,
                    productId = product.id,
                    productName = product.name,
                    unitName = product.retailUnit,
                    quantity = line.quantity,
                    unitCostOriginal = line.unitCostOriginal,
                    costCurrency = line.costCurrency.code,
                    unitCostUsd = incomingUnitCostUsd,
                    lineTotalUsd = lineTotalUsd,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )
            }

            val discountUsd = CurrencyConverter.toUsd(discountInDisplayCurrency, displayCurrency, rate)
                .coerceIn(0.0, subtotalUsd)
            val totalUsd = (subtotalUsd - discountUsd).coerceAtLeast(0.0)
            val paidUsd = when (paymentMethod) {
                PaymentMethodType.CASH -> totalUsd
                PaymentMethodType.CREDIT -> 0.0
                PaymentMethodType.PARTIAL -> CurrencyConverter.toUsd(paidAmountInDisplayCurrency, displayCurrency, rate)
                    .coerceIn(0.0, totalUsd)
            }
            val remainingUsd = (totalUsd - paidUsd).coerceAtLeast(0.0)
            val paymentStatus = when {
                remainingUsd <= 0.005 -> "PAID"
                paidUsd > 0.0 -> "PARTIAL"
                else -> "UNPAID"
            }

            if (supplierId != null && remainingUsd > 0.005) {
                val sup = partyDao.getSupplierById(supplierId) ?: error("المورّد غير موجود")
                partyDao.updateSupplier(sup.copy(currentBalanceUsd = sup.currentBalanceUsd + remainingUsd, updatedAt = now))
                financeDao.insertDebt(
                    DebtEntity(
                        partyType = "SUPPLIER",
                        partyId = sup.id,
                        partyName = sup.name,
                        invoiceId = invoiceId,
                        originalAmountUsd = remainingUsd,
                        paidAmountUsd = 0.0,
                        remainingAmountUsd = remainingUsd,
                        exchangeRateAtCreation = rate,
                        status = "OPEN",
                        note = "متبقي فاتورة شراء #$nextNumber",
                        createdAt = now,
                        createdBy = userId
                    )
                )
            }

            val invoice = PurchaseInvoiceEntity(
                id = invoiceId,
                invoiceNumber = nextNumber,
                supplierId = supplierId,
                supplierName = supplierName.ifBlank { "مورد عام" },
                displayCurrency = displayCurrency.code,
                exchangeRateAtCreation = rate,
                subtotalUsd = subtotalUsd,
                discountUsd = discountUsd,
                totalUsd = totalUsd,
                paidUsd = paidUsd,
                remainingUsd = remainingUsd,
                paymentMethod = paymentMethod.name,
                paymentStatus = paymentStatus,
                notes = notes?.takeIf { it.isNotBlank() },
                userId = userId,
                userName = userName,
                createdAt = now,
                updatedAt = now,
                createdBy = userId
            )
            invoiceDao.insertPurchaseInvoice(invoice)
            invoiceDao.insertPurchaseInvoiceItems(itemEntities)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CREATE_PURCHASE_INVOICE",
                    entityType = "purchase_invoices",
                    entityId = invoiceId,
                    details = "فاتورة شراء #$nextNumber بمبلغ ${NumberFormatter.formatNumber(totalUsd, 2)}$",
                    createdAt = now,
                    createdBy = userId
                )
            )
            invoice
        }
    }

    suspend fun processReturn(
        isSaleReturn: Boolean,
        originalInvoiceId: String,
        productId: String,
        quantity: Double,
        reason: String?,
        userId: String,
        userName: String
    ): Result<ReturnEntity> = runCatching {
        require(quantity > 0.0) { "كمية المرتجع يجب أن تكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()

        db.withTransaction {
            val product = inventoryDao.getProductById(productId) ?: error("الصنف غير موجود")
            val retNumber = invoiceDao.getMaxReturnNumber() + 1L

            if (isSaleReturn) {
                val saleInv = invoiceDao.getSalesInvoiceById(originalInvoiceId) ?: error("فاتورة المبيع غير موجودة")
                val saleItem = invoiceDao.getSalesInvoiceItems(originalInvoiceId).firstOrNull { it.productId == productId }
                val unitAmountUsd = saleItem?.unitPriceUsd ?: CurrencyConverter.toUsd(
                    product.retailPrice,
                    CurrencyCode.fromCode(product.retailCurrency),
                    rate
                )
                val totalAmountUsd = unitAmountUsd * quantity
                val newQty = product.quantity + quantity
                inventoryDao.updateProduct(product.copy(quantity = newQty, updatedAt = now))
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "SALE_RETURN",
                        quantityDelta = quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = saleItem?.unitCostUsd ?: unitAmountUsd,
                        referenceInvoiceId = originalInvoiceId,
                        note = "مرتجع مبيع #$retNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )
                saleInv.customerId?.let { cid ->
                    partyDao.getCustomerById(cid)?.let { cust ->
                        partyDao.updateCustomer(
                            cust.copy(
                                currentBalanceUsd = (cust.currentBalanceUsd - totalAmountUsd).coerceAtLeast(0.0),
                                updatedAt = now
                            )
                        )
                    }
                }
                val ret = ReturnEntity(
                    returnNumber = retNumber,
                    returnType = "SALE_RETURN",
                    originalInvoiceId = originalInvoiceId,
                    partyId = saleInv.customerId,
                    partyName = saleInv.customerName,
                    productId = product.id,
                    productName = product.name,
                    quantity = quantity,
                    unitAmountUsd = unitAmountUsd,
                    totalAmountUsd = totalAmountUsd,
                    exchangeRateAtCreation = rate,
                    reason = reason,
                    userId = userId,
                    userName = userName,
                    createdAt = now,
                    createdBy = userId
                )
                invoiceDao.insertReturn(ret)
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "SALE_RETURN",
                        entityType = "returns",
                        entityId = ret.id,
                        details = "مرتجع مبيع #$retNumber للصنف ${product.name} (${quantity})",
                        createdAt = now,
                        createdBy = userId
                    )
                )
                ret
            } else {
                val purInv = invoiceDao.getPurchaseInvoiceById(originalInvoiceId) ?: error("فاتورة الشراء غير موجودة")
                require(product.quantity >= quantity) { "الكمية في المخزون أقل من كمية مرتجع الشراء" }
                val purItem = invoiceDao.getPurchaseInvoiceItems(originalInvoiceId).firstOrNull { it.productId == productId }
                val unitAmountUsd = purItem?.unitCostUsd ?: CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val totalAmountUsd = unitAmountUsd * quantity
                val newQty = product.quantity - quantity
                inventoryDao.updateProduct(product.copy(quantity = newQty, updatedAt = now))
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "PURCHASE_RETURN",
                        quantityDelta = -quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = unitAmountUsd,
                        referenceInvoiceId = originalInvoiceId,
                        note = "مرتجع شراء #$retNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )
                purInv.supplierId?.let { sid ->
                    partyDao.getSupplierById(sid)?.let { sup ->
                        partyDao.updateSupplier(
                            sup.copy(
                                currentBalanceUsd = (sup.currentBalanceUsd - totalAmountUsd).coerceAtLeast(0.0),
                                updatedAt = now
                            )
                        )
                    }
                }
                val ret = ReturnEntity(
                    returnNumber = retNumber,
                    returnType = "PURCHASE_RETURN",
                    originalInvoiceId = originalInvoiceId,
                    partyId = purInv.supplierId,
                    partyName = purInv.supplierName,
                    productId = product.id,
                    productName = product.name,
                    quantity = quantity,
                    unitAmountUsd = unitAmountUsd,
                    totalAmountUsd = totalAmountUsd,
                    exchangeRateAtCreation = rate,
                    reason = reason,
                    userId = userId,
                    userName = userName,
                    createdAt = now,
                    createdBy = userId
                )
                invoiceDao.insertReturn(ret)
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "PURCHASE_RETURN",
                        entityType = "returns",
                        entityId = ret.id,
                        details = "مرتجع شراء #$retNumber للصنف ${product.name} (${quantity})",
                        createdAt = now,
                        createdBy = userId
                    )
                )
                ret
            }
        }
    }

    suspend fun cancelSalesInvoice(invoiceId: String, userId: String, userName: String): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val invoice = invoiceDao.getSalesInvoiceById(invoiceId) ?: error("الفاتورة غير موجودة")
            require(!invoice.isCancelled) { "الفاتورة ملغاة مسبقاً" }
            val items = invoiceDao.getSalesInvoiceItems(invoiceId)

            items.forEach { item ->
                inventoryDao.getProductById(item.productId)?.let { product ->
                    val newQty = product.quantity + item.quantity
                    inventoryDao.updateProduct(product.copy(quantity = newQty, updatedAt = now))
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = product.id,
                            productName = product.name,
                            movementType = "CANCEL_REVERSAL",
                            quantityDelta = item.quantity,
                            quantityBefore = product.quantity,
                            quantityAfter = newQty,
                            unitCostUsd = item.unitCostUsd,
                            referenceInvoiceId = invoice.id,
                            note = "إلغاء فاتورة بيع #${invoice.invoiceNumber}",
                            userId = userId,
                            userName = userName,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                }
            }

            if (invoice.customerId != null && invoice.remainingUsd > 0.0) {
                partyDao.getCustomerById(invoice.customerId)?.let { cust ->
                    partyDao.updateCustomer(
                        cust.copy(
                            currentBalanceUsd = (cust.currentBalanceUsd - invoice.remainingUsd).coerceAtLeast(0.0),
                            updatedAt = now
                        )
                    )
                }
            }

            invoiceDao.updateSalesInvoice(invoice.copy(isCancelled = true, updatedAt = now))
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CANCEL_SALE_INVOICE",
                    entityType = "sales_invoices",
                    entityId = invoice.id,
                    details = "إلغاء فاتورة بيع #${invoice.invoiceNumber} وإرجاع الكميات للمخزون",
                    createdAt = now,
                    createdBy = userId
                )
            )
        }
    }

    // Customers & Suppliers
    suspend fun saveCustomer(
        name: String,
        phone: String?,
        address: String?,
        creditLimitUsd: Double?,
        userId: String
    ): Result<CustomerEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم الزبون" }
        val customer = CustomerEntity(
            name = name.trim(),
            phone = phone?.trim()?.takeIf { it.isNotBlank() },
            address = address?.trim()?.takeIf { it.isNotBlank() },
            creditLimitUsd = creditLimitUsd?.takeIf { it > 0.0 },
            createdBy = userId
        )
        partyDao.insertCustomer(customer)
        customer
    }

    suspend fun saveSupplier(
        name: String,
        phone: String?,
        address: String?,
        userId: String
    ): Result<SupplierEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم المورّد" }
        val supplier = SupplierEntity(
            name = name.trim(),
            phone = phone?.trim()?.takeIf { it.isNotBlank() },
            address = address?.trim()?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        partyDao.insertSupplier(supplier)
        supplier
    }

    suspend fun recordDebtPayment(
        debtId: String,
        amountOriginal: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String,
        userName: String
    ): Result<Unit> = runCatching {
        require(amountOriginal > 0.0) { "المبلغ المدفوع يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amountOriginal, currency, rate)
        val now = System.currentTimeMillis()

        db.withTransaction {
            val debt = financeDao.getDebtById(debtId) ?: error("سجل الدين غير موجود")
            val appliedUsd = amountUsd.coerceAtMost(debt.remainingAmountUsd)
            val newPaid = debt.paidAmountUsd + appliedUsd
            val newRem = (debt.remainingAmountUsd - appliedUsd).coerceAtLeast(0.0)
            val newStatus = if (newRem <= 0.005) "SETTLED" else "PARTIAL"

            financeDao.updateDebt(
                debt.copy(
                    paidAmountUsd = newPaid,
                    remainingAmountUsd = newRem,
                    status = newStatus,
                    updatedAt = now
                )
            )
            if (debt.partyType == "CUSTOMER") {
                partyDao.getCustomerById(debt.partyId)?.let { c ->
                    partyDao.updateCustomer(
                        c.copy(currentBalanceUsd = (c.currentBalanceUsd - appliedUsd).coerceAtLeast(0.0), updatedAt = now)
                    )
                }
            } else {
                partyDao.getSupplierById(debt.partyId)?.let { s ->
                    partyDao.updateSupplier(
                        s.copy(currentBalanceUsd = (s.currentBalanceUsd - appliedUsd).coerceAtLeast(0.0), updatedAt = now)
                    )
                }
            }
            financeDao.insertPayment(
                PaymentEntity(
                    partyType = debt.partyType,
                    partyId = debt.partyId,
                    partyName = debt.partyName,
                    direction = if (debt.partyType == "CUSTOMER") "IN" else "OUT",
                    amountOriginal = amountOriginal,
                    currency = currency.code,
                    exchangeRateAtCreation = rate,
                    amountUsd = appliedUsd,
                    invoiceId = debt.invoiceId,
                    note = note?.takeIf { it.isNotBlank() } ?: "سداد دين",
                    userId = userId,
                    createdAt = now,
                    createdBy = userId
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DEBT_PAYMENT",
                    entityType = "debts",
                    entityId = debt.id,
                    details = "دفعة سداد دين (${debt.partyName}): ${NumberFormatter.formatNumber(appliedUsd, 2)}$",
                    createdAt = now,
                    createdBy = userId
                )
            )
        }
    }

    suspend fun addExpense(
        category: String,
        amount: Double,
        currency: CurrencyCode,
        isOperatingLoss: Boolean,
        receiptUri: String?,
        note: String?,
        userId: String,
        userName: String
    ): Result<ExpenseEntity> = runCatching {
        require(amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val expense = ExpenseEntity(
            category = category,
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            isOperatingLoss = isOperatingLoss,
            receiptImageUri = receiptUri,
            note = note?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        db.withTransaction {
            financeDao.insertExpense(expense)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "ADD_EXPENSE",
                    entityType = "expenses",
                    entityId = expense.id,
                    details = "تسجيل مصروف ($category): ${NumberFormatter.formatNumber(amountUsd, 2)}$",
                    createdBy = userId
                )
            )
        }
        expense
    }

    suspend fun addOwnerWithdrawal(
        amount: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String,
        userName: String
    ): Result<OwnerWithdrawalEntity> = runCatching {
        require(amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val entry = OwnerWithdrawalEntity(
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            note = note?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        db.withTransaction {
            financeDao.insertWithdrawal(entry)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "OWNER_WITHDRAWAL",
                    entityType = "owner_withdrawals",
                    entityId = entry.id,
                    details = "سحب شخصي لصاحب المتجر: ${NumberFormatter.formatNumber(amountUsd, 2)}$",
                    createdBy = userId
                )
            )
        }
        entry
    }

    suspend fun addCapitalEntry(
        entryType: String,
        amount: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String
    ): Result<CapitalEntity> = runCatching {
        require(amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val entry = CapitalEntity(
            entryType = entryType,
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            note = note?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        financeDao.insertCapital(entry)
        entry
    }

    suspend fun closeDailyCash(
        expectedCashUsd: Double,
        actualCountedUsd: Double,
        expectedCashSyp: Double,
        actualCountedSyp: Double,
        note: String?,
        userId: String,
        userName: String
    ): Result<CashClosingEntity> = runCatching {
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()
        val totalActualUsd = actualCountedUsd + CurrencyConverter.toUsd(actualCountedSyp, CurrencyCode.SYP, rate)
        val totalExpectedUsd = expectedCashUsd + CurrencyConverter.toUsd(expectedCashSyp, CurrencyCode.SYP, rate)
        val closing = CashClosingEntity(
            dateKey = NumberFormatter.todayDateKey(now),
            expectedCashUsd = totalExpectedUsd,
            actualCountedUsd = totalActualUsd,
            varianceUsd = totalActualUsd - totalExpectedUsd,
            expectedCashSyp = expectedCashSyp,
            actualCountedSyp = actualCountedSyp,
            exchangeRateAtClosing = rate,
            note = note?.takeIf { it.isNotBlank() },
            closedByUserId = userId,
            closedByUserName = userName,
            createdAt = now,
            createdBy = userId
        )
        db.withTransaction {
            financeDao.insertCashClosing(closing)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DAILY_CASH_CLOSING",
                    entityType = "cash_closings",
                    entityId = closing.id,
                    details = "إغلاق الصندوق اليومي (${closing.dateKey}) — الفرق: ${NumberFormatter.formatNumber(closing.varianceUsd, 2)}$",
                    createdAt = now,
                    createdBy = userId
                )
            )
        }
        closing
    }
}
