package org.henchmonkey.platescanner.ui.capture

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    private var shutter by mutableStateOf(ShutterState.Ready)
    private var recognizesAutomatically by mutableStateOf<Boolean?>(true)
    private val previewSizes = mutableListOf<Size>()
    private val zooms = mutableListOf<Float>()

    private fun showScreen() = compose.setContent {
        CaptureScreen(
            camera = camera,
            shutter = shutter,
            recognizesAutomatically = recognizesAutomatically,
            preview = { modifier -> Text("Made-up preview", modifier) },
            onAllowCamera = { taps += "allow" },
            onTakePhoto = { previewSizes += it },
            onTorchChange = { taps += "torch $it" },
            onZoom = { zooms += it },
            onRecognizesAutomaticallyChange = { taps += "recognize $it" },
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
    fun takesOnePhotoAtATime() {
        camera = PlateCameraState.Running(isTorchOn = null, zoom = null)
        showScreen()

        compose.onNodeWithContentDescription("Take photo").performClick()
        val preview = compose.onNodeWithText("Made-up preview").fetchSemanticsNode().size
        assertEquals(listOf(Size(preview.width.toFloat(), preview.height.toFloat())), previewSizes)

        shutter = ShutterState.Taking
        compose.onNodeWithContentDescription("Taking photo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").assertDoesNotExist()

        shutter = ShutterState.Failed
        compose.onNodeWithText(FAILED)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, FAILED))
        compose.onNodeWithContentDescription("Take photo").performClick()
        assertEquals(2, previewSizes.size)
    }

    @Test
    fun turnsTheTorchOnAndOff() {
        camera = PlateCameraState.Running(isTorchOn = false, zoom = null)
        showScreen()
        compose.onNodeWithText("Made-up preview").assertIsDisplayed()

        compose.onNodeWithContentDescription("Turn torch on").performClick()
        camera = PlateCameraState.Running(isTorchOn = true, zoom = null)
        compose.onNodeWithContentDescription("Turn torch off").performClick()
        assertEquals(listOf("torch true", "torch false"), taps)

        camera = PlateCameraState.Running(isTorchOn = null, zoom = null)
        compose.onNodeWithContentDescription("Turn torch on").assertDoesNotExist()
        compose.onNodeWithContentDescription("Turn torch off").assertDoesNotExist()
    }

    @Test
    fun changesWhetherToRecognizePlatesAutomatically() {
        camera = PlateCameraState.Running(isTorchOn = null, zoom = null)
        showScreen()

        compose.onNodeWithText(RECOGNIZE).assertIsOn().performClick()
        recognizesAutomatically = false
        compose.onNodeWithText(RECOGNIZE).assertIsOff().performClick()
        assertEquals(listOf("recognize false", "recognize true"), taps)

        recognizesAutomatically = null
        compose.onNodeWithText(RECOGNIZE).assertDoesNotExist()
        recognizesAutomatically = true
        camera = PlateCameraState.Failed
        compose.onNodeWithText(RECOGNIZE).assertDoesNotExist()
    }

    @Test
    fun zoomsWithTwoFingers() {
        camera = PlateCameraState.Running(isTorchOn = null, zoom = CameraZoom(1f, max = 8f))
        showScreen()
        val preview = compose.onNodeWithContentDescription(PREVIEW)

        preview.performTouchInput { swipe(center, center + Offset(width / 4f, 0f)) }
        assertEquals(emptyList<Float>(), zooms)

        preview.performTouchInput {
            val near = Offset(width / 10f, 0f)
            val far = Offset(width / 4f, 0f)
            pinch(center - near, center - far, center + near, center + far)
        }
        // The fingers end 2.5 times as far apart, but have to move a little before it zooms.
        val factor = zooms.reduce(Float::times)
        assertTrue("$factor", factor in 1.5f..2.5f)
    }

    @Test
    fun zoomsWithoutGestures() {
        camera = PlateCameraState.Running(isTorchOn = null, zoom = CameraZoom(1.5f, max = 8f))
        showScreen()
        val preview = compose.onNodeWithContentDescription(PREVIEW)
        preview.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Zoomed in 1.5 times"),
        )

        val actions = preview.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Zoom in", "Zoom out"), actions.map { it.label })
        compose.runOnUiThread { actions.forEach { it.action() } }
        assertEquals(listOf(1.5f, 1 / 1.5f), zooms)
    }

    @Test
    fun doesNotOfferToZoomIfTheCameraCannot() {
        camera = PlateCameraState.Running(isTorchOn = null, zoom = null)
        showScreen()

        compose.onNodeWithContentDescription(PREVIEW)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        compose.onNodeWithContentDescription("Zoom to", substring = true).assertDoesNotExist()
    }

    @Test
    fun zoomsWithAButton() {
        fun zoomTo(ratio: Float) {
            camera = PlateCameraState.Running(isTorchOn = null, zoom = CameraZoom(ratio, max = 8f))
        }
        zoomTo(1f)
        showScreen()

        compose.onNodeWithText("1×").performClick()
        zoomTo(2.5f)
        compose.onNodeWithText("2.5×").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zoom to 4 times").performClick()
        zoomTo(4f)
        compose.onNodeWithText("4×").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zoom to 1 times").performClick()

        assertEquals(listOf(2f, 4 / 2.5f, 1 / 4f), zooms)
    }

    @Test
    fun choosesTheNextZoom() {
        fun next(ratio: Float, max: Float) = CameraZoom(ratio, max).next

        assertEquals(listOf(2f, 4f, 1f), listOf(1f, 2f, 4f).map { next(it, max = 8f) })
        assertEquals("Almost 2 already", 4f, next(1.99f, max = 8f))
        assertEquals("Beyond the last one", 1f, next(7f, max = 8f))
        assertEquals("No 4", 1f, next(2f, max = 3f))
        assertEquals("Not even 2", 1.5f, next(1f, max = 1.5f))
        assertEquals(1f, next(1.5f, max = 1.5f))
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun fitsAPhoneOnItsSide() {
        camera = PlateCameraState.Running(isTorchOn = false, zoom = CameraZoom(1f, max = 8f))
        showScreen()

        compose.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Turn torch on").assertIsDisplayed()
        compose.onNodeWithText("1×").assertIsDisplayed()
        compose.onNodeWithText(RECOGNIZE).assertIsDisplayed()
        compose.onNodeWithText("Pick a photo").assertIsDisplayed()
        compose.onNodeWithText("Type a plate").assertIsDisplayed()
    }

    private companion object {
        const val PREVIEW = "Camera preview, with a frame for the plate"
        const val RECOGNIZE = "Recognize plates automatically"
        const val FAILED = "The photo could not be taken. Try again."
    }
}
