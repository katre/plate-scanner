package org.henchmonkey.platescanner.ui.results

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery

/** Shows the tickets of a plate, or why they could not be looked up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    query: PlateQuery,
    uiState: ResultsUiState,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.results_plate, query.plate, query.state)) },
                actions = {
                    TextButton(onClick = onEdit) { Text(stringResource(R.string.results_edit)) }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (uiState) {
                ResultsUiState.Loading -> {
                    val description = stringResource(R.string.results_loading)
                    CircularProgressIndicator(
                        Modifier.semantics { contentDescription = description },
                    )
                }
                is ResultsUiState.Loaded -> {
                    Text(uiState.result.message(query))
                    if (uiState.result !is LookupResult.Success) {
                        Button(onClick = onRetry) { Text(stringResource(R.string.results_retry)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LookupResult.message(query: PlateQuery): String = when (this) {
    is LookupResult.Success ->
        if (violations.isEmpty()) {
            stringResource(R.string.results_none, query.plate, query.state)
        } else {
            pluralStringResource(R.plurals.results_count, violations.size, violations.size)
        }
    LookupResult.NetworkError -> stringResource(R.string.results_network_error)
    is LookupResult.RateLimited -> stringResource(R.string.results_rate_limited)
    LookupResult.TokenRejected -> stringResource(R.string.results_token_rejected)
    LookupResult.ServerError -> stringResource(R.string.results_server_error)
}
