package id.kalupi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import id.kalupi.design.KalupiTokens

@Composable
fun PlaceholderScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalupiTokens.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(KalupiTokens.Space24),
        verticalArrangement = Arrangement.spacedBy(KalupiTokens.Space24),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(KalupiTokens.Space8)) {
            Text(
                text = "Kalupi",
                style = MaterialTheme.typography.headlineLarge,
                color = KalupiTokens.Forest,
            )
            Text(
                text = "Kanto Warm",
                style = MaterialTheme.typography.labelMedium,
                color = KalupiTokens.AmberDeep,
            )
        }

        Card(
            shape = RoundedCornerShape(KalupiTokens.HeroRadius),
            colors = CardDefaults.cardColors(
                containerColor = KalupiTokens.Forest,
                contentColor = KalupiTokens.Canvas,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = KalupiTokens.Elevation),
        ) {
            Column(modifier = Modifier.padding(KalupiTokens.Space24)) {
                Text(
                    text = "Safe to spend".uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = KalupiTokens.Amber,
                )
                Spacer(modifier = Modifier.height(KalupiTokens.Space12))
                Text(
                    text = "₱12,480",
                    style = MaterialTheme.typography.displayLarge,
                    color = KalupiTokens.Canvas,
                )
                Spacer(modifier = Modifier.height(KalupiTokens.Space8))
                Text(
                    text = "until payday · Dec 31",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KalupiTokens.Sage,
                )
                Spacer(modifier = Modifier.height(KalupiTokens.Space16))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KalupiTokens.PillRadius))
                        .background(KalupiTokens.Sage)
                        .padding(horizontal = KalupiTokens.Space12, vertical = KalupiTokens.Space8),
                ) {
                    Text(
                        text = "Ready to assign ₱840",
                        style = MaterialTheme.typography.labelMedium,
                        color = KalupiTokens.Forest,
                    )
                }
            }
        }

        Text(
            text = "Kanto Warm palette",
            style = MaterialTheme.typography.titleLarge,
            color = KalupiTokens.Ink,
        )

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
                                .height(56.dp)
                                .clip(RoundedCornerShape(KalupiTokens.CardRadius))
                                .background(color)
                                .border(
                                    width = 1.dp,
                                    color = KalupiTokens.Line,
                                    shape = RoundedCornerShape(KalupiTokens.CardRadius),
                                ),
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            color = KalupiTokens.InkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
