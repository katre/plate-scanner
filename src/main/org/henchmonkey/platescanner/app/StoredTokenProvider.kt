package org.henchmonkey.platescanner.app

import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.henchmonkey.platescanner.data.TokenProvider
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore

/** Reads the saved token for each request, so that a change applies to the next one. */
class StoredTokenProvider(private val tokenStore: TokenStore) : TokenProvider {
    override fun getToken(): String? = try {
        // This is called on a background thread, which can wait.
        runBlocking { (tokenStore.state.first() as? TokenState.Saved)?.token }
    } catch (e: IOException) {
        // Lookups also work without a token.
        null
    }
}
