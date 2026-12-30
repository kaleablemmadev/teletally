package com.teletally.telebirrlitenertest

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakePaymentDao : PaymentDao {
    private val store = mutableListOf<PaymentEntity>()
    private val flow = MutableStateFlow<List<PaymentEntity>>(emptyList())

    override suspend fun insert(payment: PaymentEntity): Long {
        if (store.any { it.reference == payment.reference }) return -1L
        store.add(payment)
        flow.value = store.toList()
        return store.size.toLong()
    }

    override fun observeActive(): Flow<List<PaymentEntity>> =
        flow.asStateFlow().map { rows ->
            rows.filter { it.sessionId == null }.sortedByDescending { it.receivedAt }
        }

    override fun observeBySession(sessionId: Long): Flow<List<PaymentEntity>> =
        flow.asStateFlow().map { rows ->
            rows.filter { it.sessionId == sessionId }.sortedByDescending { it.receivedAt }
        }

    override suspend fun getAll(): List<PaymentEntity> = store.toList()

    override suspend fun exists(ref: String): Boolean = store.any { it.reference == ref }

    override suspend fun resolvePending(ref: String, isFare: Boolean) {
        val idx = store.indexOfFirst { it.reference == ref }

        if (idx >= 0) {
            store[idx] = store[idx].copy(isFare = isFare, pending = false)
            flow.value = store.toList()
        }
    }

    override suspend fun reclassify(ref: String, isFare: Boolean) {
        val idx = store.indexOfFirst { it.reference == ref }

        if (idx >= 0) {
            store[idx] = store[idx].copy(isFare = isFare)
            flow.value = store.toList()
        }
    }

    override suspend fun archiveActive(sessionId: Long) {
        for (i in store.indices) {
            if (store[i].sessionId == null) store[i] = store[i].copy(sessionId = sessionId)
        }
        flow.value = store.toList()
    }

    override suspend fun oldestActiveTimestamp(): Long? =
        store.filter { it.sessionId == null }.minOfOrNull { it.receivedAt }

    override suspend fun rejectOldPending(cutoff: Long) {
        for (i in store.indices) {
            if (store[i].pending && store[i].receivedAt < cutoff) {
                store[i] = store[i].copy(pending = false, isFare = false)
            }
        }
        flow.value = store.toList()
    }

    override suspend fun deleteBefore(cutoff: Long) {
        store.removeAll { it.receivedAt < cutoff }
        flow.value = store.toList()
    }
}