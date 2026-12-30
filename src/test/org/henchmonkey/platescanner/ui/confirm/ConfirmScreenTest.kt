package org.henchmonkey.platescanner.ui.confirm

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateReading
import org.henchmonkey.platescanner.domain.PlateState
import org.henchmonkey.platescanner.domain.TextBox
import org.henchmonkey.platescanner.ocr.PlateRecognizer
import org.henchmonkey.platescanner.ocr.RecognitionException
import org.henchmonkey.platescanner.settings.FakeTokenStore
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfirmScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val savedState = SavedStateHandle()
    private val queries = mutableListOf<PlateQuery>()
    private var openedAdmin = 0
    private var openedCrop = 0
    private var retaken = 0

    private val photo: Bitmap = Bitmap.createBitmap(1000, 800, Bitmap.Config.ARGB_8888)
    private var loadPhoto: suspend (Uri) -> Bitmap = { photo }
    private var recognizer = PlateRecognizer { NO_PLATE }
    private lateinit var viewModel: ConfirmViewModel

    private fun createViewModel(store: TokenStore = FakeTokenStore()) =
        ConfirmViewModel(savedState, store, { recognizer.read(it) }, { loadPhoto(it) })

    private fun showScreen(store: TokenStore = FakeTokenStore()) {
        viewModel = createViewModel(store)
        compose.setContent {
            val uiState by viewModel.uiState.collectAsState()
            val isTokenLost by viewModel.isTokenLost.collectAsState()
            ConfirmScreen(
                uiState,
                isTokenLost,
                viewModel::dismissLostToken,
                onRetakePhoto = { retaken++ },
                onCropPhoto = { openedCrop++ },
                onPlateChange = viewModel::setPlate,
                onStateChange = viewModel::setState,
                onLookUp = queries::add,
                onOpenAdmin = { openedAdmin++ },
                onBack = {},
            )
        }
    }

    private fun query(plate: String, state: String) = PlateQuery.of(plate, state)!!

    @Test
    fun looksUpATypedPlateInNewYork() {
        showScreen()
        compose.onNodeWithText("Look up").assertIsNotEnabled()

        compose.onNodeWithText("Plate").performTextInput("abc 1234")
        compose.onNodeWithText("Look up").assertIsEnabled().performClick()

        assertEquals(listOf(query("ABC1234", "NY")), queries)
    }

    @Test
    fun looksUpAPlateFromAnotherState() {
        showScreen()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")

        compose.onNodeWithText("New York (NY)").performClick()
        compose.onNodeWithText("Vermont (VT)").performScrollTo().performClick()
        compose.onNodeWithText("Vermont (VT)").assertIsDisplayed()
        compose.onNodeWithText("Look up").performClick()

        assertEquals(listOf(query("ABC1234", "VT")), queries)
    }

    @Test
    fun looksUpFromTheKeyboard() {
        showScreen()

        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("ABC1234").performImeAction()

        assertEquals(listOf(query("ABC1234", "NY")), queries)
    }

    @Test
    fun explainsWhyAPlateIsNotValid() {
        showScreen()

        compose.onNodeWithText("Plate").performTextInput("ABC'1234")
        compose.onNodeWithText("ABC'1234").performImeAction()

        compose.onNodeWithText("Use up to 10 letters and digits").assertIsDisplayed()
        compose.onNodeWithText("Look up").assertIsNotEnabled()
        assertEquals(emptyList<PlateQuery>(), queries)
    }

    @Test
    fun restoresThePlateAndState() {
        createViewModel().apply {
            setPlate("ABC1234")
            setState(PlateState.fromCode("NJ")!!)
        }

        showScreen()

        compose.onNodeWithText("ABC1234").assertIsDisplayed()
        compose.onNodeWithText("New Jersey (NJ)").assertIsDisplayed()
    }

    @Test
    fun readsAPhotoAndOffersOtherPlates() {
        recognizer = PlateRecognizer {
            PlateReading(
                plates = listOf("ABC12O4", "ABC1204"),
                state = PlateState.fromCode("NJ"),
                box = TextBox(300, 400, 700, 500),
            )
        }
        showScreen()

        readPhoto()

        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertIsDisplayed()
        compose.onNodeWithText("New Jersey (NJ)").performScrollTo().assertIsDisplayed()
        val image = (viewModel.uiState.value.photo as PlatePhoto.Read).image
        assertEquals("Cropped to the plate", 500 to 200, image.width to image.height)
        assertEquals("ABC12O4", viewModel.uiState.value.plate)

        compose.onNodeWithText("ABC1204").performScrollTo().performClick()
        assertEquals("ABC1204", viewModel.uiState.value.plate)
        // The first reading is now the other one.
        compose.onNode(hasText("ABC12O4") and hasClickAction()).assertExists()
        compose.onNodeWithText("Look up").performScrollTo().performClick()
        assertEquals(listOf(query("ABC1204", "NJ")), queries)

        compose.runOnIdle { viewModel.discardPhoto() }
        compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertDoesNotExist()
        compose.onNodeWithText("ABC12O4").assertDoesNotExist()
        compose.onNodeWithText("ABC1204").assertIsDisplayed()
    }

    @Test
    fun showsTheWholePhotoIfThereIsNoPlate() {
        for (reader in listOf(
            PlateRecognizer { NO_PLATE },
            PlateRecognizer { throw RecognitionException(IOException("made up")) },
        )) {
            recognizer = reader
            if (!::viewModel.isInitialized) showScreen()
            compose.runOnIdle { viewModel.setPlate("OLD1234") }

            readPhoto()

            compose.onNodeWithText("No plate was found", substring = true).assertIsDisplayed()
            compose.onNodeWithContentDescription("Photo of the plate", substring = true).assertIsDisplayed()
            assertEquals(photo.bounds(), (viewModel.uiState.value.photo as PlatePhoto.Read).area)
            assertEquals("Not from this photo", "", viewModel.uiState.value.plate)
        }
    }

    /** A screen reader says each character, so that O and 0 sound different. */
    @Test
    fun announcesThePlateInAPhoto() {
        recognizer = PlateRecognizer {
            PlateReading(listOf("ABC12O4", "ABC1204"), state = null, box = null)
        }
        showScreen()

        readPhoto()

        val message = "Photo of the plate, read as A B C 1 2 O 4"
        compose.onNodeWithContentDescription(message).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, message))
            .assertExists()
        compose.onNodeWithContentDescription("A B C 1 2 0 4").assert(hasClickAction())
    }

    @Test
    fun readsPartOfAPhotoFromTheCamera() {
        val sizes = mutableListOf<Pair<Int, Int>>()
        var box: TextBox? = TextBox(100, 100, 300, 200)
        recognizer = PlateRecognizer {
            sizes += it.width to it.height
            PlateReading(listOfNotNull(box?.let { "ABC1234" }), state = null, box = box)
        }
        showScreen()
        compose.onNodeWithText("Retake").assertDoesNotExist()
        val area = TextBox(200, -50, 900, 400)

        compose.runOnIdle { viewModel.readPhoto(photo, area) }

        compose.onNodeWithText("ABC1234").assertExists()
        val read = viewModel.uiState.value.photo as PlatePhoto.Read
        assertEquals("Where the plate is in the whole photo", TextBox(250, 50, 550, 250), read.area)
        assertEquals("Can crop to another part", photo, read.photo)
        compose.onNodeWithText("Retake").performClick()
        assertEquals(1, retaken)

        box = null
        compose.runOnIdle { viewModel.readPhoto(photo, area) }

        compose.onNodeWithText("No plate was found", substring = true).assertExists()
        assertEquals(area, (viewModel.uiState.value.photo as PlatePhoto.Read).area)
        assertEquals(listOf(700 to 400, 700 to 400), sizes)
    }

    @Test
    fun keepsThePlateIfThePhotoCannotBeOpened() {
        loadPhoto = { throw IOException("made up") }
        showScreen()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")

        readPhoto()

        compose.onNodeWithText("This photo could not be opened", substring = true).assertIsDisplayed()
        compose.onNodeWithText("ABC1234").assertIsDisplayed()
    }

    @Test
    fun keepsWhatIsTypedWhileReadingAndIgnoresAnEarlierPhoto() {
        val results = List(2) { CompletableDeferred<PlateReading>() }
        var count = 0
        recognizer = PlateRecognizer { results[count++].await() }
        showScreen()
        readPhoto()
        compose.onNodeWithText("Reading the photo…").assertIsDisplayed()

        readPhoto()
        results[0].complete(PlateReading(listOf("FIRST"), null, null))
        compose.onNodeWithText("Reading the photo…").assertIsDisplayed()

        compose.onNodeWithText("Plate").performTextInput("TYPED")
        results[1].complete(PlateReading(listOf("SECOND"), null, null))
        compose.onNodeWithText("Reading the photo…").assertDoesNotExist()
        assertEquals("TYPED", viewModel.uiState.value.plate)
        compose.onNodeWithText("SECOND").assertExists()
        compose.onNodeWithText("FIRST").assertDoesNotExist()
    }

    @Test
    fun cropsAPlateAtTheEdgeOfThePhoto() {
        val cropped = photo.crop(TextBox(-10, 700, 990, 810).withMargin())

        assertEquals(1000 to 155, cropped.width to cropped.height)
    }

    @Test
    fun readsOnlyTheCroppedPart() {
        val sizes = mutableListOf<Pair<Int, Int>>()
        val readings = mutableListOf(
            PlateReading(listOf("DEALER1"), PlateState.fromCode("NJ"), TextBox(0, 0, 100, 20)),
            PlateReading(listOf("ABC1234"), state = null, box = TextBox(10, 10, 90, 40)),
            NO_PLATE,
        )
        recognizer = PlateRecognizer {
            sizes += it.width to it.height
            readings.removeAt(0)
        }
        showScreen()
        compose.onNodeWithText("Crop").assertDoesNotExist()
        readPhoto()
        compose.onNodeWithText("Crop").performClick()
        assertEquals(1, openedCrop)

        compose.runOnIdle { viewModel.crop(TextBox(300, 200, 500, 300)) }

        compose.onNodeWithText("ABC1234").assertExists()
        compose.onNodeWithText("New Jersey (NJ)").assertExists()
        compose.onNodeWithText("DEALER1").assertDoesNotExist()
        val cropped = viewModel.uiState.value.photo as PlatePhoto.Read
        assertEquals(TextBox(300, 200, 500, 300), cropped.area)
        assertEquals("Can crop again", photo, cropped.photo)

        // Past the edge, and without a plate.
        compose.runOnIdle { viewModel.crop(TextBox(900, 700, 1100, 800)) }

        compose.onNodeWithText("No plate was found", substring = true).assertExists()
        assertEquals("ABC1234", viewModel.uiState.value.plate)
        assertEquals(listOf(1000 to 800, 200 to 100, 100 to 100), sizes)
    }

    private fun readPhoto() = compose.runOnIdle { viewModel.readPhoto(Uri.EMPTY) }

    @Test
    fun asksForALostTokenUntilDismissed() {
        val store = FakeTokenStore(TokenState.Lost).apply { isBroken = true }
        showScreen(store)
        val message = compose.onNodeWithText("Your saved app token could not be read", substring = true)
        message.assertIsDisplayed()
        compose.onNodeWithText("Open Admin").performClick()
        assertEquals(1, openedAdmin)

        compose.onNodeWithText("Dismiss").performClick()
        message.assertIsDisplayed()

        store.isBroken = false
        compose.onNodeWithText("Dismiss").performClick()
        message.assertDoesNotExist()
        assertEquals(TokenState.None, store.state.value)
    }

    @Test
    fun worksIfTheTokenCannotBeRead() {
        showScreen(
            object : TokenStore by FakeTokenStore() {
                override val state = flow<TokenState> { throw IOException("made up") }
            },
        )

        compose.onNodeWithText("Dismiss").assertDoesNotExist()
        compose.onNodeWithText("Look up").assertIsDisplayed()
    }

    private companion object {
        val NO_PLATE = PlateReading(plates = emptyList(), state = null, box = null)
    }
}
