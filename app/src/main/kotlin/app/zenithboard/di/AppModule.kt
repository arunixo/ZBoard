package app.zenithboard.di

import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.core.privacy.AnalyticsDimension
import app.zenithboard.core.privacy.AnalyticsEvent
import app.zenithboard.core.privacy.AnalyticsGate
import app.zenithboard.core.privacy.PrivacyGuard
import app.zenithboard.core.privacy.PrivacyProfile
import app.zenithboard.core.privacy.PrivacyProfileMatcher
import app.zenithboard.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /**
     * The package-name to privacy-profile matcher, kept in a singleton and fed by the
     * user's per-app overrides whenever the settings change.
     */
    @Provides
    @Singleton
    fun privacyProfileMatcher(
        settings: SettingsRepository,
        @ApplicationScope scope: CoroutineScope,
    ): PrivacyProfileMatcher {
        val matcher = PrivacyProfileMatcher()
        scope.launch {
            settings.settings.collect { current ->
                matcher.setOverrides(
                    current.packageProfiles
                        .mapNotNull { (pkg, id) -> PrivacyProfile.byId(id)?.let { pkg to it } }
                        .toMap(),
                )
            }
        }
        return matcher
    }

    /**
     * The keyboard's analytics are a closed vocabulary of events with numeric
     * dimensions, and their only transport is the sanitized debug log: in a release
     * build the log has no sink, so nothing is recorded anywhere. In Local-Only mode
     * the gate drops events before they even reach that log.
     */
    @Provides
    @Singleton
    fun analyticsGate(
        settings: SettingsRepository,
        @ApplicationScope scope: CoroutineScope,
    ): AnalyticsGate {
        val localOnly = AtomicBoolean(false)
        scope.launch { settings.settings.collect { localOnly.set(it.localOnly) } }
        return AnalyticsGate(
            localOnly = { localOnly.get() },
            transport = { event: AnalyticsEvent, dimensions: Map<AnalyticsDimension, Long> ->
                PrivacyGuard.log("ZenithAnalytics", "$event $dimensions")
            },
        )
    }
}
