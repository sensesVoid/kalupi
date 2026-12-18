# Kalupi Plan 3: Debt, Goals and Import (M6–M8)

> **For the implementing agent:** the tasks are ordered by dependency and each is reviewable alone.
> Read the whole task before starting. Run `.\gradlew.bat assembleDebug test detekt` before reporting done.

**Goal:** the three remaining money features of Phase 1 before Insights: debts (credit-line terms and
term loans with projections and payment logging), goals (pace and projections on GOAL envelopes),
and CSV import (mapping, preview, dedupe, batch reversal).

**Architecture:** the debt and goal maths are pure functions in `core:domain`; persistence and
transactions live in `core:data` over `core:database`; screens live in `feature/debts`,
`feature/goals` and `feature/settings` (import).

**Tech stack:** Kotlin 2.0.21, Compose (BOM 2025.11.01), Room 2.6.1, manual DI in `:app`.

**Spec:** `docs/product/SPEC.md` §7.8 (goals), §7.9 (debt), §13 (capture/import), §8 (data model).

**Standing constraints:** money is `Long` centavos; `readyToAssign` is derived; no Hilt; features never
import `core:database` in production (test-only); Kanto Warm via `MaterialTheme`; TDD for every task.

**BASE:** the merge commit of Plan 2 on `main`.

---

### Task 1: Debt schema, model and repository

**Files:**
- Modify: `core/model/src/main/kotlin/id/kalupi/model/Entities.kt`
- Create: `core/database/src/main/kotlin/id/kalupi/database/entity/DebtEntity.kt`, `DebtPaymentEntity.kt`
- Create: `core/database/src/main/kotlin/id/kalupi/database/dao/DebtDao.kt`, `DebtPaymentDao.kt`
- Modify: `core/database/src/main/kotlin/id/kalupi/database/KalupiDatabase.kt`, `KalupiDatabaseFactory.kt`
- Create: `core/data/src/main/kotlin/id/kalupi/data/DebtRepository.kt`
- Modify: `core/data/src/main/kotlin/id/kalupi/data/mapper/Mappers.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/DebtRepositoryTest.kt`, `core/database/src/test/kotlin/id/kalupi/database/MigrationTest.kt`

**Interfaces:**
- Produces: `data class Debt(id, name, isCreditLine, openingBalance: Money?, annualRate: Int?, termPeriods: Int?, fixedPayment: Money?, minimumPayment: Money?, dueDay: Int?)` with invariants: a credit line has no `openingBalance` and needs `minimumPayment` + `dueDay`; a term loan has `openingBalance`, `termPeriods`, `fixedPayment` and `dueDay`; `annualRate` is basis points (e.g. 2999 = 29.99%).
- Produces: `data class DebtPayment(id, debtId, amount: Money, principal: Money, interest: Money, date: LocalDate, transactionId: String)` requiring `principal + interest == amount`.
- Produces: `DebtDao` (`insert`, `observeAll(): Flow<List<DebtEntity>>`, `all()`, `byId(id)`, `byAccountId?` — the link is `Account.debtId`), `DebtPaymentDao` (`insert`, `observeForDebt(debtId)`, `all()`, `count()`).
- Produces: `DebtRepository(debtDao, debtPaymentDao)` with `observeDebts(): Flow<List<Debt>>`, `debts()`, `add(debt)`, `recordPayment(payment)`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `a credit line debt round-trips through the database`() = runBlocking {
    repository.add(Debt("d1", "Card", isCreditLine = true, openingBalance = null, annualRate = 2999,
        termPeriods = null, fixedPayment = null, minimumPayment = Money.ofPesos(500), dueDay = 15))
    val saved = repository.debts().single()
    assertEquals("Card", saved.name)
    assertEquals(Money.ofPesos(500), saved.minimumPayment)
}
@Test fun `a credit line without a minimum payment is rejected`() {
    assertThrows(IllegalArgumentException::class.java) {
        Debt("d1", "Card", isCreditLine = true, openingBalance = null, annualRate = null,
            termPeriods = null, fixedPayment = null, minimumPayment = null, dueDay = 15)
    }
}
@Test fun `a debt payment requires principal plus interest to equal the amount`() {
    assertThrows(IllegalArgumentException::class.java) {
        DebtPayment("p1", "d1", Money.ofPesos(100), Money.ofPesos(90), Money.ofPesos(20),
            LocalDate.of(2026, 12, 18), "txn-1")
    }
}
@Test fun `the debt tables migrate from version one`() { // MigrationTest
    val migrated = helper.createDatabase(TEST_DB, 1)
    // seed a v1 row set here if any table must survive
    migrated.close()
    val upgraded = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)
    assertEquals(0, upgraded.query("SELECT COUNT(*) FROM debt").getInt(0).let { upgraded.close(); it })
}
```

- [ ] **Step 2: Run to verify they fail** (unresolved `Debt`, `DebtRepository`, migration missing)

- [ ] **Step 3: Implement**
- Model with `init` invariants (one `require` per rule).
- Entities mirror the model, storing `Money` as `Long` and `LocalDate`/`Instant` as ISO text, as the existing entities do.
- Bump `KalupiDatabase` to version 2 and add `MIGRATION_1_2` creating both tables; register it in `KalupiDatabaseFactory`. Check whether Room schema export is configured; if not, configure `room.schemaLocation` for the migration helper in this task.
- Repository maps and delegates; no business rules.

- [ ] **Step 4: Run to verify they pass**

---

### Task 2: Debt projection engine

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/debt/DebtProjector.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/debt/DebtProjectorTest.kt`

