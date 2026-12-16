# Plan 2: Capture, Budget and Home (M3–M5) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A useable app: enter transactions, see them in Activity, assign money in Plan, and read the Home hero. After this plan the author can dogfood.

**Architecture:** Four new feature modules (`dashboard`, `transactions`, `budgets`, `settings`) plus the existing `core:*` layers. Screens are thin: a `Route` composable takes a ViewModel, a `Screen` composable takes plain state and callbacks. ViewModels hold the logic and are tested on the JVM against in-memory Room. Manual dependency injection in `:app` (`AppContainer` + `viewModelFactory`), no Hilt. Navigation is one `NavHost` in `:app` with a bottom bar and a centre FAB that opens the add sheet.

**Tech Stack:** Kotlin 2.0.21, AGP 8.9.1, Jetpack Compose (BOM 2025.11.01), navigation-compose 2.8.4, Room 2.6.1, JUnit 5, Robolectric, Detekt.

**Spec:** `docs/product/SPEC.md`

## Global Constraints

- **JUnit 5 assertions.** `assertThrows(IllegalArgumentException::class.java) { … }`, never `assertThrows<T> { … }`.
- **Room and Compose tests run on the JVM under Robolectric.** No `connectedAndroidTest`: there is no device in the loop.
- **Money is `Long` centavos** (`id.kalupi.model.Money`). No `Double` or `Float` in `core:model` or `core:domain`; the build scan enforces it on `src/main`.
- **Polarity comes from `TransactionKind` alone** (`SignRules.direction`). `AccountType` is used only to validate.
- **`readyToAssign = netCashable − Σ available`, derived, never accumulated.** `netCashable = Σ signed account balances`.
- **Exactly one period is assignable at a time.** Over-assignment is allowed and is the OVER_ASSIGNED Home state, not an error.
- **A sweep is a negative `Allocation` in the receiving period.** `EnvelopeEngine.closePeriod` is idempotent: a second call sees a zero balance and writes nothing.
- **`IRREGULAR` never invents a payday.**
- **No `INTERNET` permission** in any manifest.
- **No Hilt in this plan.** Manual DI in `:app`; revisit when the graph exceeds roughly thirty bindings or a feature module needs its own injected graph.
- **Kanto Warm only.** Colours come from `KalupiTokens` through `MaterialTheme`; the palette swatch is the only place raw tokens appear. Never colour alone: negative amounts carry a sign and a label.
- **Copy:** English labels and figures, light Taglish microcopy for warmth (e.g. "Wala pang laman" as an empty-state line), never in a place where it replaces a required label.
- **Ponytail discipline.** The smallest complete change. No abstraction, option or "for later" code nobody asked for. One-line comments for the why only. Mark known limits with `shortcut: <limit>, <when to upgrade>`.
- **Modules depend inward only:** `feature → core:data / core:domain / core:model / core:designsystem / core:common`. A feature module never imports `core:database` or `:app`.
- **Feature UI contract:** `XxxRoute(viewModel: XxxViewModel)` collects state and delegates to `XxxScreen(state, callbacks)`. `:app` owns ViewModel construction.
- Commit at the end of every task with a conventional-commit message.

## Review Focus

The failure modes most likely to bite a person using this app, each pinned by a test in the owning task:

1. **A save into a stale account.** The add sheet is open, the account was archived or deleted meanwhile. Saving must fail loudly, never insert an orphan row. (Task 4, 7)
2. **Over-assignment.** Assigning more than `readyToAssign` must be allowed, must make it negative, and Home must flip to OVER_ASSIGNED. Never clamp. (Task 11, 13)
3. **Editing changes what a row means.** Editing an expense into an amount on a different account, or into a transfer, must re-run the pair rules on the new values, not only at insert. (Task 4, 8)
4. **Closing a period twice.** A double tap on Close must not double-sweep. (Task 10)
5. **A peso figure rendered wrongly.** Negative and sub-peso amounts in every list row, through the single `MoneyFormatter`. (Tasks 5, 7, 11, 13)

---

## File Structure

```
app/                         AppContainer, KalupiApp (NavHost), navigation model, MainActivity
feature/dashboard/           Home: hero states, ledger line, obligations, banner, teaser
feature/transactions/        Activity list, filters, edit/delete/undo, add sheet
feature/budgets/             Plan: envelopes, assign, move, overspend, close period
feature/settings/            Accounts, categories, pay schedule
core/data/                   repositories: + category add/archive, period lifecycle, envelope rows
core/database/               DAOs: paging, filters, update/delete, account by id, period reads
core/domain/                 EnvelopeEngine.move; archive guards
core/designsystem/           shared components: AmountText, SectionHeader, EmptyState
```

Each feature is one module with `ui/` (screens), `XxxViewModel.kt`, and `di`-free construction. Test files mirror the source package under `src/test`.

---

### Task 1: Feature modules and build support

**Files:**
- Modify: `settings.gradle.kts:23-31`
- Modify: `gradle/libs.versions.toml`
- Modify: `build-logic/convention/src/main/kotlin/id/kalupi/buildlogic/KalupiAndroidLibraryPlugin.kt`
- Modify: `core/database/build.gradle.kts`, `core/data/build.gradle.kts`
- Create: `feature/dashboard/build.gradle.kts`, `feature/transactions/build.gradle.kts`, `feature/budgets/build.gradle.kts`, `feature/settings/build.gradle.kts`
- Create: `feature/dashboard/src/main/kotlin/id/kalupi/dashboard/DashboardRoute.kt` (and the same stub for the other three)

**Interfaces:**
- Produces: modules `:feature:dashboard`, `:feature:transactions`, `:feature:budgets`, `:feature:settings`, each applying `kalupi.android.feature` and depending on `projects.core.model`, `projects.core.domain`, `projects.core.data`, `projects.core.designsystem`, `projects.core.common`.
- Produces: catalog aliases `androidx-lifecycle-viewmodel-compose`, `androidx-lifecycle-runtime-compose`, `kotlinx-coroutines-test`.
- Produces: one `@Composable fun XxxRoute()` per feature (empty body), so Task 2 can wire navigation before any screen exists.
- Produces: `kalupi.android.library` now supplies Robolectric test configuration, so a module gets JVM Android tests by applying the plugin and adding `testImplementation(libs.robolectric)`.

- [ ] **Step 1: Move the Robolectric test configuration into the convention plugin**

`core:database/build.gradle.kts` and `core:data/build.gradle.kts` each carry an identical eight-flag `--add-opens` block and the same `robolectric`/`junit-vintage` test dependencies. Move the JVM args and those two test dependencies into `KalupiAndroidLibraryPlugin` (`tasks.withType<Test> { jvmArgs(...) }` and `dependencies { testImplementation(...) }`), then delete both copies from the two module build files.

- [ ] **Step 2: Run the existing suites to verify nothing broke**

Run: `.\gradlew.bat :core:database:test :core:data:test`
Expected: PASS, the same test counts as before the move.

- [ ] **Step 3: Add the new modules**

Add the four `feature/*` modules to `settings.gradle.kts` and write each `build.gradle.kts` as:

```kotlin
plugins { id("kalupi.android.feature") }

android { namespace = "id.kalupi.dashboard" }

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit.platform.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
```

(One module per package: `id.kalupi.dashboard`, `id.kalupi.transactions`, `id.kalupi.budgets`, `id.kalupi.settings`.)

