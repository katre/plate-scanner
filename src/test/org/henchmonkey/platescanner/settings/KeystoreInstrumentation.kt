package org.henchmonkey.platescanner.settings

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.util.Log
import java.io.File
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Checks saving a token with the real Android Keystore, which Robolectric does not have. */
class KeystoreInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        val results = Bundle()
        val passed = try {
            runBlocking { checkTokenStore() }
            true
        } catch (e: Throwable) {
            results.putString("error", Log.getStackTraceString(e))
            false
        }
        finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }

    private suspend fun checkTokenStore() {
        val file = File(targetContext.cacheDir, "test.preferences_pb").apply { delete() }
        withStore(file) { store ->
            checkState(TokenState.None, store)
            store.save("made-up-token-1")
            store.save("made-up-token-2")
            checkState(TokenState.Saved("made-up-token-2"), store)
        }
        // As after the app restarts.
        withStore(file) { store -> checkState(TokenState.Saved("made-up-token-2"), store) }

        KeystoreTokenCipher(KEY_NAME).deleteKey()
        withStore(file) { store -> checkState(TokenState.Lost, store) }
        withStore(file) { store ->
            checkState(TokenState.Lost, store)
            store.save("made-up-token-3")
            checkState(TokenState.Saved("made-up-token-3"), store)
            store.remove()
            checkState(TokenState.None, store)
        }
        checkDecryptingNeedsTheRightKey()
    }

    private fun checkDecryptingNeedsTheRightKey() {
        val cipher = KeystoreTokenCipher(KEY_NAME)
        val old = cipher.encrypt("made-up-token")
        cipher.encrypt("made-up-token")
        try {
            cipher.decrypt(old)
        } catch (e: GeneralSecurityException) {
            return
        } finally {
            cipher.deleteKey()
        }
        throw AssertionError("Decrypted a token with the wrong key")
    }

    private suspend fun withStore(file: File, block: suspend (TokenStore) -> Unit) {
        // Only one store can use the file at a time.
        val job = Job()
        try {
            val scope = CoroutineScope(Dispatchers.IO + job)
            block(KeystoreTokenStore(file, KeystoreTokenCipher(KEY_NAME), scope))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun checkState(expected: TokenState, store: TokenStore) {
        val actual = store.state.first()
        if (actual != expected) throw AssertionError("Expected $expected, but was $actual")
    }

    private companion object {
        const val KEY_NAME = "test_token"
    }
}
