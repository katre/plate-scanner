package org.henchmonkey.platescanner.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.File
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Keeps the encrypted token in a file, and its key in Android Keystore.
 *
 * Create only one for each file.
 */
class KeystoreTokenStore(
    file: File,
    private val cipher: TokenCipher,
    scope: CoroutineScope,
) : TokenStore {
    constructor(context: Context) : this(
        file = context.preferencesDataStoreFile("settings"),
        cipher = KeystoreTokenCipher(),
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    )

    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        // A damaged file is the same to the user as a token that cannot be decrypted.
        corruptionHandler = ReplaceFileCorruptionHandler { preferencesOf(LOST to true) },
        scope = scope,
        produceFile = { file },
    )

    override val state: Flow<TokenState> =
        dataStore.data.map(::readState).distinctUntilChanged().flowOn(Dispatchers.IO)

    override suspend fun save(token: String) = withContext(Dispatchers.IO) {
        val encrypted = cipher.encrypt(token.trim())
        dataStore.edit {
            it.clearToken()
            it[IV] = encrypted.iv
            it[CIPHERTEXT] = encrypted.ciphertext
        }
        Unit
    }

    override suspend fun remove() = withContext(Dispatchers.IO) {
        dataStore.edit { it.clearToken() }
        try {
            cipher.deleteKey()
        } catch (e: GeneralSecurityException) {
            // The token is gone, so the key is useless.
        }
    }

    private suspend fun readState(preferences: Preferences): TokenState {
        val iv = preferences[IV]
        val ciphertext = preferences[CIPHERTEXT]
        if (iv == null || ciphertext == null) {
            return if (preferences[LOST] == true) TokenState.Lost else TokenState.None
        }
        return try {
            TokenState.Saved(cipher.decrypt(EncryptedToken(iv, ciphertext)))
        } catch (e: GeneralSecurityException) {
            dataStore.edit {
                // Keep a token that was saved in the meantime.
                if (it[CIPHERTEXT].contentEquals(ciphertext)) {
                    it.clearToken()
                    it[LOST] = true
                }
            }
            TokenState.Lost
        }
    }

    private fun MutablePreferences.clearToken() {
        remove(IV)
        remove(CIPHERTEXT)
        remove(LOST)
    }

    private companion object {
        val IV = byteArrayPreferencesKey("token_iv")
        val CIPHERTEXT = byteArrayPreferencesKey("token_ciphertext")
        val LOST = booleanPreferencesKey("token_lost")
    }
}
