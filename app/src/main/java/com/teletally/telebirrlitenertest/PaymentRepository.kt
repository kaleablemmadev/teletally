package com.teletally.telebirrlitenertest

import com.teletally.paymentlitenertest.Payment
import kotlinx.coroutines.flow.Flow

sealed class RecordResult {
    data class Green(val passengerCount: Int) : RecordResult()
    data class Red(val passengerCount: Int) : RecordResult()
    data class Pending(val passengerCount: Int) : RecordResult()
    object Duplicate : RecordResult()
}

class PaymentRepository(private val dao: PaymentDao) {
    suspend fun record(payment: Payment, fareAmount: Int, sessionId: Long? = null): RecordResult {
        val n = if (fareAmount > 0) payment.amount / fareAmount else 0
        val isMultiple = fareAmount > 0 && payment.amount % fareAmount == 0

        val (isFare, pending) = when {
            !isMultiple || n < 1 -> false to false // red
            n in 1..5 -> true to false // auto-green
            n in 6..MAX_PASSENGERS -> false to true // pending decision
            else -> false to false // red
        }

        val entity = PaymentEntity(
            reference = payment.reference,
            amount = payment.amount,
            senderName = payment.senderName,
            receivedAt = payment.receivedAt,
            isFare = isFare,
            sessionId = sessionId,
            passengerCount = if (isMultiple && n >= 1) n else 0,
            pending = pending
        )

        val inserted = dao.insert(entity)
        if (inserted == -1L) return RecordResult.Duplicate

        return when {
            pending -> RecordResult.Pending(n)
            isFare -> RecordResult.Green(n)
            else -> RecordResult.Red(n)
        }
    }

    fun observeActive(): Flow<List<PaymentEntity>> = dao.observeActive()

    suspend fun exists(ref: String): Boolean = dao.exists(ref)

    suspend fun acceptPending(ref: String) = dao.resolvePending(ref, true)
    suspend fun rejectPending(ref: String) = dao.resolvePending(ref, false)
    suspend fun reclassify(ref: String, isFare: Boolean) = dao.reclassify(ref, isFare)

    companion object {
        const val MAX_PASSENGERS = 20
    }
}