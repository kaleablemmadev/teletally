#!/usr/bin/env kotlin

package com.teletally.paymentlitenertest

import com.teletally.telebirrlitenertest.PaymentParser
import org.junit.Assert.*
import org.junit.Test

class PaymentParserTest {

    private val sample = """
        Dear Kaleab 
        You have received ETB 900.00 from Lemma Gebre(2519****3446) 303344 on 12/12/2026 17:47:55. Your transaction number is DLC6H6GHG4. Your current E-Money Account balance is ETB 1,491.63.
        Thank you for using telebirr
        Ethio telecom
    """.trimIndent()

    @Test fun parsesRealSample() {
        val p = PaymentParser.parse("Telebirr", sample, 1700000000000L)
        assertNotNull(p)
        assertEquals(900, p!!.amount)
        assertEquals("Lemma Gebre", p.senderName)
        assertEquals("DLC6H6GHG4", p.reference)
        assertEquals(1700000000000L, p.receivedAt)
    }

    @Test fun emptyTextReturnsNull() {
        assertNull(PaymentParser.parse("", "", 0L))
    }

    @Test fun partialMessageReturnsNull() {
        assertNull(PaymentParser.parse("Telebirr", "You have received ETB 900.00", 0L))
    }
    @Test
    fun parsesDetailsSplitAcrossNotificationFields() {
        val text = "You have received ETB 900.00"
        val bigText = """
        You have received ETB 900.00 from Lemma Gebre(2519****3446).
        Your transaction number is DLC6H6GHG4.
    """.trimIndent()

        val combinedBody = "$text\n$bigText"
        val payment = PaymentParser.parse("Telebirr", combinedBody, 1000L)

        assertNotNull(payment)
        assertEquals(900, payment!!.amount)
        assertEquals("Lemma Gebre", payment.senderName)
        assertEquals("DLC6H6GHG4", payment.reference)
    }

    @Test fun badAmountReturnsNull() {
        val text = "You have received ETB abc from X(Y). transaction number is REF123"
        assertNull(PaymentParser.parse("Telebirr", text, 0L))
    }

    @Test fun commaAmountIsParsed() {
        val text = "You have received ETB 1,200.00 from X(Y). transaction number is REF123"
        assertEquals(1200, PaymentParser.parse("", text, 0L)?.amount)
    }

    @Test
    fun decimalAmountIsCurrentlyTruncated() {
        val text = "You have received ETB 900.50 from X(Y). transaction number is REF123"

        assertEquals(900, PaymentParser.parse("", text, 0L)?.amount)
    }

    @Test
    fun missingSenderReturnsNull() {
        val text = "You have received ETB 900.00 transaction number is REF123"

        assertNull(PaymentParser.parse("", text, 0L))
    }

    @Test
    fun missingReferenceReturnsNull() {
        val text = "You have received ETB 900.00 from X(Y)"

        assertNull(PaymentParser.parse("", text, 0L))
    }
}