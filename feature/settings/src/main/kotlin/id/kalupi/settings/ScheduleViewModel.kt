package id.kalupi.settings

import id.kalupi.data.BudgetRepository
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ScheduleViewModel(private val budgetRepository: BudgetRepository) {

    // The screen edits the schedule in effect: the latest effectiveFrom wins.
    val schedule: Flow<PaySchedule?> = budgetRepository.observeSchedules()
        .map { schedules -> schedules.maxByOrNull { it.effectiveFrom } }

    suspend fun save(frequency: PayFrequency, anchorDay1: Int, anchorDay2: Int?) {
        budgetRepository.addPaySchedule(
            PaySchedule(
                id = "sched-${UUID.randomUUID()}",
                frequency = frequency,
                anchorDay1 = anchorDay1,
                anchorDay2 = anchorDay2,
                effectiveFrom = LocalDate.now(),
            ),
        )
    }
}
