package id.kalupi

import android.content.Context
import id.kalupi.data.ImportRepository
import id.kalupi.data.QuarantineRepository
import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.DebtRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.data.ai.LlmClientFactory
import id.kalupi.data.LlmSettingsRepository
import id.kalupi.data.MarketRepository
import id.kalupi.data.backup.BackupRepository
import id.kalupi.data.update.AppUpdateRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.KalupiDatabaseFactory
import id.kalupi.security.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

// The whole object graph. One database instance, shared by every repository.
class AppContainer(context: Context) {
    private val database: KalupiDatabase = KalupiDatabaseFactory.create(context)
    private val secretStore: SecretStore = SecretStore(context)

    val accountRepository = AccountRepository(database.accountDao())
    val periodRepository = PeriodRepository(database)
    val transactionRepository = TransactionRepository(database.transactionDao(), database.accountDao(), database.categoryDao())
    val budgetRepository = BudgetRepository(
        accountDao = database.accountDao(),
        transactionDao = database.transactionDao(),
        categoryDao = database.categoryDao(),
        allocationDao = database.allocationDao(),
        payScheduleDao = database.payScheduleDao(),
    )
    val debtRepository = DebtRepository(
        database.debtDao(),
        database.debtPaymentDao(),
        transactionRepository,
        database,
    )
    val importRepository = ImportRepository(database)
    val marketRepository = MarketRepository(database.marketProductDao(), database.marketPriceDao())
    val llmSettingsRepository = LlmSettingsRepository(
        secretStore = secretStore,
        sharedPrefs = context.getSharedPreferences("kalupi_llm", Context.MODE_PRIVATE),
    )
    val llmClientFactory = LlmClientFactory(
        secretStore = secretStore,
        settingsRepository = llmSettingsRepository,
    )
    val clock: Clock = Clock.systemDefaultZone()
    private val currentVersion: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    }.getOrDefault("0")
    val appUpdateRepository = AppUpdateRepository(
        context = context.applicationContext,
        prefs = context.getSharedPreferences("kalupi_update", Context.MODE_PRIVATE),
        currentVersion = currentVersion,
    )
    val backupRepository = BackupRepository(database, clock)
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val today: () -> LocalDate = { LocalDate.now() }
    val now: () -> Instant = { Instant.now() }
    val quarantineRepository = QuarantineRepository(
        quarantineDao = database.quarantineDao(),
        merchantRuleDao = database.merchantRuleDao(),
        transactionRepository = transactionRepository,
        database = database,
    )
}
