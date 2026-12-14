package app.zenithboard

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import app.zenithboard.core.privacy.PrivacyGuard
import app.zenithboard.ui.media.MediaHttpClient
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class ZenithApplication : Application(), ImageLoaderFactory {
    /** Every image request is executed by the policy-checked client (see MediaModule). */
    @Inject
    @MediaHttpClient
    lateinit var imageHttpClient: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        // Logs exist only in debuggable builds, and even there only through the sanitizer,
        // which strips anything that looks like user content before it reaches the sink.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            PrivacyGuard.sink = { tag, message -> Log.d(tag, message) }
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { imageHttpClient }
            .build()
}
