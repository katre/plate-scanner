package org.henchmonkey.platescanner.app

import android.Manifest
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateReading
import org.henchmonkey.platescanner.domain.Violation
import org.henchmonkey.platescanner.settings.FakeCaptureSettings
import org.henchmonkey.platescanner.settings.FakeTokenStore
import org.henchmonkey.platescanner.ui.capture.CameraZoom
import org.henchmonkey.platescanner.ui.capture.CaptureException
import org.henchmonkey.platescanner.ui.capture.PlateCamera
import org.henchmonkey.platescanner.ui.capture.PlateCameraState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Checks moving between the screens, without using the network. */
@RunWith(RobolectricTestRunner::class)
class PlateScannerAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val queries = mutableListOf<PlateQuery>()
    private var result: LookupResult =
        LookupResult.Success(listOf(Violation("1", type = "CROSSWALK"), Violation("2")))

    /** Picks a photo without showing Android's photo picker. */
    private val photoPicker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                if (contract is RequestPermission) {
                    permissionRequests++
                    if (isCameraAllowed) {
                        shadowOf(RuntimeEnvironment.getApplication())
                            .grantPermissions(Manifest.permission.CAMERA)
                    }
                    dispatchResult(requestCode, isCameraAllowed)
                } else {
                    dispatchResult(requestCode, pickedPhoto)
                }
            }
        }
    }
    private var pickedPhoto: Uri? = Uri.parse("content://made-up/photo")

    private var permissionRequests = 0
    private var isCameraAllowed = false
    private val camera = FakeCamera()
    private val captureSettings = FakeCaptureSettings()

    /** What the camera sees in the frame. */
    private var framedPlate = "CROP123"

    private fun showApp() {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides photoPicker) {
                App()
            }
        }
    }

    @Composable
    private fun App() {
        PlateScannerApp(
            findViolations = { query, _ ->
                queries += query
                result
            },
            testToken = { null },
            tokenStore = FakeTokenStore(),
            captureSettings = captureSettings,
            camera = camera,
            plateRecognizer = { photo ->
                val plate = when {
                    photo.width == 100 -> "XYZ9876"
                    photo.height == CAMERA_PHOTO_HEIGHT -> "WHOLE99"
                    else -> framedPlate
                }
                PlateReading(listOf(plate), state = null, box = null)
            },
            loadPhoto = { uri ->
                assertEquals(pickedPhoto, uri)
                Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888)
            },
        )
    }

    @Test
    fun usesTheCameraOnlyOnTheCaptureScreen() {
        isCameraAllowed = true
        showApp()
        compose.onNodeWithText("Made-up preview").assertIsDisplayed()
        assertEquals(1, permissionRequests)

        compose.onNodeWithContentDescription("Turn torch on").performClick()
        compose.onNodeWithContentDescription("Turn torch off").assertIsDisplayed()

        compose.onNodeWithText("Type a plate").performClick()
        compose.waitForIdle()
        assertEquals(0, camera.users)

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(1, camera.users)
    }

    @Test
    fun zoomsTheCamera() {
        isCameraAllowed = true
        showApp()
        val preview = compose.onNodeWithContentDescription("Camera preview", substring = true)

        val actions = preview.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.single { it.label == "Zoom in" }.action() }

        preview.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Zoomed in 1.5 times"),
        )
    }

    @Test
    fun takesAPhotoAndRetakesIt() {
        isCameraAllowed = true
        showApp()

        compose.onNodeWithContentDescription("Take photo").performClick()
        camera.photo.completeExceptionally(CaptureException(null))
        compose.onNodeWithText("The photo could not be taken", substring = true).assertIsDisplayed()

        camera.photo = CompletableDeferred()
        compose.onNodeWithContentDescription("Take photo").performClick()
        camera.photo.complete(cameraPhoto())
        // It reads only what is in the frame.
        compose.onNodeWithText("CROP123").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Retake").performClick()
        compose.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        compose.onNodeWithText("CROP123").assertDoesNotExist()
    }

    @Test
    fun dropsThePhotoIfAnotherScreenWasOpened() {
        isCameraAllowed = true
        showApp()
        compose.onNodeWithContentDescription("Take photo").performClick()
        compose.onNodeWithText("Type a plate").performClick()

        camera.photo.complete(cameraPhoto())
        compose.waitForIdle()

        compose.onNodeWithText("Look up").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertDoesNotExist()
    }

    @Test
    fun opensAPlateThatTheCameraSees() {
        isCameraAllowed = true
        framedPlate = "ABC1234"
        showApp()

        showFrames(2)
        compose.onNodeWithText("Look up").assertDoesNotExist()
        showFrames(1)

        compose.onNodeWithText("ABC1234").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertIsDisplayed()
        assertEquals("Only the user looks it up", emptyList<PlateQuery>(), queries)

        // The camera still sees the same plate.
        compose.onNodeWithText("Retake").performClick()
        showFrames(4)
        compose.onNodeWithText("Look up").assertDoesNotExist()

        framedPlate = "DEF5678"
        showFrames(3)
        compose.onNodeWithText("DEF5678").assertIsDisplayed()
    }

    @Test
    fun doesNotOpenAPlateAgainAfterTakingItsPhoto() {
        isCameraAllowed = true
        framedPlate = "ABC1234"
        showApp()
        compose.onNodeWithContentDescription("Take photo").performClick()
        compose.waitForIdle()
        assertEquals("Not while taking a photo", 0, camera.frames.subscriptionCount.value)
        camera.photo.complete(cameraPhoto())
        compose.onNodeWithText("ABC1234").assertIsDisplayed()

        compose.onNodeWithText("Retake").performClick()
        showFrames(4)

        compose.onNodeWithText("Look up").assertDoesNotExist()
    }

    @Test
    fun ignoresPlatesIfTheUserTurnedThatOff() {
        isCameraAllowed = true
        framedPlate = "ABC1234"
        showApp()
        compose.onNodeWithText(RECOGNIZE).assertIsOn().performClick()
        compose.onNodeWithText(RECOGNIZE).assertIsOff()

        showFrames(4)

        assertEquals(0, camera.frames.subscriptionCount.value)
        compose.onNodeWithText("Look up").assertDoesNotExist()
        assertEquals(false, captureSettings.recognizesAutomatically.value)
    }

    @Test
    fun keepsTheSettingIfItCannotBeSaved() {
        isCameraAllowed = true
        captureSettings.isBroken = true
        showApp()

        compose.onNodeWithText(RECOGNIZE).performClick()

        compose.onNodeWithText(RECOGNIZE).assertIsOn()
    }

    /** Shows the app what the camera sees, one frame at a time. */
    private fun showFrames(count: Int) = repeat(count) {
        compose.waitForIdle()
        camera.frames.tryEmit(cameraPhoto())
        // The app waits a little between frames.
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
    }

    private fun cameraPhoto() =
        Bitmap.createBitmap(300, CAMERA_PHOTO_HEIGHT, Bitmap.Config.ARGB_8888)

    @Test
    fun asksForTheCameraAgainOnlyIfTheUserWantsIt() {
        showApp()
        compose.onNodeWithText("allow the app to use the camera", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithText("Type a plate").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(1, permissionRequests)
        assertEquals(0, camera.users)

        isCameraAllowed = true
        compose.onNodeWithText("Allow camera").performClick()

        compose.onNodeWithText("Made-up preview").assertIsDisplayed()
        assertEquals(2, permissionRequests)
    }

    @Test
    fun opensTheSettingsIfAndroidNoLongerAsks() {
        showApp()

        compose.onNodeWithText("Allow camera").performClick()
        compose.waitForIdle()

        val intent = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    }

    @Test
    fun discardsThePhotoAfterLookingUpThePlate() {
        showApp()

        compose.onNodeWithText("Pick a photo").performClick()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Look up").performScrollTo().performClick()
        compose.onNodeWithText("2 violations").assertIsDisplayed()

        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("XYZ9876").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertDoesNotExist()
        assertEquals(listOf(PlateQuery.of("XYZ9876", "NY")), queries)
    }

    @Test
    fun keepsThePhotoIfTheLookupFails() {
        result = LookupResult.NetworkError
        showApp()

        compose.onNodeWithText("Pick a photo").performClick()
        compose.onNodeWithText("Look up").performScrollTo().performClick()
        compose.onNodeWithText("Retry").assertIsDisplayed()

        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertIsDisplayed()
    }

    @Test
    fun cropsThePhoto() {
        showApp()
        compose.onNodeWithText("Pick a photo").performClick()
        compose.onNodeWithText("Crop").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("XYZ9876").assertIsDisplayed()

        compose.onNodeWithText("Crop").performClick()
        compose.onNodeWithContentDescription("Photo to crop").performTouchInput {
            swipe(center, center + Offset(width / 4f, 0f))
        }
        compose.onNodeWithText("Read this part").performClick()

        compose.onNodeWithText("CROP123").assertIsDisplayed()
    }

    @Test
    fun changesNothingIfNoPhotoIsPicked() {
        pickedPhoto = null
        showApp()

        compose.onNodeWithText("Pick a photo").performClick()

        compose.onNodeWithText("Type a plate").assertIsDisplayed()
        compose.onNodeWithText("Look up").assertDoesNotExist()
    }

    @Test
    fun startsAgainWithoutTheEarlierPhotoAndPlate() {
        showApp()
        compose.onNodeWithText("Pick a photo").performClick()
        compose.onNodeWithText("XYZ9876").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Look up").assertDoesNotExist()
        compose.onNodeWithText("Type a plate").performClick()

        compose.onNodeWithText("Look up").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("XYZ9876").assertDoesNotExist()
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertDoesNotExist()
    }

    @Test
    fun looksUpAPlateAndGoesBackToEditIt() {
        showApp()

        compose.onNodeWithText("Type a plate").performClick()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performScrollTo().performClick()
        compose.onNodeWithText("2 violations").assertIsDisplayed()

        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("ABC1234").assertIsDisplayed()
        compose.onNodeWithText("Look up").assertIsDisplayed()

        assertEquals(listOf(PlateQuery.of("ABC1234", "NY")), queries)
    }

    @Test
    fun opensATicketAndGoesBackWithoutAnotherLookup() {
        showApp()
        compose.onNodeWithText("Type a plate").performClick()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performScrollTo().performClick()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Due: Not available"))
        compose.onNode(hasClickAction() and hasText("CROSSWALK")).performClick()
        compose.onNodeWithText("Summons number").assertIsDisplayed()
        compose.onNodeWithText("1").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Summons number").assertDoesNotExist()
        compose.onNodeWithText("Edit").assertIsDisplayed()
        assertEquals(1, queries.size)
    }

    @Test
    fun opensAdminFromTheResultsAndGoesBackWithoutAnotherLookup() {
        showApp()
        compose.onNodeWithText("Type a plate").performClick()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performScrollTo().performClick()

        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Admin").performClick()
        compose.onNodeWithText("No token saved").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("2 violations").assertIsDisplayed()
        assertEquals(1, queries.size)
    }
}

private const val CAMERA_PHOTO_HEIGHT = 400
private const val RECOGNIZE = "Recognize plates automatically"

private class FakeCamera : PlateCamera {
    var photo = CompletableDeferred<Bitmap>()
    override val state = MutableStateFlow<PlateCameraState>(PlateCameraState.Starting)
    override val frames = MutableSharedFlow<Bitmap>(extraBufferCapacity = 1)
    var users = 0
    private var zoom = CameraZoom(1f, max = 8f)

    override suspend fun run(owner: LifecycleOwner) {
        users++
        state.value = PlateCameraState.Running(isTorchOn = false, zoom)
        try {
            awaitCancellation()
        } finally {
            users--
        }
    }

    override suspend fun takePhoto(): Bitmap = photo.await()

    override fun setTorch(isOn: Boolean) {
        state.value = PlateCameraState.Running(isOn, zoom)
    }

    override fun zoomBy(factor: Float) {
        zoom = zoom.copy(ratio = zoom.ratio * factor)
        state.value = PlateCameraState.Running(isTorchOn = false, zoom)
    }

    @Composable
    override fun Preview(modifier: Modifier) = Text("Made-up preview", modifier)
}
