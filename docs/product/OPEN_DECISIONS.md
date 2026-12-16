# Kalupi — Open Decisions

**Status:** Awaiting answers. Nothing here is final.
**How to answer:** replace `→` with a letter, or reply in chat with shorthand (`1A 2B 3D …`).

**Order of work:** Tier 1 decides the data model. The data model decides everything else, so answer Tier 1 first and the rest can wait until we reach that phase.

**A necessary caveat:** every technical claim below about libraries, versions, and platform policy is my current belief, not verified fact. PRD §7 requires verification against official documentation before implementation, and I'll do exactly that — the picks here are about *shape*, and each one gets re-checked before it's committed to.

---

## Tier 1 — Product identity

### Q1. Who is Phase 1 for, and what counts as success?

This decides whether Phase 1 is eight screens or thirty. A public launch drags in onboarding for strangers, Play policy work, a privacy policy, support, and device matrix testing. Dogfooding drags in almost none.

| | Option | Phase 1 becomes | Success bar |
|---|---|---|---|
| A | **Dogfood** — you, daily, 3 months | ~8 screens, no stranger-onboarding | You stop using notes/a spreadsheet |
| B | **Small cohort** — 5–20 people you can watch | + onboarding, empty states, crash reporting | 60% still recording in week 4 |
| C | **Public launch** | + legal, privacy policy, Play compliance, ASO | Retention and installs |

**My pick: A.** → 

The leading cause of death for solo app projects is building for imaginary users before using the thing yourself. Dogfooding also generates the real transaction history that Phase 2's recommendation engine needs to be calibrated against. Build it for yourself, but write the onboarding anyway (Q15) because naming every field out loud exposes the data model.

**If you pick C:** I'd argue for four weeks of dogfood first regardless. Play Store review will find the gaps you'd rather find yourself.

---

### Q2. Accounting model — the single biggest fork in this document.

PRD §5.1 asks the dashboard to display both "total available balance" and "monthly budget utilization" without saying how they reconcile. Users will see ₱5,000 available and ₱1,200 remaining and trust neither number. This decision fixes that.

| | Option | Mental model | The hero number |
|---|---|---|---|
| A | **Ledger** (Mint / Money Manager style) | Account balances are truth; budgets are reports on top | Available balance |
| B | **Envelope** (YNAB / Actual style) | Zero-based: every peso gets a job; accounts are just containers; sum of envelopes equals sum of accounts | Left to budget |
| C | **Safe-to-spend projection** | No visible envelope system; one derived number | Cash − committed bills − debt minimums − goal contributions due before next payday |

**My pick: B as the engine, C as the Home screen.** → 

Envelope is the model Filipinos already use in their heads — *"naka-budget na ang sweldo ko."* It is also the only model that answers "can I afford this?" rather than "what did I do?" But a full envelope UI is cognitive overhead for the minimum-wage and entry-level users in §4.1, so the engine stays envelope and Home shows one number: *"₱1,240 safe to spend until Friday."* Envelope detail is one tap away, which satisfies §8.5's one-action target and §5.8's explainability requirement at the same time.

**Cost:** B is the hardest of the three to get right — overspend handling, credit cards, and income timing all get subtle. It is also the only one that produces a number a user can trust.

**If you pick A:** you're building a tracker. Every planning feature (goals, debt strategy, market impact) becomes a bolt-on that doesn't feed back into spending decisions — which is the exact problem §2 says Kalupi exists to solve.

---

### Q3. Budget cadence

PRD FR-BUD-001 specifies monthly and weekly budgets. That misses the dominant Philippine cadence: **semi-monthly payroll (15th and 30th)**, which is how most salaried work in the country is paid. Many people are also paid weekly or daily.

| | Option | Answers the question |
|---|---|---|
| A | Monthly only | "How did last month go?" |
| B | Monthly + weekly (as specced) | Averages that match nobody's actual cash flow |
| C | **Per-paycheck primary**, monthly as a rollup | "How much do I have until the 30th?" |
| D | **Per-paycheck + windfall planning** (13th month, bonus, backpay) | The above, plus "where does the 13th month go?" |

