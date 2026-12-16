package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import id.kalupi.database.entity.CategoryEntity

@Dao
interface CategoryDao {

    @Insert
    suspend fun insert(category: CategoryEntity)
}
