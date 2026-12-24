package org.henchmonkey.platescanner.settings

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow

/** Keeps the token in memory. */
class FakeTokenStore(token: TokenState = TokenState.None) : TokenStore {
    override val state = MutableStateFlow(token)

    /** Makes saving and removing fail. */
    var isBroken = false

    override suspend fun save(token: String) {
        if (isBroken) throw IOException("made up")
        state.value = TokenState.Saved(token.trim())
    }

    override suspend fun remove() {
        if (isBroken) throw IOException("made up")
        state.value = TokenState.None
    }
}
