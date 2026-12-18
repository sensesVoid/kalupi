package id.kalupi.data

import androidx.room.Room
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.dao.AllocationDao
import id.kalupi.database.dao.BudgetPeriodDao
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import java.time.Instant
import java.time.LocalDate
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
class PeriodRepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: PeriodRepository
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var periodDao: BudgetPeriodDao
    private lateinit var allocationDao: AllocationDao

    private val semiMonthly = PaySchedule(
        id = "semi-monthly",
        frequency = PayFrequency.SEMI_MONTHLY,
        anchorDay1 = 15,
        anchorDay2 = 30,
        effectiveFrom = LocalDate.of(2026, 1, 1),
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PeriodRepository(db)
        periodDao = db.budgetPeriodDao()
        allocationDao = db.allocationDao()
        budgetRepository = BudgetRepository(
            db.accountDao(), db.transactionDao(), db.categoryDao(), db.allocationDao(), db.payScheduleDao(),
        )
        runBlocking {
            budgetRepository.addCategory(
                Category(
                    id = "food",
                    name = "Food",
                    envelopeType = EnvelopeType.SPENDABLE,
                    group = "Essentials",
                    rolloverEnabled = false,
                    archived = false,
                    goalTarget = null,
                    goalDate = null,
                ),
            )
        }
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun `ensure creates the period containing today once`() = runBlocking {
        val first = repository.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
        val second = repository.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
        assertEquals(first.id, second.id)
        assertEquals(LocalDate.of(2026, 12, 15), first.start)
        assertEquals(1, periodDao.count())
    }

    @Test fun `closing sweeps an unspent spendable envelope into the new period`() = runBlocking {
        val period = repository.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
        budgetRepository.addAllocation(
            Allocation("food", period.id, Money.ofPesos(500)),
            openPeriodId = period.id,
        )
        val next = repository.closeOpenPeriod(semiMonthly, Instant.parse("2026-12-31T00:00:00Z"))
        assertEquals(LocalDate.of(2026, 12, 30), next.start)
        assertEquals(
            Money.ofPesos(-500),
            allocationDao.byKey("food", next.id)?.assignedCentavos?.let { Money.ofCentavos(it) },
        )
    }

    @Test fun `closing twice never sweeps the same money twice`() = runBlocking {
        val period = repository.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
        budgetRepository.addAllocation(
            Allocation("food", period.id, Money.ofPesos(500)),
            openPeriodId = period.id,
        )
        repository.closeOpenPeriod(semiMonthly, Instant.parse("2026-12-31T00:00:00Z"))
        repository.closeOpenPeriod(semiMonthly, Instant.parse("2027-01-14T00:00:00Z"))
        // The original assign plus exactly one sweep.
        assertEquals(2, allocationDao.observeAll().first().size)
    }

    @Test fun `closing with no open period fails loudly`() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                repository.closeOpenPeriod(semiMonthly, Instant.parse("2026-12-31T00:00:00Z"))
            }
        }
    }
}
