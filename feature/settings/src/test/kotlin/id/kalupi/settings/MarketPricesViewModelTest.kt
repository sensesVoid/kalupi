package id.kalupi.settings

import androidx.room.Room
import id.kalupi.data.MarketRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.model.Money
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Robolectric ships a JUnit 4 runner bridged to the JUnit Platform by the vintage engine;
// assertions are Jupiter per controller rule 3. Clock fixed so a recorded price is fresh.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MarketPricesViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: MarketPricesViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val now = Instant.parse("2026-12-19T00:00:00Z")
        viewModel = MarketPricesViewModel(
            MarketRepository(db.marketProductDao(), db.marketPriceDao()) { now },
        ) { now }
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun `an added product appears in the basket with no price`() = runBlocking {
        viewModel.addProduct("Rice", "Rice", "kg")

        val item = viewModel.state.first().single()
        assertEquals("Rice", item.product.name)
        assertEquals("Rice", item.product.category)
        assertEquals("kg", item.product.unit)
        assertEquals(null, item.latest)
        assertFalse(item.stale)
    }

    @Test fun `recording a price twice sets latest and previous`() = runBlocking {
        viewModel.addProduct("Rice", "Rice", "kg")
        val productId = viewModel.state.first().single().product.id

        viewModel.recordPrice(productId, Money.ofPesos(50), "Manual")
        viewModel.recordPrice(productId, Money.ofPesos(55), "Manual")

        val item = viewModel.state.first().single()
        assertEquals(Money.ofPesos(55), item.latest)
        assertEquals(Money.ofPesos(50), item.previous)
    }

    @Test fun `a blank source defaults to a manual observation`() = runBlocking {
        viewModel.addProduct("Rice", "Rice", "kg")
        val productId = viewModel.state.first().single().product.id

        viewModel.recordPrice(productId, Money.ofPesos(50), " ")

        assertEquals(1, db.marketPriceDao().observeAllFor(productId).first().size)
        assertEquals("Manual", db.marketPriceDao().latestFor(productId)?.source)
        assertTrue(viewModel.state.first().single().latest == Money.ofPesos(50))
    }

    @Test fun `removing a product empties the basket`() = runBlocking {
        viewModel.addProduct("Rice", "Rice", "kg")
        val productId = viewModel.state.first().single().product.id

        viewModel.removeProduct(productId)

        assertTrue(viewModel.state.first().isEmpty())
    }
}
