# Kalupi Plan 1 — Foundation and Money Core

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a compiling Android project whose financial engine proves the invariant `Σ available + readyToAssign == Σ balance(every account)` under randomized event sequences, with persistence underneath it.

**Architecture:** Multi-module Clean Architecture. `core:domain` is pure Kotlin — no `android.*` imports — and owns the envelope engine, the pay schedule and the signed-balance rules. `core:database` owns Room. `core:data` maps between them. Nothing above `core:domain` is built in this plan.

**Tech Stack:** Kotlin, Jetpack Compose (theme only), Room, Hilt, DataStore, JUnit 5, kotlinx-coroutines-test, Detekt, GitHub Actions.

**Spec:** `docs/product/SPEC.md` — read §7 before starting any task. This plan implements milestones M0, M1 and M2 of §15 and nothing else.

**Scope:** Plans 2–4 cover capture and budgets (M3–M5), debt, goals, import and the listener (M6–M9), then insights, backup and polish (M10–M12). This plan ends when the app launches to a themed placeholder screen and `:core:domain:test` proves the invariant.

## Global Constraints

- **Money is `Long` centavos.** No `Double` or `Float` in any money path. Detekt fails the build on `Double` in `core:model` and `core:domain`.
- **Rounding is `HALF_UP` at every division.** Phase 1 divides in exactly two places: goal pacing (`remaining / periodsRemaining`) and effective-rate derivation. `Money.div(Int)` is the only division operator and it rounds.
- **Account balances are signed.** Assets are positive, `CREDIT_LINE` accounts are negative when money is owed.
- **`Transaction.amount` is always positive.** Polarity comes only from `TransactionKind`. No signed amounts stored.
- **`core:domain` must not import `android.*`.** Enforced by the module having no Android plugin, so the build fails rather than a reviewer noticing.
- **Nothing financial is cached in a column.** Balances, availability and `readyToAssign` are derived in every read.
- **No `INTERNET` permission.** It is not added in this plan and must not be added later without revisiting spec decision 10.
- **Version numbers are not decided here.** Verify Kotlin, AGP, Gradle, Compose BOM, Room, Hilt and Detekt against official docs at Task 1, per spec §18, and pin them in `gradle/libs.versions.toml`.
- Test commands below use `.\gradlew.bat` (Windows). Substitute `./gradlew` elsewhere.
- Commit at the end of every task. Conventional commits: `feat:`, `test:`, `chore:`, `refactor:`.

## Review Focus

The five inputs most likely to bite a real user, each of which the spec implies but no single task's happy-path test covers. Each is pinned to a test in the task that owns the code.

1. **A payday landing on a weekend or on the 30th in February** — a user paid on the 30th must get a period starting the preceding Friday in February, not the 1st of March. *(Task 6)*
2. **A transaction dated inside an already-closed period** — will happen the first time a mistyped amount is corrected, and every later period's availability must change accordingly. *(Task 8)*
3. **Assigning more than `readyToAssign` holds** — must be allowed and surfaced, never silently rejected or clamped. *(Task 7)*
4. **A credit-line account going more negative** — a card purchase must read as debt, not as a failed validation. *(Task 4)*
5. **An envelope with spending but no assignment** — must go negative, not clamp to zero. *(Task 7)*

---

### Task 1: Project skeleton, build-logic and CI

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`
- Create: `build-logic/settings.gradle.kts`, `build-logic/convention/build.gradle.kts`
- Create: `build-logic/convention/src/main/kotlin/` — `KalupiKotlinLibraryPlugin.kt`, `KalupiAndroidLibraryPlugin.kt`, `KalupiAndroidFeaturePlugin.kt`
- Create: `core/common/build.gradle.kts`, `core/model/build.gradle.kts`, `core/domain/build.gradle.kts`, `core/data/build.gradle.kts`, `core/database/build.gradle.kts`, `core/designsystem/build.gradle.kts`, `app/build.gradle.kts`
- Create: `.github/workflows/ci.yml`, `.gitignore`, `detekt.yml`
- Test: `core/common/src/test/kotlin/StartupTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces: three convention plugins — `kalupi.kotlin.library` (pure JVM Kotlin), `kalupi.android.library` (Android lib + Hilt + Compose), `kalupi.feature` (Android lib + navigation). Every later module applies one of them instead of hand-writing config.

- [ ] **Step 1: Verify the current toolchain**

