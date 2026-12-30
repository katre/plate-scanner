package org.henchmonkey.platescanner.ui.confirm

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateState
import org.henchmonkey.platescanner.ui.accessibility.ScreenTitle
import org.henchmonkey.platescanner.ui.accessibility.announce
import org.henchmonkey.platescanner.ui.accessibility.spellOut
import org.henchmonkey.platescanner.ui.menu.AppMenu
import org.henchmonkey.platescanner.ui.menu.BackButton

/** Lets the user enter or correct a plate and state before looking them up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmScreen(
    uiState: ConfirmUiState,
    isTokenLost: Boolean,
    onDismissLostToken: () -> Unit,
    onRetakePhoto: () -> Unit,
    onCropPhoto: () -> Unit,
    onPlateChange: (String) -> Unit,
    onStateChange: (PlateState) -> Unit,
    onLookUp: (PlateQuery) -> Unit,
    onOpenAdmin: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(stringResource(R.string.confirm_title)) },
                navigationIcon = { BackButton(onBack) },
                actions = { AppMenu(onOpenAdmin) },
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
            if (isTokenLost) LostTokenMessage(onOpenAdmin, onDismissLostToken)
            PhotoSection(uiState.photo, onRetakePhoto, onCropPhoto)
            PlateField(uiState, onPlateChange, onLookUp)
            if (uiState.otherPlates.isNotEmpty()) OtherPlates(uiState.otherPlates, onPlateChange)
            StatePicker(uiState.state, onStateChange)
            Button(
                onClick = { uiState.query?.let(onLookUp) },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.query != null,
            ) {
                Text(stringResource(R.string.confirm_look_up))
            }
        }
    }
}

@Composable
private fun LostTokenMessage(onOpenAdmin: () -> Unit, onDismiss: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.confirm_token_lost))
            FlowRow {
                TextButton(onClick = onOpenAdmin) {
                    Text(stringResource(R.string.confirm_open_admin))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.confirm_dismiss)) }
            }
        }
    }
}

@Composable
private fun PhotoSection(photo: PlatePhoto, onRetake: () -> Unit, onCrop: () -> Unit) {
    val message = when (photo) {
        PlatePhoto.None -> return
        PlatePhoto.Reading -> stringResource(R.string.confirm_photo_reading)
        PlatePhoto.Failed -> stringResource(R.string.confirm_photo_failed)
        is PlatePhoto.Read ->
            photo.plates.firstOrNull()
                ?.let { stringResource(R.string.confirm_photo_read_as, spellOut(it)) }
                ?: stringResource(R.string.confirm_photo_no_plate)
    }
    Column(
        modifier = Modifier.announce(message),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (photo) {
            PlatePhoto.Reading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            is PlatePhoto.Read -> {
                val isPlateFound = photo.plates.isNotEmpty()
                Image(
                    bitmap = remember(photo.image) { photo.image.asImageBitmap() },
                    contentDescription =
                        if (isPlateFound) message else stringResource(R.string.confirm_photo),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                )
                if (!isPlateFound) Text(message)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRetake) {
                        Text(stringResource(R.string.confirm_retake))
                    }
                    OutlinedButton(onClick = onCrop) {
                        Text(stringResource(R.string.confirm_crop))
                    }
                }
            }
            else -> Text(message)
        }
    }
}

@Composable
private fun OtherPlates(plates: List<String>, onSelect: (String) -> Unit) {
    Column {
        Text(stringResource(R.string.confirm_other_readings))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (plate in plates) {
                SuggestionChip(
                    onClick = { onSelect(plate) },
                    label = {
                        Text(plate, Modifier.semantics { contentDescription = spellOut(plate) })
                    },
                )
            }
        }
    }
}

@Composable
private fun PlateField(
    uiState: ConfirmUiState,
    onPlateChange: (String) -> Unit,
    onLookUp: (PlateQuery) -> Unit,
) {
    val isInvalid = uiState.plate.isNotBlank() && uiState.query == null
    OutlinedTextField(
        value = uiState.plate,
        onValueChange = onPlateChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.confirm_plate)) },
        supportingText = {
            if (isInvalid) Text(stringResource(R.string.confirm_plate_invalid))
        },
        isError = isInvalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Search,
        ),
        keyboardActions = KeyboardActions(onSearch = { uiState.query?.let(onLookUp) }),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatePicker(selected: PlateState, onSelect: (PlateState) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = isOpen, onExpandedChange = { isOpen = it }) {
        OutlinedTextField(
            value = selected.label(),
            onValueChange = {},
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            readOnly = true,
            label = { Text(stringResource(R.string.confirm_state)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isOpen) },
            singleLine = true,
        )
        ExposedDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            for (state in PlateState.ALL) {
                DropdownMenuItem(
                    text = { Text(state.label()) },
                    onClick = {
                        onSelect(state)
                        isOpen = false
                    },
                )
            }
        }
    }
}

@Composable
private fun PlateState.label() = stringResource(R.string.confirm_state_option, name, code)
