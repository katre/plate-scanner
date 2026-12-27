package org.henchmonkey.platescanner.ui.capture

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class CaptureScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val taps = mutableListOf<String>()
    private var camera by mutableStateOf<PlateCameraState?>(null)

    private fun showScreen() = compose.setContent {
        CaptureScreen(
            camera = camera,
            preview = { modifier -> Text("Made-up preview", modifier) },
            onAllowCamera = { taps += "allow" },
            onTorchChange = { taps += "torch $it" },
            onPickPhoto = { taps += "pick" },
            onTypePlate = { taps += "type" },
            onOpenAdmin = { taps += "admin" },
        )
    }

    @Test
    fun offersOtherWaysToEnterAPlateWithoutTheCamera() {
        for (state in listOf(null, PlateCameraState.Starting, PlateCameraState.Failed)) {
            camera = state
            if (state == null) showScreen()
            taps.clear()

            compose.onNodeWithText("Pick a photo").performClick()
            compose.onNodeWithText("Type a plate").performClick()

            assertEquals(listOf("pick", "type"), taps)
            compose.onNodeWithText("Made-up preview").assertDoesNotExist()
        }
        compose.onNodeWithText("The camera cannot be used", substring = true).assertIsDisplayed()
    }

    @Test
    fun opensAdmin() {
        showScreen()

        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Admin").performClick()

        assertEquals(listOf("admin"), taps)
    }

    @Test
    fun asksForPermission() {
        showScreen()

        compose.onNodeWithText("Allow camera").performClick()

        assertEquals(listOf("allow"), taps)
    }

    @Test
    fun turnsTheTorchOnAndOff() {
        camera = PlateCameraState.Running(isTorchOn = false)
        showScreen()
        compose.onNodeWithText("Made-up preview").assertIsDisplayed()

        compose.onNodeWithContentDescription("Turn torch on").performClick()
        camera = PlateCameraState.Running(isTorchOn = true)
        compose.onNodeWithContentDescription("Turn torch off").performClick()
        assertEquals(listOf("torch true", "torch false"), taps)

        camera = PlateCameraState.Running(isTorchOn = null)
        compose.onNodeWithContentDescription("Turn torch on").assertDoesNotExist()
        compose.onNodeWithContentDescription("Turn torch off").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun fitsAPhoneOnItsSide() {
        camera = PlateCameraState.Running(isTorchOn = false)
        showScreen()

        compose.onNodeWithContentDescription("Turn torch on").assertIsDisplayed()
        compose.onNodeWithText("Pick a photo").assertIsDisplayed()
        compose.onNodeWithText("Type a plate").assertIsDisplayed()
    }
}