Check official sources per spec §18: Kotlin, AGP, Gradle, Compose BOM, Room, Hilt, Detekt. Record the resolved versions and their compatibility constraints in `docs/engineering/DEPENDENCY_REGISTER.md` before writing any build file.

- [ ] **Step 2: Write the failing test**

`core/common/src/test/kotlin/StartupTest.kt`

```kotlin
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StartupTest {
    @Test fun `project compiles and runs tests`() = assertTrue(true)
}
```

- [ ] **Step 3: Run it to confirm the module graph is incomplete**

Run: `.\gradlew.bat :core:common:test`
Expected: FAIL — `Project 'core:common' not found` or a Gradle configuration error.

- [ ] **Step 4: Write the build files**

Root `settings.gradle.kts` includes `build-logic`, the seven modules listed above, and `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`. Pin every version in `libs.versions.toml` from Step 1. Register `detekt` with a rule failing on `Double`/`Float` in `core:model` and `core:domain`.

`core:domain/build.gradle.kts` applies `kalupi.kotlin.library` only — no Android plugin, which is what enforces the purity constraint.

- [ ] **Step 5: Run the test to confirm it passes**

Run: `.\gradlew.bat :core:common:test`
Expected: PASS, 1 test.

- [ ] **Step 6: Add CI**

`.github/workflows/ci.yml` runs `.\gradlew.bat assembleDebug test detekt` on push and pull request.

- [ ] **Step 7: Commit**

```bash
git init
git add .
git commit -m "chore: project skeleton, convention plugins, CI"
```

---

### Task 2: `Money`

**Files:**
- Create: `core/model/src/main/kotlin/id/kalupi/model/Money.kt`
- Create: `core/model/src/main/kotlin/id/kalupi/model/MoneyFormatter.kt`
- Test: `core/model/src/test/kotlin/id/kalupi/model/MoneyTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces: `@JvmInline value class Money(val centavos: Long)` with `Money.ofCentavos(Long)`, `Money.ofPesos(Long)`, `Money.parse(String)`, `plus`, `minus`, `unaryMinus`, `times(Int)`, `div(Int): Money` (HALF_UP), `Comparable<Money>`, `Money.ZERO`, `isNegative()`, `isZero()`. `MoneyFormatter.format(Money): String`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `parse strips currency symbol and thousands separators`() {
    assertEquals(124050L, Money.parse("₱1,240.50").centavos)
}
@Test fun `parse rejects three decimal places`() {
    assertThrows<IllegalArgumentException> { Money.parse("1,240.501") }
}
@Test fun `parse accepts whole pesos without separator`() {
    assertEquals(50000L, Money.parse("500").centavos)
}
@Test fun `addition and subtraction are exact`() {
    assertEquals(Money.ofCentavos(30), Money.ofCentavos(10) + Money.ofCentavos(20))
    assertEquals(Money.ofCentavos(999999999999), Money.ofCentavos(1000000000000) - Money.ofCentavos(1))
}
@Test fun `division rounds half up`() {
    assertEquals(Money.ofCentavos(333), Money.ofCentavos(1000).div(3))
    assertEquals(Money.ofCentavos(334), Money.ofCentavos(1001).div(3))
}
@Test fun `formatting uses peso symbol and two decimals`() {
    assertEquals("₱1,240.00", MoneyFormatter.format(Money.ofCentavos(124000)))
    assertEquals("₱0.05", MoneyFormatter.format(Money.ofCentavos(5)))
    assertEquals("-₱1,240.00", MoneyFormatter.format(Money.ofCentavos(-124000)))
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:model:test --tests "*MoneyTest*"`
Expected: FAIL — `Unresolved reference: Money`.

- [ ] **Step 3: Implement `Money` and `MoneyFormatter`**

