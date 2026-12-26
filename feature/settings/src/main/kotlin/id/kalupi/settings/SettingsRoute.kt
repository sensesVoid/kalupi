package id.kalupi.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.kalupi.data.LlmSettingsRepository
import id.kalupi.data.update.AppUpdateRepository

private enum class SettingsPane {
    HUB, ACCOUNTS, CATEGORIES, SCHEDULE, AI_PROVIDER, MARKET_PRICES, APP_UPDATE,
}

@Composable
fun SettingsRoute(
    accounts: AccountsViewModel,
    categories: CategoriesViewModel,
    schedule: ScheduleViewModel,
    llmSettingsRepository: LlmSettingsRepository,
    marketPrices: MarketPricesViewModel,
    appUpdateRepository: AppUpdateRepository,
    onImport: () -> Unit,
    onNotificationAccess: () -> Unit,
    onBackup: () -> Unit,
) {
    var pane by remember { mutableStateOf(SettingsPane.HUB) }

    when (pane) {
        SettingsPane.HUB -> SettingsHub(
            onAccounts = { pane = SettingsPane.ACCOUNTS },
            onCategories = { pane = SettingsPane.CATEGORIES },
            onSchedule = { pane = SettingsPane.SCHEDULE },
            onImport = onImport,
            onNotificationAccess = onNotificationAccess,
            onBackup = onBackup,
            onAiProvider = { pane = SettingsPane.AI_PROVIDER },
            onMarketPrices = { pane = SettingsPane.MARKET_PRICES },
            onAppUpdates = { pane = SettingsPane.APP_UPDATE },
        )
        SettingsPane.ACCOUNTS -> AccountsScreen(accounts) { pane = SettingsPane.HUB }
        SettingsPane.CATEGORIES -> CategoriesScreen(categories) { pane = SettingsPane.HUB }
        SettingsPane.SCHEDULE -> ScheduleScreen(schedule) { pane = SettingsPane.HUB }
        SettingsPane.AI_PROVIDER -> LlmSettingsScreen(
            viewModel = remember(llmSettingsRepository) { LlmSettingsViewModel(llmSettingsRepository) },
            onBack = { pane = SettingsPane.HUB },
        )
        SettingsPane.MARKET_PRICES -> MarketPricesScreen(marketPrices) { pane = SettingsPane.HUB }
        SettingsPane.APP_UPDATE -> AppUpdateScreen(
            viewModel = remember(appUpdateRepository) { AppUpdateViewModel(appUpdateRepository) },
            onBack = { pane = SettingsPane.HUB },
        )
    }
}

@Composable
private fun SettingsHub(
    onAccounts: () -> Unit,
    onCategories: () -> Unit,
    onSchedule: () -> Unit,
    onImport: () -> Unit,
    onNotificationAccess: () -> Unit,
    onBackup: () -> Unit,
    onAiProvider: () -> Unit,
    onMarketPrices: () -> Unit,
    onAppUpdates: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
        Text(
            "Settings",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
        )
        ListItem(
            headlineContent = { Text("Accounts") },
            supportingContent = { Text("Cash, wallets, banks and cards") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open accounts", onClick = onAccounts),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("Categories") },
            supportingContent = { Text("The envelopes you spend from") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open categories", onClick = onCategories),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("Pay schedule") },
            supportingContent = { Text("When your period starts and ends") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open pay schedule", onClick = onSchedule),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("Import") },
            supportingContent = { Text("Import CSV transactions") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open import", onClick = onImport),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("Backup & restore") },
            supportingContent = { Text("Encrypted backup you keep yourself") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open backup and restore", onClick = onBackup),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("AI provider") },
            supportingContent = { Text("Bring your own key for the AI advisor") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open AI provider settings", onClick = onAiProvider),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("Market prices") },
            supportingContent = { Text("Your grocery basket and the prices you observe") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open market prices", onClick = onMarketPrices),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("Notification access") },
            supportingContent = { Text("Capture payments from bank and wallet notifications") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open notification access settings", onClick = onNotificationAccess),
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("App updates") },
            supportingContent = { Text("Check for a new version; manual or automatic") },
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open app update settings", onClick = onAppUpdates),
        )
        HorizontalDivider()
    }
}
