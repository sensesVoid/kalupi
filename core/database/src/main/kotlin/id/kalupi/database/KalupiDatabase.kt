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
import id.kalupi.database.dao.MarketPriceDao
import id.kalupi.database.dao.MarketProductDao
import id.kalupi.database.dao.MerchantRuleDao
import id.kalupi.database.dao.PayScheduleDao
import id.kalupi.database.dao.QuarantineDao
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.BudgetPeriodEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.DebtEntity
import id.kalupi.database.entity.DebtPaymentEntity
import id.kalupi.database.entity.MarketPriceEntity
import id.kalupi.database.entity.MarketProductEntity
import id.kalupi.database.entity.MerchantRuleEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.database.entity.QuarantineEntity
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
        MarketProductEntity::class,
        MarketPriceEntity::class,
        QuarantineEntity::class,
        MerchantRuleEntity::class,
    ],
    version = 6,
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

    abstract fun marketProductDao(): MarketProductDao

    abstract fun marketPriceDao(): MarketPriceDao

    abstract fun quarantineDao(): QuarantineDao

    abstract fun merchantRuleDao(): MerchantRuleDao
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

// v3 -> v4 adds the market tables only; every v3 row survives untouched. The SQL must
// match the createSql Room generates for MarketProductEntity/MarketPriceEntity (see 4.json).
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `market_product` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `unit` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `market_price` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` TEXT NOT NULL, `centavos` INTEGER NOT NULL, `source` TEXT NOT NULL, `observedAt` INTEGER NOT NULL, FOREIGN KEY(`productId`) REFERENCES `market_product`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_product_name` ON `market_product` (`name`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `idx_market_price_productId_observedAt` ON `market_price` (`productId` ASC, `observedAt` DESC)")
    }
}

// v4 -> v5 adds the quarantine queue and the learned merchant rules. Every v4 row survives.
// The SQL must match the createSql Room generates for the two entities (see 5.json).
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `quarantine` (`id` TEXT NOT NULL, `packageName` TEXT NOT NULL, `rawText` TEXT NOT NULL, `amountCentavos` INTEGER NOT NULL, `merchant` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_quarantine_dedupe` ON `quarantine` (`packageName`, `rawText`, `postedAt`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `merchant_rule` (`payee` TEXT NOT NULL, `categoryId` TEXT NOT NULL, PRIMARY KEY(`payee`), FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_merchant_rule_categoryId` ON `merchant_rule` (`categoryId`)")
    }
}

// v5 -> v6 replaces the txn account/category indexes with covering indexes for the 100k
// aggregate queries and adds the kind/date/amount index. Every v5 row survives untouched.
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS `idx_txn_accountId`")
        db.execSQL("DROP INDEX IF EXISTS `idx_txn_categoryId`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `idx_txn_account_kind_amount` ON `txn` (`accountId`, `kind`, `amountCentavos`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `idx_txn_category_kind_amount` ON `txn` (`categoryId`, `kind`, `amountCentavos`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `idx_txn_kind_date_amount` ON `txn` (`kind`, `date`, `amountCentavos`)")
    }
}