`parse` works on the string, never through `Double`: strip `₱`, spaces and commas, split on `.`, reject more than two decimal digits, left-pad the fraction to two, then `Long.parseLong`. Formatting is manual (`₱` + grouped integer part + `.` + two digits) rather than `NumberFormat`, so output is identical on every JVM and the assertions above are stable.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:model:test --tests "*MoneyTest*"`
Expected: PASS, 6 tests.

- [ ] **Step 5: Commit**

```bash
git add core/model
git commit -m "feat: Money value class over Long centavos"
```

---

### Task 3: Account types, transaction kinds, and polarity

**Files:**
- Create: `core/model/src/main/kotlin/id/kalupi/model/TransactionKind.kt`
- Create: `core/model/src/main/kotlin/id/kalupi/model/AccountType.kt`
- Create: `core/model/src/main/kotlin/id/kalupi/model/SignRules.kt`
- Test: `core/model/src/test/kotlin/id/kalupi/model/SignRulesTest.kt`

**Interfaces:**
- Consumes: `Money`.
- Produces: `enum class AccountType { CASH, EWALLET, BANK, CREDIT_LINE }` with `isCreditLine: Boolean`; `enum class TransactionKind { EXPENSE, INCOME, REFUND, TRANSFER_OUT, TRANSFER_IN, DEBT_PAYMENT, LOAN_PROCEEDS, ADJUSTMENT_INCREASE, ADJUSTMENT_DECREASE }`; `SignRules.direction(kind): Int` returning `+1` or `-1`; `SignRules.delta(accountType, kind, amount): Money` returning the signed balance effect; `SignRules.validate(accountType, kind): Result<Unit>`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `expense decreases any account including a credit line`() {
    assertEquals(-1, SignRules.direction(TransactionKind.EXPENSE))
    assertEquals(Money.ofCentavos(-1000), SignRules.delta(AccountType.CREDIT_LINE, TransactionKind.EXPENSE, Money.ofCentavos(1000)))
}
@Test fun `transfer legs oppose each other regardless of account type`() {
    assertEquals(Money.ofCentavos(-500), SignRules.delta(AccountType.BANK, TransactionKind.TRANSFER_OUT, Money.ofCentavos(500)))
    assertEquals(Money.ofCentavos(500), SignRules.delta(AccountType.CREDIT_LINE, TransactionKind.TRANSFER_IN, Money.ofCentavos(500)))
}
@Test fun `income on a credit line is rejected`() {
    assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.INCOME).isFailure)
}
@Test fun `debt payment on a credit line is rejected in favour of a transfer`() {
    assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.DEBT_PAYMENT).isFailure)
}
@Test fun `card expense is valid`() {
    assertTrue(SignRules.validate(AccountType.CREDIT_LINE, TransactionKind.EXPENSE).isSuccess)
}
@Test fun `every kind has exactly one direction`() {
    TransactionKind.entries.forEach { assertTrue(SignRules.direction(it) in listOf(-1, 1) || it.name.startsWith("ADJUSTMENT")) }
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:model:test --tests "*SignRulesTest*"`
Expected: FAIL — `Unresolved reference: SignRules`.

- [ ] **Step 3: Implement the rules**

Polarity does **not** depend on `AccountType` — that is the simplification this task exists to lock in. `EXPENSE`, `TRANSFER_OUT`, `DEBT_PAYMENT`, `ADJUSTMENT_DECREASE` are `-1`; `INCOME`, `REFUND`, `TRANSFER_IN`, `LOAN_PROCEEDS`, `ADJUSTMENT_INCREASE` are `+1`. `AccountType` is used only by `validate`, which rejects `INCOME` and `LOAN_PROCEEDS` on a credit line and `DEBT_PAYMENT` on a credit line.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:model:test --tests "*SignRulesTest*"`
Expected: PASS, 6 tests.

- [ ] **Step 5: Commit**

```bash
git add core/model
git commit -m "feat: transaction kinds with derived polarity and validation"
```

---

### Task 4: Entities

**Files:**
- Create: `core/model/src/main/kotlin/id/kalupi/model/Entities.kt`
- Test: `core/model/src/test/kotlin/id/kalupi/model/EntitiesTest.kt`

**Interfaces:**
- Consumes: `Money`, `AccountType`, `TransactionKind`.
- Produces: `Account(id, name, type, openingBalance, debtId?, archived)`, `Transaction(id, accountId, kind, amount, date, categoryId?, transferGroupId?, payee, note?, createdAt)`, `Category(id, name, envelopeType, group, rolloverEnabled, archived, goalTarget?, goalDate?)`, `EnvelopeType { SPENDABLE, RESERVED, GOAL, DEBT_SERVICE, ADJUSTMENT }`, `PaySchedule(id, frequency, anchorDay1, anchorDay2?, effectiveFrom)`, `PayFrequency { SEMI_MONTHLY, MONTHLY, BIWEEKLY, WEEKLY, IRREGULAR }`, `BudgetPeriod(start, end, index)`, `Allocation(categoryId, periodId, assigned)`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `transaction amount must be positive`() {
    assertThrows<IllegalArgumentException> {
        aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofCentavos(-100))
    }
}
@Test fun `transfer requires a group id`() {
    assertThrows<IllegalArgumentException> {
        aTransaction(kind = TransactionKind.TRANSFER_OUT, transferGroupId = null)
    }
}
@Test fun `non-transfer must not carry a group id`() {
    assertThrows<IllegalArgumentException> {
        aTransaction(kind = TransactionKind.EXPENSE, transferGroupId = "g1")
    }
}
@Test fun `a goal category requires a target and a date`() {
    assertThrows<IllegalArgumentException> {
        aCategory(envelopeType = EnvelopeType.GOAL, goalTarget = null, goalDate = null)
    }
}
@Test fun `credit line account must reference its debt terms`() {
    assertThrows<IllegalArgumentException> {
        anAccount(type = AccountType.CREDIT_LINE, debtId = null)
    }
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:model:test --tests "*EntitiesTest*"`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the entities**

