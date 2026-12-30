package org.henchmonkey.platescanner.ui.accessibility

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics

/**
 * The title at the top of a screen.
 *
 * @param spoken what a screen reader says instead of the text
 */
@Composable
fun ScreenTitle(text: String, spoken: String = text) {
    Text(
        text,
        modifier = Modifier.semantics {
            heading()
            if (spoken != text) contentDescription = spoken
        },
    )
}

/**
 * Makes a screen reader say a message when it appears or changes. It still reads what is in
 * this as usual.
 *
 * This is a pane title because Compose tells Android when one appears. A live region is only
 * announced when it changes, so it would have to be there before the message.
 *
 * @param message null to say nothing
 */
fun Modifier.announce(message: String?): Modifier =
    if (message == null) this else semantics { paneTitle = message }

/** Makes a screen reader read these as one item, such as a name and its value. */
fun Modifier.readTogether(): Modifier = semantics(mergeDescendants = true) {}

/** Makes a screen reader say each character of a plate, so that O and 0 sound different. */
fun spellOut(plate: String): String = plate.toList().joinToString(" ")
