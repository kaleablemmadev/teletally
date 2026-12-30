package com.teletally.telebirrlitenertest

data class CountingState(
    val countingOn: Boolean,
    val greenCount: Int,
    val totalBirr: Int,
    val checkCount: Int,
    val lastTelebirrAt: Long,
    val voiceEnabled: Boolean,
)