Validation lives in `init` blocks so the invariant cannot be constructed away. `Accounts` are the only place a signed balance lives, and it is a constructor parameter named `openingBalance` — never a mutable current balance.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:model:test --tests "*EntitiesTest*"`
Expected: PASS, 5 tests.

- [ ] **Step 5: Commit**

```bash
git add core/model
git commit -m "feat: domain entities with constructor validation"
```

---

### Task 5: `Money` arithmetic across the event table

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/ledger/Ledger.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/ledger/LedgerTest.kt`

**Interfaces:**
- Consumes: `Money`, `AccountType`, `TransactionKind`, `SignRules`, `Transaction`.
- Produces: `Ledger.balance(account: Account, transactions: List<Transaction>): Money` — filters to the account's own rows, so a mixed list cannot leak another account's deltas; `Ledger.envelopeDelta(tx: Transaction): Money?` returning `null` for kinds that do not touch an envelope; `Ledger.affectsReadyToAssign(tx: Transaction): Money`.

- [ ] **Step 1: Write the failing tests**

One test per row of spec §7.4, checking both the account effect and the envelope effect:

```kotlin
@Test fun `cash expense reduces account and envelope`() {
    val tx = aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofPesos(100), categoryId = "food")
    assertEquals(Money.ofPesos(-100), Ledger.envelopeDelta(tx))
    assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
}
@Test fun `income raises ready to assign and not an envelope`() {
    val tx = aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(5000))
    assertNull(Ledger.envelopeDelta(tx))
    assertEquals(Money.ofPesos(5000), Ledger.affectsReadyToAssign(tx))
}
@Test fun `loan proceeds are ready to assign`() {
    val tx = aTransaction(kind = TransactionKind.LOAN_PROCEEDS, amount = Money.ofPesos(50000))
    assertEquals(Money.ofPesos(50000), Ledger.affectsReadyToAssign(tx))
}
@Test fun `transfer touches neither envelope nor ready to assign`() {
    val tx = aTransaction(kind = TransactionKind.TRANSFER_OUT, amount = Money.ofPesos(600), transferGroupId = "g")
    assertNull(Ledger.envelopeDelta(tx))
    assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
}
@Test fun `refund restores the envelope`() {
    val tx = aTransaction(kind = TransactionKind.REFUND, amount = Money.ofPesos(250), categoryId = "food")
    assertEquals(Money.ofPesos(250), Ledger.envelopeDelta(tx))
}
@Test fun `adjustment does not touch ready to assign`() {
    val tx = aTransaction(kind = TransactionKind.ADJUSTMENT_INCREASE, amount = Money.ofPesos(30), categoryId = "adjust")
    assertEquals(Money.ofPesos(30), Ledger.envelopeDelta(tx))
    assertEquals(Money.ZERO, Ledger.affectsReadyToAssign(tx))
}
@Test fun `balance sums signed deltas onto the opening balance`() {
    val txs = listOf(
        aTransaction(kind = TransactionKind.INCOME, amount = Money.ofPesos(5000)),
        aTransaction(kind = TransactionKind.EXPENSE, amount = Money.ofPesos(1200)),
    )
    assertEquals(Money.ofPesos(3800), Ledger.balance(Money.ZERO, txs, AccountType.EWALLET))
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:domain:test --tests "*LedgerTest*"`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement `Ledger`**

All three functions are pure folds over the transaction list using `SignRules`. No database, no Android, no clock.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:domain:test --tests "*LedgerTest*"`
Expected: PASS, 7 tests.

- [ ] **Step 5: Commit**

```bash
git add core/domain
git commit -m "feat: ledger effects for every event kind"
```

---

### Task 6: Pay schedule and period generation

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/schedule/PayScheduleCalculator.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/schedule/PayScheduleCalculatorTest.kt`

