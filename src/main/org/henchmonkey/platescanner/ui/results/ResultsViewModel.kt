package org.henchmonkey.platescanner.ui.results

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery

sealed interface ResultsUiState {
    data object Loading : ResultsUiState

    data class Loaded(val result: LookupResult) : ResultsUiState
}

/** Looks up a plate as soon as it is created. */
class ResultsViewModel(
    val query: PlateQuery,
    private val findViolations: suspend (PlateQuery) -> LookupResult,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<ResultsUiState>(ResultsUiState.Loading)
    val uiState: StateFlow<ResultsUiState> = mutableUiState.asStateFlow()

    init {
        lookUp()
    }

    /** Tries again after an error. */
    fun retry() {
        if (uiState.value != ResultsUiState.Loading) lookUp()
    }

    private fun lookUp() {
        mutableUiState.value = ResultsUiState.Loading
        viewModelScope.launch {
            mutableUiState.value = ResultsUiState.Loaded(findViolations(query))
        }
    }
}
