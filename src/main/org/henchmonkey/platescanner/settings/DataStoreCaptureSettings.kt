package org.henchmonkey.platescanner.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Keeps the settings in a file of their own, so that a problem with it cannot lose the token.
 *
 * Create only one for each file.
 */
class DataStoreCaptureSettings(file: File, scope: CoroutineScope) : CaptureSettings {
    constructor(context: Context) : this(
        file = context.preferencesDataStoreFile("capture"),
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    )

    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = { file },
    )

    override val recognizesAutomatically: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error !is IOException) throw error
            emit(emptyPreferences())
        }
        .map { it[RECOGNIZES_AUTOMATICALLY] ?: true }
        .distinctUntilChanged()

    override suspend fun setRecognizesAutomatically(isOn: Boolean) {
        dataStore.edit { it[RECOGNIZES_AUTOMATICALLY] = isOn }
    }

    private companion object {
        val RECOGNIZES_AUTOMATICALLY = booleanPreferencesKey("recognizes_automatically")
    }
}