**Interfaces:**
- Produces: `data class DebtProjection(val monthsToClear: Int, val totalInterest: Money, val effectiveRateBps: Int?)`
- Produces: `object DebtProjector`:
  - `fun project(balance: Money, annualRateBps: Int?, payment: Money): DebtProjection` — a month-by-month amortization in centavos (interest = balance × rate / 12, then payment applied), capped at 600 months; a payment that never covers the interest returns a projection flagged as unpayable (`monthsToClear = UNPAYABLE`).
  - `fun effectiveRateBps(principal: Money, termPeriods: Int, fixedPayment: Money): Int?` — binary-search the monthly rate that amortizes exactly; null when the inputs are insufficient (e.g. payment × term <= principal means 0% does not even amortize).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `a zero rate loan clears in principal over payment months`() { ... }
@Test fun `interest compounds monthly and is reported`() {
    val p = DebtProjector.project(Money.ofPesos(10_000), annualRateBps = 1200, payment = Money.ofPesos(1_000))
    assertEquals(11, p.monthsToClear) // exact value derived in the test by hand
    assertTrue(p.totalInterest > Money.ZERO)
}
@Test fun `a payment below the interest is unpayable`() {
    assertEquals(DebtProjector.UNPAYABLE, DebtProjector.project(Money.ofPesos(10_000), 1200, Money.ofPesos(50)).monthsToClear)
}
@Test fun `a marketed zero percent rate is replaced by the derived one`() {
    val derived = DebtProjector.effectiveRateBps(Money.ofPesos(10_000), termPeriods = 12, fixedPayment = Money.ofPesos(900))
    assertNotNull(derived); assertTrue(derived!! > 0)
}
@Test fun `insufficient inputs give no effective rate`() {
    assertNull(DebtProjector.effectiveRateBps(Money.ofPesos(10_000), termPeriods = 12, fixedPayment = Money.ofPesos(10)))
}
```

- [ ] **Step 2: Run to verify they fail**
- [ ] **Step 3: Implement** with `Long` maths only; the binary search is over `Int` basis points with a fixed iteration count (40), no floating point.
- [ ] **Step 4: Run to verify they pass**

---

### Task 3: Debts screen and terms

**Files:**
- Modify: `settings.gradle.kts` (include `:feature:debts`), `app/src/main/kotlin/id/kalupi/KalupiApp.kt`, `app/src/main/kotlin/id/kalupi/AppContainer.kt`
- Create: `feature/debts/src/main/kotlin/id/kalupi/debts/DebtsViewModel.kt`, `DebtsScreen.kt`
- Test: `feature/debts/src/test/kotlin/id/kalupi/debts/DebtsViewModelTest.kt`

**Interfaces:**
- Produces: `DebtsViewModel(debtRepository, accountRepository, budgetRepository)` with `state: StateFlow<DebtsUiState>` combining accounts of type CREDIT_LINE (balance from `observeBalances`), term-loan debts, and each debt's `DebtProjection` for its minimum/fixed payment.
- Produces: a Plan entry into a Debts route listing each debt: name, balance (from the account for credit lines, from `openingBalance` for term loans), and the projection line "clears in N months · ₱X interest" or "the payment does not cover the interest".
- Produces: a terms editor dialog for a credit line (annual rate, minimum payment, due day) writing through `DebtRepository.add` (upsert by id).

- [ ] **Step 1: failing tests** for the ViewModel: a credit-line account without terms appears with a "set terms" state; with terms it carries the projection; a term loan appears with its own balance.
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 4: Debt payment logging

**Files:**
- Modify: `core/data/src/main/kotlin/id/kalupi/data/DebtRepository.kt`
- Modify: `feature/debts/src/main/kotlin/id/kalupi/debts/DebtsViewModel.kt`, `DebtsScreen.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/DebtPaymentTest.kt`

**Interfaces:**
- Produces: `suspend fun DebtRepository.payCreditLine(fromAccountId, cardAccountId, debtId, amount, principal, interest, date, now): DebtPayment` inside `database.withTransaction`: one `TRANSFER_OUT`/`TRANSFER_IN` pair (the card payment) plus a `DebtPayment` row; `principal + interest == amount` holds across the row and the transfer.
- Produces: `suspend fun DebtRepository.payTermLoan(debtId, amount, principal, interest, date, now, debtServiceCategoryId): DebtPayment`: one `EXPENSE` on the asset account with the DEBT_SERVICE category plus the `DebtPayment` row, same transaction.

- [ ] **Step 1: failing tests** - a card payment writes a transfer pair and one DebtPayment row; a term payment writes an expense and one row; a mismatched split throws and writes nothing.
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 5: Goal pace engine

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/goal/GoalPace.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/goal/GoalPaceTest.kt`