Catalog additions: `lifecycle-viewmodel-compose` and `lifecycle-runtime-compose` at version `lifecycle = "2.8.7"`, `kotlinx-coroutines-test` at the existing `coroutines` version, and `androidx-compose-material-icons-core = { module = "androidx.compose.material:material-icons-core" }` (BOM-managed). If Gradle resolves a different lifecycle version already in the cache, use that and record it in `docs/engineering/DEPENDENCY_REGISTER.md`.

- [ ] **Step 4: Create the four route stubs**

```kotlin
package id.kalupi.dashboard

import androidx.compose.runtime.Composable

@Composable
fun DashboardRoute() = Unit
```

Same shape in the other three modules with `ActivityRoute`, `PlanRoute`, `SettingsRoute`.

- [ ] **Step 5: Verify the build**

Run: `.\gradlew.bat assembleDebug test detekt`
Expected: BUILD SUCCESSFUL with eleven modules.

- [ ] **Step 6: Commit**

```bash
git add settings.gradle.kts gradle/libs.versions.toml build-logic core/database core/data feature
git commit -m "build: four feature modules and shared Robolectric test config"
```

---

### Task 2: App shell, manual DI and navigation

**Files:**
- Create: `app/src/main/kotlin/id/kalupi/AppContainer.kt`
- Create: `app/src/main/kotlin/id/kalupi/navigation/Destination.kt`
- Test: `app/src/test/kotlin/id/kalupi/navigation/DestinationTest.kt`
- Modify: `app/src/main/kotlin/id/kalupi/KalupiApp.kt`, `app/src/main/kotlin/id/kalupi/MainActivity.kt`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- Consumes: the four `XxxRoute()` stubs from Task 1.
- Produces: `class AppContainer(context: Context)` exposing `accountRepository: AccountRepository`, `transactionRepository: TransactionRepository`, `budgetRepository: BudgetRepository`, plus `today: () -> LocalDate` and `now: () -> Instant`. `PeriodRepository` is added to it in Task 11.
- Produces: `enum class Destination(val route: String, val label: String) { HOME("home", "Home"), ACTIVITY("activity", "Activity"), PLAN("plan", "Plan"), INSIGHTS("insights", "Insights") }` and `fun selectedDestination(route: String?): Destination` returning the tab whose route matches, else `HOME`.

- [ ] **Step 1: Write the failing navigation test**

```kotlin
class DestinationTest {
    @Test fun `each route selects its own tab`() {
        Destination.entries.forEach { assertEquals(it, selectedDestination(it.route)) }
    }
    @Test fun `an unknown or null route falls back to home`() {
        assertEquals(Destination.HOME, selectedDestination(null))
        assertEquals(Destination.HOME, selectedDestination("nope"))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*DestinationTest*"`
Expected: FAIL, unresolved reference `Destination`.

- [ ] **Step 3: Implement `Destination` and `selectedDestination`**

```kotlin
enum class Destination(val route: String, val label: String) {
    HOME("home", "Home"), ACTIVITY("activity", "Activity"), PLAN("plan", "Plan"), INSIGHTS("insights", "Insights");

    companion object { fun forRoute(route: String?): Destination = entries.firstOrNull { it.route == route } ?: HOME }
}
fun selectedDestination(route: String?): Destination = Destination.forRoute(route)
```

- [ ] **Step 4: Run it to verify it passes**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*DestinationTest*"`
Expected: PASS, 2 tests.

- [ ] **Step 5: Build `AppContainer`, the NavHost, the bottom bar and the FAB**

`AppContainer` constructs `KalupiDatabase` once with `Room.databaseBuilder(context, KalupiDatabase::class.java, "kalupi.db").build()` and exposes the repositories from its DAOs plus `today`/`now` lambdas.

`KalupiApp(container: AppContainer)`:
- `Scaffold` with the Kanto Warm canvas, a `NavigationBar` when the current route is a tab, and a centred `FloatingActionButton` (amber, `Icons.Filled.Add`) that sets `showAddSheet = true`.
- `NavHost(startDestination = Destination.HOME.route)` with `composable("home") { DashboardRoute() }`, `"activity" { ActivityRoute() }`, `"plan" { PlanRoute() }`, `"insights" { InsightsPlaceholder() }`, `"settings" { SettingsRoute() }`. `InsightsPlaceholder` is a small composable in `:app` that says "Insights arrive in Plan 4" (marked `shortcut:`), because `:feature:insights` is not created until it has content.
- Tab icons from material-icons-core: Home `Icons.Filled.Home`, Activity `Icons.Filled.List`, Plan `Icons.Filled.ShoppingCart`, Insights `Icons.Filled.Info`, settings `Icons.Filled.Settings`.
- The add sheet is a `ModalBottomSheet` shown when the FAB is tapped; until Task 7 it is a two-line stub `AddTransactionSheet(onDismiss)` in `:feature:transactions` that shows "Add a transaction" and a Close button.
- `MainActivity` keeps `enableEdgeToEdge()` and passes `AppContainer(applicationContext)` down.

`app/build.gradle.kts` adds the four feature modules, navigation-compose and lifecycle-compose.

- [ ] **Step 6: Verify**

Run: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest detekt`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add app
git commit -m "feat: app shell with bottom navigation, FAB and manual DI"
```

---

### Task 3: Settings screens for accounts, categories and the pay schedule

**Files:**
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/AccountsScreen.kt`, `AccountsViewModel.kt`
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/CategoriesScreen.kt`, `CategoriesViewModel.kt`
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/ScheduleScreen.kt`, `ScheduleViewModel.kt`
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/SettingsRoute.kt` (replaces the Task 1 stub; a hub listing the three)
- Modify: `core/data/src/main/kotlin/id/kalupi/data/AccountRepository.kt`, `BudgetRepository.kt` (category read/add already exists)
- Test: `feature/settings/src/test/kotlin/id/kalupi/settings/AccountsViewModelTest.kt`, `CategoriesViewModelTest.kt`, `ScheduleViewModelTest.kt`

**Interfaces:**
- Consumes: `AccountRepository`, `BudgetRepository`, `AppContainer` (in `:app` only).
- Produces: `AccountsViewModel(accountRepository, balancesFlow): StateFlow<AccountsUiState>` with `data class AccountsUiState(val accounts: List<AccountRow>, val canAdd: Boolean)`; `AccountRow(account: Account, balance: Money)`; `fun add(name: String, type: AccountType, opening: Money)`; `fun archive(id: String): Result<Unit>` (fails when the balance is non-zero).
- Produces: `CategoriesViewModel(budgetRepository)` with `fun add(name: String, envelopeType: EnvelopeType, group: String, rollover: Boolean)` and `fun archive(id: String): Result<Unit>` (fails when available is non-zero).
- Produces: `ScheduleViewModel(budgetRepository)` with `fun save(frequency: PayFrequency, anchorDay1: Int, anchorDay2: Int?)`; the first `SEMI_MONTHLY(15, 30)` schedule is offered as the default.
- Produces in `core:data`: `AccountRepository.observeAccounts(): Flow<List<Account>>`, `AccountRepository.archive(id: String)` guarded by a non-zero balance, `BudgetRepository.observeCategories(): Flow<List<Category>>`, `CategoryRepository` is not created; category archiving lives in `BudgetRepository` beside the existing `addCategory`.

- [ ] **Step 1: Write the failing tests**

`AccountsViewModelTest` (Robolectric, in-memory Room, real repositories):

