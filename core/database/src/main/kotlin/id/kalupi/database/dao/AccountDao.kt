package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import id.kalupi.database.entity.AccountEntity

data class AccountBalance(
    val accountId: String,
    val centavos: Long,
)

@Dao
interface AccountDao {

    @Insert
    suspend fun insert(account: AccountEntity)

    // Direction per kind mirrors SignRules.direction; the opening balance is the only stored figure.
    @Query(
        """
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
        """,
    )
    suspend fun balances(): List<AccountBalance>
}
