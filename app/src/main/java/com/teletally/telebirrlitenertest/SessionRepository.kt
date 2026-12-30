package com.teletally.telebirrlitenertest

import kotlinx.coroutines.flow.Flow

data class SessionStats(val greenCount: Int, val totalBirr: Int, val checkCount: Int)

class SessionRepository(
    private val paymentDao: PaymentDao,
    private val sessionDao: SessionDao,
) {
    /** Archives active entries into a new session. Returns the session id. */
    suspend fun resetActive(): Long {
        val now = System.currentTimeMillis()
        val startedAt = paymentDao.oldestActiveTimestamp() ?: now
        val sessionId = sessionDao.insert(Session(startedAt = startedAt, endedAt = now))
        paymentDao.archiveActive(sessionId)
        return sessionId
    }

    fun observeSessions(): Flow<List<Session>> = sessionDao.observeAll()

    suspend fun deleteSession(id: Long) {
        sessionDao.deletePaymentsBySession(id)
        sessionDao.deleteById(id)
    }

    // inside SessionRepository:
    suspend fun statsFor(id: Long): SessionStats = SessionStats(
        greenCount = sessionDao.greenCountForSession(id),
        totalBirr = sessionDao.totalForSession(id),
        checkCount = sessionDao.checkCountForSession(id),
    )

    fun observePayments(sessionId: Long): Flow<List<PaymentEntity>> = paymentDao.observeBySession(sessionId)
}