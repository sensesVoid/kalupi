# Kalupi — Phase 1 Design Specification

**Status:** Draft for approval (revision 2)
**Date:** 2026-12-16
**Supersedes:** nothing. Resolves `docs/product/OPEN_DECISIONS.md`.
**Companion:** `PRD.md.md` (product intent), `docs/design/directions.html` (visual direction)

**Revision 2** incorporates nine findings from an independent builder review. The financial model changed materially: credit lines are now accounts rather than netted debts, which removes the netting rule entirely, and the set of blocked operations was made explicit.

---

## 1. What Phase 1 is

Kalupi is a personal finance app for Filipinos built on a zero-based envelope budget with real ledger accounts. Phase 1 is a dogfooding build: one user - the author - using it daily for three months, on a sideloaded APK, with network features opt-in (AI via BYOK, market prices), no monetization, and no Play Store presence.

Success is narrow and testable: **you stop using notes or a spreadsheet to track money.** If you still need the old system after three months, Phase 1 failed regardless of how much of it works.

## 2. Goals

- Financial correctness that is provable, not asserted — every money path is integer centavos and covered by tests.
- A single trustworthy number on Home that answers "can I afford this?"
- Zero friction to record a transaction, because that determines whether the app survives month two.
- A codebase where the financial engine is portable and the UI is disposable.

## 3. Non-goals

Real users other than the author. Multi-device or sharing. Filipino-language localization. Investment advice.

## 4. Anti-goals

- **A dashboard where two numbers can disagree.** They are terms of one equation, so they cannot.
- **Silent budget modification.** Nothing reassigns money without an explicit user action.
- **An app that requires the network to be useful.**
- **A number the app cannot explain.** Every figure is reproducible from stored data.
- **An app that lies confidently.** A supposed answer that is wrong is worse than a refusal.

## 5. Constraints

| Constraint | Consequence |
|---|---|
| Android only, sideloaded | No Play policy, no target-API deadline, no Billing, no review latency |
| No backend | All computation on device; backup is a file the user owns |
| Network only for opted-in features | `INTERNET` permission; AI (BYOK) and market prices are opt-in in settings, and the app stays fully usable offline |
| Solo builder, evenings | ~9.5 weeks; the sequence must produce something usable early |
| Room + pure-Kotlin domain | `core:domain` has no `android.*` imports; enforced by the build |
| Money is `Long` centavos | No `Double`/`Float` in any money path; enforced by Detekt |

---

## 6. Resolved decisions

| # | Decision | Choice |
|---|---|---|
| 1 | Phase 1 audience | Dogfood, author only, 3 months |
| 2 | Accounting model | Ledger accounts + zero-based envelopes, strict invariant |
| 3 | Budget cadence | User-configured pay schedule; semi-monthly 15/30 default; irregular is its own mode; windfalls modelled |
| 4 | Home hero number | Safe to spend until next payday |
| 5 | Capture | Manual + CSV weeks 1–4; notification listener weeks 5–6 |
| 6 | Credit | Credit lines are signed accounts; term loans are debts (§7.3) |
| 7 | Monetization | None. No entitlement layer |
| 8 | Platform | Android only, Room, pure-Kotlin domain and data |
| 9 | Module layout | Full PRD tree; build-logic first; only populated modules in `settings.gradle.kts` |
| 10 | Network | AI via BYOK and market prices, opt-in; owner decision 2026-12-19 |
| 11 | Charts | Hand-rolled Compose Canvas in `core:chart` |
| 12 | Backup | Encrypted SAF archive, manual trigger, atomic restore |
| 13 | Scale target | Design and test for 100k transactions |
| 14 | Navigation | Home / Activity / Plan / Insights + centre FAB |
| 15 | Onboarding | Three questions, everything else asked in context |
| 16 | Insights | Fixed rules over an immutable `FinancialSnapshot` |
| 17 | Language | English labels and figures, Taglish microcopy |
| 18 | Design direction | Kanto Warm |

---

## 7. Financial model

Normative. This is the part a builder would otherwise guess wrong.

### 7.1 Money and time

