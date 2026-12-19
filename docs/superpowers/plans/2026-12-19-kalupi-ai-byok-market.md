# Kalupi Plan: AI advisor with BYOK and market prices

> **Owner decision (2026-12-19):** the app is AI-powered through BYOK. This overrides the earlier
> "no network" Phase 1 stance recorded in SPEC §17. The app stays fully usable offline; AI and
> market prices are opt-in.

**Goal:** an AI advisor that reads the budget (envelopes, available, ready-to-assign, obligations,
overspending) and market prices for the user's needs, and proposes concrete adjustments -
reassign this, move that - each with a figure and a reason, applied only on confirmation.

**Provider model:** BYOK, generalized. The user configures any OpenAI-compatible endpoint
(base URL, model name, API key). No provider is hard-coded and no key ships with the app.

**Architecture:**
- `core:security` - Keystore-backed secret storage (the key never touches the Room DB or logs).
- `core:domain` - pure AI context building, prompt construction, strict response parsing
  (`AiSuggestion`), and the `LlmClient` interface. No android imports.
- `core:data` - the HTTP `LlmClient` (platform `HttpURLConnection` + `org.json`, no new dependency),
  provider settings repository, market price repository.
- `feature/insights` - the AI advisor card and suggestion list; `feature/settings` - BYOK setup and
  the market price editor.
- `core:designsystem` - the suggestion card.

**Standing constraints:** money is `Long` centavos; no `Double`/`Float` in money; features depend
inward only; Kanto Warm via `MaterialTheme`; no silent budget mutation - every AI action is a
proposal the user confirms; the key is never logged nor sent anywhere but the configured endpoint.

**PRD alignment (PRD.md §6 and §5.6, binding):** provider presets for Gemini, OpenAI, OpenRouter and
Ollama/local plus a custom base URL; provider and model selection; credential validation where the
provider supports it ("Test connection"); AI preferences and a global disable; structured outputs;
every AI output validated before display; the minimum financial data sent, with per-item sharing
controls; provider cost disclosure. The AI explains and proposes only - it never modifies records,
executes transactions or changes budgets; the deterministic engine stays the source of truth, and an
applied suggestion is the user's explicit tap into the same validated repository calls as a manual
action. Market prices start with user-submitted observations (product, category, unit, price,
source, date) with stale/unavailable states; DA/PSA/DTI integrations are later.

**BASE:** `main` at the Plan 3 merge (`36c5dac`).

---

### Task 1: Keystore-backed secret storage in `core:security`

**Files:** create `core/security/build.gradle.kts`, `SecretStore.kt`; include the module; test.
**Interfaces:** `class SecretStore(context: Context) { fun put(name: String, secret: String); fun get(name: String): String?; fun remove(name: String) }` - an AES-GCM key generated in the Android Keystore, the ciphertext stored in private SharedPreferences with the IV prefixed. No secret is ever written in plaintext.
**Tests:** a value round-trips; the stored preference is not the plaintext; overwrite and remove work; a second instance reads the first's value.
**Ponytail:** the platform Keystore is the installed dependency; no security-crypto library.

### Task 2: BYOK provider settings

**Files:** modify `core:model` (`LlmProvider(baseUrl: String, model: String)`), create `core/data/.../LlmSettingsRepository.kt` (stores the provider in Room or SharedPreferences - choose the leaner; the key goes through `SecretStore`), `feature/settings/.../LlmSettingsViewModel.kt`, `LlmSettingsScreen.kt`.
**Interfaces:** `LlmSettingsRepository(secretStore, ...) { fun observe(): Flow<LlmSettings?>; suspend fun save(provider: LlmProvider, apiKey: String); suspend fun clear() }`; `LlmSettings(provider, hasKey: Boolean)` never exposes the key.
**Behaviour:** base URL must be http(s) and end normally (strip a trailing `/`); the model is required; the API key is required on save and masked in the UI; a "Clear" removes both. The settings hub gains an "AI provider" row.
**Tests:** save/round-trip with a fake SecretStore, blank model rejected, a URL without a scheme rejected, clear removes the key.

### Task 3: The LLM client

