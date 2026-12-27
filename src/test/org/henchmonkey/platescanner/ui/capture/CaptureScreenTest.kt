package org.henchmonkey.platescanner.ui.capture

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptureScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun offersEachWayToEnterAPlate() {
        val taps = mutableListOf<String>()
        compose.setContent {
            CaptureScreen(
                onPickPhoto = { taps += "pick" },
                onTypePlate = { taps += "type" },
                onOpenAdmin = { taps += "admin" },
            )
        }

        compose.onNodeWithText("Pick a photo").performClick()
        compose.onNodeWithText("Type a plate").performClick()
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Admin").performClick()

        assertEquals(listOf("pick", "type", "admin"), taps)
    }
}
