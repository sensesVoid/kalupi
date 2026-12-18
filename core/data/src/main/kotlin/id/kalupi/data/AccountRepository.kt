package id.kalupi.data

import id.kalupi.data.mapper.toAccount
import id.kalupi.data.mapper.toEntity
import id.kalupi.database.dao.AccountDao
import id.kalupi.model.Account
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AccountRepository(private val accountDao: AccountDao) {

    suspend fun add(account: Account) {
        accountDao.insert(account.toEntity())
    }

    suspend fun accounts(): List<Account> = accountDao.all().map { it.toAccount() }

    // Archived rows are excluded from lists: the archive guards require a zero balance, so
    // hiding them cannot change any total. The balance query itself still sees every account.
    fun observeAccounts(): Flow<List<Account>> =
        accountDao.observeAll().map { rows -> rows.filterNot { it.archived }.map { it.toAccount() } }

    // Signed SQL balances (opening + signed transaction effects), keyed by account id.
    suspend fun balances(): Map<String, Money> =
        accountDao.balances().associate { it.accountId to Money.ofCentavos(it.centavos) }

    fun observeBalances(): Flow<Map<String, Money>> = accountDao.observeBalances()
        .map { rows -> rows.associate { it.accountId to Money.ofCentavos(it.centavos) } }

    suspend fun archive(id: String) {
        val balance = balances()[id] ?: error("unknown account $id")
        require(balance.isZero()) { "an account holding ${MoneyFormatter.format(balance)} cannot be archived" }
        accountDao.archive(id)
    }
}
