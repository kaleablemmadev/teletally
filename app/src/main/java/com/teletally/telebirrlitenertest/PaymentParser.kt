package com.teletally.telebirrlitenertest

import com.teletally.paymentlitenertest.Payment

object PaymentParser {
    private val AMOUNT_REGEX = Regex("""You have received ETB\s+([\d,]+(?:\.\d+)?)""")
    private val SENDER_REGEX = Regex("""from\s+(.+?)\s*\(""")
    private val REFERENCE_REGEX = Regex("""transaction number is\s+([A-Za-z0-9]+)""")

    fun parse(title: String, text: String, receivedAt: Long): Payment? {
        val combined = "$title\n$text"
        val amountStr = AMOUNT_REGEX.find(combined)?.groupValues?.get(1) ?: return null
        val sender    = SENDER_REGEX.find(combined)?.groupValues?.get(1)?.trim() ?: return null
        val reference = REFERENCE_REGEX.find(combined)?.groupValues?.get(1) ?: return null

        val amount = amountStr.replace(",", "").toDoubleOrNull()?.toInt() ?: return null
        return Payment(
            reference = reference,
            amount = amount,
            senderName = sender,
            receivedAt = receivedAt
        )
    }
}