```kotlin
@Test fun `a new account appears with its opening balance`() = runBlocking {
    val vm = accountsViewModel()
    vm.add("GCash", AccountType.EWALLET, Money.ofPesos(500))
    assertEquals(listOf("GCash"), vm.state.first().accounts.map { it.account.name })
    assertEquals(Money.ofPesos(500), vm.state.first().accounts.single().balance)
}
@Test fun `an account with money cannot be archived`() = runBlocking {
    val vm = accountsViewModel()
    vm.add("GCash", AccountType.EWALLET, Money.ofPesos(500))
    val result = vm.archive("gcash")
    assertTrue(result.isFailure)
    assertEquals(1, vm.state.first().accounts.size)
}
@Test fun `an empty account can be archived`() = runBlocking {
    val vm = accountsViewModel()
    vm.add("Old card", AccountType.CREDIT_LINE, Money.ZERO)
    assertTrue(vm.archive(vm.state.first().accounts.single().account.id).isSuccess)
    assertTrue(vm.state.first().accounts.isEmpty())
}
```

`CategoriesViewModelTest`:

```kotlin
@Test fun `a category appears with zero available`() = runBlocking {
    val vm = categoriesViewModel()
    vm.add("Food", EnvelopeType.SPENDABLE, group = "Needs", rollover = true)
    assertEquals(Money.ZERO, vm.state.first().categories.single().available)
}
@Test fun `a category holding money cannot be archived`() = runBlocking {
    val vm = categoriesViewModel()
    vm.add("Food", EnvelopeType.SPENDABLE, group = "Needs", rollover = true)
    // Seed the allocation directly: archiving is guarded by the available balance, and the
    // period lifecycle (Task 10) does not exist yet at this point in the plan.
    val period = BudgetPeriod(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 29), index = 0)
    database.budgetPeriodDao().insert(period.toEntity())
    budgetRepository.addAllocation(Allocation("food", period.id, Money.ofPesos(100)), openPeriodId = period.id)
    assertTrue(vm.archive("food").isFailure)
}
```

`ScheduleViewModelTest`:

```kotlin
@Test fun `saving a schedule persists it and defaults are semi monthly`() = runBlocking {
    val vm = scheduleViewModel()
    vm.save(PayFrequency.SEMI_MONTHLY, 15, 30)
    assertEquals(PayFrequency.SEMI_MONTHLY, vm.schedule.first()?.frequency)
    assertEquals(15, vm.schedule.first()?.anchorDay1)
    assertEquals(30, vm.schedule.first()?.anchorDay2)
}
@Test fun `a semi monthly schedule without a second anchor is rejected before saving`() {
    val vm = scheduleViewModel()
    assertThrows(IllegalArgumentException::class.java) { vm.save(PayFrequency.SEMI_MONTHLY, 15, null) }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `.\gradlew.bat :feature:settings:testDebugUnitTest`
Expected: FAIL, unresolved references for the ViewModels and repository methods.

- [ ] **Step 3: Implement the repository additions**

`AccountRepository`: `observeAccounts(): Flow<List<Account>>` from `AccountDao.observeAll()` (add it if the DAO only has the suspend `all()`), and

```kotlin
suspend fun archive(id: String) {
    val balance = balances()[id] ?: error("unknown account $id")
    require(balance.isZero()) { "an account holding ${MoneyFormatter.format(balance)} cannot be archived" }
    accountDao.archive(id)   // UPDATE account SET archived = 1 WHERE id = :id
}
```

`BudgetRepository`: `observeCategories()`, `observeAllocations()`, and

```kotlin
suspend fun archiveCategory(id: String) {
    val available = EnvelopeEngine.available(category, allocations, transactions)
    require(available.isZero()) { "a category holding ${MoneyFormatter.format(available)} cannot be archived" }
    categoryDao.archive(id)
}
```

Add `@Query("UPDATE account SET archived = 1 WHERE id = :id")` and the same for category.

- [ ] **Step 4: Implement the three ViewModels and screens**

Screens are lists with an add dialog each. `AccountsScreen` rows: name, type, balance via `MoneyFormatter`, an archive icon; the archive icon is disabled while the balance is non-zero, and tapping it on a non-zero row shows the guard's message as a snackbar. Same shape for categories (name, type, available). `ScheduleScreen`: frequency dropdown, two number fields enabled per frequency, save button.

- [ ] **Step 5: Run them to verify they pass**

Run: `.\gradlew.bat :feature:settings:testDebugUnitTest`
Expected: PASS, 7 tests.

- [ ] **Step 6: Commit**

```bash
git add feature/settings core/data core/database
git commit -m "feat: accounts, categories and pay schedule screens with archive guards"
```

---

### Task 4: Transaction write path

**Files:**
- Modify: `core/database/src/main/kotlin/id/kalupi/database/dao/TransactionDao.kt`
- Modify: `core/database/src/main/kotlin/id/kalupi/database/dao/AccountDao.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/TransactionRepository.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/TransactionRepositoryTest.kt`

**Interfaces:**
- Produces: `AccountDao.byId(id: String): AccountEntity?`.
- Produces: `TransactionDao.update(entity: TransactionEntity)`, `deleteById(id: String)`, `@Transaction suspend fun insertPair(out: TransactionEntity, into: TransactionEntity)`, plus `@Query("SELECT COUNT(*) FROM txn") suspend fun count(): Int` and `@Query("SELECT * FROM txn") suspend fun all(): List<TransactionEntity>` (add `all()` only if absent; it backs later tests).
- Produces: `TransactionRepository.add(tx: Transaction)` throws `IllegalArgumentException` for an unknown account or an account/kind pair that `SignRules.validate` rejects.
- Produces: `TransactionRepository.addTransfer(out: Transaction, into: Transaction)`: requires `out.kind == TRANSFER_OUT`, `into.kind == TRANSFER_IN`, equal amounts, equal dates, equal non-null `transferGroupId`, different accounts; inserts both legs atomically.
- Produces: `TransactionRepository.update(tx: Transaction)` (re-runs the same rules as `add`; refuses transfer rows) and `TransactionRepository.delete(id: String)`.

- [ ] **Step 1: Write the failing tests**

Real in-memory Room under Robolectric, a real `AccountDao` row for `bank` (BANK) and `card` (CREDIT_LINE):

```kotlin
@Test fun `saving into an unknown account fails loudly`() {
    assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository().add(anExpense(accountId = "ghost")) }
    }
}
@Test fun `income on a credit line is rejected at the write boundary`() {
    assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository().add(anIncome(accountId = "card")) }
    }
}
@Test fun `a transfer inserts both legs or neither`() {
    val repo = repository()
    runBlocking {
        val out = aTransfer(TransactionKind.TRANSFER_OUT, accountId = "bank", id = "same", group = "g1")
        val into = aTransfer(TransactionKind.TRANSFER_IN, accountId = "card", id = "same", group = "g1")
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { repo.addTransfer(out, into) } }
        assertEquals(0, transactionDao.count())
    }
}
@Test fun `a transfer requires opposite kinds, equal amounts and two accounts`() {
    val repo = repository()
    assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repo.addTransfer(aTransfer(TRANSFER_OUT, "bank"), aTransfer(TRANSFER_OUT, "card")) }
    }
    assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repo.addTransfer(aTransfer(TRANSFER_OUT, "bank", amount = Money.ofPesos(5)), aTransfer(TRANSFER_IN, "card", amount = Money.ofPesos(6))) }
    }
}
@Test fun `an edit is revalidated and leaves the stored row unchanged when rejected`() {
    val repo = repository()
    runBlocking {
        val saved = anExpense(accountId = "bank")
        repo.add(saved)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.update(saved.copy(accountId = "card", kind = TransactionKind.INCOME)) }
        }
        assertEquals(saved.amount, repo.transactionsFor(saved.categoryId!!, saved.date, saved.date).single().amount)
    }
}
```

Add `@Query("SELECT COUNT(*) FROM txn") suspend fun count(): Int` to the DAO for the assertion.

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :core:data:testDebugUnitTest --tests "*TransactionRepositoryTest*"`
Expected: FAIL, unresolved references `addTransfer`, `update`, `insertPair`.

