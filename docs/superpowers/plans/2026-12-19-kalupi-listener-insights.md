# Kalupi Plan 4: Notification Listener and Insights (M9–M10)

> **For the implementing agent:** the tasks are ordered by dependency and each is reviewable alone.
> Read the whole task before starting. Run `.\gradlew.bat assembleDebug test detekt` before reporting done.

**Goal:** automatic capture from bank and wallet notifications into a quarantine queue the user
reviews, plus the Insights screen with a `FinancialSnapshot`, the three Phase-1 rules and charts.

**Architecture:** notification parsing and the insight rules are pure functions in `core:domain`;
the quarantine and merchant-rule persistence live in `core:database`/`core:data`; the
`NotificationListenerService` is owned by `:app` (it needs the manifest entry and the app graph);
the review screen lives in `feature:transactions` and the new `feature:insights` module owns the
snapshot screen.

**Tech stack:** Kotlin 2.0.21, Compose (BOM 2025.11.01), Room 2.6.1, manual DI in `:app`.

**Spec:** `docs/product/SPEC.md` §11 (insight rules), §13 (capture/listener), §10 (screens),
§16 (testing). `PRD.md` for the product-level constraints (explainable recommendations, nothing
leaves the device).

**Standing constraints:** money is `Long` centavos; `readyToAssign` is derived; no Hilt; features
never import `core:database` in production (test-only); Kanto Warm via `MaterialTheme`; TDD for
every task; the listener only ever writes to quarantine, never to the ledger; unknown
notifications are ignored rather than guessed at.

**BASE:** the merge of the AI/BYOK plan on `main` (its market migration is schema v4; this plan
adds v5. If it has not landed, rebase the migration version on the current schema).

---

### Task 1: Quarantine and merchant-rule schema, model and repository

**Files:**
- Modify: `core/model/src/main/kotlin/id/kalupi/model/Entities.kt`
- Create: `core/database/src/main/kotlin/id/kalupi/database/entity/QuarantineEntity.kt`, `MerchantRuleEntity.kt`
- Create: `core/database/src/main/kotlin/id/kalupi/database/dao/QuarantineDao.kt`, `MerchantRuleDao.kt`
- Modify: `core/database/src/main/kotlin/id/kalupi/database/KalupiDatabase.kt`, `KalupiDatabaseFactory.kt`
- Create: `core/data/src/main/kotlin/id/kalupi/data/QuarantineRepository.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/mapper/Mappers.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/QuarantineRepositoryTest.kt`, `core/database/src/test/kotlin/id/kalupi/database/MigrationTest.kt`

**Interfaces:**
- Produces: `data class QuarantineCandidate(id, packageName, rawText, amount: Money, merchant: String, postedAt: Instant, status: QuarantineStatus)` with `enum QuarantineStatus { PENDING, CONFIRMED, IGNORED }`.
- Produces: `data class MerchantRule(payee: String, categoryId: String)`.
- Produces: `QuarantineDao` (`insert`, `observePending(): Flow<List<QuarantineEntity>>`, `pending()`, `byId(id)`, `setStatus(id, status)`, `count()`), `MerchantRuleDao` (`upsert`, `byPayee(payee)`, `all()`).
- Produces: `QuarantineRepository(quarantineDao, merchantRuleDao, transactionRepository, accountDao?)` with `observePending()`, `enqueue(candidate)`, `confirm(id, categoryId?, accountId?)` (creates the transaction through the normal validated `TransactionRepository` call, saves the payee→category rule when a category was chosen, marks CONFIRMED), `ignore(id)`, `learnedCategoryFor(payee): String?`.
- One Room migration v5 adds both tables (unique index on `MerchantRule.payee`); confirm is transactional.

**Behaviour:** a candidate never becomes a transaction without `confirm`; `confirm` runs in one
database transaction so a failure leaves the queue untouched; a repeated notification with the
same package, text and timestamp is not enqueued twice (unique index or a repository check).

**Tests:** enqueue appears as pending; confirm creates exactly one transaction with the candidate's
amount/merchant and marks it CONFIRMED; confirm with a category stores the rule and a later
candidate for the same payee offers it; ignore marks IGNORED and creates nothing; a duplicate
candidate is not enqueued twice; migration 4→5.

