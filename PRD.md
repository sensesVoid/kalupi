\# KALUPI

\## Product Requirements Document (PRD)



\*\*Product:\*\* Kalupi  

\*\*Product category:\*\* Personal Finance Management \& Budget Intelligence  

\*\*Initial platform:\*\* Android  

\*\*Primary language:\*\* Kotlin  

\*\*UI framework:\*\* Jetpack Compose  

\*\*Target market:\*\* Philippines  

\*\*Document version:\*\* 1.0  

\*\*Status:\*\* Product and Engineering Specification  

\*\*Currency:\*\* Philippine Peso (PHP / ₱)



\---



\# 1. Executive Summary



\## 1.1 Product Overview



Kalupi is an intelligent, goal-driven personal finance management application designed primarily for Filipino consumers.



Its purpose is to help individuals understand, organize, manage, and improve their financial situation through expense tracking, adaptive budgeting, savings goals, debt management, market price intelligence, financial analytics, and optional AI-powered recommendations.



Unlike conventional expense trackers, Kalupi considers both the user's financial circumstances and changes in the cost of living.



The application should understand:



\- How much money the user earns.

\- Where their money goes.

\- What financial obligations they have.

\- What necessities currently cost.

\- What financial goals they want to achieve.

\- How their financial situation changes over time.



Using this information, Kalupi provides explainable recommendations and proposes adjustments to help users make informed financial decisions.



Kalupi is not an investment platform, bank, payment gateway, or financial advisory service.



It is a personal financial management and decision-support tool.



\## 1.2 Product Vision



\*\*Help Filipinos make better financial decisions through intelligent budgeting, financial awareness, and accessible technology.\*\*



\## 1.3 Core Product Philosophy



Kalupi should follow five principles:



1\. Financial clarity over unnecessary complexity.

2\. Speed and ease of use over feature density.

3\. Explainable recommendations over black-box AI.

4\. User control over automation.

5\. Financial accuracy over artificial intelligence convenience.



The application must remain useful without an AI provider, internet connection, or paid subscription.



\---



\# 2. Problem Statement



Many existing budgeting applications focus on recording transactions and displaying spending summaries.



However, tracking expenses alone does not necessarily help users improve their financial situation.



Common problems include:



\- Users do not know how much they can realistically save.

\- Budget allocations become outdated when prices increase.

\- Debt repayment competes with savings goals.

\- Users struggle to determine which expenses they can reduce.

\- Financial analytics are often too complicated for ordinary consumers.

\- Financial recommendations are not always contextual.

\- Users lack a consolidated understanding of their financial progress.



Kalupi addresses these problems by connecting financial tracking, goal management, market information, and decision-support capabilities.



\## 2.1 Primary User Goals



The application must support three primary financial objectives:



\### A. Save Money

\- Establish realistic savings targets.

\- Track savings progress.

\- Identify opportunities to reduce unnecessary expenses.

\- Calculate achievable savings allocations.

\- Forecast goal completion dates.



\### B. Pay Debts

\- Track multiple debt obligations.

\- Record interest rates and payment schedules.

\- Compare debt repayment approaches.

\- Calculate repayment projections.

\- Identify the impact of additional payments.



\### C. Become Investment-Ready

\- Understand current financial capacity.

\- Evaluate emergency fund progress.

\- Understand debt obligations.

\- Learn about investment products and associated risks.

\- Explore educational investment scenarios.



Kalupi must not execute investments or present projected returns as guaranteed outcomes.



\---



\# 3. Product Scope



\## 3.1 What Kalupi IS



\- A personal finance management application.

\- A goal-driven budgeting platform.

\- An expense and income tracker.

\- A debt management tool.

\- A financial analytics platform.

\- A Philippine market price intelligence tool.

\- An AI-assisted financial decision-support application.

\- A BYOK-compatible application.

\- An offline-first financial management tool.



\## 3.2 What Kalupi IS NOT



\- A banking application.

\- A payment gateway.

\- A brokerage or trading platform.

\- An investment execution platform.

\- A lending application.

\- A professional financial advisory service.

\- A replacement for certified financial professionals.

\- An application that guarantees investment returns.

\- An application that automatically transfers or invests money.



\---



\# 4. Target Users



\## 4.1 Primary Audience



Filipino individuals who want better control over their finances.



Typical users include:



\- Employees with fixed monthly salaries.

\- Minimum-wage and entry-level workers.

\- Freelancers with irregular income.

\- Individuals managing multiple debts.

\- Individuals building emergency funds.

\- Young professionals beginning financial planning.

\- Families managing household expenses.



\## 4.2 Secondary Audience



\- Small household budget managers.

\- Students managing limited allowances.

\- Individuals preparing for major purchases.

\- Individuals learning personal finance and investing.



\## 4.3 Localization Requirements



The application must support Philippine financial conventions.



Requirements:



\- Default currency: PHP.

\- Currency formatting: ₱25,000.00.

\- Time zone: Asia/Manila.

\- Local date formatting.

\- Philippine regional locations.

\- Filipino English terminology.

\- Optional Filipino-language localization.

\- Philippine-specific financial categories.

\- Philippine government market data integrations where available.



\---



\# 5. Core Product Modules



\## 5.1 Financial Dashboard



\*\*Priority: P0 — Critical\*\*



The dashboard is the primary landing experience.



It must provide an immediate understanding of the user's financial position without requiring navigation through multiple screens.



\### Required Information



\- Total available balance.

\- Total income.

\- Total expenses.

\- Monthly budget utilization.

\- Savings progress.

\- Debt obligations.

\- Upcoming bills.

\- Financial health indicators.

\- Important financial insights.



\### Requirements



FR-DASH-001: Display available balance.



FR-DASH-002: Display income and expenses for the selected period.



FR-DASH-003: Display budget utilization.



FR-DASH-004: Display savings and debt progress.



FR-DASH-005: Highlight important upcoming financial obligations.



FR-DASH-006: Display actionable financial insights.



