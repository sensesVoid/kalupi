package id.kalupi.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import id.kalupi.database.dao.AccountDao
import id.kalupi.database.dao.AllocationDao
import id.kalupi.database.dao.BudgetPeriodDao
import id.kalupi.database.dao.CategoryDao
import id.kalupi.database.dao.DebtDao
import id.kalupi.database.dao.DebtPaymentDao
import id.kalupi.database.dao.PayScheduleDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.BudgetPeriodEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.DebtEntity
import id.kalupi.database.entity.DebtPaymentEntity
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
        DebtEntity::class,
        DebtPaymentEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class KalupiDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao

    abstract fun transactionDao(): TransactionDao

    abstract fun categoryDao(): CategoryDao

    abstract fun payScheduleDao(): PayScheduleDao

    abstract fun budgetPeriodDao(): BudgetPeriodDao

    abstract fun allocationDao(): AllocationDao

    abstract fun debtDao(): DebtDao

    abstract fun debtPaymentDao(): DebtPaymentDao
}

// v1 -> v2 adds the debt tables only; every v1 row survives untouched. The SQL must
// match the createSql Room generates for DebtEntity/DebtPaymentEntity (see 2.json).
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `debt` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `isCreditLine` INTEGER NOT NULL, `openingBalanceCentavos` INTEGER, `annualRate` INTEGER, `termPeriods` INTEGER, `fixedPaymentCentavos` INTEGER, `minimumPaymentCentavos` INTEGER, `dueDay` INTEGER, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `debt_payment` (`id` TEXT NOT NULL, `debtId` TEXT NOT NULL, `amountCentavos` INTEGER NOT NULL, `principalCentavos` INTEGER NOT NULL, `interestCentavos` INTEGER NOT NULL, `date` TEXT NOT NULL, `transactionId` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `idx_debt_payment_debtId` ON `debt_payment` (`debtId`)")
    }
}

// v2 -> v3 adds the importBatchId column to the txn table.
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txn ADD COLUMN importBatchId TEXT")
    }
}
