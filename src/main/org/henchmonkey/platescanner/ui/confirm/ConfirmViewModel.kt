package org.henchmonkey.platescanner.ui.confirm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateState
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore

/** @property plate the text as the user typed it */
data class ConfirmUiState(val plate: String, val state: PlateState) {
    /** Null if the plate is not valid. */
    val query: PlateQuery? = PlateQuery.of(plate, state.code)
}

/** @param savedState keeps the user's text if Android closes the app in the background */
class ConfirmViewModel(
    private val savedState: SavedStateHandle,
    private val tokenStore: TokenStore,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        ConfirmUiState(
            plate = savedState[PLATE] ?: "",
            state = savedState.get<String>(STATE)?.let(PlateState::fromCode) ?: PlateState.NEW_YORK,
        ),
    )
    val uiState: StateFlow<ConfirmUiState> = mutableUiState.asStateFlow()

    /** Whether the saved token could not be read, so the user needs to enter it again. */
    val isTokenLost: StateFlow<Boolean> = tokenStore.state
        .map { it == TokenState.Lost }
        .catch { error ->
            if (error !is IOException) throw error
            // The Admin screen explains this.
            emit(false)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = false)

    /** Forgets that there was a token. */
    fun dismissLostToken() {
        viewModelScope.launch {
            try {
                tokenStore.remove()
            } catch (e: IOException) {
                // The message stays, so the user can try again.
            }
        }
    }

    fun setPlate(plate: String) {
        savedState[PLATE] = plate
        mutableUiState.value = uiState.value.copy(plate = plate)
    }

    fun setState(state: PlateState) {
        savedState[STATE] = state.code
        mutableUiState.value = uiState.value.copy(state = state)
    }

    private companion object {
        const val PLATE = "plate"
        const val STATE = "state"
    }
}