FR-DASH-007: Allow users to select reporting periods.



FR-DASH-008: Support dashboard customization without compromising usability.



FR-DASH-009: Display cached information when offline.



FR-DASH-010: Avoid loading unnecessary historical transaction records when displaying dashboard summaries.



\### UX Requirement



The user must be able to understand their current financial position within approximately five seconds of opening the application.



\---



\## 5.2 Transaction Management



\*\*Priority: P0 — Critical\*\*



Users must be able to record, review, modify, categorize, and delete financial transactions.



\### Supported Transaction Types



\- Income.

\- Expense.

\- Transfer.

\- Debt payment.

\- Savings contribution.

\- Refund.

\- Adjustment.



\### Required Fields



\- Transaction identifier.

\- Amount.

\- Transaction type.

\- Category.

\- Account.

\- Transaction date.

\- Description.

\- Optional merchant.

\- Optional tags.

\- Creation timestamp.

\- Modification timestamp.



\### Functional Requirements



FR-TRANS-001: Create transactions.



FR-TRANS-002: Edit transactions.



FR-TRANS-003: Delete transactions with appropriate confirmation and undo support where possible.



FR-TRANS-004: Categorize transactions.



FR-TRANS-005: Search transactions.



FR-TRANS-006: Filter by date, amount, category, account, and transaction type.



FR-TRANS-007: Support recurring transactions.



FR-TRANS-008: Support CSV imports and exports.



FR-TRANS-009: Detect potential duplicate imports.



FR-TRANS-010: Support paginated transaction history.



FR-TRANS-011: Support bulk categorization.



FR-TRANS-012: Preserve transaction history when changing budgets.



\### Data Integrity



Financial amounts must use integer minor units (centavos) or an appropriately precise decimal representation.



Floating-point arithmetic must not be used for financial calculations.



Transfers between accounts must not be incorrectly counted as income or expenses.



\---



\## 5.3 Budget Management



\*\*Priority: P0 — Critical\*\*



Users must be able to create and manage flexible budgets.



\### Budget Categories



Suggested default categories:



\- Food and groceries.

\- Housing and rent.

\- Utilities.

\- Transportation.

\- Healthcare.

\- Education.

\- Communication.

\- Personal care.

\- Entertainment.

\- Debt payments.

\- Savings.

\- Miscellaneous.



Users must be able to create custom categories.



\### Functional Requirements



FR-BUD-001: Create monthly and weekly budgets.



FR-BUD-002: Create category-level budgets.



FR-BUD-003: Set spending limits.



FR-BUD-004: Track actual versus planned spending.



FR-BUD-005: Display remaining budget.



FR-BUD-006: Identify overspending.



FR-BUD-007: Support budget rollover as an optional setting.



FR-BUD-008: Support irregular income budgeting.



FR-BUD-009: Recommend budget adjustments.



FR-BUD-010: Maintain budget history.



\### Adaptive Budgeting



Budgets should respond to changes in:



\- Income.

\- Expenses.

\- Market prices.

\- Debt obligations.

\- Savings goals.

\- Financial deadlines.



Changes must be presented as recommendations requiring user approval.



The application must never silently modify an approved budget.



\---



\## 5.4 Goal Management Engine



\*\*Priority: P0 — Critical\*\*



Financial goals must influence budget allocation.



Goals must not function as isolated tracking widgets.



\### Supported Goals



\- Emergency fund.

\- General savings.

\- Debt-free target.

\- Major purchases.

\- Education.

\- Travel.

\- Household improvements.

\- Investment readiness.

\- Custom goals.



\### Goal Properties



\- Goal identifier.

\- Goal name.

\- Target amount.

\- Current amount.

\- Priority.

\- Target date.

\- Contribution frequency.

\- Contribution amount.

\- Linked account.

\- Goal status.



\### Functional Requirements



FR-GOAL-001: Create goals.



FR-GOAL-002: Modify goals.



FR-GOAL-003: Pause or archive goals.



FR-GOAL-004: Track progress.



FR-GOAL-005: Calculate required contributions.



FR-GOAL-006: Estimate completion dates.



FR-GOAL-007: Support multiple simultaneous goals.



FR-GOAL-008: Identify conflicting goals.



FR-GOAL-009: Recommend alternative contribution allocations.



FR-GOAL-010: Recalculate projections when financial circumstances change.



\### Goal Prioritization



The optimization engine must consider:



1\. Essential living expenses.

2\. Mandatory financial obligations.

3\. Minimum debt payments.

4\. Emergency fund requirements.

5\. User-defined financial goals.

6\. Discretionary spending.



This ordering is a default policy, not an inflexible rule.



Users must be able to customize priorities within financially responsible constraints.



\---



\## 5.5 Debt Management



\*\*Priority: P0 — Critical\*\*



\### Required Capabilities



\- Multiple debt accounts.

\- Outstanding balances.

\- Interest rates.

\- Minimum payments.

\- Payment deadlines.

\- Payment history.

\- Creditor information.

\- Debt repayment projections.



\### Repayment Strategies



Implement:



\*\*Debt Snowball\*\*



Prioritize the smallest outstanding balance.



\*\*Debt Avalanche\*\*



Prioritize the highest interest rate.



\### Functional Requirements



FR-DEBT-001: Create debt records.



FR-DEBT-002: Track outstanding balances.



FR-DEBT-003: Record payments.



FR-DEBT-004: Calculate interest estimates.



FR-DEBT-005: Compare repayment strategies.



FR-DEBT-006: Estimate debt-free dates.



FR-DEBT-007: Show the effects of additional payments.



FR-DEBT-008: Integrate debt payments into budget planning.



Interest calculations must support appropriate compounding and payment conventions. If these details are unknown, the application must request or disclose assumptions rather than inventing them.



\---



\## 5.6 Market Watch — Philippine Price Intelligence



\*\*Priority: P1 — High\*\*



This module differentiates Kalupi from conventional expense trackers.



It monitors the cost of necessities and estimates their impact on personal budgets.



\### Initial Categories



