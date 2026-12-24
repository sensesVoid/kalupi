package id.kalupi.insights

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import id.kalupi.design.KalupiTheme
import id.kalupi.insights.components.DebtLineChart
import id.kalupi.insights.components.IncomeExpenseBarChart
import id.kalupi.model.Money
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChartsSemanticsTest {

    @get:Rule val compose = createComposeRule()

    private val points = listOf(
        MonthPoint("Oct", Money.ofPesos(30_000), Money.ofPesos(12_000), Money.ofPesos(50_000)),
        MonthPoint("Nov", Money.ofPesos(30_000), Money.ofPesos(18_500), Money.ofPesos(41_000)),
    )

    @Test fun `the income versus expense chart exposes a data-driven text alternative`() {
        compose.setContent {
            KalupiTheme { IncomeExpenseBarChart(points) }
        }
        val summary = "Oct: income ₱30,000.00, expense ₱12,000.00; Nov: income ₱30,000.00, expense ₱18,500.00"
        compose.onNodeWithContentDescription(summary).assertIsDisplayed()
        compose.onNodeWithText(summary, substring = true).assertIsDisplayed()
    }

    @Test fun `the debt chart exposes a data-driven text alternative`() {
        compose.setContent {
            KalupiTheme { DebtLineChart(points) }
        }
        val summary = "Debt: Oct ₱50,000.00; Nov ₱41,000.00"
        compose.onNodeWithContentDescription(summary).assertIsDisplayed()
        compose.onNodeWithText(summary, substring = true).assertIsDisplayed()
    }
}
