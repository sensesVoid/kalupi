package id.kalupi.data

import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.dao.TransactionDao
import id.kalupi.model.Transaction
import java.time.LocalDate

class TransactionRepository(private val transactionDao: TransactionDao) {

    suspend fun add(transaction: Transaction) {
        transactionDao.insert(transaction.toEntity())
    }

    suspend fun transactionsFor(categoryId: String, from: LocalDate, to: LocalDate): List<Transaction> =
        transactionDao.transactionsFor(categoryId, from.toString(), to.toString())
            .map { it.toTransaction() }
}
