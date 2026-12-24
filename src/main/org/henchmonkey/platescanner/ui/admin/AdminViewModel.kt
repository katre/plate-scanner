package org.henchmonkey.platescanner.ui.admin

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.henchmonkey.platescanner.data.isValidToken
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore

data class AdminUiState(
    val status: Status = Status.Loading,
    val error: Error? = null,
    /** True while a token is being saved or removed. */
    val isBusy: Boolean = false,
) {
    sealed interface Status {
        data object Loading : Status

        data class Read(val token: TokenState) : Status

        data object Unavailable : Status
    }

    enum class Error { SAVE_FAILED, REMOVE_FAILED }
}

class AdminViewModel(private val tokenStore: TokenStore) : ViewModel() {
    /** What the user is typing. It is only kept in memory, because it is not encrypted. */
    val input = TextFieldState()

    private val mutableUiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = mutableUiState.asStateFlow()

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

    private fun change(errorIfFailed: AdminUiState.Error, block: suspend () -> Unit) {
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