### Task 2: Notification parser registry (pure)

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/capture/NotificationParser.kt`, `NotificationParsers.kt`, `ParsedNotification.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/capture/NotificationParsersTest.kt`

**Interfaces:**
- Produces: `data class ParsedNotification(amount: Money, merchant: String, postedAt: Instant?)`.
- Produces: `interface NotificationParser { val packages: Set<String>; fun parse(title: String, text: String): ParsedNotification? }`.
- Produces: `object NotificationParsers { fun forPackage(packageName: String): NotificationParser? }` seeded with GCash (`com.globe.gcash.android`), Maya (`com.paymaya`), and the major bank packages configured in one list; unknown packages return null.

**Behaviour:** parsers are pure, anchored on the real notification shapes (amount with ₱/PHP/P,
merchant after the amount or a known prefix), and return null when the text does not clearly match
- never a guessed amount. Sent money is not a spend (ignore "You sent", "You received") unless the
message is a payment to a merchant.

**Tests (fixtures, one per parser):** a GCash payment parses amount and merchant; a received-money
notification is ignored; a Maya payment parses; malformed text returns null; an unknown package
has no parser; thousands separators (`₱1,248.50`) parse to centavos.

### Task 3: The NotificationListenerService in `:app`

**Files:**
- Create: `app/src/main/kotlin/id/kalupi/capture/KalupiNotificationListener.kt`
- Modify: `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/id/kalupi/AppContainer.kt`
- Test: `app/src/test/kotlin/id/kalupi/capture/NotificationListenerTest.kt` (the parsing/handling function extracted and tested, Robolectric)

**Interfaces:**
- `override fun onNotificationPosted(sbn: StatusBarNotification)` reads `EXTRA_TITLE`/`EXTRA_TEXT`, resolves a parser by package, and enqueues a `QuarantineCandidate` through the repository on an application scope.
- Manifest: `<service android:name=".capture.KalupiNotificationListener" android:exported="false" android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"> <intent-filter><action android:name="android.service.notification.NotificationListenerService" /></intent-filter></service>`.
- Produces: `fun isListenerEnabled(context): Boolean` via `NotificationManagerCompat.getEnabledListenerPackages`.

**Behaviour:** no notification content is logged; a parse failure is swallowed (the notification is
simply not enqueued); a duplicate post is skipped; the service does nothing when no parser matches.

**Tests:** a matching notification is enqueued; a non-matching package is not; a malformed text is
not; `isListenerEnabled` reflects the enabled-packages set.

### Task 4: Quarantine review screen

**Files:**
- Create: `feature/transactions/src/main/kotlin/id/kalupi/transactions/QuarantineViewModel.kt`, `QuarantineScreen.kt`, `QuarantineRoute.kt`
- Modify: `feature/transactions/build.gradle.kts` (depends on `core:data` already), `app/src/main/kotlin/id/kalupi/KalupiApp.kt`, `navigation/`
- Test: `feature/transactions/src/test/kotlin/id/kalupi/transactions/QuarantineViewModelTest.kt` (real in-memory Room)

**Interfaces:**
- `QuarantineViewModel(repository, transactionRepository, accountRepository, scope)` with `state: QuarantineState(rows: List<QuarantineRow>)`, `fun confirm(id, categoryId?, accountId?)`, `fun edit(id)`, `fun ignore(id)`.
- Entry point: a row on the Activity screen (or a badge) navigates to `QUARANTINE_ROUTE`; each row shows "₱248 · GRAB · today", with confirm, edit (opens the add-transaction sheet prefilled) and ignore.

**Behaviour:** editing reuses the existing add sheet with the candidate's figures; the learned
category is preselected; an empty queue shows a calm empty state explaining what will appear here;
confirmation errors surface and keep the row.

**Tests:** confirming a row creates the transaction and removes it from the pending list; ignoring
removes it without a transaction; the learned category preselects for the same payee; an error
keeps the row and exposes a message.

### Task 5: Listener setup and health screen

