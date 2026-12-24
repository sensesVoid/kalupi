package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.DebtPaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtPaymentDao {

    @Insert
    suspend fun insert(payment: DebtPaymentEntity)

    @Query("SELECT * FROM debt_payment WHERE debtId = :debtId ORDER BY date, id")
    fun observeForDebt(debtId: String): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debt_payment ORDER BY date, id")
    suspend fun all(): List<DebtPaymentEntity>

    @Query("SELECT COUNT(*) FROM debt_payment")
    suspend fun count(): Int

    @Query("DELETE FROM debt_payment")
    suspend fun deleteAll()
}
