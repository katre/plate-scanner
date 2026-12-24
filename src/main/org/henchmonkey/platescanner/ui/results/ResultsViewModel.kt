package org.henchmonkey.platescanner.ui.results

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.henchmonkey.platescanner.data.LookupError
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.henchmonkey.platescanner.domain.ViolationSummary
import org.henchmonkey.platescanner.domain.newestFirst

sealed interface ResultsUiState {
    data object Loading : ResultsUiState

    /** @property violations starts with the newest */
    data class Loaded(
        val summary: ViolationSummary,
        val violations: List<Violation>,
        val lookedUpAt: Instant,
    ) : ResultsUiState

    data class Failed(val error: LookupError) : ResultsUiState
}

/** Looks up a plate as soon as it is created. */
class ResultsViewModel(
    val query: PlateQuery,
    private val clock: Clock = Clock.systemUTC(),
    private val findViolations: suspend (PlateQuery, useToken: Boolean) -> LookupResult,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<ResultsUiState>(ResultsUiState.Loading)
    val uiState: StateFlow<ResultsUiState> = mutableUiState.asStateFlow()

    init {
        lookUp(useToken = true)
    }

    /** Tries again after an error, with the token that is saved now. */
    fun retry() {
        if (uiState.value is ResultsUiState.Failed) lookUp(useToken = true)
    }

    /** Tries again after an error, without the saved token. */
    fun retryWithoutToken() {
        if (uiState.value is ResultsUiState.Failed) lookUp(useToken = false)
    }

    private fun lookUp(useToken: Boolean) {
        mutableUiState.value = ResultsUiState.Loading
        viewModelScope.launch {
            mutableUiState.value = when (val result = findViolations(query, useToken)) {
                is LookupResult.Success -> loaded(result.violations)
                is LookupError -> ResultsUiState.Failed(result)
            }
        }
    }

    private fun loaded(violations: List<Violation>): ResultsUiState.Loaded {
        val now = clock.instant()
        return ResultsUiState.Loaded(
            summary = ViolationSummary.of(violations, today = now.atZone(NEW_YORK).toLocalDate()),
            violations = violations.newestFirst(),
            lookedUpAt = now,
        )
    }

    private companion object {
        val NEW_YORK: ZoneId = ZoneId.of("America/New_York")
    }
}
