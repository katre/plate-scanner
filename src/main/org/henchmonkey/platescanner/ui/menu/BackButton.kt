package org.henchmonkey.platescanner.ui.menu

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

/** The arrow at the top of screens that were opened from another one. */
@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.menu_back),
            contentDescription = stringResource(R.string.menu_back),
        )
    }
}
