package com.teletally.telebirrlitenertest

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "payments")
data class PaymentEntity (
    @PrimaryKey val reference: String,
    val amount: Int,
    val senderName: String,
    val receivedAt: Long,
    val isFare: Boolean,
    val sessionId: Long? = null,
    val passengerCount: Int = 1,
    val pending: Boolean = false,
)