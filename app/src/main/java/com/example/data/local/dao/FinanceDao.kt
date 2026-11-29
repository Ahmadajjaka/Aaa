package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.DailySummaryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlySummaryEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
    // Payments
    @Query("SELECT * FROM payments WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE partyId = :partyId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observePaymentsForParty(partyId: String): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity)

    // Debts
    @Query("SELECT * FROM debts WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE partyId = :partyId AND status != 'SETTLED' AND isDeleted = 0 ORDER BY createdAt ASC")
    suspend fun getOpenDebtsForParty(partyId: String): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getDebtById(id: String): DebtEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtEntity)

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    // Expenses
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY expenseDateAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("UPDATE expenses SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDeleteExpense(id: String, now: Long = System.currentTimeMillis())

    // Owner Withdrawals
    @Query("SELECT * FROM owner_withdrawals WHERE isDeleted = 0 ORDER BY withdrawalDateAt DESC")
    fun observeWithdrawals(): Flow<List<OwnerWithdrawalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWithdrawal(withdrawal: OwnerWithdrawalEntity)

    // Capital
    @Query("SELECT * FROM capital WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeCapital(): Flow<List<CapitalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCapital(capital: CapitalEntity)

    // Cash Closings
    @Query("SELECT * FROM cash_closings WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeCashClosings(): Flow<List<CashClosingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashClosing(closing: CashClosingEntity)

    // Daily & Monthly Summaries
    @Query("SELECT * FROM daily_summary WHERE isDeleted = 0 ORDER BY dateKey DESC LIMIT 90")
    fun observeDailySummaries(): Flow<List<DailySummaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySummary(summary: DailySummaryEntity)

    @Query("SELECT * FROM monthly_summary WHERE isDeleted = 0 ORDER BY monthKey DESC LIMIT 24")
    fun observeMonthlySummaries(): Flow<List<MonthlySummaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthlySummary(summary: MonthlySummaryEntity)
}
