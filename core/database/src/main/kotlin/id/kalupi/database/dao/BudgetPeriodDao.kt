package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.BudgetPeriodEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetPeriodDao {

    @Insert
    suspend fun insert(budgetPeriod: BudgetPeriodEntity)

    @Query("SELECT * FROM budget_period ORDER BY start DESC LIMIT 1")
    suspend fun latest(): BudgetPeriodEntity?

    @Query("SELECT * FROM budget_period ORDER BY start DESC LIMIT 1")
    fun observeLatest(): Flow<BudgetPeriodEntity?>

    @Query("UPDATE budget_period SET closedAt = :closedAt WHERE id = :id")
    suspend fun markClosed(id: String, closedAt: String)

    @Query("SELECT COUNT(*) FROM budget_period")
    suspend fun count(): Int

    @Query("SELECT * FROM budget_period ORDER BY start, id")
    suspend fun all(): List<BudgetPeriodEntity>

    @Query("DELETE FROM budget_period")
    suspend fun deleteAll()
}
