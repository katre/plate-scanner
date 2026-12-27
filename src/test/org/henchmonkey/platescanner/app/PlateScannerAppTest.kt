package org.henchmonkey.platescanner.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.app.ActivityOptionsCompat
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateReading
import org.henchmonkey.platescanner.domain.Violation
import org.henchmonkey.platescanner.settings.FakeTokenStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
                dispatchResult(requestCode, pickedPhoto)
            }
        }
    }
    private var pickedPhoto: Uri? = Uri.parse("content://made-up/photo")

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
            plateRecognizer = { photo ->
                val plate = if (photo.width == 100) "XYZ9876" else "CROP123"
                PlateReading(listOf(plate), state = null, box = null)
            },
            loadPhoto = { uri ->
                assertEquals(pickedPhoto, uri)
                Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888)
            },
        )
    }

    @Test
    fun discardsThePhotoAfterLookingUpThePlate() {
        showApp()

        compose.onNodeWithText("Pick a photo").performClick()
        compose.onNodeWithContentDescription("Photo of the plate").assertIsDisplayed()
        compose.onNodeWithText("Look up").performScrollTo().performClick()
        compose.onNodeWithText("2 violations").assertIsDisplayed()

        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("XYZ9876").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo of the plate").assertDoesNotExist()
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
        compose.onNodeWithContentDescription("Photo of the plate").assertIsDisplayed()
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
        compose.onNodeWithContentDescription("Photo of the plate").assertDoesNotExist()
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
