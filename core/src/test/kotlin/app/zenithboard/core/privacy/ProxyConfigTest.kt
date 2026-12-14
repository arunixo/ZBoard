package app.zenithboard.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyConfigTest {

    @Test
    fun parsesHttpProxyWithExplicitPort() {
        val config = ProxyConfig.parse("http://127.0.0.1:3128")

        assertEquals(ProxyType.HTTP, config.type)
        assertEquals("127.0.0.1", config.host)
        assertEquals(3128, config.port)
        assertFalse(config.hasCredentials)
    }

    @Test
    fun parsesSocksProxyWithPercentEncodedCredentials() {
        val config = ProxyConfig.parse("socks5://zen%40user:p%3Ass@localhost:1080")

        assertEquals(ProxyType.SOCKS5, config.type)
        assertEquals("zen@user", config.username)
        assertEquals("p:ss", config.password)
        assertTrue(config.hasCredentials)
    }

    @Test
    fun appliesTheDefaultPortWhenNoneIsGiven() {
        assertEquals(1080, ProxyConfig.parse("socks5://proxy.local").port)
        assertEquals(8080, ProxyConfig.parse("http://proxy.local").port)
    }

    @Test
    fun parsesBracketedIpv6Literal() {
        val config = ProxyConfig.parse("socks5://[::1]:1080")

        assertEquals("::1", config.host)
        assertEquals(1080, config.port)
    }

    @Test
    fun redactedFormNeverContainsThePassword() {
        val config = ProxyConfig.parse("http://alice:hunter2@proxy.local:8080")

        assertEquals("http://alice@proxy.local:8080", config.redacted())
        assertFalse(config.redacted().contains("hunter2"))
    }

    @Test
    fun rejectsAddressesThatAreNotProxyUrls() {
        val rejected = listOf(
            "",
            "   ",
            "proxy.local:1080",
            "ftp://proxy.local:1080",
            "http://",
            "http://proxy.local:0",
            "http://proxy.local:70000",
            "http://:8080",
            "http://proxy.local:8080/path",
        )

        for (address in rejected) {
            try {
                ProxyConfig.parse(address)
                throw AssertionError("expected rejection for '$address'")
            } catch (expected: IllegalArgumentException) {
                // The message is a fixed string and never echoes the rejected input.
                assertFalse(expected.message.orEmpty().contains("proxy.local:1080/path"))
            }
        }
    }
}
