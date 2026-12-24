package org.henchmonkey.platescanner.ui.admin

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.henchmonkey.platescanner.data.LookupError
import org.henchmonkey.platescanner.data.isValidToken
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore

data class AdminUiState(
    val status: Status = Status.Loading,
    val error: Error? = null,
    /** True while a token is being saved or removed. */
    val isBusy: Boolean = false,
    val test: Test? = null,
) {
    /** The last test, until the text or the saved token changes. */
    sealed interface Test {
        data object Running : Test

        /**
         * @property isSaved false if the user has only typed the token
         * @property error null if the token works
         */
        data class Done(val isSaved: Boolean, val error: LookupError?) : Test
    }

    sealed interface Status {
        data object Loading : Status

        data class Read(val token: TokenState) : Status

        data object Unavailable : Status
    }

    enum class Error { SAVE_FAILED, REMOVE_FAILED }
}

/** @param testToken returns null if a token works */
class AdminViewModel(
    private val tokenStore: TokenStore,
    private val testToken: suspend (String) -> LookupError?,
) : ViewModel() {
    /** What the user is typing. It is only kept in memory, because it is not encrypted. */
    val input = TextFieldState()

    private val mutableUiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = mutableUiState.asStateFlow()

    private var testJob: Job? = null

    init {
        viewModelScope.launch {
            tokenStore.state
                .catch { error ->
                    if (error !is IOException) throw error
                    mutableUiState.update { it.copy(status = AdminUiState.Status.Unavailable) }
                }
                .collect { token ->
                    mutableUiState.update { it.copy(status = AdminUiState.Status.Read(token)) }
                }
        }
        viewModelScope.launch {
            // The first value is the text at the start.
            snapshotFlow { input.text.toString() }.drop(1).collect { clearTest() }
        }
    }

    /** Does nothing if the text cannot be a token. */
    fun save() {
        val token = input.text.trim().toString()
        if (uiState.value.isBusy || !isValidToken(token)) return
        change(AdminUiState.Error.SAVE_FAILED) {
            tokenStore.save(token)
            input.clearText()
        }
    }

    fun remove() {
        if (!uiState.value.isBusy) change(AdminUiState.Error.REMOVE_FAILED) { tokenStore.remove() }
    }

    /** Tests the token that the user is typing, or the saved one if the field is empty. */
    fun test() {
        val typed = input.text.trim().toString()
        val saved = (uiState.value.status as? AdminUiState.Status.Read)?.token as? TokenState.Saved
        val token = typed.ifEmpty { saved?.token } ?: return
        if (uiState.value.isBusy || !isValidToken(token)) return
        clearTest()
        mutableUiState.update { it.copy(test = AdminUiState.Test.Running, error = null) }
        testJob = viewModelScope.launch {
            val error = testToken(token)
            val result = AdminUiState.Test.Done(isSaved = typed.isEmpty(), error)
            mutableUiState.update { it.copy(test = result) }
        }
    }

    private fun clearTest() {
        testJob?.cancel()
        mutableUiState.update { it.copy(test = null) }
    }

    private fun change(errorIfFailed: AdminUiState.Error, block: suspend () -> Unit) {
        clearTest()
        mutableUiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val error = try {
                block()
                null
            } catch (e: IOException) {
                errorIfFailed
            } catch (e: GeneralSecurityException) {
                errorIfFailed
            }
            mutableUiState.update { it.copy(isBusy = false, error = error) }
        }
    }
}