- [ ] **Step 3: Implement**

`add`: look up `accountDao.byId(tx.accountId) ?: throw IllegalArgumentException("unknown account ${tx.accountId}")`; `SignRules.validate(account.type, tx.kind).getOrThrow()`; insert.
`addTransfer`: validate the five conditions with `require`, then `transactionDao.insertPair(out.toEntity(), into.toEntity())` in one Room transaction.
`update`: `require(tx.kind != TRANSFER_OUT && tx.kind != TRANSFER_IN) { "edit a transfer by deleting and re-adding it" }`; the same account lookup and validation as `add`; `transactionDao.update(tx.toEntity())`.

- [ ] **Step 4: Run to verify they pass**

Run: `.\gradlew.bat :core:data:testDebugUnitTest`
Expected: PASS, all tests.

- [ ] **Step 5: Commit**

```bash
git add core/database core/data
git commit -m "feat: transaction writes validate account and kind, transfers insert as a pair"
```

---

### Task 5: Activity list with paging and daily totals

**Files:**
- Modify: `core/database/src/main/kotlin/id/kalupi/database/dao/TransactionDao.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/TransactionRepository.kt`
- Create: `feature/transactions/src/main/kotlin/id/kalupi/transactions/ActivityViewModel.kt`
- Create: `feature/transactions/src/main/kotlin/id/kalupi/transactions/ActivityScreen.kt`
- Test: `feature/transactions/src/test/kotlin/id/kalupi/transactions/ActivityViewModelTest.kt`

**Interfaces:**
- Produces: `TransactionDao.page(beforeDate: String?, beforeCreatedAt: String?, beforeId: String?, limit: Int): List<TransactionEntity>`:
  `WHERE :beforeDate IS NULL OR date < :beforeDate OR (date = :beforeDate AND (createdAt < :beforeCreatedAt OR (createdAt = :beforeCreatedAt AND id < :beforeId))) ORDER BY date DESC, createdAt DESC, id DESC LIMIT :limit`.
  Uses `idx_txn_date`.
- Produces: `TransactionRepository.page(cursor: TransactionCursor?, limit: Int = 50): List<Transaction>` with `data class TransactionCursor(val date: LocalDate, val createdAt: Instant, val id: String)`.
- Produces: `ActivityViewModel(transactionRepository)`:
  `data class DayGroup(val date: LocalDate, val total: Money, val rows: List<Transaction>)`,
  `data class ActivityUiState(val groups: List<DayGroup>, val hasMore: Boolean, val isLoading: Boolean)`,
  `val state: StateFlow<ActivityUiState>`, `fun refresh()`, `fun loadMore()`.
  `DayGroup.total = Σ SignRules.direction(kind) × amount` (net for that day).

- [ ] **Step 1: Write the failing test**

In-memory Room with 60 rows: 30 on `2026-12-01` (alternating INCOME ₱100 and EXPENSE ₱40), 30 on `2026-12-02`, distinct `createdAt` increasing with insertion order.

```kotlin
@Test fun `the first page holds fifty rows newest first`() = runBlocking {
    val vm = viewModel()
    vm.refresh()
    val state = vm.state.first { !it.isLoading }
    assertEquals(50, state.groups.sumOf { it.rows.size })
    assertTrue(state.hasMore)
    assertEquals(LocalDate.of(2026, 12, 2), state.groups.first().date)
}
@Test fun `a day total nets income against expense`() = runBlocking {
    val vm = viewModel()
    vm.refresh()
    val day = vm.state.first { !it.isLoading }.groups.first { it.date == LocalDate.of(2026, 12, 1) }
    assertEquals(Money.ofPesos(15 * 60), day.total)   // 15 income of 100 minus 15 expenses of 40
}
@Test fun `loading more appends the rest without duplicates`() = runBlocking {
    val vm = viewModel()
    vm.refresh()
    vm.loadMore()
    val state = vm.state.first { !it.isLoading && !it.hasMore }
    assertEquals(60, state.groups.sumOf { it.rows.size })
    assertEquals(60, state.groups.flatMap { it.rows }.map { it.id }.toSet().size)
}
```

- [ ] **Step 2: Run to verify it fails**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest --tests "*ActivityViewModelTest*"`
Expected: FAIL, unresolved reference `ActivityViewModel`.

- [ ] **Step 3: Implement the page query, the repository method and the ViewModel**

The ViewModel keeps `cursor` and the accumulated rows in the ViewModel object (not in the state), groups by date with `LinkedHashMap` after sorting, and sets `hasMore = lastPage.size == limit`. It runs on `viewModelScope.launch(Dispatchers.Default)`.

- [ ] **Step 4: Implement the screen**

`LazyColumn`; a sticky header per day with the date and `MoneyFormatter.format(total)`; a row per transaction: payee, category name, account name, aligned amount as `+₱100.00` / `−₱40.00` with the sign and the `danger` colour for negatives (never colour alone). A footer row "Load more" while `hasMore`. Wire it into `ActivityRoute()`.

- [ ] **Step 5: Run to verify it passes**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest`
Expected: PASS, 3 tests.

- [ ] **Step 6: Commit**

```bash
git add core/database core/data feature/transactions
git commit -m "feat: activity list with keyset paging and daily net totals"
```

---

### Task 6: Activity filters

**Files:**
- Modify: `core/database/src/main/kotlin/id/kalupi/database/dao/TransactionDao.kt` (the page query gains filter parameters)
- Modify: `core/data/src/main/kotlin/id/kalupi/data/TransactionRepository.kt`
- Create: `feature/transactions/src/main/kotlin/id/kalupi/transactions/ActivityFilter.kt`, `FilterSheet.kt`
- Modify: `ActivityViewModel.kt`
- Test: `feature/transactions/src/test/kotlin/id/kalupi/transactions/ActivityFilterTest.kt`

**Interfaces:**
- Produces: `data class ActivityFilter(val dateFrom: LocalDate? = null, val dateTo: LocalDate? = null, val minAmount: Money? = null, val maxAmount: Money? = null, val categoryId: String? = null, val accountId: String? = null, val kind: TransactionKind? = null) { val isActive: Boolean }`.
- Produces: `TransactionDao.page(..., filter params as nullable strings/longs, limit)` with each filter as `(:param IS NULL OR column = :param)` (amounts compare on `amountCentavos`).
- Produces: `ActivityViewModel.setFilter(filter: ActivityFilter)`, which resets the cursor and reloads.

- [ ] **Step 1: Write the failing tests**

Real rows: an expense ₱40 in `food` on `bank`, an income ₱100 on `wallet`, a transfer ₱60 on `card`, all on three different dates.

