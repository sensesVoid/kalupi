package id.kalupi.settings

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.model.EnvelopeType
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CategoriesViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: CategoriesViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = CategoriesViewModel(
            BudgetRepository(
                accountDao = db.accountDao(),
                transactionDao = db.transactionDao(),
                categoryDao = db.categoryDao(),
                allocationDao = db.allocationDao(),
                payScheduleDao = db.payScheduleDao(),
            ),
        )
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun `a category appears with zero available`() = runBlocking {
        viewModel.add("Food", EnvelopeType.SPENDABLE, group = "Needs", rollover = true)
        val row = viewModel.state.first().categories.single()
        assertEquals("Food", row.category.name)
        assertEquals(Money.ZERO, row.available)
    }

    @Test fun `a category holding money cannot be archived`() = runBlocking {
        viewModel.add("Food", EnvelopeType.SPENDABLE, group = "Needs", rollover = true)
        val categoryId = viewModel.state.first().categories.single().category.id
        db.allocationDao().upsert(
            AllocationEntity(categoryId = categoryId, periodId = "2026-12-15", assignedCentavos = 10_000),
        )
        assertEquals(Money.ofPesos(100), viewModel.state.first().categories.single().available)
        assertTrue(viewModel.archive(categoryId).isFailure)
    }
}
