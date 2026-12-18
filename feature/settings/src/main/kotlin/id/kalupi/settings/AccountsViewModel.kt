package id.kalupi.settings

import id.kalupi.data.AccountRepository
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Money
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class AccountsUiState(val accounts: List<AccountRow>, val canAdd: Boolean)

data class AccountRow(val account: Account, val balance: Money)

class AccountsViewModel(private val accountRepository: AccountRepository) {

    val state: Flow<AccountsUiState> = combine(
        accountRepository.observeAccounts(),
        accountRepository.observeBalances(),
    ) { accounts, balances ->
        AccountsUiState(accounts.map { AccountRow(it, balances[it.id] ?: Money.ZERO) }, canAdd = true)
    }

    suspend fun add(name: String, type: AccountType, opening: Money) {
        // shortcut: a placeholder debt id, real debt terms arrive with the debts feature.
        accountRepository.add(
            Account(
                id = "acc-${UUID.randomUUID()}",
                name = name,
                type = type,
                openingBalance = opening,
                debtId = if (type.isCreditLine) "debt-${UUID.randomUUID()}" else null,
                archived = false,
            ),
        )
    }

    suspend fun archive(id: String): Result<Unit> = runCatching { accountRepository.archive(id) }
}
