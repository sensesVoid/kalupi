package id.kalupi.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.domain.insight.Confidence
import id.kalupi.domain.insight.Insight
import id.kalupi.insights.components.DebtLineChart
import id.kalupi.insights.components.IncomeExpenseBarChart
import id.kalupi.model.MoneyFormatter
import kotlinx.coroutines.launch

@Composable
fun InsightsScreen(
    viewModel: AiAdvisorViewModel,
    insightsViewModel: InsightsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val insightsState by insightsViewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Insights",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        AiAdvisorCard(
            state = state,
            onAnalyze = viewModel::analyze,
            onGiveConsent = viewModel::giveConsent,
            onDismiss = viewModel::dismiss,
            onApply = { suggestion -> scope.launch { viewModel.apply(suggestion) } },
        )
        if (insightsState.empty) {
            Text(
                "Wala pang insights. Add income, spending or a debt and your charts will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            SpendableCard(insightsState)
            ChartCard("Income vs expense") {
                IncomeExpenseBarChart(insightsState.incomeVsExpense)
            }
            ChartCard("Debt over time") {
                DebtLineChart(insightsState.debtOverTime)
            }
            Text(
                "Recommendations",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (insightsState.insights.isEmpty()) {
                Text(
                    "No recommendations right now. Your budget looks steady.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                insightsState.insights.forEach { insight ->
                    InsightCard(insight)
                }
            }
        }
    }
}

@Composable
private fun SpendableCard(state: InsightsUiState) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Spendable",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                MoneyFormatter.format(state.spendable),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics {
                    contentDescription = "Spendable ${MoneyFormatter.format(state.spendable)}"
                },
            )
            Text(
                "Income ${MoneyFormatter.format(state.income)} · Expense ${MoneyFormatter.format(state.expense)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun InsightCard(insight: Insight) {
    var expanded by remember(insight.id) { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(insight.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                ConfidenceChip(insight.confidence)
            }
            Text(insight.explanation, style = MaterialTheme.typography.bodyMedium)
            if (expanded) {
                insight.figures.forEach { figure ->
                    Text("• $figure", style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Hide figures" else "Show figures")
            }
        }
    }
}

@Composable
private fun ConfidenceChip(confidence: Confidence) {
    val container = if (confidence == Confidence.LOW) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val content = if (confidence == Confidence.LOW) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.extraLarge) {
        Text(
            "${confidence.name} confidence",
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
