package app.zenithboard.settings

import app.zenithboard.core.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.Base64
import javax.inject.Inject

/** Symmetric cipher used to seal secrets before they are persisted. */
interface SecretCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(cipherText: ByteArray): ByteArray
}

/**
 * Seals API keys for storage and opens them again on demand.
 *
 * The sealed form is what DataStore sees: an opaque Base64 string. Plain key material
 * exists only on the caller's stack for the duration of a request and is never logged.
 */
class SecretStore
    @Inject
    constructor(
        private val cipher: SecretCipher,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {

        suspend fun seal(value: String?): String? = value?.let { key ->
            withContext(io) { Base64.getEncoder().encodeToString(cipher.encrypt(key.toByteArray(Charsets.UTF_8))) }
        }

        suspend fun unseal(sealed: String?): String? = sealed?.let { blob ->
            withContext(io) { String(cipher.decrypt(Base64.getDecoder().decode(blob)), Charsets.UTF_8) }
        }
    }
