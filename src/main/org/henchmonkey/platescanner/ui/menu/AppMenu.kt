package org.henchmonkey.platescanner.ui.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

private const val HOWS_MY_DRIVING_URL = "https://howsmydrivingny.nyc/"

/** The menu button at the top of the main screens. */
@Composable
fun AppMenu(onOpenAdmin: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(
                painter = painterResource(R.drawable.menu_dots),
                contentDescription = stringResource(R.string.menu_open),
            )
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_admin)) },
                onClick = {
                    isOpen = false
                    onOpenAdmin()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_hows_my_driving)) },
                onClick = {
                    isOpen = false
                    uriHandler.openUri(HOWS_MY_DRIVING_URL)
                },
            )
        }
    }
}

/** Opens the same page as the menu, for when the app cannot show any tickets itself. */
@Composable
fun HowsMyDrivingButton() {
    val uriHandler = LocalUriHandler.current
    OutlinedButton(onClick = { uriHandler.openUri(HOWS_MY_DRIVING_URL) }) {
        Text(stringResource(R.string.menu_hows_my_driving))
    }
}
