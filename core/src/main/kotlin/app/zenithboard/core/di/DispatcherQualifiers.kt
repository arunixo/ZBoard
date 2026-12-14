package app.zenithboard.core.di

import javax.inject.Qualifier

/** The coroutine scope that lives as long as the process (dictionary warm-up, settings sync). */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope

/** The dispatcher for blocking work: files, Keystore, DataStore. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class IoDispatcher

/** The dispatcher for CPU-bound work: dictionary lookups, gesture decoding. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class DefaultDispatcher