**Interfaces:**
- Consumes: `PaySchedule`, `PayFrequency`, `BudgetPeriod`.
- Produces: `interface PayScheduleCalculator { fun periodContaining(date: LocalDate): BudgetPeriod; fun periodsBetween(from: LocalDate, to: LocalDate): List<BudgetPeriod>; fun nextPayday(after: LocalDate): LocalDate? }`, and `class DefaultPayScheduleCalculator(schedule: PaySchedule, bankingDayShift: Boolean = true) : PayScheduleCalculator`.

- [ ] **Step 1: Write the failing tests, including both Review Focus cases**

```kotlin
@Test fun `semi monthly periods start on the fifteenth and thirtieth`() {
    val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
    val p = calc.periodContaining(LocalDate.of(2026, 12, 20))
    assertEquals(LocalDate.of(2026, 12, 15), p.start)
    assertEquals(LocalDate.of(2026, 12, 29), p.end)
}
@Test fun `anchor 30 clamps to the last day of February then shifts to a banking day`() {
    val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
    val p = calc.periodContaining(LocalDate.of(2026, 2, 20))
    assertEquals(LocalDate.of(2026, 2, 13), p.start)
}
@Test fun `a saturday payday shifts to the preceding friday`() {
    // 2026-12-19 is a Saturday, so the 20th-period does not apply; use a monthly schedule anchored on the 19th
    val calc = DefaultPayScheduleCalculator(monthly(19))
    val p = calc.periodContaining(LocalDate.of(2026, 12, 25))
    assertEquals(LocalDate.of(2026, 12, 18), p.start)
}
@Test fun `periods do not overlap and leave no gap across a year`() {
    val calc = DefaultPayScheduleCalculator(semiMonthly(15, 30))
    val periods = calc.periodsBetween(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
    periods.zipWithNext().forEach { (a, b) -> assertEquals(a.end.plusDays(1), b.start) }
}
@Test fun `irregular schedule has no next payday`() {
    val calc = DefaultPayScheduleCalculator(PaySchedule(irregular()))
    assertNull(calc.nextPayday(LocalDate.of(2026, 12, 16)))
}
@Test fun `leap year february 29 is a valid anchor`() {
    val calc = DefaultPayScheduleCalculator(monthly(29))
    assertEquals(LocalDate.of(2028, 2, 29), calc.periodContaining(LocalDate.of(2028, 3, 1)).start)
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:domain:test --tests "*PaySchedule*"`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the calculator**

Algorithm per §7.6, in this order: clamp the anchor to the month's length (`min(anchorDay, lengthOfMonth)`), **then** apply the banking-day shift by walking backwards while the date is a Saturday or Sunday. Holidays are a `HolidayProvider` returning an empty set in Phase 1 — the seam exists, the table does not. `periodsBetween` generates period starts and pairs each with the day before the next start.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:domain:test --tests "*PaySchedule*"`
Expected: PASS, 6 tests.

- [ ] **Step 5: Commit**

```bash
git add core/domain
git commit -m "feat: pay schedule with month clamp and banking-day shift"
```

---

