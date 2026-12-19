package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import id.kalupi.database.entity.MerchantRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MerchantRuleDao {

    @Upsert
    suspend fun upsert(rule: MerchantRuleEntity)

    @Query("SELECT * FROM merchant_rule WHERE payee = :payee")
    suspend fun byPayee(payee: String): MerchantRuleEntity?

    @Query("SELECT * FROM merchant_rule")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT COUNT(*) FROM merchant_rule")
    suspend fun count(): Int
}
