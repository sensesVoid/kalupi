package id.kalupi.database

import androidx.room.Database
import androidx.room.RoomDatabase
import id.kalupi.database.dao.AccountDao
import id.kalupi.database.dao.AllocationDao
import id.kalupi.database.dao.BudgetPeriodDao
import id.kalupi.database.dao.CategoryDao
import id.kalupi.database.dao.PayScheduleDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.BudgetPeriodEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.database.entity.TransactionEntity

// Entities hold only TEXT/INTEGER/boolean columns (money as centavos, dates ISO-8601,
// enums by name), so no TypeConverters are needed; core:data mappers translate to core:model.
@Database(
    entities = [
        AccountEntity::class,
        TransactionEntity::class,
        CategoryEntity::class,
        PayScheduleEntity::class,
        BudgetPeriodEntity::class,
        AllocationEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class KalupiDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao

    abstract fun transactionDao(): TransactionDao

    abstract fun categoryDao(): CategoryDao

    abstract fun payScheduleDao(): PayScheduleDao

    abstract fun budgetPeriodDao(): BudgetPeriodDao

    abstract fun allocationDao(): AllocationDao
}