\- Rice.

\- Meat.

\- Poultry.

\- Fish.

\- Vegetables.

\- Fruits.

\- Eggs.

\- Cooking oil.

\- Sugar.

\- Milk.

\- Fuel.

\- Other household necessities.



\### Potential Data Sources



\- Department of Agriculture.

\- Philippine Statistics Authority.

\- Department of Trade and Industry.

\- Authorized retailer data integrations.

\- User-submitted observations.



Each source must be evaluated for accessibility, licensing, permitted usage, update frequency, and data quality.



\### Required Price Record



\- Product identifier.

\- Product name.

\- Category.

\- Price.

\- Unit.

\- Market or retailer.

\- Location.

\- Source.

\- Observation date.

\- Retrieval date.

\- Verification status.



\### Functional Requirements



FR-MKT-001: Display available commodity prices.



FR-MKT-002: Support regional price information.



FR-MKT-003: Display historical price movements.



FR-MKT-004: Identify significant price changes.



FR-MKT-005: Support user-defined grocery baskets.



FR-MKT-006: Estimate basket costs.



FR-MKT-007: Compare basket costs over time.



FR-MKT-008: Connect price changes to budget recommendations.



FR-MKT-009: Display source attribution.



FR-MKT-010: Display data freshness.



FR-MKT-011: Identify stale or unavailable data.



FR-MKT-012: Support manual price observations.



\### Data Integrity Requirements



National averages must not be represented as guaranteed local retail prices.



Products must have normalized units.



Comparisons must account for product specifications and measurement differences.



Every displayed market price must identify its source and observation date.



When live data is unavailable, the interface must clearly communicate that limitation.



\---



\## 5.7 Financial Analytics



\*\*Priority: P0 — Critical\*\*



Kalupi must generate meaningful financial visualizations.



\### Required Visualizations



| Visualization | Purpose |

|---|---|

| Income vs expenses | Financial balance |

| Cash flow trend | Spending and earning patterns |

| Expense distribution | Category analysis |

| Budget vs actual | Budget performance |

| Savings trajectory | Goal projections |

| Debt repayment | Debt reduction progress |

| Net worth | Overall financial position |

| Commodity price trend | Cost-of-living changes |

| Goal progress | Financial goal tracking |



\### Functional Requirements



FR-AN-001: Support daily, weekly, monthly, and yearly reports where relevant.



FR-AN-002: Aggregate historical transaction data.



FR-AN-003: Support date-range filtering.



FR-AN-004: Compare financial periods.



FR-AN-005: Display chart legends and meaningful units.



FR-AN-006: Provide accessible textual summaries.



FR-AN-007: Avoid misleading chart scales.



FR-AN-008: Export relevant reports.



\### Performance Requirement



Charts must use aggregated data rather than loading all raw transactions into the UI.



The application must remain responsive when switching between reporting periods.



\---



\## 5.8 Financial Intelligence and Recommendations



\*\*Priority: P1 — High\*\*



This module combines deterministic financial rules, statistical analysis, and optional AI.



\### Recommendation Categories



\- Budget optimization.

\- Savings opportunities.

\- Debt repayment.

\- Spending behavior.

\- Market price impact.

\- Financial goal adjustments.

\- Emergency fund planning.

\- Investment education.



\### Recommendation Structure



Every recommendation must contain:



1\. Recommendation title.

2\. Explanation.

3\. Supporting financial data.

4\. Expected impact.

5\. Assumptions.

6\. Confidence or data-quality indicator.

7\. Potential trade-offs.

8\. Suggested action.

9\. Approval or dismissal controls.



\### Example



"Your grocery expenses increased by ₱650 compared with your previous three-month average. You could review discretionary food purchases and potentially reallocate ₱250 toward your emergency fund."



The recommendation must be grounded in actual available data.



The application must not invent supporting statistics.



\---



\## 5.9 Investment Readiness and Education



\*\*Priority: P2 — Future Release\*\*



This module provides financial education and readiness assessments.



\### Features



\- Emergency fund readiness.

\- Debt burden assessment.

\- Cash flow assessment.

\- Risk tolerance education.

\- Investment terminology.

\- Product comparisons.

\- Fees and liquidity explanations.

\- Educational investment scenarios.



No trading, brokerage, custody, or investment execution functionality.



Any personalized investment recommendation functionality must undergo appropriate Philippine regulatory and legal review before release.



\---



\# 6. AI and BYOK Requirements



\## 6.1 AI Philosophy



AI must be an optional intelligence layer.



Core financial functionality must work without an AI provider.



\### Supported Provider Architecture



Implement a provider-agnostic interface that can accommodate:



\- Google Gemini.

\- OpenAI.

\- OpenRouter.

\- Local models through Ollama or compatible local inference endpoints.



Provider availability and current API compatibility must be verified during implementation.



Do not assume that every provider supports identical functionality.



\### Functional Requirements



FR-AI-001: Allow users to configure their own API credentials.



FR-AI-002: Allow provider selection.



FR-AI-003: Allow model selection based on verified provider capabilities.



FR-AI-004: Validate credentials before use when the provider supports validation.



FR-AI-005: Support configurable AI preferences.



FR-AI-006: Allow AI functionality to be disabled.



FR-AI-007: Provide deterministic fallback behavior.



FR-AI-008: Use structured outputs where supported.



FR-AI-009: Validate AI outputs before presenting recommendations.



FR-AI-010: Minimize financial information transmitted to external providers.



FR-AI-011: Provide user control over the information shared with AI.



FR-AI-012: Communicate potential provider costs.



\### AI Responsibilities



AI may:



\- Explain spending patterns.

\- Summarize financial reports.

\- Explain budget trade-offs.

\- Generate financial education.

\- Interpret market trends.

\- Help users explore hypothetical scenarios.

\- Explain deterministic recommendations.



AI must not independently:



\- Modify financial records.

\- Execute financial transactions.

\- Change approved budgets.

\- Invent financial figures.

\- Guarantee investment performance.

