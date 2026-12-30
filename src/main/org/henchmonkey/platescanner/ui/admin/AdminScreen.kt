package org.henchmonkey.platescanner.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.data.isValidToken
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.ui.accessibility.ScreenTitle
import org.henchmonkey.platescanner.ui.accessibility.announce
import org.henchmonkey.platescanner.ui.menu.BackButton

private const val INSTRUCTIONS_URL = "https://dev.socrata.com/docs/app-tokens"

/** Lets the user save or remove their Socrata app token. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    uiState: AdminUiState,
    input: TextFieldState,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onTest: () -> Unit,
    onBack: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val typedToken = input.text.trim().toString()
    val token = (uiState.status as? AdminUiState.Status.Read)?.token
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(stringResource(R.string.admin_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val status = uiState.status.text()
            Text(
                status,
                modifier = Modifier.announce(status.ifEmpty { null }),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.admin_about))
            TokenField(input, isInvalid = typedToken.isNotEmpty() && !isValidToken(typedToken), onSave)
            // Moves buttons to another line if they do not fit.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onSave, enabled = isValidToken(typedToken) && !uiState.isBusy) {
                    Text(stringResource(R.string.admin_save))
                }
                OutlinedButton(
                    onClick = onTest,
                    enabled = !uiState.isBusy && uiState.test != AdminUiState.Test.Running &&
                        if (typedToken.isEmpty()) {
                            token is TokenState.Saved
                        } else {
                            isValidToken(typedToken)
                        },
                ) {
                    Text(stringResource(R.string.admin_test))
                }
                if (token is TokenState.Saved) RemoveButton(!uiState.isBusy, onRemove)
            }
            uiState.error?.text()?.let {
                Text(it, Modifier.announce(it), color = MaterialTheme.colorScheme.error)
            }
            uiState.test?.let { TestResult(it) }
            TextButton(onClick = { uriHandler.openUri(INSTRUCTIONS_URL) }) {
                Text(stringResource(R.string.admin_instructions))
            }
        }
    }
}

/** This kind of field hides the text, does not let it be copied, and turns off suggestions. */
@Composable
private fun TokenField(input: TextFieldState, isInvalid: Boolean, onSave: () -> Unit) {
    var isVisible by remember { mutableStateOf(false) }
    OutlinedSecureTextField(
        state = input,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.admin_token)) },
        trailingIcon = {
            TextButton(onClick = { isVisible = !isVisible }) {
                Text(stringResource(if (isVisible) R.string.admin_hide else R.string.admin_show))
            }
        },
        supportingText = {
            if (isInvalid) Text(stringResource(R.string.admin_token_invalid))
        },
        isError = isInvalid,
        textObfuscationMode = if (isVisible) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.Hidden
        },
        onKeyboardAction = { onSave() },
    )
}

@Composable
private fun TestResult(test: AdminUiState.Test) {
    val isError = test is AdminUiState.Test.Done && test.error != null
    Text(
        test.text(),
        modifier = Modifier.announce(test.text()),
        color = if (isError) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
}

/** Asks for confirmation first. */
@Composable
private fun RemoveButton(enabled: Boolean, onRemove: () -> Unit) {
    var isAsking by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { isAsking = true }, enabled = enabled) {
        Text(stringResource(R.string.admin_remove))
    }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(R.string.admin_remove_title)) },
            text = { Text(stringResource(R.string.admin_remove_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        onRemove()
                    },
                ) {
                    Text(stringResource(R.string.admin_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { isAsking = false }) {
                    Text(stringResource(R.string.admin_cancel))
                }
            },
        )
    }
}

@Composable
private fun AdminUiState.Status.text(): String = when (this) {
    AdminUiState.Status.Loading -> ""
    AdminUiState.Status.Unavailable -> stringResource(R.string.admin_token_unavailable)
    is AdminUiState.Status.Read -> when (val token = token) {
        TokenState.None -> stringResource(R.string.admin_no_token)
        TokenState.Lost -> stringResource(R.string.admin_token_lost)
        is TokenState.Saved ->
            // The end of a very short token would reveal too much of it.
            if (token.token.length >= 12) {
                stringResource(R.string.admin_token_saved_ending, token.token.takeLast(4))
            } else {
                stringResource(R.string.admin_token_saved)
            }
    }
}

@Composable
private fun AdminUiState.Error.text(): String = when (this) {
    AdminUiState.Error.SAVE_FAILED -> stringResource(R.string.admin_save_failed)
    AdminUiState.Error.REMOVE_FAILED -> stringResource(R.string.admin_remove_failed)
}

@Composable
private fun AdminUiState.Test.text(): String = when (this) {
    AdminUiState.Test.Running -> stringResource(R.string.admin_test_running)
    is AdminUiState.Test.Done -> when (error) {
        null ->
            if (isSaved) {
                stringResource(R.string.admin_test_saved_works)
            } else {
                stringResource(R.string.admin_test_typed_works)
            }
        LookupResult.TokenRejected -> stringResource(R.string.admin_test_rejected)
        LookupResult.NetworkError -> stringResource(R.string.admin_test_network_error)
        is LookupResult.RateLimited, LookupResult.ServerError ->
            stringResource(R.string.admin_test_server_error)
    }
}
