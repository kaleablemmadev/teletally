
package com.teletally.telebirrlitenertest

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeSessionDao : SessionDao {
    private val sessions = mutableListOf<Session>()
    private val flow = MutableStateFlow<List<Session>>(emptyList())
    private var nextId = 1L

    var greenCount = 0
    var totalBirr = 0
    var checkCount = 0

    val deletedSessionIds = mutableListOf<Long>()
    val deletedPaymentSessionIds = mutableListOf<Long>()
    val allSessions: List<Session>
        get() = sessions.toList()

    override suspend fun insert(session: Session): Long {
        val id = nextId++
        sessions.add(session.copy(id = id))
        flow.value = sessions.toList()
        return id
    }

    override fun observeAll(): Flow<List<Session>> = flow.asStateFlow()

    override suspend fun deleteById(id: Long) {
        deletedSessionIds.add(id)
        sessions.removeAll { it.id == id }
        flow.value = sessions.toList()
    }

    override suspend fun deletePaymentsBySession(sessionId: Long) {
        deletedPaymentSessionIds.add(sessionId)
    }

    override suspend fun greenCountForSession(sessionId: Long) = greenCount

    override suspend fun totalForSession(sessionId: Long) = totalBirr

    override suspend fun checkCountForSession(sessionId: Long) = checkCount

    override suspend fun deleteBefore(cutoff: Long) {
        sessions.removeAll { it.startedAt < cutoff }
        flow.value = sessions.toList()
    }
}
