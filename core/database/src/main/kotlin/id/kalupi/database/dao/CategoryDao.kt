package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import id.kalupi.database.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Upsert
    suspend fun insert(category: CategoryEntity)

    @Query("SELECT * FROM category ORDER BY id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY id")
    suspend fun all(): List<CategoryEntity>

    @Query("UPDATE category SET archived = 1 WHERE id = :id")
    suspend fun archive(id: String)

    @Query("DELETE FROM category")
    suspend fun deleteAll()
}