**Interfaces:**
- Produces: `data class GoalPace(val requiredPerPeriod: Money, val completion: LocalDate?, val onTrack: Boolean)`
- Produces: `object GoalPace { fun of(target: Money, available: Money, targetDate: LocalDate, today: LocalDate, periodLengthDays: Int, contributionRate: Money? = null): GoalPace }`:
  - `remaining = target - available` (never below zero for pacing);
  - `periodsRemaining = max(1, days between today and targetDate / periodLengthDays)`;
  - `requiredPerPeriod = remaining / periodsRemaining` (half-up division);
  - linear projection `completion = today + ceil(remaining / rate) * periodLengthDays` where `rate` is `requiredPerPeriod` or, when given, the trailing `contributionRate` (irregular mode);
  - `onTrack = completion != null && !completion.isAfter(targetDate)`; a goal that cannot complete is reported plainly, never silently extended.

- [ ] **Step 1: failing tests**: on-track goal, behind goal (completion after target, onTrack false), already complete (remaining zero, required zero), irregular mode using the trailing rate, and a zero rate giving a null completion.
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 6: Goals screen

**Files:**
- Modify: `settings.gradle.kts` (include `:feature:goals`), `app/src/main/kotlin/id/kalupi/KalupiApp.kt`, `AppContainer.kt`
- Create: `feature/goals/src/main/kotlin/id/kalupi/goals/GoalsViewModel.kt`, `GoalsScreen.kt`
- Test: `feature/goals/src/test/kotlin/id/kalupi/goals/GoalsViewModelTest.kt`

**Interfaces:**
- Produces: `GoalsViewModel(budgetRepository, isIrregular: Boolean = false, today: () -> LocalDate)` with rows of GOAL envelopes: name, available, target, pace line ("₱X per period", "done by <date>" or "behind: <date> vs target <date>").
- Edit dialog for a goal's target and date (writes through `BudgetRepository.addCategory`, which is an upsert? verify; otherwise add an update method).
- Plan links into the Goals route.

