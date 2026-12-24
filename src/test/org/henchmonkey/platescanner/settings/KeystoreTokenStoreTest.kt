package org.henchmonkey.platescanner.settings

import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStoreException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Uses a cipher without Android Keystore. KeystoreInstrumentation checks the real one. */
@RunWith(RobolectricTestRunner::class)
class KeystoreTokenStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var file: File
    private val cipher = FakeCipher()

    @Before
    fun setUp() {
        file = File(folder.root, "test.preferences_pb")
    }

    /** Runs a block as if the app had just started. */
    private fun withStore(block: suspend CoroutineScope.(TokenStore) -> Unit) = runBlocking {
        val job = Job()
        try {
            block(KeystoreTokenStore(file, cipher, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun hasNoTokenAtFirst() = withStore { store ->
        assertEquals(TokenState.None, store.state.first())
    }

    @Test
    fun keepsATokenAfterARestart() {
        withStore { it.save(" made-up-token\n") }

        withStore { store ->
            assertEquals(TokenState.Saved("made-up-token"), store.state.first())
        }
    }

    @Test
    fun doesNotWriteTheTokenToTheFile() {
        withStore { it.save("made-up-token") }

        assertFalse("made-up-token" in file.readText(Charsets.ISO_8859_1))
    }

    @Test
    fun replacesTheToken() = withStore { store ->
        store.save("made-up-token-1")
        assertEquals(TokenState.Saved("made-up-token-1"), store.state.first())

        store.save("made-up-token-2")
        assertEquals(TokenState.Saved("made-up-token-2"), store.state.first())
    }

    @Test
    fun removesTheTokenAndItsKey() {
        withStore { store ->
            store.save("made-up-token")
            store.remove()
            assertEquals(TokenState.None, store.state.first())
        }

        assertNull(cipher.key)
    }

    @Test
    fun deletesATokenThatCannotBeDecrypted() {
        withStore { it.save("made-up-token") }
        val key = cipher.key
        cipher.key = null

        withStore { assertEquals(TokenState.Lost, it.state.first()) }

        // The token is gone, even if the key works again.
        cipher.key = key
        withStore { assertEquals(TokenState.Lost, it.state.first()) }
    }

    @Test
    fun savingOrRemovingEndsTheLostState() {
        for (change in listOf<suspend (TokenStore) -> Unit>({ it.save("new") }, { it.remove() })) {
            withStore { it.save("made-up-token") }
            cipher.key = null
            withStore { store ->
                assertEquals(TokenState.Lost, store.state.first())
                change(store)
            }
            withStore { assertFalse(it.state.first() == TokenState.Lost) }
        }
    }

    @Test
    fun treatsADamagedFileAsALostToken() {
        file.writeText("not a preferences file")

        withStore { assertEquals(TokenState.Lost, it.state.first()) }
    }

    @Test
    fun keepsTheOldTokenIfTheNewOneCannotBeEncrypted() {
        withStore { store ->
            store.save("made-up-token")
            cipher.failToEncrypt = true
            assertThrows(GeneralSecurityException::class.java) {
                runBlocking { store.save("new") }
            }
            assertEquals(TokenState.Saved("made-up-token"), store.state.first())
        }
    }

    @Test
    fun aStateDoesNotRevealTheToken() {
        assertEquals("Saved", TokenState.Saved("made-up-token").toString())
    }
}

private class FakeCipher : TokenCipher {
    var key: SecretKey? = null
    var failToEncrypt = false

    override fun encrypt(token: String): EncryptedToken {
        if (failToEncrypt) throw KeyStoreException("made up")
        key = KeyGenerator.getInstance("AES").generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return EncryptedToken(cipher.iv, cipher.doFinal(token.toByteArray()))
    }

    override fun decrypt(encrypted: EncryptedToken): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key ?: throw KeyStoreException("no key"),
            GCMParameterSpec(128, encrypted.iv),
        )
        return String(cipher.doFinal(encrypted.ciphertext))
    }

    override fun deleteKey() {
        key = null
    }
}