### Task 7: Envelope availability and the assignment engine

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/envelope/EnvelopeEngine.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/envelope/EnvelopeEngineTest.kt`

**Interfaces:**
- Consumes: `Money`, `Allocation`, `Category`, `Transaction`, `Ledger`, `BudgetPeriod`.
- Produces: `EnvelopeEngine.available(category: Category, allocations: List<Allocation>, transactions: List<Transaction>): Money`; `EnvelopeEngine.totalAvailable(categories, allocations, transactions): Money`; `EnvelopeEngine.safeToSpend(categories, allocations, transactions): Money`; `EnvelopeEngine.assign(current: List<Allocation>, categoryId: CategoryId, amount: Money, periodId: PeriodId, openPeriod: PeriodId): List<Allocation>` — throws `IllegalArgumentException` when `periodId != openPeriod`; `EnvelopeEngine.closePeriod(categories, allocations, transactions, nextPeriodId): List<Allocation>`.

- [ ] **Step 1: Write the failing tests, including both Review Focus cases**

```kotlin
@Test fun `available is assignments plus activity across all periods`() {
    val allocs = listOf(alloc("food", "p1", 500000), alloc("food", "p2", 300000))
    val txs = listOf(expense("food", 200000))
    assertEquals(Money.ofCentavos(600000), engine.available(food, allocs, txs))
}
@Test fun `an envelope with spending and no assignment goes negative`() {
    assertEquals(Money.ofCentavos(-200000), engine.available(food, emptyList(), listOf(expense("food", 200000))))
}
@Test fun `assigning beyond ready to assign is allowed and produces a negative remainder`() {
    val allocs = engine.assign(emptyList(), "food", Money.ofPesos(9000), p1, openPeriod = p1)
    val rta = Money.ofPesos(5000).minus(engine.totalAvailable(listOf(food), allocs, emptyList()))
    assertTrue(rta.isNegative())
    assertEquals(Money.ofPesos(-4000), rta)
}
@Test fun `safe to spend counts only spendable envelopes`() {
    val cats = listOf(category("food", SPENDABLE), category("bills", RESERVED))
    val allocs = listOf(alloc("food", "p1", 64000), alloc("bills", "p1", 260000))
    assertEquals(Money.ofCentavos(64000), engine.safeToSpend(cats, allocs, emptyList()))
}
@Test fun `close period sweeps an unspent spendable envelope into the next period as a negative assignment`() {
    val allocs = listOf(alloc("food", "p1", 100000))
    val txs = listOf(expense("food", 60000))
    val next = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
    val p2Row = next.single { it.categoryId == "food" && it.periodId == "p2" }
    assertEquals(Money.ofCentavos(-40000), p2Row.assigned)
}
@Test fun `a negative envelope carries forward without sweeping`() {
    val allocs = listOf(alloc("food", "p1", 50000))
    val txs = listOf(expense("food", 90000))
    val next = engine.closePeriod(listOf(food), allocs, txs, nextPeriodId = p2)
    assertTrue(next.none { it.periodId == "p2" && it.categoryId == "food" })
}
@Test fun `a positive adjustment envelope returns to ready to assign at close`() {
    val allocs = listOf(alloc("adjust", "p1", 30000))
    val next = engine.closePeriod(listOf(adjustment), allocs, emptyList(), nextPeriodId = p2)
    assertEquals(Money.ofCentavos(-30000), next.single { it.periodId == "p2" }.assigned)
}
@Test fun `assign rejects a period that is not open`() {
    assertThrows<IllegalArgumentException> {
        engine.assign(emptyList(), "food", Money.ofPesos(100), periodId = p2, openPeriod = p1)
    }
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:domain:test --tests "*EnvelopeEngine*"`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the engine**

`available = Σ assigned (all periods) + Σ envelopeDelta (all transactions)`. Sweeping is expressed as a negative `Allocation` in the new period rather than a separate ledger concept — which is why `readyToAssign` needs no explicit update at close: it is derived as `netCashable − totalAvailable`, so reducing availability raises it automatically.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:domain:test --tests "*EnvelopeEngine*"`
Expected: PASS, 6 tests.

- [ ] **Step 5: Commit**

```bash
git add core/domain
git commit -m "feat: envelope availability, assignment, and period close"
```

---

### Task 8: The invariant, proven

**Files:**
- Create: `core/domain/src/main/kotlin/id/kalupi/domain/invariant/Invariant.kt`
- Test: `core/domain/src/test/kotlin/id/kalupi/domain/invariant/InvariantPropertyTest.kt`

**Interfaces:**
- Consumes: everything from Tasks 2–7.
- Produces: `Invariant.netCashable(accounts: List<Account>, transactions: List<Transaction>): Money`; `Invariant.check(accounts, categories, allocations, transactions): InvariantResult` where `InvariantResult` is either `Holds(left: Money, right: Money)` or `Violated(left: Money, right: Money, delta: Money)`.

- [ ] **Step 1: Write the failing property test**

```kotlin
@Test fun `invariant holds across ten thousand random event sequences`() {
    val random = Random(20261216)
    repeat(10_000) {
        val world = randomWorld(random)          // random accounts incl. a credit line, categories, periods
        val events = world.randomEvents(random, count = random.nextInt(1, 40))
        val result = Invariant.check(world.apply(events))
        assertTrue(result is InvariantResult.Holds, "violated by ${result}")
    }
}

@Test fun `a transaction dated inside a closed period updates later availability`() {
    val world = worldWithClosedPeriod()
    val before = world.engine.available(world.food, world.allocs, world.txs)
    val after = world.withExpense("food", Money.ofPesos(100), date = world.p1.start.plusDays(1))
    assertEquals(before.minus(Money.ofPesos(100)), after.engine.available(world.food, after.allocs, after.txs))
}

@Test fun `over assignment keeps the invariant and reports a negative remainder`() {
    val world = worldWithCash(Money.ofPesos(5000))
    val assigned = world.assign("food", Money.ofPesos(9000))
    val result = Invariant.check(assigned)
    assertTrue(result is InvariantResult.Holds)
    assertTrue(Invariant.readyToAssign(assigned).isNegative())
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:domain:test --tests "*InvariantPropertyTest*"`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the invariant check and the random world generator**

`randomWorld` must include a `CREDIT_LINE` account alongside cash, and must generate transfers as paired legs sharing a `transferGroupId`, because an unpaired transfer is the most likely way to accidentally break the equation while testing.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:domain:test --tests "*InvariantPropertyTest*"`
Expected: PASS, 3 tests, 10,000 iterations under 5 seconds.

- [ ] **Step 5: Commit**

```bash
git add core/domain
git commit -m "test: prove the invariant under randomized event sequences"
```

---

### Task 9: Room schema and DAOs

**Files:**
- Create: `core/database/src/main/kotlin/id/kalupi/database/KalupiDatabase.kt`
- Create: `core/database/src/main/kotlin/id/kalupi/database/entity/*.kt` — `AccountEntity`, `TransactionEntity`, `CategoryEntity`, `PayScheduleEntity`, `BudgetPeriodEntity`, `AllocationEntity`
- Create: `core/database/src/main/kotlin/id/kalupi/database/dao/*.kt`
- Test: `core/database/src/androidTest/kotlin/id/kalupi/database/DaoTest.kt`

**Interfaces:**
- Consumes: `core:model` types for mapping.
- Produces: `KalupiDatabase` with version 1 and `exportSchema = true`; DAOs exposing `balances(): List<AccountBalance>` (a single `SUM(direction × amount) + opening` query), `transactionsFor(categoryId, from, to)`, `allocationsUpTo(periodId)`.

- [ ] **Step 1: Write the failing instrumented test**

```kotlin
@Test fun `balance query sums signed deltas onto the opening balance`() = runTest {
    db.accountDao().insert(accountEntity("gcash", opening = 0))
    db.transactionDao().insertAll(
        txn("gcash", "INCOME", 500000), txn("gcash", "EXPENSE", 120000))
    assertEquals(380000L, db.accountDao().balances().single().centavos)
}
@Test fun `a credit line balance reads negative when money is owed`() = runTest {
    db.accountDao().insert(accountEntity("card", type = "CREDIT_LINE", opening = 0))
    db.transactionDao().insert(txn("card", "EXPENSE", 100000))
    assertEquals(-100000L, db.accountDao().balances().single().centavos)
}
@Test fun `balance query is indexed on date and account`() = runTest {
    // assert the generated query plan uses idx_txn_accountId via EXPLAIN QUERY PLAN
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:database:connectedAndroidTest`
Expected: FAIL — no such class.

- [ ] **Step 3: Implement the schema**

Tables per spec §8. Indices on `txn(accountId)`, `txn(categoryId)`, `txn(date)`. `amountCentavos` is `NOT NULL CHECK(amountCentavos > 0)`. Dates stored as ISO-8601 `TEXT`. Enable `exportSchema` and commit the generated `/schemas/1.json`.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:database:connectedAndroidTest`
Expected: PASS, 3 tests (requires a running emulator or device).

- [ ] **Step 5: Commit**

```bash
git add core/database
git commit -m "feat: Room schema v1 with derived signed balances"
```

---

### Task 10: Repositories

**Files:**
- Create: `core/data/src/main/kotlin/id/kalupi/data/AccountRepository.kt`
- Create: `core/data/src/main/kotlin/id/kalupi/data/TransactionRepository.kt`
- Create: `core/data/src/main/kotlin/id/kalupi/data/BudgetRepository.kt`
- Create: `core/data/src/main/kotlin/id/kalupi/data/mapper/Mappers.kt`
- Test: `core/data/src/test/kotlin/id/kalupi/data/RepositoryTest.kt`

**Interfaces:**
- Consumes: DAOs, `core:domain` engine and invariant.
- Produces: `BudgetRepository.observeHome(): Flow<HomeSnapshot>` where `HomeSnapshot` carries `netCashable`, `readyToAssign`, `safeToSpend`, `nextPayday`, and `state: HomeState { NORMAL, DEFICIT, OVER_ASSIGNED }` — the three states of spec §7.10.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `home state is deficit when net cashable is negative`() = runTest {
    givenCash(5_000); givenCardDebt(20_000)
    assertEquals(HomeState.DEFICIT, repo.observeHome().first().state)
}
@Test fun `home state is over assigned when cashable is positive but the remainder is negative`() = runTest {
    givenCash(5_000); assign("food", 9_000)
    assertEquals(HomeState.OVER_ASSIGNED, repo.observeHome().first().state)
}
@Test fun `home state is normal when all three figures agree`() = runTest {
    givenCash(5_000); assign("food", 2_000)
    val home = repo.observeHome().first()
    assertEquals(HomeState.NORMAL, home.state)
    assertEquals(Money.ofPesos(3_000), home.readyToAssign)
    assertEquals(Money.ofPesos(2_000), home.safeToSpend)
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:data:test --tests "*RepositoryTest*"`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the repositories**

Mapping lives in `Mappers.kt` and is the only place `Entity` and domain types meet. `observeHome` derives every figure; nothing is stored.

- [ ] **Step 4: Run to verify pass**

Run: `.\gradlew.bat :core:data:test --tests "*RepositoryTest*"`
Expected: PASS, 3 tests.

- [ ] **Step 5: Commit**

```bash
git add core:data
git commit -m "feat: repositories exposing derived home figures and the three states"
```

---

### Task 11: Kanto Warm theme and a runnable app

**Files:**
- Create: `core/designsystem/src/main/kotlin/id/kalupi/design/Theme.kt`
- Create: `core/designsystem/src/main/kotlin/id/kalupi/design/Tokens.kt`
- Create: `app/src/main/kotlin/id/kalupi/KalupiApp.kt`
- Create: `app/src/main/kotlin/id/kalupi/PlaceholderScreen.kt`
- Create: `app/src/main/AndroidManifest.xml`
- Test: `core/designsystem/src/test/kotlin/id/kalupi/design/TokensTest.kt`

**Interfaces:**
- Consumes: `core:designsystem` tokens.
- Produces: `KalupiTheme { content }` and `KalupiTokens` — the twelve colour tokens, the type scale, the radii and the single elevation from spec §12.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun `canvas and forest match the approved spec`() {
    assertEquals(0xFFFBF7EE.toInt(), KalupiTokens.Canvas.toArgb())
    assertEquals(0xFF14251E.toInt(), KalupiTokens.Forest.toArgb())
}
@Test fun `every colour token is fully opaque`() {
    KalupiTokens.allColors().forEach { assertEquals(0xFF, it.alpha) }
}
```

- [ ] **Step 2: Run to verify failure**

Run: `.\gradlew.bat :core:designsystem:test`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the theme**

Define tokens from spec §12 exactly. `KalupiTheme` wires a `MaterialTheme` colour scheme from them and applies the Nunito type scale with tabular numerals. The placeholder screen renders the safe-to-spend hero in the forest hero card with sample figures, so the direction is visible on a device.

- [ ] **Step 4: Run the test and install the app**

Run: `.\gradlew.bat :core:designsystem:test installDebug`
Expected: PASS, then the app launches to a themed placeholder screen.

- [ ] **Step 5: Commit**

```bash
git add core/designsystem app
git commit -m "feat: Kanto Warm theme and runnable placeholder app"
```

---

## Definition of done for this plan

- `.\gradlew.bat test detekt` passes with zero warnings in `core:model` and `core:domain`.
- `.\gradlew.bat :core:domain:test` runs the 10,000-iteration invariant property test in under five seconds.
- `describe the invariant` appears in no production code — it is a test, not a runtime guard, in this plan.
- The app installs and shows the Kanto Warm hero on a device.
- `docs/engineering/DEPENDENCY_REGISTER.md` records every resolved version.

## What this plan does not do

No capture UI, no home screen, no budgets screen, no debt, no goals, no import, no listener, no insights, no backup. Those are Plans 2–4. The only UI is a placeholder that proves the theme.

Two deliberate forward references exist and are safe: `Account.debtId` points at a `Debt` entity that arrives in Plan 3, and `Windfall` arrives with the budget screens in Plan 2. Neither is read by anything in this plan, so neither can break it.

The blocked operations of spec §7.11 — debt-to-debt conversion, drawing from a term loan, budgeting a future period, splits — have no guards yet because they have no UI. Each guard ships with the screen that would otherwise offer the operation.

If any task above turns out to need something not in `core:model` or `core:domain`, stop and report it rather than widening the task.
