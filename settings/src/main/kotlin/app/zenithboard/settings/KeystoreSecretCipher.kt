package app.zenithboard.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seals secrets with AES-GCM under a key that is generated inside, and never leaves, the
 * Android Keystore. Each sealed value carries its own random IV, so sealing the same key
 * twice produces different ciphertexts.
 */
@Singleton
class KeystoreSecretCipher
    @Inject
    constructor() : SecretCipher {

        private val key: SecretKey by lazy { loadOrCreateKey() }

        override fun encrypt(plain: ByteArray): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            return iv + cipher.doFinal(plain)
        }

        override fun decrypt(cipherText: ByteArray): ByteArray {
            require(cipherText.size > IV_LENGTH_BYTES) { "Sealed value is too short" }
            val iv = cipherText.copyOfRange(0, IV_LENGTH_BYTES)
            val body = cipherText.copyOfRange(IV_LENGTH_BYTES, cipherText.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            return cipher.doFinal(body)
        }

        private fun loadOrCreateKey(): SecretKey {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

            val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build()
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(spec)
            return generator.generateKey()
        }

        private companion object {
            const val ANDROID_KEYSTORE = "AndroidKeyStore"
            const val KEY_ALIAS = "zenithboard.secrets"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val KEY_SIZE_BITS = 256
            const val TAG_LENGTH_BITS = 128
            const val IV_LENGTH_BYTES = 12
        }
    }
