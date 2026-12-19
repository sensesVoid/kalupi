package id.kalupi.insights

import id.kalupi.domain.ai.*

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