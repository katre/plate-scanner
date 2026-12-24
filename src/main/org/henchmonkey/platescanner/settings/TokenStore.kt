package org.henchmonkey.platescanner.settings

import kotlinx.coroutines.flow.Flow

/** Keeps the user's Socrata app token on the phone. */
interface TokenStore {
    /** The current state, and then every change. Fails with an IOException if it cannot be read. */
    val state: Flow<TokenState>

    /**
     * Replaces any saved token, and removes whitespace around the new one.
     *
     * @throws java.io.IOException if it could not be written
     * @throws java.security.GeneralSecurityException if it could not be encrypted
     */
    suspend fun save(token: String)

    /** @throws java.io.IOException if it could not be removed */
    suspend fun remove()
}

sealed interface TokenState {
    data object None : TokenState

    data class Saved(val token: String) : TokenState {
        /** Leaves out the token, so that it cannot end up in a log. */
        override fun toString() = "Saved"
    }

    /**
     * There was a token, but it could not be decrypted and was deleted. The user needs to
     * enter it again. This lasts until a token is saved or removed.
     */
    data object Lost : TokenState
}
