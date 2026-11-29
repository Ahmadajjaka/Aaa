package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "customers",
    indices = [Index("name"), Index("phone"), Index("isDeleted")]
)
data class CustomerEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val creditLimitUsd: Double? = null,
    val currentBalanceUsd: Double = 0.0, // Positive = customer owes the store
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "suppliers",
    indices = [Index("name"), Index("phone"), Index("isDeleted")]
)
data class SupplierEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val currentBalanceUsd: Double = 0.0, // Positive = store owes supplier
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "sales_invoices",
    indices = [
        Index("invoiceNumber", unique = true),
        Index("customerId"),
        Index("userId"),
        Index("paymentStatus"),
        Index("createdAt"),
        Index("isDeleted")
    ]
)
data class SalesInvoiceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val invoiceNumber: Long,
    val customerId: String? = null,
    val customerName: String = "زبون نقدي",
    val saleType: String = "RETAIL", // RETAIL or WHOLESALE
    val displayCurrency: String = "USD",
    val exchangeRateAtCreation: Double,
    val subtotalUsd: Double,
    val discountUsd: Double = 0.0,
    val totalUsd: Double,
    val paidUsd: Double,
    val remainingUsd: Double,
    val totalCostUsd: Double,
    val totalProfitUsd: Double,
    val paymentMethod: String, // CASH, CREDIT, PARTIAL
    val paymentStatus: String, // PAID, PARTIAL, UNPAID
    val isCancelled: Boolean = false,
    val notes: String? = null,
    val userId: String,
    val userName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "sales_invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = SalesInvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("invoiceId"), Index("productId")]
)
data class SalesInvoiceItemEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val invoiceId: String,
    val productId: String,
    val productName: String,
    val unitName: String,
    val quantity: Double,
    val unitPriceOriginal: Double,
    val priceCurrency: String,
    val unitPriceUsd: Double,
    val unitCostUsd: Double,
    val discountUsd: Double = 0.0,
    val lineTotalUsd: Double,
    val lineProfitUsd: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "purchase_invoices",
    indices = [
        Index("invoiceNumber", unique = true),
        Index("supplierId"),
        Index("userId"),
        Index("createdAt"),
        Index("isDeleted")
    ]
)
data class PurchaseInvoiceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val invoiceNumber: Long,
    val supplierId: String? = null,
    val supplierName: String = "مورد عام",
    val displayCurrency: String = "USD",
    val exchangeRateAtCreation: Double,
    val subtotalUsd: Double,
    val discountUsd: Double = 0.0,
    val totalUsd: Double,
    val paidUsd: Double,
    val remainingUsd: Double,
    val paymentMethod: String,
    val paymentStatus: String,
    val isCancelled: Boolean = false,
    val notes: String? = null,
    val userId: String,
    val userName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "purchase_invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseInvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("invoiceId"), Index("productId")]
)
data class PurchaseInvoiceItemEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val invoiceId: String,
    val productId: String,
    val productName: String,
    val unitName: String,
    val quantity: Double,
    val unitCostOriginal: Double,
    val costCurrency: String,
    val unitCostUsd: Double,
    val lineTotalUsd: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "returns",
    indices = [Index("returnType"), Index("originalInvoiceId"), Index("productId"), Index("createdAt")]
)
data class ReturnEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val returnNumber: Long,
    val returnType: String, // SALE_RETURN or PURCHASE_RETURN
    val originalInvoiceId: String,
    val partyId: String? = null,
    val partyName: String,
    val productId: String,
    val productName: String,
    val quantity: Double,
    val unitAmountUsd: Double,
    val totalAmountUsd: Double,
    val exchangeRateAtCreation: Double,
    val reason: String? = null,
    val userId: String,
    val userName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)