**My pick: D.** → 

The 13th month is often the only real savings event in a Filipino household's year; a budgeting app that treats it as an ordinary income month is wrong about the most important month. D is only a modest amount more domain logic than C, and it's the difference between a budget people follow and a budget people abandon.

**Cost:** more complex period handling. All of it is pure domain code with excellent unit tests, which is precisely where complexity belongs. Retrofitting cadence later means migrating every budget row and every historical report.

---

### Q4. What is the hero number on Home?

| | Option | Notes |
|---|---|---|
| A | Net worth | A finance-nerd metric; meaningless to §4.1 |
| B | Available cash | True but not actionable |
| C | **Left to spend until next payday** | Actionable, trust-building |
| D | Left to budget this period | Only meaningful once a budget exists |

**My pick: C.** → 

This depends on Q2 and Q3 — it needs the envelope engine and real payday dates. It's also the number that makes the five-second-dashboard requirement in §5.1 achievable: one large figure, one sentence of context.

---

### Q5. How does money get in?

This is the retention question, and the PRD doesn't address it. Manual entry loses to apps that do less typing.

| | Option | Reality |
|---|---|---|
| A | Manual only | The default; highest abandonment |
| B | **Manual + CSV import** | Already P0 in FR-TRANS-008; zero policy risk |
| C | **+ Notification listener** — reads GCash/Maya/bank push notifications, offers "add this expense?" | Works across every bank and e-wallet with no partnership; learns merchant→category mapping over time |
| D | + SMS parsing | Powerful, but Play requires a declared core-function justification and has removed apps that abused it |
| E | + receipt OCR | High effort, low coverage for sari-sari and market buying |

**My pick: B in Phase 1, C in Phase 1.5.** → 

C is the sleeper feature for this market. It works on day one for GCash, Maya, and every banking app without asking anyone's permission, and unlike SMS it doesn't carry Play's core-function declaration burden. I would put it ahead of Market Watch in priority — it changes whether people open the app.

**Action:** I'll verify current Play policy and permission behavior for C before we commit to it.

---

### Q6. Credit cards and installment plans

| | Option | Scope |
|---|---|---|
| A | **Credit card = liability account with statement cycle; installment plans = separate debt records** | Statement date, due date, minimum due, running balance |
| B | All credit and loans = debt records only | Simpler; "how much is due this month" gets fuzzier |
| C | Defer to Phase 5 | Defers the most-asked household question |

**My pick: B for Phase 1, A for Phase 1.5.** → 

"What do I owe on the card this month and when is it due" is the most-asked question in Philippine household finance, but Phase 1 survives without billing cycles.

**Regardless of the choice, model two debt types:**
- **Revolving** — balance, rate, minimum payment
- **Installment** — principal, term, fixed monthly amount, effective rate derived

A retail "0% installment" plan is not a 0% loan; the interest is priced into the item. The PRD's §5.5 requirement to disclose assumptions rather than invent them lands exactly here.

---

### Q7. Does Kalupi need to earn money?

| | Option | Consequence |
|---|---|---|
| A | **Free, no monetization, personal forever** | No support burden, no compliance surface |
| B | Free + one-time "supporter" purchase | Covers nothing meaningful; keeps the app clean |
| C | Freemium with feature gates | Forces a server and subscription compliance |
| D | Ads | §12.3 forbids financial-behavior advertising, and ads in a finance app destroy trust |

**My pick: A or B.** → 

There is no server to pay for and the app is BYOK; a subscription would fight the product's own positioning in §12.3. Pick A if this is yours, B if you want a small gesture toward sustainability.

---

## Tier 2 — Technical forks

Decide before scaffolding, because these are expensive to reverse.

### Q8. Android-only, or keep a door open to iOS?

| | Option | Cost |
|---|---|---|
| A | **Android only; keep `domain` and `data` free of Android imports as cheap insurance** | Zero cost, keeps a seam |
| B | KMP-ready: SQLDelight instead of Room, Kotlin-only modules | Slower build now for a hypothetical |
| C | Compose Multiplatform now | Much slower build, thin ecosystem for finance UI |