\- Override financial constraints.



\### Calculation Authority



The deterministic financial engine is the source of truth.



AI consumes validated financial summaries and explains results.



All numerical recommendations must be validated by the application.



\---



\# 7. Critical Engineering Requirement: Current Documentation and Dependency Verification



\*\*Priority: P0 — Mandatory engineering constraint\*\*



This requirement applies to every autonomous coding agent, developer, and implementation workflow.



\## 7.1 No Reliance on Pretrained Dependency or API Knowledge



The implementation agent must NOT assume that its pretrained knowledge contains current information about:



\- Kotlin versions.

\- Android Gradle Plugin versions.

\- Gradle versions.

\- Jetpack Compose APIs.

\- Android SDK APIs.

\- Room APIs.

\- Hilt APIs.

\- Networking libraries.

\- Charting libraries.

\- AI provider SDKs.

\- REST API endpoints.

\- Authentication mechanisms.

\- Database APIs.

\- Third-party services.

\- Deprecated functions.

\- Configuration formats.



The agent's internal knowledge may be used to identify possible technologies, but never as authoritative implementation documentation.



All external dependencies, SDKs, and APIs must be independently verified during the build.



\## 7.2 Mandatory Research-First Workflow



Before implementing any external dependency or API:



\*\*Step 1 — Identify\*\*



Identify the dependency, service, SDK, API, or integration required.



\*\*Step 2 — Discover official documentation\*\*



Locate the official documentation from its maintainer or provider.



Preferred sources:



1\. Official developer documentation.

2\. Official release notes.

3\. Official migration guides.

4\. Official GitHub repositories maintained by the provider.

5\. Official package registries.

6\. Official API specifications.



Third-party tutorials, blog posts, forum answers, and AI-generated examples are supplementary only.



\*\*Step 3 — Verify current versions\*\*



Determine:



\- Latest stable release.

\- Release date.

\- Supported Kotlin version.

\- Supported Android Gradle Plugin version.

\- Supported Gradle version.

\- Minimum Android SDK requirements.

\- Compatibility with the existing project.

\- Deprecated APIs.

\- Breaking changes.

\- Known compatibility issues.



Do not blindly install the newest version if it is incompatible with the project.



Choose the newest suitable stable version.



\*\*Step 4 — Inspect actual APIs\*\*



Inspect current documentation and examples.



Confirm:



\- Actual package names.

\- Class names.

\- Method signatures.

\- Function parameters.

\- Return types.

\- Authentication requirements.

\- Error handling.

\- Required permissions.

\- Initialization procedures.



Never invent API signatures or method names.



\*\*Step 5 — Implement a minimal proof of integration\*\*



Before building a large feature around a dependency, implement a small test integration.



Verify that it compiles and behaves as documented.



\*\*Step 6 — Validate\*\*



Run appropriate:



\- Compilation.

\- Unit tests.

\- Integration tests.

\- Runtime tests.

\- API response validation.

\- Compatibility tests.



\*\*Step 7 — Record evidence\*\*



Maintain a dependency and API verification record.



\## 7.3 Required Documentation Sources



The agent should use current official sources, including:



\- Kotlin: https://kotlinlang.org/docs/

\- Android Developers: https://developer.android.com/

\- Jetpack Compose: https://developer.android.com/develop/ui/compose

\- AndroidX releases: https://developer.android.com/jetpack/androidx/versions

\- Gradle: https://docs.gradle.org/current/userguide/userguide.html

\- PostgreSQL: https://www.postgresql.org/docs/

\- SQLite: https://www.sqlite.org/docs.html

\- Google AI: https://ai.google.dev/gemini-api/docs

\- OpenAI API: https://platform.openai.com/docs

\- OpenRouter: https://openrouter.ai/docs

\- Ollama: https://docs.ollama.com/

\- GitHub: https://github.com/



These are starting points, not an exhaustive dependency list. The agent must identify the actual documentation for every selected technology.



\## 7.4 Dependency Management Rules



\- Prefer stable releases.

\- Avoid alpha, beta, RC, snapshot, or abandoned dependencies unless explicitly justified.

\- Avoid unnecessary dependencies.

\- Check dependency maintenance activity.

\- Check known vulnerabilities.

\- Check licensing compatibility.

\- Pin resolved versions.

\- Commit dependency lockfiles where applicable.

\- Use Gradle dependency verification and checksums where appropriate.

\- Document reasons for selecting dependencies.

\- Re-evaluate dependencies when upgrading.



The agent must not introduce a dependency simply because it is familiar or convenient.



\## 7.5 API Verification Rules



For every external API integration:



\- Verify the current base URL.

\- Verify endpoint paths.

\- Verify HTTP methods.

\- Verify authentication.

\- Verify request schemas.

\- Verify response schemas.

\- Verify rate limits.

\- Verify pagination.

\- Verify error responses.

\- Verify usage restrictions.

\- Verify data licensing.

\- Verify deprecation status.



Mock responses may be used for testing, but they must not be mistaken for actual production API behavior.



If documentation cannot be accessed or verified, the agent must:



1\. Mark the integration as blocked or unverified.

2\. Avoid fabricating implementation details.

3\. Continue independent work where possible.

4\. Report what information is missing.



\## 7.6 Documentation and Verification Artifacts



Maintain:



`docs/engineering/DEPENDENCY\_REGISTER.md`



Contains:



\- Dependency name.

\- Current selected version.

\- Official source.

\- Release date.

\- Compatibility information.

\- License.

\- Reason for use.

\- Verification date.



`docs/engineering/API\_REGISTER.md`



Contains:



\- API provider.

\- Official documentation.

\- Endpoint or integration.

\- Authentication.

\- Data format.

\- Rate limits.

\- Licensing.

\- Verification status.

\- Last verification date.



`docs/engineering/BUILD\_LOG.md`



Contains:



\- Build environment.

\- Toolchain versions.

\- Build results.

\- Test results.

\- Failed integrations.

\- Resolutions.



