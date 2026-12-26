package id.kalupi

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.kalupi.budgets.PlanRoute
import id.kalupi.budgets.PlanViewModel
import id.kalupi.dashboard.DashboardRoute
import id.kalupi.dashboard.HomeViewModel
import id.kalupi.insights.AiAdvisorViewModel
import id.kalupi.insights.InsightsScreen
import id.kalupi.insights.InsightsViewModel
import id.kalupi.design.KalupiTheme
import id.kalupi.navigation.DEBTS_ROUTE
import id.kalupi.navigation.Destination
import id.kalupi.navigation.GOALS_ROUTE
import id.kalupi.capture.isListenerEnabled
import id.kalupi.capture.listenerLastSeen
import id.kalupi.navigation.BACKUP_ROUTE
import id.kalupi.navigation.IMPORT_ROUTE
import id.kalupi.navigation.LISTENER_SETUP_ROUTE
import id.kalupi.navigation.QUARANTINE_ROUTE
import id.kalupi.navigation.SETTINGS_ROUTE
import id.kalupi.navigation.selectedDestination
import id.kalupi.goals.GoalsRoute
import id.kalupi.goals.GoalsViewModel
import id.kalupi.settings.AccountsViewModel
import id.kalupi.settings.CategoriesViewModel
import id.kalupi.settings.ImportRoute
import id.kalupi.settings.ImportViewModel
import id.kalupi.settings.BackupScreen
import id.kalupi.settings.BackupViewModel
import id.kalupi.settings.ListenerSetupScreen
import id.kalupi.settings.ListenerSetupViewModel
import id.kalupi.settings.MarketPricesViewModel
import id.kalupi.settings.ScheduleViewModel
import id.kalupi.settings.SettingsRoute
import id.kalupi.transactions.ActivityRoute
import id.kalupi.transactions.ActivityViewModel
import id.kalupi.transactions.AddTransactionSheet
import id.kalupi.transactions.AddTransactionViewModel
import id.kalupi.transactions.QuarantineRoute
import id.kalupi.transactions.QuarantineViewModel
import id.kalupi.debts.DebtsRoute
import id.kalupi.debts.DebtsViewModel
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as KalupiApplication).container
        setContent { KalupiApp(container) }
    }
}

