package com.example.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideMamoDatabase(@ApplicationContext context: Context): MamoDatabase {
        return Room.databaseBuilder(
            context,
            MamoDatabase::class.java,
            MamoDatabase.DB_NAME
        )
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .addMigrations(MamoDatabase.MIGRATION_1_2)
            .build()
    }

    @Provides fun provideUserDao(db: MamoDatabase): UserDao = db.userDao()
    @Provides fun provideSystemDao(db: MamoDatabase): SystemDao = db.systemDao()
    @Provides fun provideExchangeRateDao(db: MamoDatabase): ExchangeRateDao = db.exchangeRateDao()
    @Provides fun provideInventoryDao(db: MamoDatabase): InventoryDao = db.inventoryDao()
    @Provides fun providePartyDao(db: MamoDatabase): PartyDao = db.partyDao()
    @Provides fun provideInvoiceDao(db: MamoDatabase): InvoiceDao = db.invoiceDao()
    @Provides fun provideFinanceDao(db: MamoDatabase): FinanceDao = db.financeDao()
}
