package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "payments",
    indices = [Index("partyType"), Index("partyId"), Index("direction"), Index("createdAt")]
)
data class PaymentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val partyType: String, // CUSTOMER or SUPPLIER
    val partyId: String,
    val partyName: String,
    val direction: String, // IN (received from customer) or OUT (paid to supplier)
    val amountOriginal: Double,
    val currency: String,
    val exchangeRateAtCreation: Double,
    val amountUsd: Double,
    val invoiceId: String? = null,
    val note: String? = null,
    val userId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "debts",
    indices = [Index("partyType"), Index("partyId"), Index("status"), Index("dueDateAt")]
)
data class DebtEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val partyType: String, // CUSTOMER (receivable) or SUPPLIER (payable)
    val partyId: String,
    val partyName: String,
    val invoiceId: String? = null,
    val originalAmountUsd: Double,
    val paidAmountUsd: Double = 0.0,
    val remainingAmountUsd: Double,
    val exchangeRateAtCreation: Double,
    val dueDateAt: Long? = null,
    val status: String = "OPEN", // OPEN, PARTIAL, SETTLED
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "expenses",
    indices = [Index("category"), Index("createdAt"), Index("isDeleted")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val category: String, // إيجار، كهرباء، رواتب، نقل، صيانة، تالف/خسائر، أخرى
    val amountOriginal: Double,
    val currency: String,
    val exchangeRateAtCreation: Double,
    val amountUsd: Double,
    val isOperatingLoss: Boolean = false,
    val receiptImageUri: String? = null,
    val note: String? = null,
    val expenseDateAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "owner_withdrawals",
    indices = [Index("withdrawalDateAt"), Index("isDeleted")]
)
data class OwnerWithdrawalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val amountOriginal: Double,
    val currency: String,
    val exchangeRateAtCreation: Double,
    val amountUsd: Double,
    val note: String? = null,
    val withdrawalDateAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "capital",
    indices = [Index("entryType"), Index("createdAt")]
)
data class CapitalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val entryType: String, // INITIAL, ADDITION, REDUCTION
    val amountOriginal: Double,
    val currency: String,
    val exchangeRateAtCreation: Double,
    val amountUsd: Double,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "cash_closings",
    indices = [Index("dateKey"), Index("createdAt")]
)
data class CashClosingEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateKey: String,
    val expectedCashUsd: Double,
    val actualCountedUsd: Double,
    val varianceUsd: Double,
    val expectedCashSyp: Double,
    val actualCountedSyp: Double,
    val exchangeRateAtClosing: Double,
    val note: String? = null,
    val closedByUserId: String,
    val closedByUserName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "daily_summary",
    indices = [Index("dateKey", unique = true)]
)
data class DailySummaryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateKey: String,
    val totalSalesUsd: Double,
    val totalCostUsd: Double,
    val grossProfitUsd: Double,
    val totalExpensesUsd: Double,
    val netProfitUsd: Double,
    val withdrawalsUsd: Double,
    val exchangeRate: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String = "SYSTEM",
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "monthly_summary",
    indices = [Index("monthKey", unique = true)]
)
data class MonthlySummaryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val monthKey: String, // yyyy-MM
    val totalSalesUsd: Double,
    val totalCostUsd: Double,
    val grossProfitUsd: Double,
    val totalExpensesUsd: Double,
    val netProfitUsd: Double,
    val withdrawalsUsd: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String = "SYSTEM",
    val isDeleted: Boolean = false
)