```kotlin
@Test fun `filtering by category keeps only that category`() = runBlocking {
    val vm = viewModel()
    vm.setFilter(ActivityFilter(categoryId = "food"))
    assertEquals(setOf("food"), vm.state.first { !it.isLoading }.groups.flatMap { it.rows }.mapNotNull { it.categoryId }.toSet())
}
@Test fun `the date range includes both edges`() = runBlocking {
    val vm = viewModel()
    vm.setFilter(ActivityFilter(dateFrom = firstDate, dateTo = middleDate))
    assertEquals(2, vm.state.first { !it.isLoading }.groups.sumOf { it.rows.size })
}
@Test fun `filters combine and clearing restores everything`() = runBlocking {
    val vm = viewModel()
    vm.setFilter(ActivityFilter(accountId = "bank", kind = TransactionKind.EXPENSE))
    assertEquals(1, vm.state.first { !it.isLoading }.groups.sumOf { it.rows.size })
    vm.setFilter(ActivityFilter())
    assertEquals(3, vm.state.first { !it.isLoading }.groups.sumOf { it.rows.size })
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest --tests "*ActivityFilterTest*"`
Expected: FAIL, unresolved reference `ActivityFilter` / `setFilter`.

- [ ] **Step 3: Implement**

Extend the SQL (one query, nullable params, no Kotlin copy of the predicate). Build the filter chips in a `ModalBottomSheet`: date fields, amount fields, category dropdown, account dropdown, kind dropdown, Apply and Clear.

- [ ] **Step 4: Run to verify they pass**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest`
Expected: PASS, 6 tests in the module.

- [ ] **Step 5: Commit**

```bash
git add core/database core/data feature/transactions
git commit -m "feat: activity filters by date, amount, category, account and kind"
```

---

### Task 7: Add sheet

**Files:**
- Create: `feature/transactions/src/main/kotlin/id/kalupi/transactions/AddTransactionViewModel.kt`
- Create: `feature/transactions/src/main/kotlin/id/kalupi/transactions/AddTransactionSheet.kt`
- Modify: `core/database/src/main/kotlin/id/kalupi/database/dao/TransactionDao.kt` (latest account)
- Modify: `core/data/src/main/kotlin/id/kalupi/data/TransactionRepository.kt`
- Test: `feature/transactions/src/test/kotlin/id/kalupi/transactions/AddTransactionViewModelTest.kt`

**Interfaces:**
- Produces: `TransactionDao.latestAccountId(): String?` = `SELECT accountId FROM txn ORDER BY createdAt DESC, id DESC LIMIT 1`.
- Produces: `TransactionRepository.latestAccountId(): String?`.
- Produces: `enum class AddAction { EXPENSE, INCOME, TRANSFER }`.
- Produces: `data class AddSheetState(val action: AddAction = EXPENSE, val amountText: String = "", val categoryId: String? = null, val accountId: String? = null, val toAccountId: String? = null, val date: LocalDate, val note: String = "", val noteVisible: Boolean = false, val accounts: List<Account> = emptyList(), val categories: List<Category> = emptyList())` with `val amount: Money?` (null when unparseable) and `val canSave: Boolean`.
- Produces: `AddTransactionViewModel(accountRepository, budgetRepository, transactionRepository, today: () -> LocalDate, now: () -> Instant)` with `val state: StateFlow<AddSheetState>`, `fun setAction(AddAction)`, `fun setAmount(String)`, `fun setCategory(String?)`, `fun setAccount(String)`, `fun setToAccount(String)`, `fun setDate(LocalDate)`, `fun setNote(String)`, `fun revealNote()`, `fun save(): Result<Unit>`.
- `canSave` rules: amount parses and is positive; `accountId != null`; for EXPENSE and INCOME a `categoryId != null`; for TRANSFER `toAccountId != null && toAccountId != accountId`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `an expense saves with its category and leaves ready to assign untouched`() = runBlocking {
    val vm = viewModel()   // one account, one spendable category, open period
    vm.setAmount("40")
    vm.setCategory("food")
    assertTrue(vm.save().isSuccess)
    assertEquals(1, transactionDao.count())
    assertEquals(Money.ofPesos(-40), envelopeAvailable("food"))
}
@Test fun `a credit line income cannot be saved`() = runBlocking {
    val vm = viewModel(accounts = listOf(cash, card))   // card is CREDIT_LINE
    vm.setAccount("card")
    vm.setAmount("100")
    assertThrows(IllegalArgumentException::class.java) { runBlocking { vm.save() } }
}
@Test fun `a transfer saves two legs and refuses the same account twice`() = runBlocking {
    val vm = viewModel(accounts = listOf(cash, wallet))
    vm.setAction(AddAction.TRANSFER)
    vm.setAccount("cash")
    vm.setToAccount("cash")
    assertFalse(vm.state.value.canSave)
    vm.setToAccount("wallet")
    vm.setAmount("200")
    assertTrue(vm.save().isSuccess)
    assertEquals(2, transactionDao.count())
}
@Test fun `an expense without a category cannot be saved`() {
    val vm = viewModel()
    vm.setAmount("40")
    assertFalse(vm.state.value.canSave)
}
@Test fun `the default account is the one the last transaction used`() = runBlocking {
    transactionRepository.add(anExpense(accountId = "wallet"))
    val vm = viewModel(accounts = listOf(cash, wallet))
    assertEquals("wallet", vm.state.value.accountId)
}
@Test fun `the note stays hidden until revealed`() {
    val vm = viewModel()
    assertFalse(vm.state.value.noteVisible)
    vm.revealNote()
    assertTrue(vm.state.value.noteVisible)
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest --tests "*AddTransactionViewModelTest*"`
Expected: FAIL, unresolved reference `AddTransactionViewModel`.

- [ ] **Step 3: Implement the ViewModel**

`suspend fun save(): Result<Unit>` builds the transaction(s) with `id = UUID.randomUUID().toString()`, `createdAt = now()`, `date` from state; EXPENSE/INCOME go through `add`, TRANSFER through `addTransfer` with `transferGroupId = UUID…` shared by both legs. It does NOT catch the repository's exceptions: a bad pairing is a loud failure the sheet surfaces. `canSave` is the pre-check; the repository is the enforcement.

- [ ] **Step 4: Implement the sheet**

`ModalBottomSheet` on the Kanto Warm canvas. Amount `OutlinedTextField` autofocused with `KeyboardType.Decimal`, a three-way `SingleChoiceSegmentedButtonRow` (Expense / Income / Transfer), category `FilterChip` flow row (hidden for TRANSFER), account dropdown, a "To" dropdown for TRANSFER, a date row with -1 / +1 day buttons and the formatted date, a "＋ Note" text button that reveals the note field, and a full-width Save button disabled unless `canSave`. On success `onDismiss()`.

