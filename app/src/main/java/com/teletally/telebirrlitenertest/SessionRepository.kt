// SessionRepository.kt
package com.teletally.telebirrlitenertest

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

data class SessionStats(
    val greenCount: Int,
    val totalBirr: Int,
    val checkCount: Int
)

class SessionRepository(private val db: AppDatabase) {

    private val paymentDao = db.paymentDao()
    private val sessionDao = db.sessionDao()

    suspend fun resetActive(): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val startedAt = paymentDao.oldestActiveTimestamp() ?: now

        val sessionId = sessionDao.insert(
            Session(startedAt = startedAt, endedAt = now)
        )

        paymentDao.archiveActive(sessionId)
        sessionId
    }

    fun observeSessions(): Flow<List<Session>> =
        sessionDao.observeAll()

    suspend fun deleteSession(id: Long) {
        db.withTransaction {
            sessionDao.deletePaymentsBySession(id)
            sessionDao.deleteById(id)
        }
    }

    suspend fun clearPreviousDays(cutoff: Long) {
        db.withTransaction {
            paymentDao.deleteBefore(cutoff)
            sessionDao.deleteBefore(cutoff)
        }
    }

    suspend fun statsFor(id: Long): SessionStats = SessionStats(
        greenCount = sessionDao.greenCountForSession(id),
        totalBirr = sessionDao.totalForSession(id),
        checkCount = sessionDao.checkCountForSession(id)
    )

    fun observePayments(sessionId: Long): Flow<List<PaymentEntity>> =
        paymentDao.observeBySession(sessionId)
}