**My pick: A.** → 

iOS share in the Philippines is real but you have no iOS users yet. The cheap seam — a pure-Kotlin domain and data layer — costs nothing today and is exactly where you'd fork later. Choosing Room is the thing that forecloses KMP, so this is really a Room-vs-SQLDelight decision wearing a disguise.

---

### Q9. Module layout

| | Option | Cost |
|---|---|---|
| A | Full tree from §9.3 (12+ Gradle modules day 1) | Build-config tax before anything exists to isolate |
| B | **`app` + `core:model` + `core:domain` + `core:data` + `core:designsystem`; add `feature:*` as each earns it** | Small, credible |
| C | Single `app` module with packages | Fastest start; painful split later |

**My pick: B.** → 

Convention plugins become worth their cost when a third module exists, not before. Splitting a feature module out later is a mechanical move; untangling a monolith is not.

---

### Q10. Backend

| | Option | Consequence |
|---|---|---|
| A | None, ever | Market Watch has no external data |
| B | **No app backend; prices served as one static JSON on a CDN, refreshed by a scheduled job you run** | Cheapest possible price feed |
| C | Minimal Ktor + Postgres service | Removes §9.2's PostgreSQL row only by replacing it |
| D | Full backend incl. sync | §10.4 warns against exactly this |

**My pick: B.** → 

You cannot ship a scraper that hits DTI or DA from every install — that's abuse, and it gets the app blocked. One nightly job writing one JSON file is the entire backend a price feed needs. This takes PostgreSQL off the critical path entirely, which removes a real dependency from §9.2.

---

### Q11. Charts

| | Option | Consequence |
|---|---|---|
| A | **Hand-rolled Compose Canvas for the 4-5 charts that matter** | Full design control; ~800 lines |
| B | Vico | Fast to start; stock look |
| C | Hybrid: Canvas for signature charts, library for the rest | Two systems to maintain |

**My pick: A.** → 

§8.3's hard requirement is that Kalupi must not look like a generic AI-generated dashboard, and stock chart libraries are exactly where generic comes from. Four chart types is a bounded amount of Canvas work. Vico stays the fallback if a chart gets genuinely hard — verify its current maintenance before relying on it.

---

### Q12. Backup and restore

**This is the most severe gap in the current PRD.** §12.1 promises export and deletion, but for an offline-only finance app the loss of a phone is total, permanent data loss. Nobody keeps using an app that ate their financial history.

| | Option | Consequence |
|---|---|---|
| A | Manual CSV/JSON export only | Users will not do it |
| B | **Scheduled encrypted backup to a user-chosen folder (SAF)** | Survives phone loss; no account, no server, no OAuth review |
| C | Google Drive appdata | OAuth, Play verification, more trust surface |

**My pick: B.** → 

One encrypted `.kalupi` archive written to the folder the user already syncs to their Drive is enough. Do it in Phase 1 — this is not a hardening task to defer.

---

### Q13. The 1,000,000-transaction requirement (§11.2)

Reality check: a heavy user records perhaps 3,000–6,000 transactions in a decade. 500,000 to 1,000,000 is a spec artifact.

| | Option | Consequence |
|---|---|---|
| A | Keep as specified | Drives architecture toward things no user needs |
| B | **Architect and test for 100k; synthetic-benchmark at 1M only if cheap** | Keeps performance discipline without distortion |
| C | Drop entirely | Loses a useful forcing function |

**My pick: B.** → 

Indexes plus monthly aggregates handle 100k comfortably, and that *is* the PRD's real requirement — charts must consume aggregates, not raw rows. Keeping 1M as a stretch benchmark costs nothing; letting it shape the schema costs weeks.

---

## Tier 3 — Product surface

Can wait until the design phase, but they're cheap to answer now.

### Q14. Navigation shape

| | Option | Notes |
|---|---|---|
| A | Home, Activity, Goals, Insights, More (as specced in §8.5) | Goals alone doesn't earn a tab; "More" is where features die |
| B | **Home, Activity, Plan, Insights + center FAB** | Plan holds budgets, goals, debts — everything with a target |
| C | Three tabs + drawer | Hides the primary actions |

