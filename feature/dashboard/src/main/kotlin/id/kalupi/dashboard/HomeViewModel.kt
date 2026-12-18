package id.kalupi.dashboard

import id.kalupi.data.BudgetRepository
import id.kalupi.data.EnvelopeRow
import id.kalupi.data.HomeSnapshot
import id.kalupi.data.HomeState
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class HomeUiState(
    val state: HomeState,
    val heroLabel: String,
    val heroAmount: Money,
    val heroCaption: String?,
    val banner: String?,
    val bannerAction: String?,
    val obligations: List<UpcomingObligation>,
    val teaser: String?,
)

data class UpcomingObligation(
    val label: String,
    val date: LocalDate,
    val remaining: Money?,
)

class HomeViewModel(
    private val budgetRepository: BudgetRepository,
    private val isIrregular: Boolean = false,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(
        HomeUiState(
            state = HomeState.NORMAL,
            heroLabel = "Safe to spend",
            heroAmount = Money.ZERO,
            heroCaption = null,
            banner = null,
            bannerAction = null,
            obligations = emptyList(),
            teaser = null,
        ),
    )
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        scope.launch {
            combine(
                budgetRepository.observeHome(),
                budgetRepository.observeEnvelopes(),
            ) { home, envelopes ->
                toUiState(home, envelopes)
            }.flowOn(Dispatchers.Default) // mapping leaves the collector's thread (Main in UI)
                .collect { _state.value = it }
        }
    }

    fun close() {
        scope.cancel()
    }

    private fun toUiState(home: HomeSnapshot, envelopes: List<EnvelopeRow>): HomeUiState {
        val teaser = home.worstEnvelope?.let { worst ->
            "${worst.category.name} is ${MoneyFormatter.format(-worst.available)} over"
        }
        val availableById = envelopes.associate { it.category.id to it.available }
        val todayDate = today()
        val obligations = envelopes
            .map { it.category }
            .filter { category ->
                val goalDate = category.goalDate
                goalDate != null && goalDate.isAfter(todayDate)
            }
            .sortedBy { it.goalDate }
            .take(2)
            .map { category ->
                val remaining = category.goalTarget?.let { target ->
                    availableById[category.id]?.let { available -> target - available }
                }
                UpcomingObligation(
                    label = category.name,
                    date = checkNotNull(category.goalDate),
                    remaining = remaining,
                )
            }
        return when (home.state) {
            HomeState.NORMAL -> HomeUiState(
                state = home.state,
                heroLabel = "Safe to spend",
                heroAmount = home.safeToSpend,
                heroCaption = normalCaption(home),
                // The NORMAL banner is the to-assign line, present only when money is unassigned.
                banner = if (home.readyToAssign.isZero()) {
                    null
                } else {
                    "To assign " + MoneyFormatter.format(home.readyToAssign)
                },
                bannerAction = if (home.readyToAssign.isZero()) null else "Assign",
                obligations = obligations,
                teaser = teaser,
            )
            HomeState.DEFICIT -> HomeUiState(
                state = home.state,
                heroLabel = "You're behind",
                heroAmount = -home.netCashable,
                heroCaption = null,
                banner = "You're " + MoneyFormatter.format(-home.netCashable) + " behind",
                bannerAction = "Create a payoff envelope",
                obligations = obligations,
                teaser = teaser,
            )
            HomeState.OVER_ASSIGNED -> HomeUiState(
                state = home.state,
                heroLabel = "Assigned beyond your money",
                heroAmount = -home.readyToAssign,
                heroCaption = null,
                banner = "You've assigned " + MoneyFormatter.format(-home.readyToAssign) +
                    " more than you have",
                bannerAction = "Unassign",
                obligations = obligations,
                teaser = teaser,
            )
        }
    }

    private fun normalCaption(home: HomeSnapshot): String? {
        if (isIrregular) {
            // Irregular income has no payday to promise; the runway is safe-to-spend over
            // the trailing daily average, i.e. safe * 30 / trailing spend.
            if (home.trailing30DaySpend.isZero()) return null
            val runwayDays = (home.safeToSpend.centavos * 30) / home.trailing30DaySpend.centavos
            return MoneyFormatter.format(home.safeToSpend) + " left · " + runwayDays + " day runway"
        }
        return home.nextPayday?.let { payday ->
            "until payday " + payday.format(DateTimeFormatter.ofPattern("MMM d"))
        }
    }
}