- [ ] **Step 5: Run to verify they pass**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest`
Expected: PASS, 12 tests in the module.

- [ ] **Step 6: Commit**

```bash
git add feature/transactions core/data core/database
git commit -m "feat: add sheet for expense, income and transfer"
```

---

### Task 8: Edit, delete and undo

**Files:**
- Modify: `feature/transactions/src/main/kotlin/id/kalupi/transactions/ActivityScreen.kt`, `ActivityViewModel.kt`
- Modify: `feature/transactions/src/main/kotlin/id/kalupi/transactions/AddTransactionSheet.kt`, `AddTransactionViewModel.kt`
- Test: `feature/transactions/src/test/kotlin/id/kalupi/transactions/EditDeleteTest.kt`

**Interfaces:**
- Produces: `ActivityViewModel.delete(tx: Transaction)` and `ActivityViewModel.undoDelete(last: Transaction)`.
- Produces: `AddTransactionViewModel(..., initial: Transaction? = null)`; when `initial != null`, `save()` calls `update` and `canSave` uses the edited values. A transfer row opens read-only with a "Delete and re-add to change a transfer" line.
- Produces: `ActivityViewModel.editing: StateFlow<Transaction?>` that the screen passes to the sheet.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `deleting removes the row and undo restores it exactly`() = runBlocking {
    transactionRepository.add(anExpense(accountId = "bank", id = "t1"))
    val vm = activityViewModel()
    vm.refresh()
    val row = vm.state.first { !it.isLoading }.groups.single().rows.single()
    vm.delete(row)
    assertEquals(0, transactionDao.count())
    vm.undoDelete(row)
    assertEquals("t1", transactionDao.all().single().id)
}
@Test fun `editing an amount persists it`() = runBlocking {
    transactionRepository.add(anExpense(accountId = "bank", id = "t1", amount = Money.ofPesos(40)))
    val vm = addViewModel(initial = transactionDao.all().single().toTransaction())
    vm.setAmount("55")
    assertTrue(vm.save().isSuccess)
    assertEquals(Money.ofPesos(55), transactionDao.all().single().amount)
}
@Test fun `a transfer row cannot be edited, only re-added`() = runBlocking {
    // pair inserted via addTransfer
    val vm = addViewModel(initial = outLeg)
    assertTrue(vm.state.value.isTransferLocked)
    assertThrows(IllegalArgumentException::class.java) { runBlocking { vm.save() } }
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest --tests "*EditDeleteTest*"`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement**

Long-press a row opens a `DropdownMenu` with Edit and Delete. Delete calls the ViewModel and shows a `Snackbar` with Undo, which re-inserts the exact row. Edit sets `editing`, the sheet opens prefilled, `save()` updates.

- [ ] **Step 4: Run to verify they pass**

Run: `.\gradlew.bat :feature:transactions:testDebugUnitTest`
Expected: PASS, 15 tests in the module.

- [ ] **Step 5: Commit**

```bash
git add feature/transactions
git commit -m "feat: edit, delete and undo from the activity list"
```

---

### Task 9: Moving money between envelopes

**Files:**
- Modify: `core/domain/src/main/kotlin/id/kalupi/domain/envelope/EnvelopeEngine.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/envelope/MoveTest.kt`

**Interfaces:**
- Produces: `EnvelopeEngine.move(current: List<Allocation>, fromCategoryId: String, toCategoryId: String, amount: Money, periodId: String, openPeriod: String): List<Allocation>`.
  Requires `amount > Money.ZERO`, `fromCategoryId != toCategoryId`, `periodId == openPeriod`. Returns `assign(assign(current, from, -amount, …), to, +amount, …)`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `a move shifts the amount from one envelope to another`() {
    val allocs = engine.assign(emptyList(), "food", Money.ofPesos(500), p1, openPeriod = p1)
    val moved = engine.move(allocs, "food", "rent", Money.ofPesos(300), p1, openPeriod = p1)
    assertEquals(Money.ofPesos(200), assigned("food", moved))
    assertEquals(Money.ofPesos(300), assigned("rent", moved))
}
@Test fun `a move may overdraw its source, like an assign may`() {
    val moved = engine.move(emptyList(), "food", "rent", Money.ofPesos(100), p1, openPeriod = p1)
    assertEquals(Money.ofPesos(-100), assigned("food", moved))
}
@Test fun `a move rejects a closed period, a zero amount and the same envelope`() {
    assertThrows(IllegalArgumentException::class.java) { engine.move(emptyList(), "a", "b", Money.ofPesos(1), p2, openPeriod = p1) }
    assertThrows(IllegalArgumentException::class.java) { engine.move(emptyList(), "a", "b", Money.ZERO, p1, openPeriod = p1) }
    assertThrows(IllegalArgumentException::class.java) { engine.move(emptyList(), "a", "a", Money.ofPesos(1), p1, openPeriod = p1) }
}
```

- [ ] **Step 2: Run to verify it fails**

Run: `.\gradlew.bat :core:domain:test --tests "*MoveTest*"`
Expected: FAIL, unresolved reference `move`.

- [ ] **Step 3: Implement**

```kotlin
fun move(current: List<Allocation>, fromCategoryId: String, toCategoryId: String, amount: Money, periodId: String, openPeriod: String): List<Allocation> {
    require(fromCategoryId != toCategoryId) { "cannot move to the same envelope" }
    require(amount > Money.ZERO) { "move amount must be positive" }
    val debited = assign(current, fromCategoryId, -amount, periodId, openPeriod)
    return assign(debited, toCategoryId, amount, periodId, openPeriod)
}
```

- [ ] **Step 4: Run to verify it passes**

Run: `.\gradlew.bat :core:domain:test`
Expected: PASS, all tests.

- [ ] **Step 5: Commit**

```bash
git add core/domain
git commit -m "feat: move money between envelopes"
```

---

### Task 10: Period lifecycle

**Files:**
- Create: `core/data/src/main/kotlin/id/kalupi/data/PeriodRepository.kt`
- Modify: `core/database/src/main/kotlin/id/kalupi/database/dao/BudgetPeriodDao.kt`, `AllocationDao.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/PeriodRepositoryTest.kt`

**Interfaces:**
- Consumes: `DefaultPayScheduleCalculator(schedule)`, `EnvelopeEngine.closePeriod(categories, allocations, transactions, nextPeriodId)`.
- Produces: `PeriodRepository(database: KalupiDatabase)`:
  - `fun observeOpenPeriod(): Flow<BudgetPeriod?>` = the row with the greatest `start`.
  - `suspend fun ensureOpenPeriod(schedule: PaySchedule, today: LocalDate): BudgetPeriod` inserts the period containing `today` (index 0) when none exists, else returns the latest.
  - `suspend fun closeOpenPeriod(schedule: PaySchedule, closedAt: Instant): BudgetPeriod` returns the newly opened period. Throws `IllegalStateException` when no period is open.
- Produces: `BudgetPeriodDao.latest(): BudgetPeriodEntity?`, `observeLatest(): Flow<BudgetPeriodEntity?>`, `markClosed(id: String, closedAt: String)`, `count(): Int`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `ensure creates the period containing today once`() = runBlocking {
    val repo = repository()
    val first = repo.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
    val second = repo.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
    assertEquals(first.id, second.id)
    assertEquals(LocalDate.of(2026, 12, 15), first.start)
    assertEquals(1, periodDao.count())
}
@Test fun `closing sweeps an unspent spendable envelope into the new period`() = runBlocking {
    val repo = repository()
    val period = repo.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
    budgetRepository.addAllocation(Allocation("food", period.id, Money.ofPesos(500)), openPeriodId = period.id)
    val next = repo.closeOpenPeriod(semiMonthly, Instant.parse("2026-12-31T00:00:00Z"))
    assertEquals(LocalDate.of(2026, 12, 30), next.start)
    assertEquals(Money.ofPesos(-500), allocationDao.byKey("food", next.id)?.assignedCentavos?.let { Money.ofCentavos(it) })
}
@Test fun `closing twice never sweeps the same money twice`() = runBlocking {
    val repo = repository()
    val period = repo.ensureOpenPeriod(semiMonthly, LocalDate.of(2026, 12, 20))
    budgetRepository.addAllocation(Allocation("food", period.id, Money.ofPesos(500)), openPeriodId = period.id)
    repo.closeOpenPeriod(semiMonthly, Instant.parse("2026-12-31T00:00:00Z"))
    repo.closeOpenPeriod(semiMonthly, Instant.parse("2027-01-14T00:00:00Z"))
    assertEquals(2, allocationDao.observeAll().first().size)   // the original assign plus exactly one sweep
}
@Test fun `closing with no open period fails loudly`() {
    assertThrows(IllegalStateException::class.java) {
        runBlocking { repository().closeOpenPeriod(semiMonthly, Instant.parse("2026-12-31T00:00:00Z")) }
    }
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :core:data:testDebugUnitTest --tests "*PeriodRepositoryTest*"`
Expected: FAIL, unresolved reference `PeriodRepository`.

