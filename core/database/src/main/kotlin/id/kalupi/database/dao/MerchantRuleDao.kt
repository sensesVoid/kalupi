package id.kalupi.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import id.kalupi.database.entity.MerchantRuleEntity

@Dao
interface MerchantRuleDao {

    @Upsert
    suspend fun upsert(rule: MerchantRuleEntity)

    @Query("SELECT * FROM merchant_rule WHERE payee COLLATE NOCASE = :payee")
    suspend fun byPayee(payee: String): MerchantRuleEntity?

    @Query("SELECT * FROM merchant_rule ORDER BY payee")
    suspend fun all(): List<MerchantRuleEntity>

    @Query("DELETE FROM merchant_rule")
    suspend fun deleteAll()
}