`docs/engineering/ARCHITECTURE\_DECISIONS.md`



Contains architectural decisions, alternatives, trade-offs, and reasons.



\## 7.7 Mandatory Build Gate



A feature must not be marked complete merely because the agent generated code.



Definition of Done requires:



\- Verified current documentation.

\- Compatible dependencies.

\- Successful compilation.

\- Passing relevant automated tests.

\- Validated runtime behavior.

\- No unresolved critical errors.

\- Updated documentation.

\- No fabricated API integrations.



\*\*Core rule: The agent must build against verified current reality, not remembered examples from training data.\*\*



\---



\# 8. UI/UX Design Requirements



\*\*Priority: P0 — Critical\*\*



\## 8.1 Design Objective



Kalupi must look and behave like a professionally designed consumer finance application.



The design must prioritize:



1\. Speed.

2\. Ease of use.

3\. Clarity.

4\. Consistency.

5\. Accessibility.

6\. Trust.

7\. Visual refinement.



The design must not resemble a generic AI-generated dashboard.



\## 8.2 Design Direction



Recommended visual direction:



\*\*Modern editorial finance design with restrained natural colors.\*\*



Suggested palette:



| Token | Color | Purpose |

|---|---|---|

| Forest | #14251E | Primary brand |

| Canvas | #F5F3EC | Light background |

| Sage | #C6D9C9 | Secondary accent |

| Amber | #D6A85D | Highlights |

| Graphite | #242824 | Primary text |

| Muted | #858B85 | Secondary text |



Dark mode must be supported through a separately considered theme rather than a simple color inversion.



These are starting tokens, not permission to use the palette without design validation.



\## 8.3 Visual Design Restrictions



Avoid:



\- Generic AI dashboard templates.

\- Excessive gradients.

\- Purple neon AI aesthetics.

\- Excessive glassmorphism.

\- Unnecessary decorative illustrations.

\- Excessive rounded cards.

\- Arbitrary floating elements.

\- Excessive shadows.

\- Overcrowded dashboards.

\- Decorative charts without purpose.

\- Excessive use of icons.

\- Chatbot-first navigation.

\- Inconsistent typography.

\- Random spacing and component sizes.



Do not use visual trends simply because they are fashionable.



Every design decision must serve usability, hierarchy, accessibility, or brand identity.



\## 8.4 Professional Design Process



The agent must perform a structured design process before implementing production screens.



\### Stage A — UX Research



Identify:



\- Primary user journeys.

\- Financial tasks users perform frequently.

\- Common points of friction.

\- Information hierarchy.

\- Required user decisions.

\- Potential accessibility issues.



Use actual user research when available. Clearly distinguish research findings from design assumptions.



\### Stage B — Information Architecture



Define navigation, screen hierarchy, module relationships, and user flows.



\### Stage C — Wireframing



Create low-fidelity layouts for:



\- Onboarding.

\- Dashboard.

\- Transaction entry.

\- Transaction history.

\- Budget management.

\- Goal creation.

\- Debt management.

\- Market Watch.

\- Analytics.

\- AI assistant.

\- Settings.



\### Stage D — Design System



Establish:



\- Color tokens.

\- Typography scale.

\- Spacing scale.

\- Component sizes.

\- Elevation.

\- Iconography.

\- Input styles.

\- Navigation patterns.

\- Empty states.

\- Error states.

\- Loading states.

\- Success states.



\### Stage E — High-Fidelity Design



Create production-quality screen designs using realistic financial data.



\### Stage F — Usability Validation



Evaluate the designs against real user tasks.



Do not treat visual attractiveness as proof of usability.



\## 8.5 Speed and Ease-of-Use Requirements



The application should minimize the number of actions required for common tasks.



Priority interactions:



| User task | Target |

|---|---|

| Quick-add expense | 3 actions or fewer after launch |

| View available balance | Immediately visible on dashboard |

| View current budget | One navigation action |

| Review recent transactions | One navigation action |

| Check goal progress | One navigation action |

| Understand a recommendation | One tap to view explanation |



These are design targets, not excuses to remove necessary confirmation or validation.



\### Transaction Entry UX



Transaction entry must be optimized for speed.



Prioritize:



\- Numeric amount input.

\- Recent categories.

\- Default account.

\- Current date.

\- Quick transaction type selection.

\- Optional description.

\- Clear save action.



Do not force users to complete unnecessary fields.



\### Navigation UX



Use a small number of persistent navigation destinations.



Recommended initial structure:



1\. Home.

2\. Activity.

3\. Goals.

4\. Insights.

5\. More.



Place Market Watch, debt management, accounts, and settings within appropriate sections.



\### Accessibility



Support:



\- Readable typography.

\- Adequate contrast.

\- Screen readers.

\- Scalable text.

\- Appropriate touch targets.

\- Meaningful labels.

\- Non-color-only financial indicators.



\### UX Acceptance Criteria



\- Core functions are discoverable without tutorials.

\- Users can complete common financial tasks quickly.

\- The dashboard prioritizes important financial information.

\- No essential functionality depends on an AI chatbot.

\- Error messages explain how to recover.

\- Financial recommendations explain their reasoning.

\- Loading states do not block unrelated interactions.

\- Empty states provide clear next actions.



\---



\# 9. Technical Architecture



\## 9.1 Architectural Approach



Use modular Clean Architecture with MVVM.



The architecture must separate:



\- Presentation.

\- Domain.

\- Data.

\- Financial calculations.

\- AI integrations.

\- Market data integrations.



Avoid unnecessary microservices in the initial release.



\## 9.2 Technology Selection



The following are proposed technologies, subject to the mandatory current-documentation verification process.



| Layer | Proposed technology |

|---|---|

| Language | Kotlin |

| UI | Jetpack Compose |

| Architecture | Clean Architecture + MVVM |

| Dependency injection | Hilt |

| Local database | Room / SQLite |

| Networking | Ktor or Retrofit |

| Serialization | Kotlinx Serialization |

| Background jobs | WorkManager |

