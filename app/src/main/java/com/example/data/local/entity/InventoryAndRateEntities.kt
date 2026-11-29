package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "exchange_rates",
    indices = [Index("dateKey"), Index("createdAt")]
)
data class ExchangeRateEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateKey: String, // yyyy-MM-dd
    val usdToSypRate: Double,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "categories",
    indices = [Index("name"), Index("sortOrder"), Index("isDeleted")]
)
data class CategoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val iconKey: String = "hardware",
    val colorHex: String = "#1C377E",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("categoryId"),
        Index("name"),
        Index("sku"),
        Index("barcode"),
        Index("defaultSupplierId"),
        Index("isDeleted")
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sku: String,
    val barcode: String? = null,
    val categoryId: String,
    val subCategory: String? = null,
    val imageUri: String? = null,
    val retailUnit: String = "قطعة",
    val wholesaleUnit: String = "كرتونة",
    val unitsPerWholesale: Double = 1.0,
    val purchasePrice: Double, // Current Weighted Average Cost in purchaseCurrency
    val purchaseCurrency: String = "USD",
    val wholesalePrice: Double,
    val wholesaleCurrency: String = "USD",
    val retailPrice: Double,
    val retailCurrency: String = "USD",
    val quantity: Double = 0.0,
    val minAlertQuantity: Double = 5.0,
    val defaultSupplierId: String? = null,
    val notes: String? = null,
    val lastSoldAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "product_prices",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("productId"), Index("createdAt")]
)
data class ProductPriceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val productId: String,
    val purchasePrice: Double,
    val purchaseCurrency: String,
    val wholesalePrice: Double,
    val wholesaleCurrency: String,
    val retailPrice: Double,
    val retailCurrency: String,
    val exchangeRateAtChange: Double,
    val reason: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("productId"), Index("movementType"), Index("createdAt")]
)
data class StockMovementEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val productId: String,
    val productName: String,
    val movementType: String, // PURCHASE, SALE, SALE_RETURN, PURCHASE_RETURN, STOCKTAKE_ADJUST, INITIAL, CANCEL_REVERSAL
    val quantityDelta: Double,
    val quantityBefore: Double,
    val quantityAfter: Double,
    val unitCostUsd: Double,
    val referenceInvoiceId: String? = null,
    val note: String? = null,
    val userId: String,
    val userName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)