@Composable
fun KalupiApp(container: AppContainer) {
    KalupiTheme {
        val context = LocalContext.current
        LaunchedEffect(Unit) {
            container.appUpdateRepository.autoUpdateIntentIfDue()?.let { intent ->
                runCatching { context.startActivity(intent) }
            }
        }
        val navController = rememberNavController()
        var showAddSheet by remember { mutableStateOf(false) }
        val activityViewModel = remember { ActivityViewModel(container.transactionRepository) }
        val editing by activityViewModel.editing.collectAsStateWithLifecycle()
        val route by navController.currentBackStackEntryAsState()
            .let { backStack -> androidx.compose.runtime.derivedStateOf { backStack.value?.destination?.route } }
        val isTab = Destination.entries.any { it.route == route }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (isTab) {
                    NavigationBar {
                        Destination.entries.forEach { destination ->
                            NavigationBarItem(
                                selected = selectedDestination(route) == destination,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                // The label below carries the meaning; the icon is decorative here.
                                icon = { Icon(destination.icon(), contentDescription = null) },
                                label = { Text(destination.label) },
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(onClick = { showAddSheet = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add transaction")
                }
            },
            floatingActionButtonPosition = FabPosition.Center,
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Destination.HOME.route,
                modifier = Modifier.padding(padding),
            ) {
                composable(Destination.HOME.route) {
                    val accounts by remember { container.accountRepository.observeAccounts() }
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val balances by remember { container.accountRepository.observeBalances() }
                        .collectAsStateWithLifecycle(initialValue = emptyMap())
                    val homeViewModel = remember { HomeViewModel(container.budgetRepository) }
                    DashboardRoute(
                        homeViewModel,
                        accounts = accounts,
                        balances = balances,
                        onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
                        onOpenPlan = { navController.navigate(Destination.PLAN.route) },
                    )
                }
                composable(Destination.ACTIVITY.route) {
                    ActivityRoute(
                        viewModel = activityViewModel,
                        onOpenQuarantine = { navController.navigate(QUARANTINE_ROUTE) },
                    )
                }
                composable(Destination.PLAN.route) {
                    val schedules by remember { container.budgetRepository.observeSchedules() }
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val planViewModel = remember {
                        PlanViewModel(
                            container.periodRepository,
                            container.budgetRepository,
                            container.today,
                            now = container.now,
                        )
                    }
                    // Same source of truth as Home's snapshot: the schedule with the latest
                    // effectiveFrom wins, not whichever row sorts first by id.
                    PlanRoute(
                        planViewModel,
                        schedule = schedules.maxByOrNull { it.effectiveFrom },
                        onOpenDebts = { navController.navigate(DEBTS_ROUTE) },
                        onOpenGoals = { navController.navigate(GOALS_ROUTE) },
                    )
                }
                composable(Destination.INSIGHTS.route) {
                    val aiAdvisorViewModel = remember {
                        AiAdvisorViewModel(
                            budgetRepository = container.budgetRepository,
                            marketRepository = container.marketRepository,
                            periodRepository = container.periodRepository,
                            llmClientProvider = { container.llmClientFactory.create() },
                            scope = container.scope,
                        )
                    }
                    val insightsViewModel = remember {
                        InsightsViewModel(
                            budgetRepository = container.budgetRepository,
                            transactionRepository = container.transactionRepository,
                            periodRepository = container.periodRepository,
                            debtRepository = container.debtRepository,
                            clock = container.today,
                            scope = container.scope,
                        )
                    }
                    InsightsScreen(
                        viewModel = aiAdvisorViewModel,
                        insightsViewModel = insightsViewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(SETTINGS_ROUTE) {
                    val accountRepository = container.accountRepository
                    val budgetRepository = container.budgetRepository
                    val llmSettingsRepository = container.llmSettingsRepository
                    SettingsRoute(
                        accounts = remember { AccountsViewModel(accountRepository) },
                        categories = remember { CategoriesViewModel(budgetRepository) },
                        schedule = remember { ScheduleViewModel(budgetRepository) },
                        llmSettingsRepository = llmSettingsRepository,
                        marketPrices = remember { MarketPricesViewModel(container.marketRepository) },
                        appUpdateRepository = container.appUpdateRepository,
                        onImport = { navController.navigate(IMPORT_ROUTE) },
                        onNotificationAccess = { navController.navigate(LISTENER_SETUP_ROUTE) },
                        onBackup = { navController.navigate(BACKUP_ROUTE) },
                    )
                }
                composable(LISTENER_SETUP_ROUTE) {
                    val context = LocalContext.current
                    val listenerViewModel = remember(context) {
                        ListenerSetupViewModel(
                            enabled = { isListenerEnabled(context, "id.kalupi") },
                            lastSeen = { listenerLastSeen(context) },
                        )
                    }
                    ListenerSetupScreen(
                        viewModel = listenerViewModel,
                        onBack = { navController.popBackStack() },
                        openSettings = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                    )
                }
                composable(DEBTS_ROUTE) {
                    val debtsViewModel = remember {
                        DebtsViewModel(container.debtRepository, container.accountRepository)
                    }
                    DebtsRoute(
                        viewModel = debtsViewModel,
                        onOpenPlan = { navController.popBackStack() },
                    )
                }
                composable(GOALS_ROUTE) {
                    val goalsViewModel = remember {
                        GoalsViewModel(container.budgetRepository, container.periodRepository, isIrregular = false)
                    }
                    GoalsRoute(
                        viewModel = goalsViewModel,
                        onOpenPlan = { navController.popBackStack() },
                    )
                }
                composable(BACKUP_ROUTE) {
                    val context = LocalContext.current
                    val backupViewModel = remember(context) {
                        BackupViewModel(
                            backupRepository = container.backupRepository,
                            contentResolver = context.contentResolver,
                            clock = container.clock,
                            scope = container.scope,
                        )
                    }
                    BackupScreen(
                        viewModel = backupViewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(IMPORT_ROUTE) {
                    val importViewModel = remember {
                        ImportViewModel(
                            importRepository = container.importRepository,
                            accountRepository = container.accountRepository,
                            budgetRepository = container.budgetRepository,
                            now = container.now,
                        )
                    }
                    ImportRoute(
                        viewModel = importViewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(QUARANTINE_ROUTE) {
                    val categories by remember { container.budgetRepository.observeCategories() }
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    var latestAccountId by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(Unit) {
                        latestAccountId = container.transactionRepository.latestAccountId()
                    }
                    val quarantineViewModel = remember {
                        QuarantineViewModel(
                            quarantineRepository = container.quarantineRepository,
                            accountRepository = container.accountRepository,
                        )
                    }
                    QuarantineRoute(
                        viewModel = quarantineViewModel,
                        categories = categories,
                        onBack = { navController.popBackStack() },
                        defaultAccountId = latestAccountId,
                    )
                }
            }
        }

        if (showAddSheet || editing != null) {
            val addViewModel = remember(showAddSheet, editing) {
                AddTransactionViewModel(
                    accountRepository = container.accountRepository,
                    budgetRepository = container.budgetRepository,
                    transactionRepository = container.transactionRepository,
                    today = container.today,
                    now = container.now,
                    initial = editing,
                )
            }
            AddTransactionSheet(
                viewModel = addViewModel,
                onDismiss = {
                    showAddSheet = false
                    activityViewModel.clearEditing()
                    // A save may have added or changed rows; reload so the list cannot go stale
                    // (a stale cursor plus a changed row can duplicate a key on Load more).
                    activityViewModel.refresh()
                },
            )
        }
    }
}

private fun Destination.icon(): ImageVector = when (this) {
    Destination.HOME -> Icons.Filled.Home
    Destination.ACTIVITY -> Icons.Filled.List
    Destination.PLAN -> Icons.Filled.ShoppingCart
    Destination.INSIGHTS -> Icons.Filled.Info
}
