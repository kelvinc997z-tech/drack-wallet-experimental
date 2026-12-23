package com.example.moneymanager

import org.junit.Assert.assertEquals
import org.junit.Test

/** Jumlah di Catat diketik lewat keyboard angka HP: hanya angka, tanpa nol di depan, paling banyak 12 digit. */
class AmountDigitsTest {
    @Test fun keepsDigitsOnly() {
        assertEquals("50000", amountDigits("50.000"))
        assertEquals("1250000", amountDigits("Rp 1,250,000"))
        assertEquals("", amountDigits("abc -"))
    }

    @Test fun dropsLeadingZeros() {
        assertEquals("", amountDigits("0"))
        assertEquals("75", amountDigits("0075"))
    }

    @Test fun stopsAtTwelveDigits() = assertEquals("123456789012", amountDigits("1234567890123456"))
}
