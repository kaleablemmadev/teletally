
package com.teletally.telebirrlitenertest

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.flow.first

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: PaymentDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        dao = database.paymentDao()
    }

    @After
    fun teardown() {
        database.close()
    }

    private fun payment(
        reference: String,
        sessionId: Long? = null,
        pending: Boolean = false
    ) = PaymentEntity(
        reference = reference,
        amount = 100,
        senderName = "Abebe",
        receivedAt = 1000L,
        isFare = true,
        sessionId = sessionId,
        pending = pending
    )

    @Test
    fun resetActive_createsSessionAndArchivesPayments() = runBlocking {
        dao.insert(payment("REF001"))

        val repository = SessionRepository(database)
        val sessionId = repository.resetActive()

        val sessions = database.sessionDao().observeAll().first()
        val payments = dao.getAll()

        assertEquals(1, sessions.size)
        assertEquals(sessionId, sessions.first().id)
        assertEquals(sessionId, payments.first().sessionId)
    }

    @Test
    fun resetActive_withoutPayments_stillCreatesSession() = runBlocking {
        val repository = SessionRepository(database)

        val sessionId = repository.resetActive()

        val sessions = database.sessionDao().observeAll().first()

        assertEquals(1, sessions.size)
        assertEquals(sessionId, sessions.first().id)
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun deleteSession_removesSessionAndAssociatedPayments() = runBlocking {
        dao.insert(payment("REF001"))

        val repository = SessionRepository(database)
        val sessionId = repository.resetActive()

        repository.deleteSession(sessionId)

        assertTrue(database.sessionDao().observeAll().first().isEmpty())
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun insertPayment_storesSuccessfully() = runBlocking {
        val result = dao.insert(payment("REF001"))

        assertTrue(result != -1L)
        assertEquals(1, dao.getAll().size)
    }

    @Test
    fun statsFor_returnsCorrectSessionStatistics() = runBlocking {
        val sessionId = database.sessionDao().insert(
            Session(startedAt = 1000L, endedAt = 2000L)
        )

        dao.insert(
            payment("GREEN", sessionId).copy(amount = 100)
        )
        dao.insert(
            payment("PENDING", sessionId, pending = true)
                .copy(amount = 200)
        )
        dao.insert(
            payment("RED", sessionId).copy(isFare = false, amount = 50)
        )

        val repository = SessionRepository(database)
        val stats = repository.statsFor(sessionId)

        assertEquals(1, stats.greenCount)
        assertEquals(100, stats.totalBirr)
        assertEquals(2, stats.checkCount)
    }

    @Test
    fun deleteSession_doesNotAffectOtherSessions() = runBlocking {
        val sessionDao = database.sessionDao()

        val firstSessionId = sessionDao.insert(
            Session(startedAt = 1000L, endedAt = 2000L)
        )
        val secondSessionId = sessionDao.insert(
            Session(startedAt = 3000L, endedAt = 4000L)
        )

        dao.insert(payment("REF1", firstSessionId))
        dao.insert(payment("REF2", secondSessionId))

        val repository = SessionRepository(database)
        repository.deleteSession(firstSessionId)

        val remainingSessions = sessionDao.observeAll().first()
        val remainingPayments = dao.getAll()

        assertEquals(1, remainingSessions.size)
        assertEquals(secondSessionId, remainingSessions.first().id)

        assertEquals(1, remainingPayments.size)
        assertEquals("REF2", remainingPayments.first().reference)
        assertEquals(secondSessionId, remainingPayments.first().sessionId)
    }

    @Test
    fun clearPreviousDays_deletesOldDataAndPreservesToday() = runBlocking {
        val cutoff = 1500L
        val sessionDao = database.sessionDao()

        val oldSessionId = sessionDao.insert(
            Session(startedAt = 1000L, endedAt = 2000L)
        )
        val todaySessionId = sessionDao.insert(
            Session(startedAt = cutoff, endedAt = 2500L)
        )

        dao.insert(payment("OLD_STANDALONE").copy(receivedAt = 1000L))
        dao.insert(payment("OLD_SESSION", oldSessionId).copy(receivedAt = 2000L))
        dao.insert(payment("TODAY_SESSION", todaySessionId).copy(receivedAt = 2000L))
        dao.insert(payment("TODAY_ACTIVE").copy(receivedAt = 2000L))

        SessionRepository(database).clearPreviousDays(cutoff)

        val remainingSessions = sessionDao.observeAll().first()
        val remainingPayments = dao.getAll()

        assertEquals(1, remainingSessions.size)
        assertEquals(todaySessionId, remainingSessions.first().id)

        assertEquals(2, remainingPayments.size)
        assertTrue(remainingPayments.any { it.reference == "TODAY_SESSION" })
        assertTrue(remainingPayments.any { it.reference == "TODAY_ACTIVE" })
    }

    @Test
    fun duplicateReference_isIgnored() = runBlocking {
        dao.insert(payment("REF001"))

        val result = dao.insert(payment("REF001"))

        assertEquals(-1L, result)
        assertEquals(1, dao.getAll().size)
    }

    @Test
    fun exists_returnsCorrectResult() = runBlocking {
        dao.insert(payment("REF001"))

        assertTrue(dao.exists("REF001"))
        assertFalse(dao.exists("UNKNOWN"))
    }

    @Test
    fun archiveActive_assignsSessionId() = runBlocking {
        dao.insert(payment("REF001"))

        dao.archiveActive(5L)

        assertEquals(5L, dao.getAll().first().sessionId)
    }

    @Test
    fun rejectOldPending_clearsExpiredPendingPayments() = runBlocking {
        dao.insert(payment("OLD", pending = true))
        dao.insert(payment("NEW", pending = true).copy(receivedAt = 2000L))

        dao.rejectOldPending(1500L)

        val rows = dao.getAll()

        assertFalse(rows.first { it.reference == "OLD" }.pending)
        assertTrue(rows.first { it.reference == "NEW" }.pending)
    }
}
