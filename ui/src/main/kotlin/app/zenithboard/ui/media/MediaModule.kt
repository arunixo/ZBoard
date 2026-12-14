package app.zenithboard.ui.media

import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.settings.HttpClientProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import javax.inject.Qualifier
import javax.inject.Singleton

/** The OkHttp client image loading goes through; it never connects by itself. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class MediaHttpClient

/**
 * Hands every image request to the policy-checked, proxy-routed client.
 *
 * Coil brings its own HTTP stack, which would bypass the proxy tunnel and Local-Only mode.
 * Installing this interceptor on the client Coil uses closes that gap: the request is
 * executed by the same client the GIF search used, so an image can only load when the
 * search itself was allowed.
 */
class RoutedImageInterceptor(private val http: HttpClientProvider) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        // Interceptors run on OkHttp's own threads, never on the main thread.
        val client = runBlocking { http.clientFor(NetworkPurpose.GIF_SEARCH) }
        return client.newCall(chain.request()).execute()
    }
}

@Module
@InstallIn(SingletonComponent::class)
object MediaModule {

    @Provides
    @Singleton
    @MediaHttpClient
    fun imageHttpClient(http: HttpClientProvider): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(RoutedImageInterceptor(http)).build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MediaBindingModule {

    @Binds
    abstract fun bindMediaRepository(implementation: GiphyClient): MediaRepository
}
