package org.henchmonkey.platescanner.ui.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.henchmonkey.platescanner.ui.menu.AppMenu

/** The first screen, where the user chooses how to enter a plate. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(onPickPhoto: () -> Unit, onTypePlate: () -> Unit, onOpenAdmin: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.capture_title)) },
                actions = { AppMenu(onOpenAdmin) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.capture_instructions))
            Button(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.capture_pick_photo))
            }
            OutlinedButton(onClick = onTypePlate, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.capture_type_plate))
            }
        }
    }
}
