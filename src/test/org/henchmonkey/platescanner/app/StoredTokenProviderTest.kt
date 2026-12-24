package org.henchmonkey.platescanner.app

import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoredTokenProviderTest {
    private fun providerFor(state: Flow<TokenState>) = StoredTokenProvider(
        object : TokenStore {
            override val state = state

            override suspend fun save(token: String) = throw UnsupportedOperationException()

            override suspend fun remove() = throw UnsupportedOperationException()
        },
    )

    @Test
    fun usesTheCurrentTokenEachTime() {
        val state = MutableStateFlow<TokenState>(TokenState.None)
        val provider = providerFor(state)
        assertNull(provider.getToken())

        state.value = TokenState.Saved("made-up-token-1")
        assertEquals("made-up-token-1", provider.getToken())
        state.value = TokenState.Saved("made-up-token-2")
        assertEquals("made-up-token-2", provider.getToken())
        state.value = TokenState.Lost
        assertNull(provider.getToken())
    }

    @Test
    fun hasNoTokenIfItCannotBeRead() {
        assertNull(providerFor(flow { throw IOException("made up") }).getToken())
    }
}
