package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DailySummaryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlySummaryEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SettingEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        CategoryEntity::class,
        ProductEntity::class,
        ProductPriceEntity::class,
        StockMovementEntity::class,
        ExchangeRateEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        SalesInvoiceEntity::class,
        SalesInvoiceItemEntity::class,
        PurchaseInvoiceEntity::class,
        PurchaseInvoiceItemEntity::class,
        ReturnEntity::class,
        PaymentEntity::class,
        DebtEntity::class,
        ExpenseEntity::class,
        OwnerWithdrawalEntity::class,
        CapitalEntity::class,
        CashClosingEntity::class,
        DailySummaryEntity::class,
        MonthlySummaryEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
        BackupLogEntity::class,
        SettingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MamoDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun systemDao(): SystemDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun partyDao(): PartyDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun financeDao(): FinanceDao

    companion object {
        const val DB_NAME = "mamo_accounting.db"

        val FOREIGN_KEY_CALLBACK = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.setForeignKeyConstraintsEnabled(true)
            }
        }

        // Safe future migration scaffold (no destructive fallback)
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved for future schema upgrades without losing store data
            }
        }
    }
}