- `Money` is a value class over `Long`, in centavos. It is the only way to construct or combine money.
- One `MoneyFormatter`: `en-PH`, `₱`, two decimals, grouping. Formatting is presentation and never round-trips.
- Dates are `LocalDate` in `Asia/Manila`. `date` is when a transaction occurred; `createdAt` is when it was recorded.
- Rounding is `HALF_UP` at every division. Phase 1 divides in exactly two places: goal pacing (§7.8) and effective-rate derivation (§7.9). Nothing else divides, so nothing else rounds.
- **No split transactions in Phase 1.** One category per transaction. Splits are deferred, and the schema does not pretend otherwise.

### 7.2 The invariant

Every account carries a **signed** balance. Asset accounts are positive; credit-line accounts are negative when you owe. There is one kind of account and one sum.

```
netCashable = Σ balance(every account)          // signed, so credit lines subtract naturally
Σ available(open period) + readyToAssign == netCashable
```

The right-hand side is "money you actually control." The left-hand side is "every peso, with a job." Because both sides are one equation, no two numbers on any screen can disagree — that is a structural property, not a policy.

Two scope rules make the equation well-formed:

- **Σ available is evaluated for the currently open period**, never as a sum across periods (`available(p1) + available(p2)` is meaningless). `available(open)` is itself a cumulative quantity: it aggregates every allocation and every envelope effect from the first period to now. Rows in closed periods remain terms of that aggregate — that is what makes a backdated transaction flow forward instead of being frozen out.
- **Exactly one period is assignable at a time.** Budgeting for next month is out of scope in Phase 1. `EnvelopeEngine.assign()` rejects any period other than the open one, with a test.

`readyToAssign` is always derived, never stored. Asserted in debug builds after every mutation, and covered by property tests that apply random transaction sequences and assert the equality holds.

### 7.3 Accounts, credit lines, and loans

The distinction that replaces the previous "netting" rule is a single question: **can you draw money from it on demand?**

| | Credit line | Term loan |
|---|---|---|
| Example | Credit card, GCredit, Maya Credit, SPayLater, Cashalo | Salary loan, car loan, housing loan |
| Modelled as | An `Account` of type `CREDIT_LINE`, with negative balance | A `Debt` only; not an account |
| In `netCashable` | Yes, as a negative balance | No |
| Spending from it | Card expense debits the envelope and the account | Not possible in-app |
| Monthly payment | A transfer: asset account −x, credit account +x. No envelope | An expense: asset −x, `DEBT_SERVICE` envelope −x |
| Balance | Derived from its transactions | Derived: `openingBalance − Σ principal repaid` |

This yields three properties worth stating because they are counter-intuitive and a builder would otherwise get them wrong:

- **The user never budgets for a card payment.** The money left the budget when it was spent. Paying the card is a transfer between two accounts and touches no envelope.
- **The user always budgets for a loan payment.** The money leaves their cash, so it is a real expense, and the whole payment — principal included — debits the `DEBT_SERVICE` envelope. Principal is *not* booked as a liability reduction; doing so would break the equation by the principal amount.
- **`DebtPayment.principal` and `.interest` are reporting and amortisation fields only.** Neither touches the invariant.

### 7.4 Event semantics

Every mutation must satisfy §7.2. This table is exhaustive for Phase 1.

| Event | Account effect | Envelope | readyToAssign |
|---|---|---|---|
| Income received | asset + | — | + |
| Assign / unassign | — | ± | ∓ |
| Cash expense | asset − | − | — |
| Credit-line expense | credit − (more negative) | − | — |
| Refund to credit line | credit + | + | — |
| Refund to cash | asset + | + | — |
| Transfer between accounts | − / + | — | — |
| Repayment of a credit line | asset − / credit + | — | — |
| Loan payment (incl. principal) | asset − | − | — |
| Credit-line cash advance | credit − / asset + | — | — |
| Loan proceeds received | asset + | — | + (kind `LOAN_PROCEEDS`) |
| Card interest, as posted | credit − | − | — |
| Reconcile adjustment | account ± | Adjustment ± | — |
| Windfall received | asset + | — | + |

Notes that resolve specific ambiguities:

- **`LOAN_PROCEEDS` is not income.** It enters `readyToAssign` because the cash is real and must be allocatable, but it is excluded from income reporting and labelled as borrowing in the UI. Recording it as ordinary income would make the income chart lie.
- **Card interest is posted manually, not calculated.** Projections use `annualRate` and are labelled estimates. The posted transaction is what touches the balance, so interest is never counted twice. There is no scheduler and no auto-posting path in Phase 1.
- **A reconcile of a credit line is the same shape as any reconcile** — the delta hits the Adjustment envelope — because credit lines are accounts. No separate event exists.
- **Windfall proceeds are ordinary income.** A windfall is an event with an allocation prompt, not new accounting.

