package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

data class AccountBalance(
    val accountId: String,
    val centavos: Long,
)

object AccountQueries {
    // Direction per kind mirrors SignRules.direction; the opening balance is the only stored
    // figure. The plan test explains this exact text, so the two cannot drift apart.
    const val BALANCES = """
        SELECT a.id AS accountId,
               a.openingBalanceCentavos + COALESCE(SUM(
                   CASE t.kind
                       WHEN 'INCOME' THEN t.amountCentavos
                       WHEN 'REFUND' THEN t.amountCentavos
                       WHEN 'TRANSFER_IN' THEN t.amountCentavos
                       WHEN 'LOAN_PROCEEDS' THEN t.amountCentavos
                       WHEN 'ADJUSTMENT_INCREASE' THEN t.amountCentavos
                       WHEN 'EXPENSE' THEN -t.amountCentavos
                       WHEN 'TRANSFER_OUT' THEN -t.amountCentavos
                       WHEN 'DEBT_PAYMENT' THEN -t.amountCentavos
                       WHEN 'ADJUSTMENT_DECREASE' THEN -t.amountCentavos
                       ELSE 0
                   END), 0) AS centavos
        FROM account AS a
        LEFT JOIN txn AS t ON t.accountId = a.id
        GROUP BY a.id, a.openingBalanceCentavos
    """

    const val BALANCES_PLAN = "EXPLAIN QUERY PLAN $BALANCES"
}

@Dao
interface AccountDao {

    @Insert
    suspend fun insert(account: AccountEntity)

    @Query(AccountQueries.BALANCES)
    suspend fun balances(): List<AccountBalance>

    @Query(AccountQueries.BALANCES)
    fun observeBalances(): Flow<List<AccountBalance>>

    @Query("SELECT * FROM account ORDER BY id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM account ORDER BY id")
    suspend fun all(): List<AccountEntity>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun byId(id: String): AccountEntity?

    @Query("UPDATE account SET archived = 1 WHERE id = :id")
    suspend fun archive(id: String)

    @Query("DELETE FROM account")
    suspend fun deleteAll()
}