**Files:**
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/ListenerSetupViewModel.kt`, `ListenerSetupScreen.kt`
- Modify: settings hub, `app` navigation.
- Test: `feature/settings/src/test/kotlin/id/kalupi/settings/ListenerSetupViewModelTest.kt`

**Interfaces:** `ListenerSetupViewModel(context-agnostic checker)` with `state(enabled: Boolean, inactive: Boolean)`; actions `openSystemSettings()` (intent), and a documented walkthrough list for Xiaomi/OPPO/vivo/realme (autostart, battery exemption).

**Behaviour:** the screen states exactly what is read (notification title and text from the listed
apps), that nothing leaves the device, and opens the system listener settings; when enabled but the
service has seen nothing recently, it shows "listener appears inactive" (a last-seen timestamp
stored by the service) instead of failing silently.

**Tests:** enabled detection drives the state; an old last-seen is flagged inactive; a fresh one is not.

### Task 6: `FinancialSnapshot` (pure)

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/insight/FinancialSnapshot.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/insight/FinancialSnapshotTest.kt`

**Interfaces:**
- Produces: `data class FinancialSnapshot(spendable: Money, income: Money, expense: Money, envelopes: List<EnvelopeHistory>, obligationsBeforeNextPayday: Money, nextPayday: LocalDate?, trailingDailyAverage: Money, envelopeBalance: Map<String, Money>)` and `EnvelopeHistory(envelopeId, name, monthlyActivity: List<Money> /* trailing 3 calendar months */)`.
- Built by a pure function from already-loaded data; no repository types in `core:domain`.

**Tests:** the snapshot aggregates income/expense from given transactions; trailing months are calendar months; an empty history yields zero averages.

### Task 7: The three insight rules (pure)

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/insight/InsightRule.kt`, `InsightRules.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/insight/InsightRulesTest.kt`

**Interfaces:**
- Produces: `enum class Confidence { HIGH, LOW }`, `data class Insight(id, title, explanation, figures: List<String>, confidence: Confidence)`, `interface InsightRule { fun evaluate(snapshot: FinancialSnapshot): Insight? }`.
- `PaydayCrunchRule` (spendable below obligations before the next payday; in irregular mode the runway variant: trailing daily average gives fewer than 7 days), `CategoryDriftRule` (activity above the trailing 3-calendar-month average by >20% and >₱200; LOW confidence unless 3 months exist), `OverspendRule` (negative envelope; names two envelopes it could be covered from).

**Behaviour:** every insight carries the arithmetic in `figures` and a plain-language explanation;
confidence is `LOW` (visible on the card) unless three calendar months of history exist.

**Tests (fixtures):** crunch fires with both figures; no crunch when spendable covers obligations;
runway fires in irregular mode under 7 days; drift fires only past both thresholds; one month of
history is LOW confidence; overspend names two coverable envelopes; no rule fires on a healthy
snapshot.

### Task 8: `feature:insights` screen and charts

**Files:**
- Create: `feature/insights/build.gradle.kts`, `InsightsViewModel.kt`, `InsightsScreen.kt`, `InsightsRoute.kt`, `components/` (bar + line chart on Compose `Canvas`)
- Modify: `settings.gradle.kts`, `app` navigation (replace `InsightsPlaceholder`), `app/build.gradle.kts`
- Test: `feature/insights/src/test/kotlin/id/kalupi/insights/InsightsViewModelTest.kt`

**Interfaces:**
- `InsightsViewModel(periodRepository, transactionRepository, budgetRepository, clock)` exposing `state: InsightsState(snapshot, insights: List<Insight>, incomeVsExpense, debtOverTime)`.
- Charts: a Compose `Canvas` bar chart (income vs expense) and line chart (debt over time) - no charting dependency; Kanto Warm tokens; each chart has a text alternative.

**Behaviour:** the screen shows spendable over the period, income vs expense, debt over time, and
the fired recommendations; each recommendation expands to its figures and assumptions; empty and
single-point states render; the AI advisor card (from the AI plan) sits above the rules list.

**Tests:** the ViewModel maps the loaded data to the three sections; an empty period is an empty state, not a crash; the rules list is ordered by the SPEC rule order.

### Task 9: Close

- Whole-branch review, emulator pass (listener permission screen, quarantine review, Insights with a seeded database), merge.
- Update the SPEC/README only if a screen label changed.

---

## What this plan does not do

- No SMS parsing, no OCR, no accessibility-service scraping: notification listener only.
- No bank API integrations: parsers are seeded from notification text.
- No AI in the rules: the rules are deterministic; the AI advisor is a separate card (the AI plan).
- No charting library, no new dependency for the listener or the insights.
