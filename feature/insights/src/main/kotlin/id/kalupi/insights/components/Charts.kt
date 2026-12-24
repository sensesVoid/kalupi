package id.kalupi.insights.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.kalupi.insights.MonthPoint
import id.kalupi.model.MoneyFormatter

private val CHART_HEIGHT = 160.dp

// Hand-rolled Canvas charts (P4-5): no charting dependency. Every chart carries a visible
// text summary of its values, so colour is never the only carrier of meaning. The whole chart
// also merges into one semantics node whose content description is that same data-driven
// summary, so a screen reader hears the figures once instead of the legend and axis labels.

@Composable
fun IncomeExpenseBarChart(points: List<MonthPoint>, modifier: Modifier = Modifier) {
    val incomeColor = MaterialTheme.colorScheme.tertiary
    val expenseColor = MaterialTheme.colorScheme.error
    val axisColor = MaterialTheme.colorScheme.outline
    val summary = incomeExpenseSummary(points)
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = summary }) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Income", color = incomeColor, style = MaterialTheme.typography.labelMedium)
            Text("Expense", color = expenseColor, style = MaterialTheme.typography.labelMedium)
        }
        if (points.isEmpty()) {
            Text("No data for this chart yet.", style = MaterialTheme.typography.bodySmall)
        } else {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(CHART_HEIGHT),
            ) {
                val maxCentavos = points.maxOfOrNull { maxOf(it.income.centavos, it.expense.centavos) } ?: 0L
                drawLine(
                    color = axisColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                if (maxCentavos > 0L) {
                    val groupWidth = size.width / points.size
                    val barSlot = groupWidth / BAR_SLOTS
                    points.forEachIndexed { index, point ->
                        val left = index * groupWidth
                        barHeight(point.income.centavos, maxCentavos, size.height).let { height ->
                            drawRect(
                                color = incomeColor,
                                topLeft = Offset(left, size.height - height),
                                size = Size(barSlot * BAR_FRACTION, height),
                            )
                        }
                        barHeight(point.expense.centavos, maxCentavos, size.height).let { height ->
                            drawRect(
                                color = expenseColor,
                                topLeft = Offset(left + barSlot, size.height - height),
                                size = Size(barSlot * BAR_FRACTION, height),
                            )
                        }
                    }
                }
            }
            MonthLabels(points.map { it.label })
        }
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DebtLineChart(points: List<MonthPoint>, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.error
    val axisColor = MaterialTheme.colorScheme.outline
    val summary = debtSummary(points)
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = summary }) {
        Text("Debt", color = lineColor, style = MaterialTheme.typography.labelMedium)
        if (points.isEmpty()) {
            Text("No data for this chart yet.", style = MaterialTheme.typography.bodySmall)
        } else {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(CHART_HEIGHT),
            ) {
                drawLine(
                    color = axisColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                val maxCentavos = points.maxOfOrNull { it.debt.centavos } ?: 0L
                val positions = points.mapIndexed { index, point ->
                    val x = (index + 0.5f) * size.width / points.size
                    Offset(x, size.height - barHeight(point.debt.centavos, maxCentavos, size.height))
                }
                if (positions.size > 1) {
                    val path = Path().apply {
                        moveTo(positions.first().x, positions.first().y)
                        positions.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, color = lineColor, style = Stroke(width = LINE_WIDTH.dp.toPx()))
                }
                positions.forEach { position ->
                    drawCircle(color = lineColor, radius = DOT_RADIUS.dp.toPx(), center = position)
                }
            }
            MonthLabels(points.map { it.label })
        }
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MonthLabels(labels: List<String>) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        labels.forEach { label ->
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun barHeight(valueCentavos: Long, maxCentavos: Long, chartHeight: Float): Float =
    if (maxCentavos <= 0L || valueCentavos <= 0L) {
        0f
    } else {
        chartHeight * valueCentavos.toFloat() / maxCentavos.toFloat()
    }

internal fun incomeExpenseSummary(points: List<MonthPoint>): String {
    val shown = points.filter { !it.income.isZero() || !it.expense.isZero() }
    if (shown.isEmpty()) return "No income or expense in this period."
    return shown.joinToString("; ") { point ->
        "${point.label}: income ${MoneyFormatter.format(point.income)}, expense ${MoneyFormatter.format(point.expense)}"
    }
}

internal fun debtSummary(points: List<MonthPoint>): String {
    if (points.isEmpty()) return "No debt data."
    return "Debt: " + points.joinToString("; ") { point ->
        "${point.label} ${MoneyFormatter.format(point.debt)}"
    }
}

private const val BAR_SLOTS = 2f
private const val BAR_FRACTION = 0.8f
private const val LINE_WIDTH = 3f
private const val DOT_RADIUS = 4f
