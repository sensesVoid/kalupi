package id.kalupi.database

import android.content.Context
import androidx.room.Room

// The database module owns its construction, so the app never needs Room on its classpath.
object KalupiDatabaseFactory {
    fun create(context: Context): KalupiDatabase =
        Room.databaseBuilder(context, KalupiDatabase::class.java, "kalupi.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
}