- [ ] **Step 1: failing tests** (a goal row carries target/pace/projection; a past target date is flagged; irregular mode uses the trailing rate)
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 7: CSV parsing

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/importing/Csv.kt`, `ImportMapping.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/importing/CsvTest.kt`

**Interfaces:**
- Produces: `Csv.parse(text: String): List<List<String>>` RFC 4180: quoted fields, embedded commas/quotes/newlines, CRLF and LF.
- Produces: `AmountFormat.parse(text: String): Money?` accepting `₱1,234.56`, `1,234.56`, `1234.56`, `(123.45)` as negative, `-123.45`.
- Produces: `DateFormats.parse(text: String): LocalDate?` for `YYYY-MM-DD`, `MM/dd/yyyy`, `dd/MM/yyyy` (ambiguous formats are the mapping screen's explicit choice, not a guess).
- Produces: `data class ImportMapping(dateColumn: Int, amountColumn: Int, descriptionColumn: Int?, signRule: SignRule)` where `SignRule { AS_IS, NEGATE }`.

- [ ] **Step 1: failing tests** for quoted commas, escaped quotes, embedded newlines, `(123.45)` negative, and ambiguous dates returning null under a single format.
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 8: Import repository with dedupe and batch reversal

**Files:**
- Modify: `core/database/.../entity/TransactionEntity.kt` (+ `importBatchId: String?`), `TransactionDao.kt` (insertAll already exists; add `deleteByImportBatch(id)`, `byImportBatch(id)`), `KalupiDatabase` version 3 + `MIGRATION_2_3`
- Create: `core/data/src/main/kotlin/id/kalupi/data/ImportRepository.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/ImportRepositoryTest.kt`

**Interfaces:**
- Produces: `suspend fun ImportRepository.preview(rows: List<List<String>>, mapping: ImportMapping, accountId: String): List<ImportCandidate>` where `ImportCandidate(date, amount, payee, isDuplicate: Boolean)`; a candidate is a duplicate when an existing transaction has the same date, amount (signed by kind), and payee on that account.
- Produces: `suspend fun ImportRepository.commit(batchId: String, candidates: List<ImportCandidate>, accountId: String, categoryId: String): Int` inserting all as EXPENSE/INCOME (by sign) with `importBatchId = batchId` in one transaction, skipping duplicates.
- Produces: `suspend fun ImportRepository.reverse(batchId: String): Int` deleting that batch's rows in one transaction.

- [ ] **Step 1: failing tests** - a preview marks an exact duplicate; commit writes only new rows with the batch id; reverse deletes exactly the batch and leaves earlier rows; commit is all-or-nothing.
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 9: Import screen

**Files:**
- Create: `feature/settings/src/main/kotlin/id/kalupi/settings/ImportViewModel.kt`, `ImportScreen.kt`
- Modify: `feature/settings/src/main/kotlin/id/kalupi/settings/SettingsRoute.kt` (entry), `app/.../KalupiApp.kt` (route)
- Test: `feature/settings/src/test/kotlin/id/kalupi/settings/ImportViewModelTest.kt`

**Interfaces:**
- Produces: `ImportViewModel(importRepository, accountRepository, budgetRepository)` with `pickFile(uri)` reading via `ContentResolver` (no `INTERNET`; SAF `OpenDocument`), header detection, mapping setters, `preview`, `commit`, `reverseLast`.
- Screen: file picker, column mapping dropdowns (date/amount/description, sign rule, account, category), a preview list with duplicate rows marked and excluded, "Import N transactions", and "Undo last import".

- [ ] **Step 1: failing tests** for the ViewModel against a real in-memory DB and a fake text reader.
- [ ] **Step 2: verify fail · Step 3: implement · Step 4: verify pass**

---

### Task 10: Wiring, empty states and the Plan 3 close

- Include every new module in `settings.gradle.kts`, wire every route in `KalupiApp`, extend the Plan screen with Debts and Goals entries, and give each new screen an empty state that points at the next action.
- Whole-branch review, fixes, emulator visual pass on `kalupi34`, merge into `main`.

---

## What this plan does not do

- No snowball/avalanche comparison (§7.9: Phase 2).
- No windfall UI, no listener/notification capture, no Insights charts, no backup.
- No split transactions, no future-period budgeting.