### 7.5 Envelopes

| Type | In safe-to-spend | Rollover | At close if positive |
|---|---|---|---|
| `SPENDABLE` | Yes | Optional | Returns to `readyToAssign` unless rollover is on |
| `RESERVED` | No | Always | Carries forward |
| `GOAL` | No | Always | Carries forward |
| `DEBT_SERVICE` | No | Always | Carries forward |
| `ADJUSTMENT` | No | Never | **Returns to `readyToAssign`** |

Negative balances of any type always carry forward.

**Safe to spend** is exactly the sum of `SPENDABLE` envelopes. It needs no separate calculation, which is why it cannot contradict the budget.

**Overspend** leaves an envelope negative. That negative is already inside Σ available, so it reduces safe-to-spend immediately and honestly; `netCashable` is untouched. *(Revision 2 corrects an earlier phrasing that implied the negative was deducted from `netCashable` a second time.)* The UI offers to cover it from another envelope or adjust the assignment. Unresolved at close, it carries forward visibly and is never absorbed silently.

**A negative Adjustment balance is a loss the user must cover.** It is not spendable, so it does not reduce the hero number directly — but it drives `readyToAssign` negative, which raises the over-assigned state in §7.10 rather than quietly inflating what the user thinks they can spend.

**Archiving with money is blocked.** An account or category cannot be archived while its balance is non-zero; the flow offers a sweep to `readyToAssign` or another envelope first. An account with transactions cannot be deleted, only archived. These are domain guards with tests, not UI conventions.

### 7.6 Pay schedules and periods

| Frequency | Period generation | Notes |
|---|---|---|
| `SEMI_MONTHLY` | Anchor days, default 15 and 30 | The Philippine standard |
| `MONTHLY` | One anchor day | |
| `BIWEEKLY` | Every 14 days from an anchor | |
| `WEEKLY` | Every 7 days from an anchor | |
| `IRREGULAR` | No prediction; a period opens when income arrives | First-class mode, own UI treatment |

- An anchor day past the end of a short month **clamps to that month's last day** — the 30th becomes February 28th or 29th — *then* the banking-day rule applies.
- When an anchor lands on a weekend or holiday, the period starts on the **preceding banking day**, since that is when PH banks credit. Configurable.
- Periods are computed on demand. A period row is persisted when closed, for reporting only; **nothing is frozen.** A transaction may be dated inside a closed period, and doing so recomputes every affected carry-forward lazily because carry is derived rather than stored (§8).
- **Irregular mode has no known end date.** Home shows `₱X left` with a trailing 30-day average and an estimated runway, and never claims to know the next payday.

### 7.7 Windfalls

A `Windfall` is an expected amount with a date and a name: 13th month, bonus, backpay. It arrives as ordinary income into `readyToAssign`, flagged so the UI offers an allocation plan — a bulk assign, still requiring confirmation. No special accounting, no auto-assignment. The app should prompt for one in December specifically.

### 7.8 Goals are envelopes

A `Goal` is a `GOAL` envelope with `targetAmount`, `targetDate`, and optional `linkedAccount`. No separate goal maths, no separate ledger.

`requiredPerPeriod = (target − available) / periodsRemaining`, recomputed each period. Projection is linear: `completion = today + ceil(remaining / currentRate) × periodLength`. No compounding, no expected returns. A goal that cannot complete by its target date is flagged plainly rather than silently extended. In irregular mode, `requiredPerPeriod` uses the trailing 30-day contribution rate instead of period length.

### 7.9 Debt

**Credit lines** are accounts (§7.3). Their terms — `annualRate`, `minimumPayment`, `dueDay` — live on a linked `Debt` row with `isCreditLine = true`. Balance derives from the account.

**Term loans** are `Debt` rows with `openingBalance`, `annualRate`, `termPeriods`, `fixedPayment`, `dueDay`.

When a retailer advertises 0% but prices it into the item, the app derives the effective rate from `principal` and `fixedPayment` and displays that rather than echoing the marketed figure. If the inputs are insufficient, the app says so — it does not invent a rate, per PRD §5.5.

