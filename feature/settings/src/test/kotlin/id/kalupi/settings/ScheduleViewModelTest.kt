package id.kalupi.settings

import androidx.room.Room
import id.kalupi.data.BudgetRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.model.PayFrequency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScheduleViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: ScheduleViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = ScheduleViewModel(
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

    @Test fun `saving a schedule persists it`() = runBlocking {
        viewModel.save(PayFrequency.SEMI_MONTHLY, 15, 30)
        val schedule = viewModel.schedule.first()
        assertEquals(PayFrequency.SEMI_MONTHLY, schedule?.frequency)
        assertEquals(15, schedule?.anchorDay1)
        assertEquals(30, schedule?.anchorDay2)
    }

    @Test fun `a semi monthly schedule without a second anchor is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { viewModel.save(PayFrequency.SEMI_MONTHLY, 15, null) }
        }
    }
}
