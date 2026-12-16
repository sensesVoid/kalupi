package id.kalupi.data

import id.kalupi.data.mapper.toAccount
import id.kalupi.data.mapper.toEntity
import id.kalupi.database.dao.AccountDao
import id.kalupi.model.Account
import id.kalupi.model.Money

class AccountRepository(private val accountDao: AccountDao) {

    suspend fun add(account: Account) {
        accountDao.insert(account.toEntity())
    }

    suspend fun accounts(): List<Account> = accountDao.all().map { it.toAccount() }

    // Signed SQL balances (opening + signed transaction effects), keyed by account id.
    suspend fun balances(): Map<String, Money> =
        accountDao.balances().associate { it.accountId to Money.ofCentavos(it.centavos) }
}