**My pick: B.** → 

B also buys the ≤3-action quick-add target in §8.5, because the FAB is always the entry point.

---

### Q15. Onboarding depth

| | Option | Notes |
|---|---|---|
| A | Wizard: income → accounts → bills → goals → budget | Highest abandonment |
| B | **Two fields: "How much cash do you have right now?" then first expense** | Income and bills get asked when they're first needed |
| C | None | Fine for dogfood, wrong the moment anyone else opens it |

**My pick: B.** → 

§16's metric "percentage of users completing initial financial setup" is a trap. The best setup has nothing to complete. Ask for income at the first budget, and for bills when they come due.

---

### Q16. Market Watch data strategy

The module is the stated differentiator (§5.6) and the least verified part of the document.

| | Option | Notes |
|---|---|---|
| A | **Manual observations + baskets only; no external feed** | Ships honestly; answers "did my groceries get more expensive?" |
| B | **Nightly scrape of DTI e-Presyo / DA Bantay Presyo / PSA into static JSON, manual supplement** | Upside, pending legal and technical verification |
| C | Wait for a licensed API | May never arrive |
| D | Drop Market Watch | Loses the differentiator |

**My pick: B, with A as the shipping floor.** → 

The user-facing value is basket cost over time, and manual observation delivers that immediately with full honesty and zero licensing risk. Scrapers are accretion, not foundation. **Action:** I'll verify what's actually available and licensed before we commit to B.

---

### Q17. Insights engine scope

| | Option | Notes |
|---|---|---|
| A | Pluggable "insights platform" | §5.8's explainability becomes untestable |
| B | **Six to eight fixed deterministic rules, each with an explanation template** | Auditable, testable, shippable |

**My pick: B.** → 

Proposed starting rules: category overspend vs. a three-month trailing average; cash-until-payday warning; minimum-payment-only debt detection with its peso cost; idle envelope sweep suggestion; goal funded while the emergency fund is bare; possible duplicate recurring charge; basket-price delta against its budget line.

"Explainable recommendation" only means something when the list is finite.

---

### Q18. Language and tone

| | Option | Notes |
|---|---|---|
| A | English, neutral and professional | Cold for a consumer app |
| B | **English, warm and kababayan — light Taglish in microcopy** | Reads like it was made for the audience |
| C | English + Filipino localization day 1 | Real cost; Filipino finance vocabulary is already English-heavy |

**My pick: B now, C later.** → 

All strings go into `strings.xml` from the first screen either way. The win here is tone, not translation.

---

### Q19. Design direction

| | Option | Notes |
|---|---|---|
| A | Ship §8.2's forest / sage / amber palette as specced | Unvalidated |
| B | **I propose three directions with real screens side by side before committing** | Validates, as §8.2 itself asks |
| C | You already have something specific in mind | Then tell me what it is |

**My pick: B.** → 

§8.2 explicitly says these are starting tokens and not permission to use the palette without design validation. I can put the directions in a browser tab so you can react to them rather than read about them.

---

## Tier 4 — I'll just do these unless you object

- `git init`, first commit, GitHub Actions CI running `assembleDebug` plus unit tests
- A `Money` value class over `Long` centavos; no `Double` or `Float` anywhere in a money path, enforced by Detekt or lint
- Every user-facing string in `strings.xml` from the first screen
- Full test coverage on money math, period math, and debt math; no coverage target on UI
- Start `docs/engineering/DEPENDENCY_REGISTER.md`, `API_REGISTER.md`, `BUILD_LOG.md`, `ARCHITECTURE_DECISIONS.md` per §7.6 on day one

---

## After Tier 1

Answering Q1–Q7 fixes the data model. Then I will:

1. Verify the Philippine price-data sources and their licensing (Q16)
2. Verify Play policy and permission behavior for a notification listener (Q5)
3. Verify the current Android toolchain per §7 — Kotlin, AGP, Gradle, Compose, Room, Hilt, Ktor
4. Write the design document for approval
