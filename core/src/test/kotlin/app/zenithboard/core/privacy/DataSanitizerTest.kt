package app.zenithboard.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataSanitizerTest {

    @Test
    fun redactsEmails() {
        val out = DataSanitizer.sanitize("failed to sync for john.doe@example.com")
        assertFalse(out.contains("john.doe@example.com"))
        assertTrue(DataSanitizer.isRedacted(out))
    }

    @Test
    fun redactsUrls() {
        val out = DataSanitizer.sanitize("GET https://api.example.com/v1/user?token=abc failed")
        assertFalse(out.contains("api.example.com"))
        assertTrue(DataSanitizer.isRedacted(out))
    }

    @Test
    fun redactsPhoneNumbers() {
        val out = DataSanitizer.sanitize("call to +8801711223344 timed out")
        assertFalse(out.contains("8801711223344"))
        assertTrue(DataSanitizer.isRedacted(out))
    }

    @Test
    fun redactsIpAddresses() {
        val out = DataSanitizer.sanitize("connection to 192.168.10.44 refused")
        assertFalse(out.contains("192.168.10.44"))
        assertTrue(DataSanitizer.isRedacted(out))
    }

    @Test
    fun redactsLongTokens() {
        val out = DataSanitizer.sanitize("key aK9dP2qLr8sT5vW1xY3zB6nM4cJ7hG0fE= rejected")
        assertFalse(out.contains("aK9dP2qLr8sT5vW1xY3zB6nM4cJ7hG0fE="))
    }

    @Test
    fun leavesOrdinaryTextUntouched() {
        val message = "pack bn.json downloaded, 3 rows parsed"
        assertEquals(message, DataSanitizer.sanitize(message))
    }

    @Test
    fun throwableMessagesAreSanitized() {
        val out = DataSanitizer.sanitizeThrowable(IllegalStateException("bad key for user@example.com"))
        assertFalse(out.contains("user@example.com"))
        assertTrue(out.startsWith("IllegalStateException"))
    }
}