| Async operations | Coroutines + Flow |

| Preferences | DataStore |

| Charts | Vico or another verified maintained library |

| Security | Android Keystore |

| Backend, if needed | Kotlin + Ktor |

| Server database | PostgreSQL |

| Testing | JUnit and appropriate Android testing tools |



No dependency version is permanently mandated by this PRD.



The implementation agent must select compatible, currently supported stable versions during development.



\## 9.3 Proposed Project Structure



```text

kalupi/

│

├── app/

│

├── core/

│   ├── common/

│   ├── database/

│   ├── network/

│   ├── security/

│   ├── design-system/

│   └── analytics/

│

├── feature/

│   ├── dashboard/

│   ├── transactions/

│   ├── budgets/

│   ├── goals/

│   ├── debts/

│   ├── marketwatch/

│   ├── insights/

│   ├── investments/

│   └── settings/

│

├── domain/

│   ├── models/

│   ├── repositories/

│   ├── usecases/

│   └── optimization/

│

├── data/

│   ├── local/

│   ├── remote/

│   ├── market/

│   └── repositories/

│

├── ai/

│   ├── providers/

│   ├── orchestration/

│   ├── prompts/

│   ├── schemas/

│   └── privacy/

│

└── docs/

&#x20;   ├── product/

&#x20;   ├── design/

&#x20;   ├── engineering/

&#x20;   └── testing/

```



Modules must have clearly defined responsibilities and dependencies.



Avoid circular dependencies.



\---



\# 10. Offline-First and Data Management



\## 10.1 Local-First Requirements



Kalupi must support basic financial management without internet connectivity.



Core offline functionality:



\- Record transactions.

\- Review transaction history.

\- Manage budgets.

\- Manage goals.

\- Track debts.

\- View cached analytics.

\- Generate deterministic recommendations.



AI and live market updates may require external connectivity unless a compatible local model or cached dataset is available.



\## 10.2 Database Requirements



Use a relational data model.



Initial entities:



\- UserProfile.

\- Account.

\- Transaction.

\- Category.

\- Budget.

\- BudgetAllocation.

\- Goal.

\- GoalContribution.

\- Debt.

\- DebtPayment.

\- MarketProduct.

\- MarketPrice.

\- GroceryBasket.

\- Recommendation.

\- FinancialSnapshot.

\- RecurringTransaction.



Relationships and constraints must be formally documented before implementation.



\## 10.3 Data Integrity



Requirements:



\- Stable identifiers.

\- Referential integrity.

\- Database transactions.

\- Migration support.

\- Duplicate prevention.

\- Input validation.

\- Consistent monetary representation.

\- Recoverable imports.

\- Safe deletion behavior.



Never allow an incomplete import to corrupt existing financial records.



\## 10.4 Optional Synchronization



The architecture should allow optional synchronization in a future release.



Synchronization must account for:



\- Duplicate records.

\- Conflicting edits.

\- Offline changes.

\- Deletions.

\- Device changes.

\- Data ownership.

\- Encryption.



Do not implement cloud synchronization merely for architectural fashion.



\---



\# 11. Scalability and Performance



\*\*Priority: P0 — Critical\*\*



Kalupi must be engineered to support large datasets without requiring a complete architectural rewrite.



\## 11.1 Performance Requirements



Initial engineering targets:



| Operation | Target |

|---|---|

| Cold application launch | Under 2.5 seconds on reference hardware |

| Dashboard display with cached data | Under 1 second after launch |

| Quick transaction save | Under 300 ms under normal local conditions |

| Basic indexed transaction query | Under 300 ms for representative workloads |

| Chart rendering | Under 500 ms for normal aggregated datasets |

| UI interaction | Maintain approximately 60 FPS on supported reference devices |



These targets must be measured on defined hardware and realistic datasets.



They are performance goals, not guaranteed outcomes.



\## 11.2 Large Dataset Requirements



The application must be tested with:



\- 10,000 transactions.

\- 100,000 transactions.

\- 500,000 transactions.

\- 1,000,000 transactions.



Where practical, also test larger datasets to identify scaling limits.



\### Required Optimization Techniques



\- Database indexing.

\- Pagination.

\- Lazy rendering.

\- Background processing.

\- Incremental analytics.

\- Aggregated financial summaries.

\- Efficient database queries.

\- Batched imports.

\- Memory-aware processing.

\- Caching.

\- Avoiding unnecessary recompositions.



\### Charting



Charts must consume aggregated datasets.



A five-year monthly spending chart should retrieve approximately 60 monthly aggregate points rather than load every transaction.



\### Memory



Avoid loading entire transaction histories into application memory.



Use bounded data access and background processing.



\### Performance Testing



Measure:



\- Database query time.

\- Import performance.

\- Memory consumption.

\- Startup performance.

\- UI frame performance.

\- Chart rendering.

\- Battery impact.



\---



\# 12. Security and Privacy



\*\*Priority: P0 — Critical\*\*



Financial data is sensitive.



Security must be incorporated into the architecture from the beginning.



\## 12.1 Security Requirements



\- Protect sensitive local data.

\- Use Android Keystore-backed encryption where appropriate.

\- Never store API keys in plaintext.

\- Never hardcode API credentials.

\- Never commit secrets to source control.

\- Validate imported files.

\- Prevent SQL injection through parameterized queries.

\- Use secure network communication.

\- Avoid logging sensitive financial data.

\- Provide data export and deletion.

\- Minimize external data transmission.



\## 12.2 AI Privacy



Before sharing financial context with an external AI provider:



\- Minimize the information transmitted.

\- Remove unnecessary identifiers.

\- Disclose the provider.

\- Explain what data is shared.

\- Allow users to disable sharing.

\- Avoid sending raw transaction histories when summaries are sufficient.



Users must understand that BYOK does not eliminate third-party provider data processing.



\## 12.3 Privacy Philosophy



Kalupi should not sell personal financial data or monetize users through financial behavior advertising.



The user must remain in control of their financial information.



