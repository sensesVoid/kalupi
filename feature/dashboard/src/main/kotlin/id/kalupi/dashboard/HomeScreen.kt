package id.kalupi.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.data.HomeState
import id.kalupi.design.KalupiTokens
import id.kalupi.model.Account
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import java.time.format.DateTimeFormatter

@Composable
fun DashboardRoute(
    viewModel: HomeViewModel,
    accounts: List<Account> = emptyList(),
    balances: Map<String, Money> = emptyMap(),
    onOpenSettings: () -> Unit = {},
    onOpenPlan: () -> Unit = {},
) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    HomeScreen(viewModel, accounts, balances, onOpenSettings, onOpenPlan)
}

@Composable
private fun HomeScreen(
    viewModel: HomeViewModel,
    accounts: List<Account>,
    balances: Map<String, Money>,
    onOpenSettings: () -> Unit,
    onOpenPlan: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cashTotal = accounts
        .filter { !it.type.isCreditLine }
        .fold(Money.ZERO) { total, account -> total + (balances[account.id] ?: Money.ZERO) }
    val cardsTotal = accounts
        .filter { it.type.isCreditLine }
        .fold(Money.ZERO) { total, account -> total + (balances[account.id] ?: Money.ZERO) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Home",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onOpenSettings, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                Icon(Icons.Filled.Settings, contentDescription = "Open settings")
            }
        }
        HeroCard(state)
        Text(
            "Cash " + MoneyFormatter.format(cashTotal) + " · Cards " + MoneyFormatter.format(cardsTotal),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (accounts.isEmpty()) {
            Column(Modifier.padding(top = 24.dp)) {
                TextButton(onClick = onOpenSettings) { Text("Add your first account") }
                Text(
                    "Add an account in Settings to get started.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.banner?.let { HomeBanner(state, onAssign = onOpenPlan) }
        state.obligations.forEach { obligation -> ObligationRow(obligation) }
        Spacer(Modifier.weight(1f))
        state.teaser?.let { teaser ->
            Text(
                teaser,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun HeroCard(state: HomeUiState) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KalupiTokens.HeroRadius))
            .background(KalupiTokens.Forest),
    ) {
        // The one radial glow allowed on the hero, Amber at low alpha behind the figure.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(KalupiTokens.Amber.copy(alpha = 0.35f), Color.Transparent),
                    ),
                ),
        )
        Column(Modifier.padding(24.dp)) {
            Text(
                state.heroLabel,
                color = KalupiTokens.Canvas,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                MoneyFormatter.format(state.heroAmount),
                color = KalupiTokens.Canvas,
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            state.heroCaption?.let { caption ->
                Text(
                    caption,
                    color = KalupiTokens.Canvas.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeBanner(state: HomeUiState, onAssign: () -> Unit) {
    val banner = state.banner ?: return
    val isToAssign = state.state == HomeState.NORMAL
    Card(
        shape = RoundedCornerShape(KalupiTokens.CardRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (isToAssign) {
                KalupiTokens.Amber.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
        ),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val textColor = if (isToAssign) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }
            Text(banner, color = textColor, modifier = Modifier.weight(1f))
            state.bannerAction?.let { action ->
                if (isToAssign) {
                    TextButton(onClick = onAssign) { Text(action) }
                } else {
                    // shortcut: no payoff or unassign flow exists yet, so the action is text, not a dead button.
                    Text(
                        action,
                        color = textColor,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ObligationRow(obligation: UpcomingObligation) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(obligation.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            obligation.date.format(DateTimeFormatter.ofPattern("MMM d")),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        obligation.remaining?.let { remaining ->
            Text(
                MoneyFormatter.format(remaining),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
