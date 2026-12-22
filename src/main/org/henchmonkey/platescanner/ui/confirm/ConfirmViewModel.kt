package org.henchmonkey.platescanner.ui.confirm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateState

/** @property plate the text as the user typed it */
data class ConfirmUiState(val plate: String, val state: PlateState) {
    /** Null if the plate is not valid. */
    val query: PlateQuery? = PlateQuery.of(plate, state.code)
}

/** @param savedState keeps the user's text if Android closes the app in the background */
class ConfirmViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        ConfirmUiState(
            plate = savedState[PLATE] ?: "",
            state = savedState.get<String>(STATE)?.let(PlateState::fromCode) ?: PlateState.NEW_YORK,
        ),
    )
    val uiState: StateFlow<ConfirmUiState> = mutableUiState.asStateFlow()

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
