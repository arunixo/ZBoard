package app.zenithboard.settings

import app.zenithboard.core.privacy.NetworkPurpose
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

class ProxyTunnelTest {

    @Test
    fun socksProxyKeepsTheHostnameUnresolvedSoDnsStaysAtTheProxy() {
        val client = ProxyTunnel.buildClient(
            proxyUrl = "socks5://user:secret@proxy.local:1080",
            isBlocked = { false },
            purpose = NetworkPurpose.VOICE_TRANSCRIPTION,
        )

        assertEquals(Proxy.Type.SOCKS, client.proxy?.type())
        val address = checkNotNull(client.proxy?.address() as? InetSocketAddress) { "expected a proxy address" }
        assertTrue(address.isUnresolved)
        assertEquals("proxy.local", address.hostName)
        assertEquals(1080, address.port)
    }

    @Test
    fun httpProxyUsesTheGivenPort() {
        val client = ProxyTunnel.buildClient("http://127.0.0.1:3128", { false }, NetworkPurpose.TRANSLATION)

        assertEquals(Proxy.Type.HTTP, client.proxy?.type())
        assertEquals(3128, (client.proxy?.address() as InetSocketAddress).port)
    }

    @Test
    fun withoutAProxyAddressTheClientConnectsDirectly() {
        val client = ProxyTunnel.buildClient(null, { false }, NetworkPurpose.UPDATE_CHECK)

        assertNull(client.proxy)
    }

    @Test
    fun anInvalidProxyAddressIsRejectedBeforeAnyRequestIsBuilt() {
        try {
            ProxyTunnel.buildClient("proxy.local", { false }, NetworkPurpose.UPDATE_CHECK)
            fail("expected rejection")
        } catch (expected: IllegalArgumentException) {
            assertFalse(expected.message.orEmpty().contains("proxy.local"))
        }
    }

    @Test
    fun localOnlyInterceptorRefusesRequestsWhileBlocked() {
        val interceptor = LocalOnlyInterceptor(isBlocked = { true }, purpose = NetworkPurpose.VOICE_TRANSCRIPTION)

        try {
            interceptor.intercept(FakeChain(okResponse()))
            fail("expected the request to be refused")
        } catch (expected: NetworkBlockedException) {
            assertTrue(expected.message.orEmpty().contains(NetworkPurpose.VOICE_TRANSCRIPTION.name))
        }
    }

    @Test
    fun localOnlyInterceptorLetsRequestsThroughWhenNotBlocked() {
        val response = okResponse()
        val interceptor = LocalOnlyInterceptor(isBlocked = { false }, purpose = NetworkPurpose.UPDATE_CHECK)

        assertSame(response, interceptor.intercept(FakeChain(response)))
    }

    private fun okResponse(): Response = Response.Builder()
        .request(Request.Builder().url("https://example.invalid/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .build()

    private class FakeChain(private val response: Response) : Interceptor.Chain {
        override fun call(): Call = throw UnsupportedOperationException("not needed in this test")
        override fun request(): Request = response.request
        override fun proceed(request: Request): Response = response
        override fun connection(): Connection? = null
        override fun connectTimeoutMillis(): Int = 0
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 0
        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 0
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }
}