\---



\# 13. Non-Functional Requirements



| ID | Requirement | Priority |

|---|---|---|

| NFR-001 | Offline-first core functionality | Critical |

| NFR-002 | Financial calculation accuracy | Critical |

| NFR-003 | Large dataset support | Critical |

| NFR-004 | Secure data handling | Critical |

| NFR-005 | Responsive UI | Critical |

| NFR-006 | Accessible interface | High |

| NFR-007 | Modular architecture | High |

| NFR-008 | Automated test coverage | High |

| NFR-009 | Optional AI integrations | High |

| NFR-010 | Data export and recovery | High |

| NFR-011 | Localization readiness | Medium |

| NFR-012 | Optional synchronization | Future |



\---



\# 14. Testing and Quality Assurance



Testing must be integrated throughout development.



\## 14.1 Unit Testing



Test:



\- Monetary calculations.

\- Budget allocation.

\- Goal projections.

\- Debt calculations.

\- Market price comparisons.

\- Recommendation rules.

\- Date handling.

\- Currency formatting.



\## 14.2 Integration Testing



Test:



\- Database operations.

\- Repository implementations.

\- Import and export.

\- AI provider integrations.

\- Market data adapters.

\- Background synchronization where implemented.



\## 14.3 UI Testing



Test:



\- Navigation.

\- Transaction entry.

\- Budget creation.

\- Goal creation.

\- Debt management.

\- Filtering.

\- Chart interactions.

\- Error handling.

\- Accessibility.



\## 14.4 Performance Testing



Use representative large datasets and supported Android devices.



Do not claim million-record scalability without performance evidence.



\## 14.5 Financial Accuracy Testing



Include edge cases:



\- Zero income.

\- Negative cash flow.

\- Irregular income.

\- Multiple debts.

\- Missing interest rates.

\- Partial payments.

\- Refunds.

\- Duplicate imports.

\- Budget changes.

\- Price changes.

\- Multiple simultaneous goals.

\- Date and month boundaries.

\- Centavo rounding.



Financial calculations must be deterministic and reproducible.



\---



\# 15. MVP Definition



The MVP must deliver meaningful financial utility without implementing every planned capability.



\## Phase 1 — Core Financial Management



\*\*Must ship:\*\*



\- Native Kotlin Android application.

\- Onboarding.

\- Financial dashboard.

\- Income and expense tracking.

\- Accounts and categories.

\- Transaction history.

\- Budget creation.

\- Basic savings goals.

\- Debt tracking.

\- Essential charts.

\- CSV import and export.

\- Offline operation.

\- Basic financial calculations.



\*\*Exit criteria:\*\*



A user can manage their everyday finances without requiring AI or an internet connection.



\## Phase 2 — Goal-Driven Financial Intelligence



\*\*Must ship:\*\*



\- Budget optimization.

\- Goal prioritization.

\- Debt repayment strategies.

\- Financial projections.

\- Scenario comparisons.

\- Explainable recommendations.

\- Spending analysis.



\*\*Exit criteria:\*\*



The application can generate meaningful financial recommendations using deterministic calculations.



\## Phase 3 — Philippine Market Intelligence



\*\*Must ship:\*\*



\- Verified market data integrations.

\- Market price history.

\- Regional price comparisons.

\- Grocery baskets.

\- Price movement analysis.

\- Budget adjustment suggestions.



\*\*Exit criteria:\*\*



Users can understand how changes in necessity prices affect their personal budgets.



\## Phase 4 — BYOK AI



\*\*Must ship:\*\*



\- Provider configuration.

\- Credential management.

\- AI context generation.

\- Structured AI responses.

\- Financial report explanations.

\- AI-generated insights.

\- Privacy controls.

\- Non-AI fallback.



\*\*Exit criteria:\*\*



Users can obtain AI-assisted financial explanations without making the application dependent on AI.



\## Phase 5 — Advanced Capabilities



Potential features:



\- Investment readiness.

\- Advanced analytics.

\- Predictive forecasting.

\- Optional synchronization.

\- Advanced household budgeting.

\- Additional data providers.



\---



\# 16. Product Success Metrics



Kalupi must be evaluated on usefulness, not merely the number of features.



\## Primary Metrics



\- Time required to record a transaction.

\- Percentage of users completing initial financial setup.

\- Weekly active users.

\- Monthly transaction recording consistency.

\- Percentage of users creating financial goals.

\- Budget adherence.

\- Savings goal progress.

\- Debt balance reduction over time.

\- Recommendation usefulness ratings.



\## UX Metrics



\- Task completion rate.

\- Average time to complete common tasks.

\- Navigation errors.

\- Abandoned transaction entries.

\- User-reported usability.

\- Accessibility audit results.



\## Technical Metrics



\- Application crash rate.

\- Startup time.

\- Database query latency.

\- Memory consumption.

\- Import processing time.

\- Chart rendering performance.

\- Test pass rate.



Do not optimize engagement at the expense of user financial well-being.



\---



\# 17. Risks and Mitigation



| Risk | Mitigation |

|---|---|

| Unavailable market APIs | Multiple independent adapters and manual observations |

| Stale commodity prices | Source timestamps and freshness indicators |

| Incorrect AI recommendations | Deterministic validation |

| Financial calculation errors | Unit tests and precision-safe arithmetic |

| Excessive application complexity | Phased development |

| Poor usability | User testing and usability metrics |

| Large dataset performance | Indexing, aggregation, pagination |

| API changes | Mandatory documentation verification |

| Dependency incompatibility | Compatibility checks and lockfiles |

| Financial data exposure | Encryption and data minimization |

| Incorrect investment guidance | Educational boundaries and regulatory review |



\---



\# 18. Definition of Done



A feature is not complete simply because the agent has generated its implementation.



Every feature must satisfy the following:



\### Product

\- \[ ] Requirements implemented.

\- \[ ] Acceptance criteria satisfied.

\- \[ ] Edge cases documented.

\- \[ ] Error states handled.



\### Design

