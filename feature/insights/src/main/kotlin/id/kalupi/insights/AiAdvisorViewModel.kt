package id.kalupi.insights

import id.kalupi.data.BudgetRepository
import id.kalupi.data.MarketRepository
import id.kalupi.data.PeriodRepository
import id.kalupi.domain.ai.AiAction
import id.kalupi.domain.ai.AiContext
import id.kalupi.domain.ai.AiPrompt
import id.kalupi.domain.ai.AiSuggestion
import id.kalupi.domain.ai.AiSuggestionParser
import id.kalupi.domain.ai.EnvelopeLine
import id.kalupi.domain.ai.LlmClient
import id.kalupi.domain.ai.LlmException
import id.kalupi.domain.ai.MarketLine
import id.kalupi.model.Allocation
import id.kalupi.model.Money
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * The AI advisor: builds a validated summary of the budget, asks the configured provider for
 * proposals and lets the user apply one through the same repository calls the Plan screen uses.
 * The AI never writes by itself.
 */
class AiAdvisorViewModel(
    private val budgetRepository: BudgetRepository,
    private val marketRepository: MarketRepository,
    private val periodRepository: PeriodRepository,
    private val llmClientProvider: () -> LlmClient?,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<AiAdvisorState>(AiAdvisorState.Idle)
    val state: StateFlow<AiAdvisorState> = _state.asStateFlow()

    // Consent lasts for the process: the user is asked once, and never auto-sent before that.
    private var userConsented = false

    fun analyze() {
        val client = llmClientProvider()
        if (client == null) {
            _state.value = AiAdvisorState.SetupNeeded(SETUP_MESSAGE)
            return
        }
        if (!userConsented) {
            _state.value = AiAdvisorState.ConsentNeeded
            return
        }
        _state.value = AiAdvisorState.Analyzing
        scope.launch { _state.value = requestSuggestions(client) }
    }

    fun giveConsent() {
        userConsented = true
        analyze()
    }

    fun dismiss() {
        _state.value = AiAdvisorState.Idle
    }

    /** Applies a suggestion; the state re-reads from the database flows afterwards. */
    suspend fun apply(suggestion: AiSuggestion) {
        val openPeriodId = periodRepository.observeOpenPeriod().firstOrNull()?.id
        if (openPeriodId == null) {
            _state.value = AiAdvisorState.Error(
                "No budget period is open yet. Open Plan to start one, then try applying again.",
            )
            return
        }
        try {
            when (val action = suggestion.action) {
                is AiAction.Assign -> assign(action, openPeriodId)
                is AiAction.Move -> move(action, openPeriodId)
                is AiAction.Cover -> cover(suggestion.figure, action, openPeriodId)
                AiAction.None -> Unit
            }
            _state.value = AiAdvisorState.Idle
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = AiAdvisorState.Error(
                e.message ?: "Could not apply the suggestion. Your envelopes were not changed.",
            )
        }
    }

    private suspend fun assign(action: AiAction.Assign, periodId: String) {
        budgetRepository.addAllocation(
            Allocation(categoryId = action.categoryId, periodId = periodId, assigned = action.amount),
            openPeriodId = periodId,
        )
    }

    private suspend fun move(action: AiAction.Move, periodId: String) {
        budgetRepository.addAllocation(
            Allocation(categoryId = action.toCategoryId, periodId = periodId, assigned = action.amount),
            openPeriodId = periodId,
        )
        budgetRepository.addAllocation(
            Allocation(categoryId = action.fromCategoryId, periodId = periodId, assigned = -action.amount),
            openPeriodId = periodId,
        )
    }

    private suspend fun cover(figure: Money, action: AiAction.Cover, periodId: String) {
        budgetRepository.addAllocation(
            Allocation(categoryId = action.categoryId, periodId = periodId, assigned = figure),
            openPeriodId = periodId,
        )
        if (action.fromCategoryId.isNotEmpty()) {
            budgetRepository.addAllocation(
                Allocation(categoryId = action.fromCategoryId, periodId = periodId, assigned = -figure),
                openPeriodId = periodId,
            )
        }
    }

    private suspend fun requestSuggestions(client: LlmClient): AiAdvisorState = try {
        val context = buildAiContext()
        val reply = client.complete(AiPrompt.build(context))
        AiSuggestionParser.parse(reply, context.envelopes.map { it.id }.toSet()).fold(
            onSuccess = { AiAdvisorState.Suggestions(it) },
            onFailure = {
                AiAdvisorState.Error(
                    it.message ?: "The AI reply could not be read. Try again, or check your provider in Settings.",
                )
            },
        )
    } catch (e: LlmException) {
        AiAdvisorState.Error(
            e.message ?: "The AI provider returned an error. Check your key and provider in Settings, then try again.",
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        // Offline or unreachable: explain it instead of showing the socket message.
        AiAdvisorState.Error("No connection to your AI provider. Check your network and try again.")
    } catch (e: Exception) {
        AiAdvisorState.Error(
            e.message ?: "The analysis could not finish. Try again, or check your provider in Settings.",
        )
    }

    /** Builds the validated summary sent to the provider: figures and names, never raw transactions. */
    suspend fun buildAiContext(): AiContext {
        val envelopes = budgetRepository.observeEnvelopes().first().map { row ->
            EnvelopeLine(
                id = row.category.id,
                name = row.category.name,
                available = row.available,
                assigned = row.assigned,
                activity = row.available - row.assigned,
            )
        }
        val home = budgetRepository.observeHome().first()
        val market = marketRepository.observeBasket().first().map { item ->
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
            readyToAssign = home.readyToAssign,
            netCashable = home.netCashable,
            obligations = emptyList(),
            market = market,
        )
    }

    private companion object {
        const val SETUP_MESSAGE = "Configure an AI provider in Settings > AI provider first"
    }
}
