package com.teletally.telebirrlitenertest

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import com.teletally.paymentlitenertest.Payment

class PaymentRepositoryTest {

    private lateinit var dao: FakePaymentDao
    private lateinit var repo: PaymentRepository

    @Before fun setup() {
        dao = FakePaymentDao()
        repo = PaymentRepository(dao)
    }

    private fun payment(amount: Int, ref: String = "REF$amount") =
        Payment(reference = ref, amount = amount, senderName = "Abebe", receivedAt = 1000L)

    @Test fun fareNotSet_isRed() = runBlocking {
        val r = repo.record(payment(10), fareAmount = 0)
        assertTrue(r is RecordResult.Red)
    }

    @Test fun exactFare_isGreen1() = runBlocking {
        val r = repo.record(payment(10), fareAmount = 10)
        assertEquals(RecordResult.Green(1), r)
    }

    @Test fun threePassengers_isGreen3() = runBlocking {
        val r = repo.record(payment(30), fareAmount = 10)
        assertEquals(RecordResult.Green(3), r)
    }

    @Test
    fun negativeFare_isRed() = runBlocking {
        val result = repo.record(payment(100), fareAmount = -10)
        assertTrue(result is RecordResult.Red)
    }

    @Test
    fun invalidPayment_storesZeroPassengerCount() = runBlocking {
        repo.record(payment(15), fareAmount = 10)

        val row = dao.getAll().first()
        assertEquals(0, row.passengerCount)
    }

    @Test
    fun invalidFare_storesZeroPassengerCount() = runBlocking {
        repo.record(payment(100), fareAmount = 0)

        val row = dao.getAll().first()
        assertEquals(0, row.passengerCount)
    }

    @Test fun fivePassengers_boundaryGreen() = runBlocking {
        val r = repo.record(payment(50), fareAmount = 10)
        assertEquals(RecordResult.Green(5), r)
    }

    @Test fun sixPassengers_firstPending() = runBlocking {
        val r = repo.record(payment(60), fareAmount = 10)
        assertEquals(RecordResult.Pending(6), r)
    }

    @Test fun twentyPassengers_boundaryPending() = runBlocking {
        val r = repo.record(payment(200), fareAmount = 10)
        assertEquals(RecordResult.Pending(20), r)
    }

    @Test fun twentyOnePassengers_isRed() = runBlocking {
        val r = repo.record(payment(210), fareAmount = 10)
        assertTrue(r is RecordResult.Red)
    }

    @Test fun notMultiple_isRed() = runBlocking {
        val r = repo.record(payment(15), fareAmount = 10)
        assertTrue(r is RecordResult.Red)
    }

    @Test fun underFare_isRed() = runBlocking {
        val r = repo.record(payment(5), fareAmount = 10)
        assertTrue(r is RecordResult.Red)
    }

    @Test fun duplicateReference_returnsDuplicate() = runBlocking {
        val p = payment(10, ref = "SAME")
        assertEquals(RecordResult.Green(1), repo.record(p, fareAmount = 10))
        assertEquals(RecordResult.Duplicate, repo.record(p, fareAmount = 10))
    }

    @Test fun reclassify_flipsIsFare() = runBlocking {
        repo.record(payment(10, ref = "R1"), fareAmount = 10)
        repo.reclassify("R1", false)
        assertFalse(dao.getAll().first { it.reference == "R1" }.isFare)
    }

    @Test fun acceptPending_clearsPendingAndSetsIsFare() = runBlocking {
        repo.record(payment(60, ref = "P1"), fareAmount = 10)
        repo.acceptPending("P1")
        val row = dao.getAll().first { it.reference == "P1" }
        assertFalse(row.pending)
        assertTrue(row.isFare)
    }

    @Test fun rejectPending_clearsPendingAndKeepsRed() = runBlocking {
        repo.record(payment(60, ref = "P2"), fareAmount = 10)
        repo.rejectPending("P2")
        val row = dao.getAll().first { it.reference == "P2" }
        assertFalse(row.pending)
        assertFalse(row.isFare)
    }
}