\- \[ ] Consistent with the design system.

\- \[ ] Usability requirements satisfied.

\- \[ ] Accessibility considered.

\- \[ ] Loading and empty states implemented.

\- \[ ] No unnecessary visual complexity.



\### Engineering

\- \[ ] Current dependencies verified.

\- \[ ] Official API documentation inspected.

\- \[ ] Code compiles.

\- \[ ] Relevant tests pass.

\- \[ ] Database migrations verified.

\- \[ ] No critical runtime errors.

\- \[ ] Performance evaluated.



\### Security

\- \[ ] Sensitive information protected.

\- \[ ] No hardcoded secrets.

\- \[ ] External data transmission reviewed.

\- \[ ] Input validation implemented.



\### Documentation

\- \[ ] Technical documentation updated.

\- \[ ] Dependency register updated.

\- \[ ] API register updated.

\- \[ ] Build log updated.

\- \[ ] Relevant decisions recorded.



A failed requirement must be reported honestly. The agent must not mark incomplete work as complete.



\---



\# 19. Autonomous Engineering Agent Instructions



This section is mandatory for the implementation agent.



\## 19.1 Role



Act as a coordinated senior product engineering team consisting of:



\- Product manager.

\- Senior Android engineer.

\- Kotlin architect.

\- UX researcher.

\- Senior UI/UX designer.

\- Database engineer.

\- Financial systems engineer.

\- AI integration engineer.

\- QA engineer.

\- Security engineer.



The agent must consider the responsibilities of each discipline before declaring work complete.



\## 19.2 Development Principles



1\. Understand the product before writing code.

2\. Inspect the existing repository before modifying it.

3\. Research current dependencies and APIs.

4\. Follow official documentation.

5\. Establish architecture before large-scale implementation.

6\. Design user flows before production UI.

7\. Prioritize core financial correctness.

8\. Implement incrementally.

9\. Test continuously.

10\. Document decisions.

11\. Never fabricate implementation results.

12\. Never leave critical functionality as a decorative placeholder.



\## 19.3 Required Initial Workflow



Before implementing the application:



1\. Inspect the repository and development environment.

2\. Read the complete PRD.

3\. Identify ambiguities and technical risks.

4\. Research the current Android and Kotlin toolchain.

5\. Verify all proposed dependencies.

6\. Establish the architecture.

7\. Create the initial data model.

8\. Define financial calculation rules.

9\. Establish the design system.

10\. Create wireframes and primary user journeys.

11\. Define testing strategy.

12\. Produce an implementation plan.



The agent should proceed autonomously where requirements are clear.



When an essential product decision is missing, document the assumption or request clarification rather than silently inventing business rules.



\## 19.4 Design Quality Gate



Before implementing major production screens, the agent must evaluate:



\- Is the information hierarchy clear?

\- Can the user complete the task quickly?

\- Is the screen unnecessarily complicated?

\- Are the most important actions obvious?

\- Is the typography readable?

\- Are spacing and alignment consistent?

\- Are financial figures easy to scan?

\- Are charts genuinely useful?

\- Does the screen feel like a professionally designed finance application?

\- Does it avoid generic AI-generated aesthetics?



The agent must prioritize usability over visual decoration.



\## 19.5 Engineering Quality Gate



Before implementing major integrations:



\- Verify official documentation.

\- Verify compatibility.

\- Verify actual API signatures.

\- Build a minimal integration.

\- Test actual behavior.

\- Record findings.



Do not rely on pretrained knowledge for current dependency or API details.



\## 19.6 Execution Strategy



Develop in vertical, testable increments.



Each increment must include:



\- Product requirement.

\- Design implementation.

\- Domain logic.

\- Data implementation.

\- Tests.

\- Documentation.

\- Verification.



Avoid implementing the entire application as one enormous untested code-generation operation.



\## 19.7 Prohibited Shortcuts



The agent must not:



\- Invent APIs.

\- Use deprecated APIs without justification.

\- Use unverified dependency versions.

\- Generate generic dashboard templates.

\- Replace real functionality with static mockups.

\- Hardcode financial calculations.

\- Use floating-point calculations for currency.

\- Trust AI-generated financial numbers without validation.

\- Load all historical transactions into memory.

\- Hide missing functionality behind decorative UI.

\- Claim successful tests that were not executed.

\- Ignore compiler or runtime errors.

\- Add unnecessary dependencies.

\- Introduce complex infrastructure without demonstrated need.



\---



\# 20. Final Product Acceptance Criteria



Kalupi's initial production release must demonstrate the following:



1\. A Filipino user can manage income and expenses.

2\. The user can establish realistic budgets.

3\. The user can define savings goals.

4\. The user can track and plan debt repayments.

5\. The application can explain spending patterns.

6\. The application can generate meaningful financial charts.

7\. Financial calculations are deterministic and testable.

8\. The application works offline for core functionality.

9\. The interface is fast, intuitive, and professionally designed.

10\. The architecture supports large transaction datasets.

11\. AI is optional and BYOK-compatible.

12\. External dependencies and APIs have been verified against current documentation.

13\. Market price information has transparent sourcing and freshness indicators when implemented.

14\. Financial recommendations are explainable and user-controlled.

15\. The application does not act as a bank, payment gateway, or investment execution platform.



\---



\# 21. Final Product Statement



\*\*Kalupi — Your Money, With Direction.\*\*



Kalupi is designed to make personal finance management more understandable, practical, and accessible for Filipinos.



It combines financial tracking, adaptive budgeting, goal management, debt planning, market price intelligence, and optional AI assistance into one cohesive application.



It does not simply record what users spend.



It helps them understand their financial position, evaluate their choices, and make better decisions about where their money should go next.



\*\*The ultimate measure of Kalupi's success is not how intelligent the application appears. It is how much more confident and capable users become in managing their money.\*\*



\---



\*\*End of Product Requirements Document\*\*



\*\*Document status:\*\* Baseline specification for product discovery, UX/UI design, architecture, and implementation.

