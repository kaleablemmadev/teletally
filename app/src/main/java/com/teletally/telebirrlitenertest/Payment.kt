package com.teletally.paymentlitenertest

data class Payment(
    val reference: String,
    val amount: Int,
    val senderName: String,
    val receivedAt: Long,
)