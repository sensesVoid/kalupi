package id.kalupi.insights

import id.kalupi.data.BudgetRepository
import id.kalupi.data.MarketRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.data.ai.LlmClientFactory
import id.kalupi.model.Money
import id.kalupi.domain.ai.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * The AI advisor ViewModel. No Compose imports: it is driven by the UI dispatch.
 *
 * Dependencies are injected manually:
 *   - budgetRepository: provides envelope/home financial data
 *   - marketRepository: provides market price basket data
 *   - periodRepository: provides the open budget period
 *   - llmClientFactory: creates [LlmClient] instances; null when unconfigured
 */
class AiAdvisorViewModel(
    private val budgetRepository: BudgetRepository,
    private val marketRepository: MarketRepository,
    private val periodRepository: PeriodRepository,
    private val llmClientProvider: () -> id.kalupi.domain.ai.LlmClient?,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<AiAdvisorState>(AiAdvisorState.Idle)
    val state: StateFlow<AiAdvisorState> = _state.asStateFlow()

    /** Consent flag stored in memory for this session; persists while the process runs. */
    private var userConsented = false

    /** State of the AI advisor card. */
    sealed interface AiAdvisorState {
        object Idle : AiAdvisorState
        data class SetupNeeded(val message: String) : AiAdvisorState
        object ConsentNeeded : AiAdvisorState
        object Analyzing : AiAdvisorState
        data class Suggestions(
            val list: List<AiSuggestion>
        ) : AiAdvisorState
        data class Error(val message: String) : AiAdvisorState
    }

    /** Starts the analysis flow. */
    fun analyze() {
        // 1️⃣ No client configured → explain setup
        val client = llmClientProvider()
        if (client == null) {
            _state.value = AiAdvisorState.SetupNeeded(
                "Configure an AI provider in Settings > AI provider first"
            )
            return
        }

        // 2️⃣ User has not consented → show consent gate, never auto-sends
        if (!userConsented) {
            _state.value = AiAdvisorState.ConsentNeeded
            return
        }

        // 3️⃣ Building the context and running the LLM
        _state.value = AiAdvisorState.Analyzing
        scope.launch {
            try {
                val context = buildAiContext()
                val messages = AiPrompt.build(context)
                val rawReply = client.complete(messages)
                val result = AiSuggestionParser.parse(
                    rawReply,
                    context.envelopes.map { it.id }.toSet(),
                )
                result.fold(
                    { suggestions ->
                        _state.value = AiAdvisorState.Suggestions(suggestions)
                    },
                    { error ->
                        _state.value = AiAdvisorState.Error(error.message ?: "AI provider error")
                    },
                )
            } catch (e: LlmException) {
                _state.value = AiAdvisorState.Error(e.message ?: "AI provider error")
            } catch (e: Exception) {
                _state.value = AiAdvisorState.Error(e.message ?: "Unexpected error during analysis")
            }
        }
    }

    /** Records that the user has given consent and immediately runs analysis. */
    fun giveConsent() {
        userConsented = true
        analyze()
    }

    /** Dismisses the advisor without applying any suggestion. */
    fun dismiss() {
        _state.value = AiAdvisorState.Idle
    }

    /** Applies a suggestion through the same repository calls the Plan screen uses.
     *
     * @param suggestion the [AiSuggestion] to apply; [AiAction.None] does nothing
     */
    suspend fun apply(suggestion: AiSuggestion) {
        when (suggestion.action) {
            is AiAction.Assign -> {
                val openPeriodId = periodRepository.observeOpenPeriod().firstOrNull()!!.id
                val assign = suggestion.action as AiAction.Assign
                budgetRepository.addAllocation(
                    id.kalupi.model.Allocation(
                        categoryId = assign.categoryId,
                        periodId = openPeriodId,
                        assigned = assign.amount,
                    ),
                    openPeriodId = openPeriodId,
                )
            }
            is AiAction.Move -> {
                val openPeriodId = periodRepository.observeOpenPeriod().firstOrNull()!!.id
                val move = suggestion.action as AiAction.Move
                budgetRepository.addAllocation(
                    id.kalupi.model.Allocation(
                        categoryId = move.toCategoryId,
                        periodId = openPeriodId,
                        assigned = move.amount,
                    ),
                    openPeriodId = openPeriodId,
                )
                budgetRepository.addAllocation(
                    id.kalupi.model.Allocation(
                        categoryId = move.fromCategoryId,
                        periodId = openPeriodId,
                        assigned = -move.amount,
                    ),
                    openPeriodId = openPeriodId,
                )
            }
            is AiAction.Cover -> {
                val openPeriodId = periodRepository.observeOpenPeriod().firstOrNull()!!.id
                val cover = suggestion.action as AiAction.Cover
                budgetRepository.addAllocation(
                    id.kalupi.model.Allocation(
                        categoryId = cover.categoryId,
                        periodId = openPeriodId,
                        assigned = suggestion.figure,
                    ),
                    openPeriodId = openPeriodId,
                )
                budgetRepository.addAllocation(
                    id.kalupi.model.Allocation(
                        categoryId = cover.fromCategoryId,
                        periodId = openPeriodId,
                        assigned = -suggestion.figure,
                    ),
                    openPeriodId = openPeriodId,
                )
            }
            AiAction.None -> {
                // Nothing to do - user confirmed no change
            }
        }
        reReadAndEmit()
    }

    private fun reReadAndEmit() {
        try {
            _state.value = AiAdvisorState.Idle
        } catch (e: Exception) {
            _state.value = AiAdvisorState.Error(
                "Failed to re-read budget state after applying suggestion"
            )
        }
    }

    /** Builds an [AiContext] from the current repository data. */
    suspend fun buildAiContext(): AiContext {
        // Envelope lines from the budget
        val envelopeRows = budgetRepository.observeEnvelopes().first()
        val envelopes = envelopeRows.map { row ->
            EnvelopeLine(
                id = row.category.id,
                name = row.category.name,
                available = row.available,
                assigned = row.assigned,
                activity = row.available - row.assigned,
            )
        }

        // Ready to assign and net cashable from home snapshot
        val homeSnapshot = budgetRepository.observeHome().first()
        val readyToAssign = homeSnapshot.readyToAssign
        val netCashable = homeSnapshot.netCashable

        // Obligations if available from the home snapshot, empty list otherwise
        val obligations: List<id.kalupi.domain.ai.ObligationLine> = emptyList()

        // Market lines from the basket
        val marketItems = marketRepository.observeBasket().first()
        val market = marketItems.map { item ->
            MarketLine(
                name = item.product.name,
                unit = item.product.unit,
                latest = item.latest,
                previous = item.previous,
                stale = item.stale,
            )
        }

        return AiContext(
            envelopes = envelopes,
            readyToAssign = readyToAssign,
            netCashable = netCashable,
            obligations = obligations,
            market = market,
        )
    }
}