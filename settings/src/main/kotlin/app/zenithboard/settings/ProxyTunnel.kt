package app.zenithboard.settings

import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.privacy.ProxyConfig
import app.zenithboard.core.privacy.ProxyType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Raised when a feature tries to use the network while Local-Only mode is on. */
class NetworkBlockedException(purpose: NetworkPurpose) :
    IOException("Network access is disabled in Local-Only mode (${purpose.name})")

/** Hands out OkHttp clients that honour the user's privacy choices for one purpose. */
interface HttpClientProvider {

    /** The policy verdict first, so callers can explain a refusal before building a request. */
    suspend fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean): NetworkDecision

    /** A client routed through the user's proxy, or a direct client when none is configured. */
    suspend fun clientFor(purpose: NetworkPurpose): OkHttpClient
}

/**
 * The optional proxy tunnel.
 *
 * Every cloud call in the app goes through [clientFor]. When the user has configured a
 * proxy, the client routes all traffic — DNS resolution included, because the proxy
 * address stays unresolved — through that proxy, so the service never sees the device's
 * own address. When Local-Only is on, an interceptor refuses each request as a second
 * line of defence behind the policy check.
 */
@Singleton
class ProxyTunnel
    @Inject
    constructor(
        private val repository: SettingsRepository,
        @ApplicationScope scope: CoroutineScope,
    ) : HttpClientProvider {

        @Volatile
        private var networkBlocked: Boolean = false

        init {
            scope.launch {
                repository.settings.onEach { networkBlocked = it.localOnly }.collect()
            }
        }

        override suspend fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean): NetworkDecision {
            val settings = repository.current()
            val hasCredential = when (purpose) {
                NetworkPurpose.VOICE_TRANSCRIPTION -> !settings.voiceApiKey.isNullOrBlank()
                NetworkPurpose.TRANSLATION -> !settings.translationApiKey.isNullOrBlank()
                NetworkPurpose.AI_WRITING -> !settings.translationApiKey.isNullOrBlank()
                NetworkPurpose.GIF_SEARCH -> !settings.gifApiKey.isNullOrBlank()
                else -> true
            }
            return settings.toNetworkPolicy().decide(purpose, fieldIncognito, hasCredential)
        }

        override suspend fun clientFor(purpose: NetworkPurpose): OkHttpClient =
            buildClient(repository.current().proxyUrl, isBlocked = { networkBlocked }, purpose = purpose)

        companion object {

            /**
             * Builds a client from a proxy address. Kept free of Android types so the routing
             * rules are unit tested on the JVM.
             *
             * Privacy baseline of every client: no cookies, no cache, no automatic retries
             * (a retry would re-send a voice recording without asking) and conservative
             * timeouts.
             */
            internal fun buildClient(proxyUrl: String?, isBlocked: () -> Boolean, purpose: NetworkPurpose): OkHttpClient {
                val builder = OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(60, TimeUnit.SECONDS)
                    .cookieJar(CookieJar.NO_COOKIES)
                    .retryOnConnectionFailure(false)
                    .addInterceptor(LocalOnlyInterceptor(isBlocked, purpose))

                if (!proxyUrl.isNullOrBlank()) {
                    val config = ProxyConfig.parse(proxyUrl)
                    // Unresolved on purpose: the hostname travels to the proxy, which performs
                    // the DNS lookup, so local DNS cannot reveal which service was contacted.
                    val address = InetSocketAddress.createUnresolved(config.host, config.port)
                    builder.proxy(Proxy(config.type.toJavaType(), address))
                    if (config.hasCredentials) {
                        val header = Credentials.basic(config.username.orEmpty(), config.password.orEmpty())
                        builder.proxyAuthenticator(
                            Authenticator { _, response ->
                                response.request.newBuilder()
                                    .header("Proxy-Authorization", header)
                                    .build()
                            },
                        )
                    }
                }
                return builder.build()
            }

            private fun ProxyType.toJavaType(): Proxy.Type = when (this) {
                ProxyType.HTTP -> Proxy.Type.HTTP
                ProxyType.SOCKS5 -> Proxy.Type.SOCKS
            }
        }
    }

/** Refuses every call while Local-Only mode is active, whatever tried to make it. */
class LocalOnlyInterceptor(private val isBlocked: () -> Boolean, private val purpose: NetworkPurpose) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        if (isBlocked()) throw NetworkBlockedException(purpose)
        return chain.proceed(chain.request())
    }
}

/** Convenience for building a request that carries the user's API key and nothing else identifying. */
fun Request.Builder.bearerAuthorization(apiKey: String): Request.Builder = header("Authorization", "Bearer $apiKey")
