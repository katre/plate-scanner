package org.henchmonkey.platescanner.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.henchmonkey.platescanner.data.isValidToken
import org.henchmonkey.platescanner.settings.TokenState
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
    onBack: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val typedToken = input.text.trim().toString()
    val token = (uiState.status as? AdminUiState.Status.Read)?.token
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.admin_title)) },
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
            Text(uiState.status.text(), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.admin_about))
            TokenField(input, isInvalid = typedToken.isNotEmpty() && !isValidToken(typedToken), onSave)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onSave, enabled = isValidToken(typedToken) && !uiState.isBusy) {
                    Text(stringResource(R.string.admin_save))
                }
                if (token is TokenState.Saved) RemoveButton(!uiState.isBusy, onRemove)
            }
            uiState.error?.let {
                Text(it.text(), color = MaterialTheme.colorScheme.error)
            }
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