- [ ] **Step 3: Implement**

`closeOpenPeriod` reads the latest period (or throws), computes `next = calculator.periodContaining(open.end.plusDays(1))`, and inside `database.withTransaction { }` marks the open period closed, inserts `next`, computes sweeps with `EnvelopeEngine.closePeriod(...)`, and upserts each sweep row. The transaction is what makes the double-tap harmless: the second call sees the new period with a zero balance and writes no sweep.

- [ ] **Step 4: Run to verify they pass**

Run: `.\gradlew.bat :core:data:testDebugUnitTest`
Expected: PASS, all tests.

- [ ] **Step 5: Commit**

```bash
git add core/data core/database
git commit -m "feat: open period lifecycle with transactional close and sweep"
```

---

### Task 11: Plan screen with envelope groups and assign

**Files:**
- Create: `feature/budgets/src/main/kotlin/id/kalupi/budgets/PlanViewModel.kt`, `PlanScreen.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/BudgetRepository.kt`
- Test: `feature/budgets/src/test/kotlin/id/kalupi/budgets/PlanViewModelTest.kt`

**Interfaces:**
- Produces: `BudgetRepository.observeEnvelopes(): Flow<List<EnvelopeRow>>` with `data class EnvelopeRow(val category: Category, val available: Money)`.
- Produces: `PlanViewModel(periodRepository, budgetRepository, today: () -> LocalDate)`:
  `data class PlanUiState(val readyToAssign: Money, val openPeriod: BudgetPeriod?, val groups: List<EnvelopeGroup>)`,
  `data class EnvelopeGroup(val type: EnvelopeType, val total: Money, val rows: List<EnvelopeRow>)`,
  `val state: StateFlow<PlanUiState>`, `fun assign(categoryId: String, amount: Money): Result<Unit>`, `fun ensurePeriod(paySchedule: PaySchedule)`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `envelopes are grouped by type with their totals`() = runBlocking {
    budgetRepository.addCategory(spendable("food")); budgetRepository.addCategory(goal("car"))
    val vm = planViewModel()
    val groups = vm.state.first { it.openPeriod != null }.groups
    assertEquals(listOf(EnvelopeType.SPENDABLE, EnvelopeType.GOAL), groups.map { it.type })
    assertEquals(Money.ZERO, groups.first().total)
}
@Test fun `assigning moves money from ready to assign into the envelope`() = runBlocking {
    val vm = planViewModel()   // bank with opening ₱1,000, period ensured
    val before = vm.state.first { it.openPeriod != null }.readyToAssign
    assertTrue(vm.assign("food", Money.ofPesos(300)).isSuccess)
    val after = vm.state.first { it.openPeriod != null }
    assertEquals(before - Money.ofPesos(300), after.readyToAssign)
    assertEquals(Money.ofPesos(300), after.groups.single().rows.single().available)
}
@Test fun `over assigning is allowed and drives ready to assign negative`() = runBlocking {
    val vm = planViewModel(opening = Money.ofPesos(100))
    vm.assign("food", Money.ofPesos(150))
    assertTrue(vm.state.first { it.openPeriod != null }.readyToAssign.isNegative())
}
@Test fun `assigning with no open period fails`() = runBlocking {
    val vm = planViewModel(periods = false)
    assertTrue(vm.assign("food", Money.ofPesos(10)).isFailure)
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :feature:budgets:testDebugUnitTest --tests "*PlanViewModelTest*"`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement**

The ViewModel combines `periodRepository.observeOpenPeriod()` and `budgetRepository.observeEnvelopes()` and computes `readyToAssign` from `HomeSnapshot` (`budgetRepository.observeHome()`), grouping with `EnvelopeType.entries` order. `assign` requires an open period, then calls `addAllocation(Allocation(categoryId, periodId, amount), openPeriodId)`.

- [ ] **Step 4: Implement the screen**

Sections per group with a header (`SPENDABLE`, `RESERVED`, `GOALS`, `DEBT SERVICE`, `ADJUSTMENT`), rows with name, `MoneyFormatter` amount in `danger` when negative, a progress bar (`available / assigned` when assigned is positive, else 0), and the assign action opening a dialog with a `Money` field. A sticky top bar shows "To assign ₱X" and a "Close period" button (Task 12).

- [ ] **Step 5: Run to verify they pass**

Run: `.\gradlew.bat :feature:budgets:testDebugUnitTest`
Expected: PASS, 4 tests.

- [ ] **Step 6: Commit**

```bash
git add feature/budgets core/data
git commit -m "feat: plan screen with envelope groups and assignment"
```

---

### Task 12: Move, overspend resolution and closing from Plan

**Files:**
- Modify: `feature/budgets/src/main/kotlin/id/kalupi/budgets/PlanViewModel.kt`, `PlanScreen.kt`
- Test: `feature/budgets/src/test/kotlin/id/kalupi/budgets/PlanActionsTest.kt`

**Interfaces:**
- Produces: `PlanViewModel.move(from: String, to: String, amount: Money): Result<Unit>` persisting both allocation rows through `EnvelopeEngine.move`.
- Produces: `PlanViewModel.resolveOverspend(categoryId: String, from: String): Result<Unit>` = move the absolute value of the negative available.
- Produces: `PlanViewModel.closePeriod(schedule: PaySchedule): Result<Unit>` calling `periodRepository.closeOpenPeriod(schedule, now())`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `covering an overspend zeroes it and debits the source`() = runBlocking {
    val vm = planViewModel()
    vm.assign("food", Money.ofPesos(500))
    transactionRepository.add(anExpense(categoryId = "food", amount = Money.ofPesos(800)))
    assertEquals(Money.ofPesos(-300), available(vm, "food"))
    vm.resolveOverspend("food", from = "rent")
    assertEquals(Money.ZERO, available(vm, "food"))
    assertEquals(Money.ofPesos(-300), available(vm, "rent"))
}
@Test fun `a move with an unknown envelope fails`() = runBlocking {
    assertTrue(planViewModel().move("food", "ghost", Money.ofPesos(1)).isFailure)
}
@Test fun `closing advances the open period`() = runBlocking {
    val vm = planViewModel()
    val before = vm.state.first { it.openPeriod != null }.openPeriod!!
    assertTrue(vm.closePeriod(semiMonthly).isSuccess)
    assertTrue(vm.state.first { it.openPeriod != null }.openPeriod!!.start.isAfter(before.start))
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :feature:budgets:testDebugUnitTest --tests "*PlanActionsTest*"`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement**

`move` requires both categories to exist and the open period, then writes `+amount` for `to` and `−amount` for `from` via `addAllocation` (two calls, in that order so a failure leaves no half-move... if the second fails the first remains; guard by validating both ids first, and mark `shortcut: two writes are not one transaction, wrap when a second writer exists`).

- [ ] **Step 4: Implement the UI**

Long-press or overflow on an envelope: Cover overspend (only when negative; a source picker), Move money (target picker + amount). A "Close period" button with a confirmation dialog stating that unspent spendable envelopes return to To assign.

- [ ] **Step 5: Run to verify they pass**

Run: `.\gradlew.bat :feature:budgets:testDebugUnitTest`
Expected: PASS, 7 tests.

- [ ] **Step 6: Commit**

```bash
git add feature/budgets
git commit -m "feat: move money, cover overspend and close the period from plan"
```

---

### Task 13: Home screen

**Files:**
- Create: `feature/dashboard/src/main/kotlin/id/kalupi/dashboard/HomeViewModel.kt`, `HomeScreen.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/BudgetRepository.kt` (add `worstEnvelope` to the snapshot)
- Test: `feature/dashboard/src/test/kotlin/id/kalupi/dashboard/HomeViewModelTest.kt`

**Interfaces:**
- Produces: `HomeSnapshot` gains two fields: `worstEnvelope: EnvelopeRow?` (the most negative available envelope, or null) and `trailing30DaySpend: Money` (Σ of spendable-envelope expenses dated within the last 30 days of `today`). `RepositoryTest` in `core:data` must be updated for the new constructor shape.
- Produces: `HomeViewModel(budgetRepository, isIrregular: Boolean = false)`:
  `data class HomeUiState(val state: HomeState, val heroLabel: String, val heroAmount: Money, val heroCaption: String?, val banner: String?, val bannerAction: String?, val obligations: List<UpcomingObligation>, val teaser: String?)`,
  `data class UpcomingObligation(val label: String, val date: LocalDate, val remaining: Money?)`,
  `val state: StateFlow<HomeUiState>`.
- Runway in irregular mode: `runwayDays = (safeToSpend.centavos * 30) / trailing30DaySpend.centavos` when that is non-zero, else null; caption `"<₱X> left · <n> day runway"`, never a payday.
- Copy, per §7.10 and §7.6:
  - NORMAL: label "Safe to spend", amount `safeToSpend`, caption "until payday <MMM d>" or, in irregular mode, "₱X left · <n> day runway" from the trailing 30-day average (average = Σ spendable expenses in the last 30 days ÷ 30; runway = `safeToSpend ÷ average`).
  - DEFICIT: label "You're behind", amount `−netCashable` (shown positive), action "Create a payoff envelope".
  - OVER_ASSIGNED: label "Assigned beyond your money", amount `−readyToAssign` (shown positive), banner in `danger`, action "Unassign".
  - Teaser: `"${worstEnvelope.category.name} is ${format(−available)} over"` or null.
  - Obligations: the two nearest categories with a `goalDate` in the future, `remaining = goalTarget − available`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `normal shows safe to spend and the payday`() = runBlocking {
    val vm = homeViewModel(opening = Money.ofPesos(1000), nextPayday = LocalDate.of(2026, 12, 30))
    val ui = vm.state.first()
    assertEquals(HomeState.NORMAL, ui.state)
    assertEquals("Safe to spend", ui.heroLabel)
    assertEquals(Money.ofPesos(1000), ui.heroAmount)
    assertEquals("until payday Dec 30", ui.heroCaption)
}
@Test fun `deficit shows the shortfall as a positive figure`() = runBlocking {
    val vm = homeViewModel(opening = Money.ofPesos(-2000))
    val ui = vm.state.first()
    assertEquals(HomeState.DEFICIT, ui.state)
    assertEquals(Money.ofPesos(2000), ui.heroAmount)
    assertEquals("Create a payoff envelope", ui.bannerAction)
}
@Test fun `over assigned wins over normal and loses to deficit`() = runBlocking {
    assertEquals(HomeState.OVER_ASSIGNED, homeViewModel(opening = Money.ofPesos(100), overAssigned = true).state.first().state)
    assertEquals(HomeState.DEFICIT, homeViewModel(opening = Money.ofPesos(-100), overAssigned = true).state.first().state)
}
@Test fun `irregular mode shows a runway and never a payday`() = runBlocking {
    val vm = homeViewModel(opening = Money.ofPesos(3000), irregular = true, spentLast30Days = Money.ofPesos(3000))
    assertEquals("₱3,000.00 left · 30 day runway", vm.state.first().heroCaption)
}
@Test fun `the teaser names the most negative envelope`() = runBlocking {
    val vm = homeViewModel(overspent = mapOf("food" to Money.ofPesos(-412), "rent" to Money.ofPesos(-50)))
    assertEquals("food is ₱412.00 over", vm.state.first().teaser)
}
@Test fun `obligations are the two nearest goal dates`() = runBlocking {
    val vm = homeViewModel(goals = listOf("car" to LocalDate.of(2027, 3, 1), "laptop" to LocalDate.of(2026, 12, 20), "trip" to LocalDate.of(2027, 6, 1)))
    assertEquals(listOf("laptop", "car"), vm.state.first().obligations.map { it.label })
}
```

- [ ] **Step 2: Run to verify they fail**

Run: `.\gradlew.bat :feature:dashboard:testDebugUnitTest --tests "*HomeViewModelTest*"`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement the ViewModel and the copy**

`heroAmount` for DEFICIT and OVER_ASSIGNED is `unaryMinus()` of the negative figure, so the number is always displayed positive with the label carrying the meaning.

- [ ] **Step 4: Implement the screen**

Forest hero card with radius 26 and the single radial glow allowed by §12, hero label, big tabular figure, caption. The ledger line underneath: `Cash ₱X · Cards −₱Y` from the account balances. The to-assign banner only when `readyToAssign != 0`, amber, with its action. Two obligation rows. The teaser at the bottom in `inkSecondary`. The settings entry is a gear in the top bar navigating to the settings route.

- [ ] **Step 5: Run to verify they pass**

Run: `.\gradlew.bat :feature:dashboard:testDebugUnitTest`
Expected: PASS, 6 tests.

- [ ] **Step 6: Run the whole gate**

Run: `.\gradlew.bat assembleDebug test detekt`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add feature/dashboard core/data
git commit -m "feat: home with the three hero states, obligations and teaser"
```

---

## What this plan does not do

- **No windfall prompt** (§7.7). A windfall is ordinary income today; the allocation-plan UI lands with the goals work in Plan 3.
- **No onboarding wizard.** First run is empty states that point at Settings: Home says "Add your first account" and the add sheet stays disabled until an account exists. The three onboarding questions ("What should I call your cash?", "When do you get paid?", "Roughly how much is on your cards?") are Plan 3.
- **No Insights.** The tab is a placeholder until Plan 4.
- **No debts.** `Account.debtId` still points at an entity from Plan 3, so Plan's debt view and Home's "cards and loans listed" show cards only, from their account balances.
- **No charts.** `core:chart` arrives with Insights.
- **No Compose UI tests.** Screens are verified on the emulator; ViewModels carry the tested logic. `shortcut: no UI tests, add them when a screen has behaviour a ViewModel cannot hold`.
- **No dark theme.** Deferred until after dogfooding (§12).

## Execution order note

Tasks 1–13 are ordered by dependency and each is reviewable alone. If a reviewer is unavailable, the whole branch is gated by `assembleDebug test detekt` plus the emulator pass before merge.
