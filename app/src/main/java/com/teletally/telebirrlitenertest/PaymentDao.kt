// PaymentDao.kt
package com.teletally.telebirrlitenertest

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(payment: PaymentEntity): Long

    @Query("SELECT * FROM payments WHERE sessionId IS NULL ORDER BY receivedAt DESC")
    fun observeActive(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY receivedAt DESC")
    suspend fun getAll(): List<PaymentEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM payments WHERE reference = :ref)")
    suspend fun exists(ref: String): Boolean

    @Query("UPDATE payments SET pending = 0, isFare = :isFare WHERE reference = :ref")
    suspend fun resolvePending(ref: String, isFare: Boolean)

    @Query("UPDATE payments SET isFare = :isFare WHERE reference = :ref")
    suspend fun reclassify(ref: String, isFare: Boolean)

    @Query("UPDATE payments SET sessionId = :sessionId WHERE sessionId IS NULL")
    suspend fun archiveActive(sessionId: Long)

    @Query("SELECT MIN(receivedAt) FROM payments WHERE sessionId IS NULL")
    suspend fun oldestActiveTimestamp(): Long?

    @Query("UPDATE payments SET pending = 0, isFare = 0 WHERE pending = 1 AND receivedAt < :cutoff")
    suspend fun rejectOldPending(cutoff: Long)

    @Query("SELECT * FROM payments WHERE sessionId = :sessionId ORDER BY receivedAt DESC")
    fun observeBySession(sessionId: Long): Flow<List<PaymentEntity>>

    @Query("""
    DELETE FROM payments
    WHERE receivedAt < :cutoff
    OR sessionId IN (
        SELECT id FROM sessions WHERE startedAt < :cutoff
    )
""")
    suspend fun deleteBefore(cutoff: Long)
}