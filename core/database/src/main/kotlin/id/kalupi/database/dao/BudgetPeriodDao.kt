package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import id.kalupi.database.entity.BudgetPeriodEntity

@Dao
interface BudgetPeriodDao {

    @Insert
    suspend fun insert(budgetPeriod: BudgetPeriodEntity)
}
