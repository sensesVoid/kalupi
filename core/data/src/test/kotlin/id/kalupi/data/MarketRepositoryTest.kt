package id.kalupi.data

import androidx.room.Room
import id.kalupi.database.KalupiDatabase
import id.kalupi.model.MarketProduct
import id.kalupi.model.Money
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Real in-memory Room database, as in DebtRepositoryTest.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MarketRepositoryTest {

    private lateinit var db: KalupiDatabase
    private lateinit var repository: MarketRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = MarketRepository(db.marketProductDao(), db.marketPriceDao()) { NOW }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `recording a price sets latest and moves the old one to previous`() = runBlocking {
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
        repository.record("p1", Money.ofPesos(50), "Manual", NOW.minusSeconds(DAY))
        repository.record("p1", Money.ofPesos(55), "Palengke", NOW)

        val item = repository.observeBasket().first().single()
        assertEquals(Money.ofPesos(55), item.latest)
        assertEquals(Money.ofPesos(50), item.previous)
        assertEquals(NOW, item.observedAt)
        assertFalse(item.stale)

        // The new price also outranks the old one even outside the flow.
        assertEquals(Money.ofPesos(55), Money.ofCentavos(db.marketPriceDao().latestFor("p1")!!.centavos))
        assertEquals(2, db.marketPriceDao().count())
        assertEquals(
            listOf(Money.ofPesos(55), Money.ofPesos(50)),
            db.marketPriceDao().observeAllFor("p1").first().map { Money.ofCentavos(it.centavos) },
        )
        assertEquals(
            Money.ofPesos(55),
            Money.ofCentavos(db.marketPriceDao().observeLatestFor("p1").first()!!.centavos),
        )
    }

    @Test
    fun `an older observation recorded later does not become the latest`() = runBlocking {
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
        repository.record("p1", Money.ofPesos(55), "Manual", NOW)
        repository.record("p1", Money.ofPesos(50), "Manual", NOW.minusSeconds(DAY))

        val item = repository.observeBasket().first().single()
        assertEquals(Money.ofPesos(55), item.latest)
        assertEquals(Money.ofPesos(50), item.previous)
    }

    @Test
    fun `the basket emits products ordered by name`() = runBlocking {
        repository.addProduct(MarketProduct("p2", "Sugar", "Sugar", "kg"))
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
        repository.addProduct(MarketProduct("p3", "Eggs", "Eggs", "tray"))

        assertEquals(
            listOf("Eggs", "Rice", "Sugar"),
            repository.observeBasket().first().map { it.product.name },
        )
    }

    @Test
    fun `a price older than thirty days is stale and a fresh one is not`() = runBlocking {
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
        repository.addProduct(MarketProduct("p2", "Milk", "Milk", "litre"))
        repository.record("p1", Money.ofPesos(50), "Manual", NOW.minusSeconds(31 * DAY))
        repository.record("p2", Money.ofPesos(90), "Manual", NOW.minusSeconds(DAY))

        val basket = repository.observeBasket().first()
        val rice = basket.single { it.product.id == "p1" }
        val milk = basket.single { it.product.id == "p2" }
        assertTrue(rice.stale)
        assertFalse(milk.stale)
    }

    @Test
    fun `a price exactly thirty days old is not stale`() = runBlocking {
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
        repository.record("p1", Money.ofPesos(50), "Manual", NOW.minusSeconds(30 * DAY))

        assertFalse(repository.observeBasket().first().single().stale)
    }

    @Test
    fun `a product with no price emits no latest previous or observation`() = runBlocking {
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))

        val item = repository.observeBasket().first().single()
        assertNull(item.latest)
        assertNull(item.previous)
        assertNull(item.observedAt)
        assertFalse(item.stale)
    }

    @Test
    fun `removing a product removes its prices too`() = runBlocking {
        repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
        repository.record("p1", Money.ofPesos(50), "Manual", NOW)
        repository.removeProduct("p1")

        assertTrue(repository.observeBasket().first().isEmpty())
        assertEquals(0, db.marketPriceDao().count())
    }

    @Test
    fun `a non positive price is rejected before anything is stored`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.addProduct(MarketProduct("p1", "Rice", "Rice", "kg"))
                repository.record("p1", Money.ZERO, "Manual", NOW)
            }
        }
        runBlocking { assertEquals(0, db.marketPriceDao().count()) }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-19T00:00:00Z")
        const val DAY: Long = 86_400L
    }
}
