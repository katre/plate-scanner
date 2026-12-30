package org.henchmonkey.platescanner.ui.results

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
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
import org.henchmonkey.platescanner.data.LookupError
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.henchmonkey.platescanner.ui.accessibility.ScreenTitle
import org.henchmonkey.platescanner.ui.accessibility.announce
import org.henchmonkey.platescanner.ui.accessibility.spellOut
import org.henchmonkey.platescanner.ui.menu.AppMenu
import org.henchmonkey.platescanner.ui.menu.HowsMyDrivingButton

/** Shows the tickets of a plate, or why they could not be looked up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    query: PlateQuery,
    uiState: ResultsUiState,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
    onRetryWithoutToken: () -> Unit,
    onOpenTicket: (Violation) -> Unit,
    onOpenAdmin: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    ScreenTitle(
                        stringResource(R.string.results_plate, query.plate, query.state),
                        spoken = stringResource(
                            R.string.results_plate,
                            spellOut(query.plate),
                            query.state,
                        ),
                    )
                },
                actions = {
                    TextButton(onClick = onEdit) { Text(stringResource(R.string.results_edit)) }
                    AppMenu(onOpenAdmin)
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier.padding(padding).fillMaxSize().announce(uiState.announcement(query)),
        ) {
            when (uiState) {
                ResultsUiState.Loading -> {
                    val description = stringResource(R.string.results_loading)
                    CircularProgressIndicator(
                        Modifier
                            .align(Alignment.Center)
                            .semantics { contentDescription = description },
                    )
                }
                is ResultsUiState.Failed -> Message(uiState.error.message()) {
                    Button(onClick = onRetry) { Text(stringResource(R.string.results_retry)) }
                    if (uiState.error == LookupResult.TokenRejected) {
                        OutlinedButton(onClick = onRetryWithoutToken) {
                            Text(stringResource(R.string.results_without_token))
                        }
                    }
                    if (uiState.error.canFixInAdmin()) {
                        OutlinedButton(onClick = onOpenAdmin) {
                            Text(stringResource(R.string.results_open_admin))
                        }
                    }
                    if (uiState.error == LookupResult.ServerError) HowsMyDrivingButton()
                }
                is ResultsUiState.Loaded ->
                    if (uiState.violations.isEmpty()) {
                        Message(stringResource(R.string.results_none, query.plate, query.state)) {
                            Text(stringResource(R.string.results_looked_up, uiState.lookedUpAt.format()))
                        }
                    } else {
                        TicketList(uiState, onOpenTicket)
                    }
            }
        }
    }
}

@Composable
private fun ResultsUiState.announcement(query: PlateQuery): String = when (this) {
    ResultsUiState.Loading -> stringResource(R.string.results_loading)
    is ResultsUiState.Failed -> error.message()
    is ResultsUiState.Loaded ->
        if (violations.isEmpty()) {
            stringResource(R.string.results_none, spellOut(query.plate), query.state)
        } else {
            pluralStringResource(R.plurals.results_count, summary.count, summary.count)
        }
}

@Composable
private fun Message(text: String, extra: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text)
        extra()
    }
}

private fun LookupError.canFixInAdmin(): Boolean =
    this == LookupResult.TokenRejected || this == LookupResult.RateLimited(usedToken = false)

@Composable
private fun LookupError.message(): String = when (this) {
    LookupResult.NetworkError -> stringResource(R.string.results_network_error)
    is LookupResult.RateLimited ->
        if (usedToken) {
            stringResource(R.string.results_rate_limited)
        } else {
            stringResource(R.string.results_rate_limited_without_token)
        }
    LookupResult.TokenRejected -> stringResource(R.string.results_token_rejected)
    LookupResult.ServerError -> stringResource(R.string.results_server_error)
}
