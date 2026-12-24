package org.henchmonkey.platescanner.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** @property iv a random value that decrypting needs; it is not secret */
class EncryptedToken(val iv: ByteArray, val ciphertext: ByteArray)

/** Encrypts the token. Each function throws a GeneralSecurityException if it fails. */
interface TokenCipher {
    /** Uses a new key, so nothing that was encrypted before can be decrypted. */
    fun encrypt(token: String): EncryptedToken

    fun decrypt(encrypted: EncryptedToken): String

    fun deleteKey()
}

/** Keeps the key in Android Keystore, which does not let the app, or a copy of it, read it. */
class KeystoreTokenCipher(private val keyName: String = "app_token") : TokenCipher {
    private val keyStore by lazy { KeyStore.getInstance(KEYSTORE).apply { load(null) } }

    override fun encrypt(token: String): EncryptedToken = keystoreCall {
        // A new key each time also replaces one that has stopped working.
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec
                .Builder(keyName, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
        EncryptedToken(cipher.iv, cipher.doFinal(token.toByteArray()))
    }

    override fun decrypt(encrypted: EncryptedToken): String = keystoreCall {
        val key = keyStore.getKey(keyName, null) as SecretKey?
            ?: throw KeyStoreException("The key does not exist")
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, encrypted.iv))
        String(cipher.doFinal(encrypted.ciphertext))
    }

    override fun deleteKey() = keystoreCall { keyStore.deleteEntry(keyName) }

    /** Some phones report Keystore problems with this unchecked exception. */
    private fun <T> keystoreCall(call: () -> T): T = try {
        call()
    } catch (e: ProviderException) {
        throw KeyStoreException(e)
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALGORITHM = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
    }
}