Snowball and avalanche comparison are Phase 2. Phase 1 shows each debt's projection individually, including a minimum-only projection that states both the time to clear and the total interest.

### 7.10 The three Home states

The hero number is not always safe-to-spend, because two situations make it meaningless and one of them is common.

| State | Condition | Home shows |
|---|---|---|
| **Normal** | `netCashable ≥ 0`, `readyToAssign ≥ 0` | Safe to spend and its payday |
| **Deficit** | `netCashable < 0` | "You're ₱X behind" with cards and loans listed, and one action: create a payoff envelope |
| **Over-assigned** | `netCashable ≥ 0`, `readyToAssign < 0` | "You've assigned ₱X more than you have" in `danger`, and what to unassign |

The deficit state is the correct first message for someone whose cards exceed their cash, which is a common onboarding position — ₱5,000 of cash against ₱20,000 of card balance. The app tells them so on day one rather than inventing a hero number that hides it.

### 7.11 Operations deliberately not supported

Refusing an operation is cheaper than modelling it wrong, and the invariant must have exactly one reading. Blocked in Phase 1, with the UI explaining why:

- **Debt-to-debt conversion** — a card balance converted to an installment plan, or a purchase booked directly as an installment. The two sides of the conversion would land in different parts of the equation.
- **Drawing from a term loan.** Loans are obligations you service, not credit you can spend.
- **Budgeting for a future period.**
- **Split transactions.**
- **Off-budget accounts.** The `onBudget` flag is removed rather than left as a setting that breaks the equation. If it returns, it returns with boundary events.

---

## 8. Data model

| Entity | Key fields | Constraints |
|---|---|---|
| `Account` | id, name, type, openingBalance, debtId?, archived | `type ∈ {CASH, EWALLET, BANK, CREDIT_LINE}`. Balance is signed and derived: `openingBalance + Σ signed transaction effects`. Never a mutable column |
| `Transaction` | id, accountId, kind, amount, date, categoryId?, payee, note, transferGroupId?, createdAt | `amount` always positive. `kind ∈ {EXPENSE, INCOME, TRANSFER_OUT, TRANSFER_IN, REFUND, DEBT_PAYMENT, LOAN_PROCEEDS, ADJUSTMENT_INCREASE, ADJUSTMENT_DECREASE}`. Polarity comes from `direction(kind)` alone (account type is used only by `SignRules.validate` to fail closed on impossible pairs such as `INCOME` on a credit line), with tests for every kind. `categoryId` is required exactly for the envelope kinds (`EXPENSE`, `REFUND`, `DEBT_PAYMENT`, `ADJUSTMENT_INCREASE`, `ADJUSTMENT_DECREASE`) and must be null for the others (`INCOME`, `LOAN_PROCEEDS`, `TRANSFER_OUT`, `TRANSFER_IN`); `Transaction` enforces this in its `init` |
| `Category` | id, name, envelopeType, group, rolloverEnabled, archived, goalTarget?, goalDate? | `envelopeType` per §7.5. Goal targets live here, not in a separate table |
| `PaySchedule` | id, frequency, anchorDay1, anchorDay2?, effectiveFrom | One active row. `PaySchedule` validates its anchors in its `init`: `SEMI_MONTHLY` requires both `anchorDay1` and `anchorDay2` in 1..31, `MONTHLY` requires `anchorDay1` in 1..31, and `WEEKLY`/`BIWEEKLY`/`IRREGULAR` have no anchor rules (their anchor is `effectiveFrom`) |
| `Allocation` | categoryId, periodId, assigned | Keyed by `(categoryId, periodId)` — no surrogate id, so pure functions can create allocations without minting one. `available = Σ assigned + Σ activity`, derived across prior periods: sweeps at period close are folded into `assigned` as negative allocations in the opening period, so there is no separate swept subtraction (a literal `− Σ swept` would double-count them). No `carryIn` column |
| `BudgetPeriod` | id (= start date), start, end, index, closedAt | `id` is the ISO start date: periods are naturally keyed, so an `Allocation` can reference one. Persisted on close for reporting only; nothing is frozen |
| `Debt` | id, name, isCreditLine, openingBalance?, annualRate?, termPeriods?, fixedPayment?, minimumPayment?, dueDay? | `openingBalance` only for term loans; credit-line balances derive from their account |
| `DebtPayment` | id, debtId, amount, principal, interest, date, transactionId | `principal + interest == amount`. Reporting only; does not affect the invariant |
| `RecurringRule` | id, categoryId, expectedAmount, dayOfMonth, nextDue, lastSeen | Generates expectations, never transactions |
| `Windfall` | id, name, expectedAmount, expectedDate, receivedTransactionId? | |
| `RecommendationDismissal` | ruleId, periodId | Per period, not permanent |
| `MarketProduct`/`MarketPrice`/`GroceryBasket` | per PRD §5.6 | Schema reserved, unused in Phase 1 |

