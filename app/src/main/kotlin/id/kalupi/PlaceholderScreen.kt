package id.kalupi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import id.kalupi.design.KalupiTokens

@Composable
fun PlaceholderScreen() {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .consumeWindowInsets(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(KalupiTokens.Space24),
        verticalArrangement = Arrangement.spacedBy(KalupiTokens.Space24),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(KalupiTokens.Space8)) {
            Text(
                text = "Kalupi",
                style = MaterialTheme.typography.headlineLarge,
                color = colorScheme.onBackground,
            )
            Text(
                text = "Kanto Warm",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
            )
        }

        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = colorScheme.inverseSurface,
                contentColor = colorScheme.inverseOnSurface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = KalupiTokens.Elevation),
        ) {
            Column(modifier = Modifier.padding(KalupiTokens.Space24)) {
                Text(
                    text = "Safe to spend".uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.inversePrimary,
                )
                Spacer(modifier = Modifier.height(KalupiTokens.Space12))
                Text(
                    text = "₱12,480",
                    style = MaterialTheme.typography.displayLarge,
                    color = colorScheme.inverseOnSurface,
                )
                Spacer(modifier = Modifier.height(KalupiTokens.Space8))
                Text(
                    text = "until payday · Dec 31",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.inverseOnSurface,
                )
                Spacer(modifier = Modifier.height(KalupiTokens.Space16))
                Box(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(colorScheme.inversePrimary)
                        .padding(horizontal = KalupiTokens.Space12, vertical = KalupiTokens.Space8),
                ) {
                    Text(
                        text = "Ready to assign ₱840",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.inverseSurface,
                    )
                }
            }
        }

        Text(
            text = "Kanto Warm palette",
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
        )

        // Palette demonstration only: raw KalupiTokens are used here to show every token.
        val palette: List<Pair<String, Color>> = listOf(
            "Canvas" to KalupiTokens.Canvas,
            "Surface" to KalupiTokens.Surface,
            "Forest" to KalupiTokens.Forest,
            "Ink" to KalupiTokens.Ink,
            "InkSecondary" to KalupiTokens.InkSecondary,
            "InkMuted" to KalupiTokens.InkMuted,
            "Amber" to KalupiTokens.Amber,
            "AmberDeep" to KalupiTokens.AmberDeep,
            "Sage" to KalupiTokens.Sage,
            "Line" to KalupiTokens.Line,
            "Danger" to KalupiTokens.Danger,
            "Success" to KalupiTokens.Success,
        )
        palette.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KalupiTokens.Space12),
            ) {
                row.forEach { (name, color) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(KalupiTokens.Space8),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(KalupiTokens.Space32 + KalupiTokens.Space24)
                                .clip(MaterialTheme.shapes.medium)
                                .background(color)
                                .border(
                                    width = KalupiTokens.Space1,
                                    color = colorScheme.outline,
                                    shape = MaterialTheme.shapes.medium,
                                ),
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
