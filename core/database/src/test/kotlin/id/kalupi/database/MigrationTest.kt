package id.kalupi.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// R3: Robolectric on the JVM, not a device. The exported v1 schema is on the test
// assets path (see core/database/build.gradle.kts), so the helper can build a real
// v1 database and Room can validate the migrated v2 schema against 2.json.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {

    private val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        KalupiDatabase::class.java,
    )

    @Test
    fun `the debt tables migrate from version one`() {
        val migrated = helper.createDatabase(TEST_DB, 1)
        migrated.execSQL(
            "INSERT INTO account (id, name, type, openingBalanceCentavos, debtId, archived) " +
                "VALUES ('cash', 'Cash', 'CASH', 500000, NULL, 0)",
        )
        migrated.close()

        val upgraded = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)
        assertEquals(1, upgraded.count("SELECT COUNT(*) FROM account"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM debt"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM debt_payment"))
        upgraded.close()
    }

    @Test
    fun `the market tables migrate from version three`() {
        val migrated = helper.createDatabase(TEST_DB, 3)
        migrated.execSQL(
            "INSERT INTO account (id, name, type, openingBalanceCentavos, debtId, archived) " +
                "VALUES ('cash', 'Cash', 'CASH', 500000, NULL, 0)",
        )
        migrated.close()

        val upgraded = helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4)
        assertEquals(1, upgraded.count("SELECT COUNT(*) FROM account"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM market_product"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM market_price"))
        upgraded.close()
    }

    @Test
    fun `the quarantine tables migrate from version four`() {
        val migrated = helper.createDatabase(TEST_DB, 4)
        migrated.execSQL(
            "INSERT INTO account (id, name, type, openingBalanceCentavos, debtId, archived) " +
                "VALUES ('cash', 'Cash', 'CASH', 500000, NULL, 0)",
        )
        migrated.close()

        val upgraded = helper.runMigrationsAndValidate(TEST_DB, 5, true, MIGRATION_4_5)
        assertEquals(1, upgraded.count("SELECT COUNT(*) FROM account"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM quarantine"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM merchant_rule"))
        upgraded.close()
    }

    @Test
    fun `the covering txn indexes migrate from version five`() {
        val migrated = helper.createDatabase(TEST_DB, 5)
        migrated.execSQL(
            "INSERT INTO account (id, name, type, openingBalanceCentavos, debtId, archived) " +
                "VALUES ('cash', 'Cash', 'CASH', 500000, NULL, 0)",
        )
        migrated.close()

        val upgraded = helper.runMigrationsAndValidate(TEST_DB, 6, true, MIGRATION_5_6)
        assertEquals(1, upgraded.count("SELECT COUNT(*) FROM account"))
        assertEquals(0, upgraded.count("SELECT COUNT(*) FROM txn"))
        upgraded.close()
    }

    private fun androidx.sqlite.db.SupportSQLiteDatabase.count(sql: String): Int =
        query(sql).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
