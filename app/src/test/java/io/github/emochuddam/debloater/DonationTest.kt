package io.github.emochuddam.debloater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DonationTest {
    @Test fun validAmountsUseTwoDecimalPlaces() {
        assertEquals("50.00", donationAmount("50"))
        assertEquals("125.50", donationAmount(" 125.5 "))
        assertEquals("0.01", donationAmount("0.01"))
    }

    @Test fun invalidAmountsCannotBeSentToPaymentApps() {
        for (value in listOf("", "0", "-1", "1.234", "1e2", "99999999", "1&pa=someone")) {
            assertNull(value, donationAmount(value))
        }
    }
}