**Files:** `core/domain/.../ai/LlmClient.kt` (interface + `LlmMessage(role, content)`), `core/data/.../ai/OpenAiCompatibleClient.kt`; add `INTERNET` and `ACCESS_NETWORK_STATE` to the manifest; test with the JDK's `com.sun.net.httpserver.HttpServer` (no new dependency).
**Interfaces:** `interface LlmClient { suspend fun complete(messages: List<LlmMessage>): String }`; `OpenAiCompatibleClient(provider: LlmProvider, apiKey: String)` POSTs `{model, messages}` to `<baseUrl>/chat/completions` with a bearer header, reads `choices[0].message.content`, and throws a typed `LlmException` with the HTTP status and provider message on failure.
**Tests:** a local server returns a canned completion -> the content is parsed; a 401 with an error body -> `LlmException` carrying the status; a malformed body -> `LlmException`; the request body carries the model and messages (assert on the server side); the key is in the header, never in the body.

### Task 4: Market prices

**Files:** `core/model` (`MarketProduct(id, name, unit)`, `MarketPrice(productId, centavos, observedAt)`), Room tables + migration v4, `core/data/.../MarketRepository.kt`, `feature/settings/.../MarketPricesViewModel.kt` + screen (manual entry).
**Interfaces:** `MarketRepository { fun observeBasket(): Flow<List<MarketItem>>; suspend fun observePrices...; suspend fun record(productId, price: Money, observedAt: Instant) }`; `MarketItem(product: MarketProduct, latest: Money?, previous: Money?)`.
**Behaviour:** the user maintains a small basket of needs (rice, egg, gas...) and records a price; the latest and previous prices drive the AI's market context. No scraping, no price API in this task.
**Tests:** recording a price updates latest/previous; the flow emits the basket ordered by name; migration 3->4.

### Task 5: AI context and prompt (pure)

**Files:** `core/domain/.../ai/AiContext.kt`, `AiPrompt.kt`, `AiSuggestion.kt`; test.
**Interfaces:** `data class AiContext(envelopes: List<EnvelopeLine>, readyToAssign: Money, netCashable: Money, obligations: List<ObligationLine>, market: List<MarketLine>)`; `AiPrompt.build(context): List<LlmMessage>` - a system message stating the rules (propose only, never invent figures, answer in JSON) and a user message with the figures in centavos + a JSON schema; `AiSuggestion(title, rationale, action: AiAction, figure: Money)` with `AiAction { NONE, ASSIGN(categoryId, amount), MOVE(from, to, amount), COVER(categoryId, from) }`; `AiSuggestion.parse(reply: String): Result<List<AiSuggestion>>` - strips a markdown code fence, rejects unknown categories, non-centavo amounts, and malformed JSON (never guesses).
**Tests:** the prompt contains the figures; a valid JSON reply parses into suggestions; a fenced reply parses; unknown category ids and a NaN/garbage amount are rejected; a non-JSON reply is a failure with a readable message.

### Task 6: The advisor ViewModel and UI

**Files:** `feature/insights/.../AiAdvisorViewModel.kt`, `AiAdvisorCard.kt`; wire into the Insights tab; test the ViewModel.
**Interfaces:** `AiAdvisorViewModel(budgetRepository, marketRepository, periodRepository, llmClientFactory, scope)` with `state: AiAdvisorState { idle, consentNeeded, analyzing, suggestions, error }`, `fun analyze()`, `fun apply(suggestion)` (routes ASSIGN/MOVE/COVER through the same repository calls as Plan, in the open period, and reports the result), `fun dismiss()`.
**Behaviour:** the first analyze shows a consent gate ("Send a summary of your budget to the provider you configured?"), never auto-sends; without a key or provider it explains the setup; a network failure shows the provider message; an applied suggestion is re-read from the DB flows, never optimistically patched.
**Tests:** no provider -> setup state; consent needed once; suggestions flow after a fake `LlmClient` reply; apply calls the repository (asserted on the real in-memory DB for an ASSIGN); a malformed reply -> error state.

### Task 7: Privacy, offline states and the close

- A short privacy note on the BYOK screen (what is sent: figures and envelope names, never the key or the raw transactions).
- Every AI surface degrades to an explanation when offline, unconfigured, or the provider errors.
- Whole-branch review, emulator pass, merge.

---

## What this plan does not do

- No automatic price scraping and no bundled price API: the user records prices, or configures a JSON URL in a later plan.
- No AI-written transactions or silent budget changes: suggestions only, applied by the user.
- No streaming responses, no chat history, no tool calling.
