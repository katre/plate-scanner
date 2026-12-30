package org.henchmonkey.platescanner.ui.confirm

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import org.henchmonkey.platescanner.domain.TextBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CropScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val photo: Bitmap = Bitmap.createBitmap(1000, 800, Bitmap.Config.ARGB_8888)
    private val crops = mutableListOf<TextBox>()
    private val restoration by lazy { StateRestorationTester(compose) }

    private fun showScreen(start: TextBox) = restoration.setContent {
        CropScreen(photo, start, onCrop = { crops += it }, onBack = {})
    }

    private fun crop(): TextBox {
        compose.onNodeWithText("Read this part").performClick()
        return compose.runOnIdle { crops.last() }
    }

    @Test
    fun startsWithTheWholePhotoOrThePlate() {
        showScreen(photo.bounds())
        assertEquals(TextBox(-300, 0, 1300, 800), crop())

        val plate = TextBox(300, 250, 500, 300)
        assertEquals(TextBox(300, 225, 500, 325), CropArea.around(plate).toBox())
    }

    @Test
    fun movesAndZoomsThePhoto() {
        showScreen(TextBox(400, 350, 600, 450))
        val image = compose.onNodeWithContentDescription("Photo to crop")

        // Moving the photo right and down shows what is further left and up.
        image.performTouchInput { swipe(center, center + Offset(width / 4f, height / 8f)) }
        val moved = crop()
        assertTrue("$moved", moved.left < 400 && moved.top < 350)
        assertEquals(200, moved.width)

        // Moving the fingers apart makes the photo larger, so less of it is in the frame.
        image.performTouchInput {
            val near = Offset(width / 10f, 0f)
            val far = Offset(width / 4f, 0f)
            pinch(center - near, center - far, center + near, center + far)
        }
        val zoomed = crop()
        assertTrue("$zoomed", zoomed.width in 100..150)
        assertEquals(moved.centerX, zoomed.centerX, 5.0)

        restoration.emulateSavedInstanceStateRestore()
        assertEquals(zoomed, crop())
    }

    @Test
    fun movesAndZoomsWithoutGestures() {
        showScreen(TextBox(400, 350, 600, 450))
        assertPosition("Zoomed in 8.0 times. The frame is 50 percent from the left and 50 percent from the top.")

        doAction("Zoom out")
        assertEquals(TextBox(350, 325, 650, 475), crop())
        doAction("Zoom in")
        doAction("Move the frame right")
        assertEquals(TextBox(450, 350, 650, 450), crop())
        doAction("Move the frame down")
        assertEquals(TextBox(450, 375, 650, 475), crop())
        assertPosition("Zoomed in 8.0 times. The frame is 55 percent from the left and 53 percent from the top.")
        doAction("Move the frame left")
        doAction("Move the frame up")
        assertEquals(TextBox(400, 350, 600, 450), crop())
    }

    private fun assertPosition(position: String) {
        compose.onNodeWithContentDescription("Photo to crop")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, position))
    }

    private fun doAction(label: String) {
        val actions = compose.onNodeWithContentDescription("Photo to crop")
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.single { it.label == label }.action() }
        compose.waitForIdle()
    }

    @Test
    fun keepsThePointBetweenTheFingers() {
        val area = CropArea(centerX = 500f, centerY = 400f, width = 400f)

        // The frame is 800 wide, so this point is at 600 in the photo.
        val zoomed = area.transform(fingers = Offset(200f, 0f), zoom = 2f)

        assertEquals(CropArea(centerX = 550f, centerY = 400f, width = 200f), zoomed)
        assertEquals(600f, zoomed.centerX + 200f * zoomed.width / 800, 0.01f)
    }

    @Test
    fun staysOnThePhotoAndLimitsTheZoom() {
        val area = CropArea(centerX = 500f, centerY = 400f, width = 400f)

        val moved = area.transform(pan = Offset(-9999f, 9999f))

        assertEquals(CropArea(centerX = 1000f, centerY = 0f, width = 400f), moved)
        assertEquals(100f, area.transform(zoom = 1000f).width, 0f)
        assertEquals("The whole photo", 1600f, area.transform(zoom = 0.001f).width, 0f)
    }

    private fun CropArea.transform(
        fingers: Offset = Offset.Zero,
        pan: Offset = Offset.Zero,
        zoom: Float = 1f,
    ) = transform(photo.width, photo.height, frameWidth = 800f, fingers, pan, zoom)
}
