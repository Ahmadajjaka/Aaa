package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PartyDao {
    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getSupplierById(id: String): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity)

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)
}

@Dao
interface InvoiceDao {
    // Sales Invoices
    @Query("SELECT * FROM sales_invoices WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeSalesInvoices(): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getSalesInvoiceById(id: String): SalesInvoiceEntity?

    @Query("SELECT * FROM sales_invoice_items WHERE invoiceId = :invoiceId AND isDeleted = 0")
    suspend fun getSalesInvoiceItems(invoiceId: String): List<SalesInvoiceItemEntity>

    @Query("SELECT * FROM sales_invoice_items WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAllSalesInvoiceItems(): Flow<List<SalesInvoiceItemEntity>>

    @Query("SELECT COALESCE(MAX(invoiceNumber), 1000) FROM sales_invoices")
    suspend fun getMaxSalesInvoiceNumber(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSalesInvoice(invoice: SalesInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSalesInvoiceItems(items: List<SalesInvoiceItemEntity>)

    @Update
    suspend fun updateSalesInvoice(invoice: SalesInvoiceEntity)

    // Purchase Invoices
    @Query("SELECT * FROM purchase_invoices WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observePurchaseInvoices(): Flow<List<PurchaseInvoiceEntity>>

    @Query("SELECT * FROM purchase_invoices WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getPurchaseInvoiceById(id: String): PurchaseInvoiceEntity?

    @Query("SELECT * FROM purchase_invoice_items WHERE invoiceId = :invoiceId AND isDeleted = 0")
    suspend fun getPurchaseInvoiceItems(invoiceId: String): List<PurchaseInvoiceItemEntity>

    @Query("SELECT COALESCE(MAX(invoiceNumber), 2000) FROM purchase_invoices")
    suspend fun getMaxPurchaseInvoiceNumber(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseInvoice(invoice: PurchaseInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseInvoiceItems(items: List<PurchaseInvoiceItemEntity>)

    @Update
    suspend fun updatePurchaseInvoice(invoice: PurchaseInvoiceEntity)

    // Returns
    @Query("SELECT * FROM returns WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeReturns(): Flow<List<ReturnEntity>>

    @Query("SELECT COALESCE(MAX(returnNumber), 3000) FROM returns")
    suspend fun getMaxReturnNumber(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReturn(ret: ReturnEntity)
}
