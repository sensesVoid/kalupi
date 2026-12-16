package id.kalupi.settings

import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.model.AccountType
import id.kalupi.model.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Robolectric ships a JUnit 4 runner bridged to the JUnit Platform by the vintage engine;
// assertions are Jupiter per controller rule 3.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountsViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: AccountsViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = AccountsViewModel(AccountRepository(db.accountDao()))
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun `a new account appears with its opening balance`() = runBlocking {
        viewModel.add("GCash", AccountType.EWALLET, Money.ofPesos(500))
        val state = viewModel.state.first()
        assertEquals(listOf("GCash"), state.accounts.map { it.account.name })
        assertEquals(Money.ofPesos(500), state.accounts.single().balance)
    }

    @Test fun `an account with money cannot be archived`() = runBlocking {
        viewModel.add("GCash", AccountType.EWALLET, Money.ofPesos(500))
        val result = viewModel.archive(viewModel.state.first().accounts.single().account.id)
        assertTrue(result.isFailure)
        assertEquals(1, viewModel.state.first().accounts.size)
    }

    @Test fun `an empty account can be archived`() = runBlocking {
        viewModel.add("Old card", AccountType.CREDIT_LINE, Money.ZERO)
        assertTrue(viewModel.archive(viewModel.state.first().accounts.single().account.id).isSuccess)
        assertTrue(viewModel.state.first().accounts.isEmpty())
    }
}
