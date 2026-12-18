package id.kalupi.data

import id.kalupi.data.mapper.toDebt
import id.kalupi.data.mapper.toEntity
import id.kalupi.database.dao.DebtDao
import id.kalupi.database.dao.DebtPaymentDao
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Persistence and mapping only; debt maths lives in core:domain (controller ruling P1).
class DebtRepository(
    private val debtDao: DebtDao,
    private val debtPaymentDao: DebtPaymentDao,
) {

    fun observeDebts(): Flow<List<Debt>> = debtDao.observeAll().map { rows -> rows.map { it.toDebt() } }

    suspend fun debts(): List<Debt> = debtDao.all().map { it.toDebt() }

    suspend fun add(debt: Debt) {
        debtDao.insert(debt.toEntity())
    }

    suspend fun recordPayment(payment: DebtPayment) {
        debtPaymentDao.insert(payment.toEntity())
    }
}
