package id.kalupi.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import id.kalupi.data.MarketRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.design.KalupiTheme
import java.time.Instant
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MarketPricesEmptyStateTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var db: KalupiDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun `the market list shows its empty state`() {
        val now = Instant.parse("2026-12-19T00:00:00Z")
        val viewModel = MarketPricesViewModel(
            MarketRepository(db.marketProductDao(), db.marketPriceDao()) { now },
        ) { now }
        compose.setContent {
            KalupiTheme {
                MarketPricesScreen(viewModel, onBack = {})
            }
        }
        val text = "Add a product, then record what it costs and the latest price will show up here"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text, substring = true).assertIsDisplayed()
    }
}