**Nothing financial is cached in a column.** Balances, availability, `readyToAssign`, `netCashable`, carry-forward and every projection are computed from transactions and allocations. A cached balance that drifts is the classic finance-app corruption bug and PRD §14.5 forbids non-determinism.

`carryIn` was removed in revision 2 because storing it creates a second source of truth that can disagree with history. Carry is derived by aggregating allocations and activity over all prior periods for that envelope. This is an indexed range aggregate, not a full recompute; at 100k transactions it is milliseconds. **Documented threshold:** if opening a period ever exceeds 100 ms at 100k rows, introduce per-envelope checkpoints with invalidation — not before.

---

## 9. Architecture

```
build-logic/            convention plugins
app/
core/common/            Money, Result types, date helpers, dispatchers
core/model/             Entities and value objects, no Android
core/domain/            Envelope engine, pay schedule, projections, rules. NO android.* imports
core/data/              Repository implementations, mappers
core/database/          Room entities, DAOs, migrations
core/designsystem/      Kanto Warm theme, tokens, base components
core/chart/             Canvas primitives: Bar, Line, Donut, Axis
core/security/          Passphrase KDF, archive encryption
feature/dashboard/      Home
feature/transactions/   Activity + add sheet
feature/budgets/        Plan → envelopes
feature/goals/          Plan → goals
feature/debts/          Plan → debts
feature/insights/       Insights + rules UI
feature/onboarding/
feature/settings/       Accounts, schedule, backup, import
```

Dependencies point inward only: `feature → core:domain → core:model`. `core:domain` depends on nothing but `core:model` and `core:common`. No feature touches `core:database`.

Key domain interfaces, all pure and synchronous:

```kotlin
interface EnvelopeEngine {
    val openPeriod: BudgetPeriod
    fun assign(categoryId: CategoryId, amount: Money): Money          // returns new readyToAssign; rejects non-open periods
    fun move(from: CategoryId, to: CategoryId, amount: Money)
    fun resolveOverspend(categoryId: CategoryId, from: CategoryId)
    fun sweepAndArchive(target: CategoryId): Result<Unit>
    fun closePeriod(): List<CarryForward>
}

interface PayScheduleCalculator {
    fun periodContaining(date: LocalDate): BudgetPeriod
    fun periodsBetween(from: LocalDate, to: LocalDate): List<BudgetPeriod>
    fun nextPayday(after: LocalDate): LocalDate?                       // null in IRREGULAR
}

interface SnapshotBuilder {
    fun build(): FinancialSnapshot
}
```

`FinancialSnapshot` is immutable and holds balances, envelope states, period boundaries, trailing 30-day and 3-month averages, debt minimums, and upcoming obligations. Every insight rule is `f(snapshot) -> Recommendation?` with no I/O.

**Hilt** for DI, **Room** for persistence, **DataStore** for settings, **WorkManager** only for the deferred backup schedule and the Phase 3 price refresh. No Ktor and no serialization beyond what CSV and the backup archive require.

---

## 10. Screens

**Home** — per §7.10. Hero, ledger line, a to-assign banner only when non-zero, two upcoming obligations, one insight teaser.

**Activity** — newest first, grouped by day with daily totals, keyset pagination at 50. Search and filter by date, amount, category, account, kind. Long-press to edit or delete, with undo on delete.

**Plan** — envelopes, goals and debts as three views of one model. Envelopes grouped by type with available amount and a progress bar; assign and move actions; overspend resolution. Goals with pace and projected date. Debts with balances, projections and payment logging.

**Insights** — spendable over the period, income versus expense, debt over time, plus fired recommendations. Every recommendation expands to the figures and assumptions behind it.

