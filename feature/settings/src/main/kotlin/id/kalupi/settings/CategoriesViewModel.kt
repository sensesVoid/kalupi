package id.kalupi.settings

import id.kalupi.data.BudgetRepository
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class CategoriesUiState(val categories: List<CategoryRow>)

data class CategoryRow(val category: Category, val available: Money)

class CategoriesViewModel(private val budgetRepository: BudgetRepository) {

    val state: Flow<CategoriesUiState> = budgetRepository.observeEnvelopes()
        .map { rows -> CategoriesUiState(rows.map { CategoryRow(it.category, it.available) }) }

    suspend fun add(
        name: String,
        envelopeType: EnvelopeType,
        group: String,
        rollover: Boolean,
        goalTarget: Money? = null,
        goalDate: LocalDate? = null,
    ) {
        budgetRepository.addCategory(
            Category(
                id = "cat-${UUID.randomUUID()}",
                name = name,
                envelopeType = envelopeType,
                group = group,
                rolloverEnabled = rollover,
                archived = false,
                goalTarget = goalTarget,
                goalDate = goalDate,
            ),
        )
    }

    suspend fun archive(id: String): Result<Unit> = runCatching { budgetRepository.archiveCategory(id) }
}
