// SessionDao.kt
package com.teletally.telebirrlitenertest

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: Session): Long

    @Query("SELECT * FROM sessions ORDER BY endedAt DESC")
    fun observeAll(): Flow<List<Session>>

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM payments WHERE sessionId = :sessionId")
    suspend fun deletePaymentsBySession(sessionId: Long)

    @Query("SELECT COUNT(*) FROM payments WHERE sessionId = :sessionId AND isFare = 1 AND pending = 0")
    suspend fun greenCountForSession(sessionId: Long): Int

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE sessionId = :sessionId AND isFare = 1 AND pending = 0")
    suspend fun totalForSession(sessionId: Long): Int

    @Query("SELECT COUNT(*) FROM payments WHERE sessionId = :sessionId AND (isFare = 0 OR pending = 1)")
    suspend fun checkCountForSession(sessionId: Long): Int

    @Query("DELETE FROM sessions WHERE startedAt < :cutoff")
    suspend fun deleteBefore(cutoff: Long)
}