**Settings** — accounts, pay schedule, categories, CSV import, backup and restore, theme, about.

**Add sheet** — bottom sheet, not a screen. Amount focused with the keypad up, category chips inline, account defaulted to last used, date defaulted to today, save on the same surface. Three actions. Description optional and revealed only if typed.

---

## 11. Insight rules

Each is a pure function of `FinancialSnapshot`, each has a fixture test, and each explains its arithmetic. Confidence is a data-quality indicator: `HIGH` when the envelope has three calendar months of history, `LOW` otherwise, and `LOW` is visible on the card.

1. **Payday crunch** — spendable total is below reserved obligations due before the next payday. Both figures shown. *In irregular mode, replaced by:* **Runway warning** — spendable divided by the trailing 30-day daily average yields fewer than 7 days, while obligations are due inside that window.
2. **Category drift** — a spendable envelope's activity exceeds its **trailing three calendar months** average by more than 20% *and* by more than ₱200. Calendar months rather than periods, so the rule is comparable across cadences, survives a schedule change, and works in irregular mode without a second definition.
3. **Envelope overspend** — an envelope is negative; the card names two envelopes it could be covered from.

Phase 2 adds: minimum-payment trap, idle envelope during a bare emergency fund, duplicate recurring charge, windfall prompt. Phase 3 adds the basket delta.

---

## 12. Design system — Kanto Warm

| Token | Value | Use |
|---|---|---|
| `canvas` | `#FBF7EE` | Screen background |
| `surface` | `#FFFFFF` | Cards |
| `forest` | `#14251E` | Hero card, primary text on light |
| `ink` | `#1B2A22` | Headings |
| `inkSecondary` | `#5A655C` | Labels |
| `inkMuted` | `#8A9188` | Meta |
| `amber` | `#D6A85D` | Primary action, FAB, active accent |
| `amberDeep` | `#A8823F` | Amber text on light |
| `sage` | `#C6D9C9` | Secondary surfaces |
| `line` | `#E9E4D6` | Dividers |
| `danger` | `#B4462F` | Negative envelopes, deficit state |
| `success` | `#4C8460` | Positive progress |

- **Type:** Nunito throughout. Display 800 at −0.03em for figures and headings; body 600–700; labels 800 uppercase at 0.13em. All figures use tabular numerals so columns align and digits don't shift.
- **Shape:** radius 26 hero, 18 cards, 100 pills. Nothing below 12.
- **Elevation:** one shadow token, `0 4px 12px -6px rgba(36,49,42,0.14)`. Nothing heavier.
- **Spacing:** 4 · 8 · 12 · 16 · 20 · 24 · 32.
- **Motion:** 180 ms ease-out for sheet entry and value changes. No decorative animation.
- **Dark mode** is designed separately, not inverted. Deferred until after dogfood begins.

Non-negotiable from PRD §8.3: one radial glow on the hero is the only gradient; no glassmorphism, no decorative illustration, no icon per row, and never colour as the sole carrier of meaning — negative amounts also carry a sign and a label.

---

## 13. Capture

**CSV import** — parser with column mapping and preview, then a review screen. Deduplication matches on date within ±2 days, exact amount, and payee similarity. Imports are transactional: a failed import leaves existing data untouched, per PRD §10.3. Each batch is reversible by id.

**Notification listener** — `NotificationListenerService` with a per-app parser registry. GCash, Maya and major bank packages are seeded; unknown notifications are ignored rather than guessed at.

Parsed candidates go to a **quarantine queue**, never straight into the ledger. A review screen shows "₱248 · GRAB* · today" with confirm and edit. One tap confirms, and each confirmation teaches a payee→category mapping applied to the next occurrence.

Two constraints that are design, not polish: the permission dialog is alarming, so it gets a screen stating exactly what is read and that nothing leaves the device; and Xiaomi, OPPO, vivo and realme dominate this market and kill background services, so setup must walk the user through autostart and battery exemptions, and the app must surface "listener appears inactive" rather than failing silently.

---

## 14. Backup

An encrypted archive written through SAF to a folder the user chooses and grants once.

