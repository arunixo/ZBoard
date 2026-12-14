package app.zenithboard.settings

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SecretStoreTest {

    /** Reverses the bytes: trivially breakable, but enough to prove the round trip. */
    private class ReversingCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain.reversedArray()
        override fun decrypt(cipherText: ByteArray): ByteArray = cipherText.reversedArray()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sealThenUnsealReturnsTheOriginalKey() = runTest {
        val store = SecretStore(ReversingCipher(), StandardTestDispatcher(testScheduler))

        val sealed = store.seal("sk-live-123")
        val opened = store.unseal(sealed)

        assertEquals("sk-live-123", opened)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sealedFormDoesNotContainThePlainKey() = runTest {
        val store = SecretStore(ReversingCipher(), StandardTestDispatcher(testScheduler))

        val sealed = store.seal("sk-live-123").orEmpty()

        assertFalse(sealed.contains("sk-live-123"))
        assertFalse(sealed.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun nullSealsToNullAndUnsealsToNull() = runTest {
        val store = SecretStore(ReversingCipher(), StandardTestDispatcher(testScheduler))

        assertNull(store.seal(null))
        assertNull(store.unseal(null))
    }
}