- Key derived from a user passphrase via PBKDF2 (≥210,000 iterations, SHA-256) or Argon2id. **Not** Android Keystore — a Keystore key does not survive a device change, which is precisely the scenario the backup exists for.
- Archive carries schema version, payload and a SHA-256 checksum; AES-GCM.
- Restore is atomic: decrypt to a temporary database, validate checksum, schema version and referential integrity, then swap. A failed restore leaves current data exactly as it was.
- Replace-only with explicit confirmation. Merge is out of scope until a second device exists.
- Passphrase setup states once and plainly that losing it loses the backup, and offers no recovery — a backstop would defeat the encryption.

---

## 15. Build sequence

| # | Milestone | Output | Est |
|---|---|---|---|
| M0 | Skeleton | Project, build-logic, seven modules, CI, Kanto Warm theme on a preview screen | 3 d |
| M1 | Money core | `Money`, envelope engine, signed-effect matrix, pay schedule including irregular, invariant property tests. No UI | 1.5 wk |
| M2 | Persistence | Room schema, DAOs, repositories, migration test, transactionality | 4 d |
| M3 | Capture | Add sheet, Activity, edit/delete/undo, accounts, categories | 1 wk |
| M4 | Budget | Plan → envelopes, assign, move, overspend resolution, period close, sweep-and-archive guards | 1 wk |
| M5 | Home | Three hero states, ledger line, obligations, to-assign banner | 3 d |
| M6 | Debt | Credit-line accounts, term loans, payment logging, projections, posted interest | 4 d |
| M7 | Goals | Goal envelopes, pace, projections | 3 d |
| M8 | Import | CSV mapping, preview, dedupe, batch reversal | 3 d |
| M9 | Listener | Service, parser registry, quarantine review, merchant learning, OEM setup | 1 wk |
| M10 | Insights | `FinancialSnapshot`, three rules, charts | 3 d |
| M11 | Backup | Passphrase KDF, encrypted archive, atomic restore | 3 d |
| M12 | Polish | Taglish microcopy, empty states, accessibility, 100k performance check | 4 d |

Total ≈ 9.5 weeks. **M0–M5 is the point at which dogfooding can begin**, running in parallel with M6 onward.

**M1 before M2, deliberately.** The financial engine is where the invariants live. Proving it with property tests before a database exists means bugs surface in the engine rather than in the wiring.

---

## 16. Testing

| Layer | What | Bar |
|---|---|---|
| Domain | Money arithmetic, signed effects, envelope engine, period generation, amortisation, projections, snapshot, rules | Every branch; property tests for the invariant under random sequences |
| Database | DAOs, migrations, transactions, referential integrity | Migration test from every prior schema version |
| Import | CSV parsing, dedupe, partial failure | Malformed files must not corrupt data |
| UI | Add sheet, assign money, period close, restore, reconcile | The five flows where a bug costs money |
| Performance | 100k generated transactions | Query < 300 ms, charts < 500 ms |

Required edge cases per PRD §14.5, plus: a payday on a weekend, a payday on a month end, an anchor of 30 in February, a transaction edited inside a closed period, cross-payment-cycle buckets, over-assignment, negative `netCashable` at onboarding, and reconciling a credit line.

No fabricated results. A milestone is complete when its tests pass and a human has seen the flow work.

---

## 17. Deferred, explicitly

Market Watch UI beyond the reserved schema, investment readiness, sync, snowball/avalanche, multi-currency, Filipino localization, dark mode, tablet layouts, recurring auto-posting, CSV export beyond the backup archive, Play compliance, monetization, split transactions, off-budget accounts, debt-to-debt conversion, budgeting future periods.

## 18. To verify before implementation

Per PRD §7, none of this is settled by the document:

- Current Kotlin, AGP, Gradle, Compose BOM, Room, Hilt and Detekt versions and their mutual compatibility.
- `NotificationListenerService` behaviour on current Android releases, and notification formats for GCash, Maya, BPI, BDO, UnionBank, CIMB, Tonik, Seabank and GoTyme.
- PBKDF2/Argon2id availability and cost on the reference device, and SAF persistence across reboots.
- Compose Canvas text measurement for the axis layer.
- Whether any Philippine government price source is licensed for redistribution, before Phase 3.

## 19. Left to the builder

Package naming, DI scoping, DAO query shape, Room type converters, animation timings beyond the motion token, empty-state copy pending the microcopy pass, and the parser registry's internal structure.

Anything not decided above and not in that list should be raised rather than assumed.
