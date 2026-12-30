package org.henchmonkey.platescanner.ui.confirm

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlin.time.TimeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateReading
import org.henchmonkey.platescanner.domain.PlateState
import org.henchmonkey.platescanner.domain.TextBox
import org.henchmonkey.platescanner.ocr.PlateRecognizer
import org.henchmonkey.platescanner.ocr.RecognitionException
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore

/** @property plate the text as it was read, or as the user typed it */
data class ConfirmUiState(
    val plate: String,
    val state: PlateState,
    val photo: PlatePhoto = PlatePhoto.None,
) {
    /** Null if the plate is not valid. */
    val query: PlateQuery? = PlateQuery.of(plate, state.code)

    /** What else the plate in the photo could be. */
    val otherPlates: List<String> =
        (photo as? PlatePhoto.Read)?.plates.orEmpty().filter { it != query?.plate }
}

/**
 * @param savedState keeps the plate and state, but not the photo, if Android closes the app
 *   in the background
 * @param loadPhoto throws [IOException] if the photo cannot be opened
 */
class ConfirmViewModel(
    private val savedState: SavedStateHandle,
    private val tokenStore: TokenStore,
    private val recognizer: PlateRecognizer,
    private val loadPhoto: suspend (Uri) -> Bitmap,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        ConfirmUiState(
            plate = savedState[PLATE] ?: "",
            state = savedState.get<String>(STATE)?.let(PlateState::fromCode) ?: PlateState.NEW_YORK,
        ),
    )
    val uiState: StateFlow<ConfirmUiState> = mutableUiState.asStateFlow()

    private var readingPhoto: Job? = null

    /** Whether the saved token could not be read, so the user needs to enter it again. */
    val isTokenLost: StateFlow<Boolean> = tokenStore.state
        .map { it == TokenState.Lost }
        .catch { error ->
            if (error !is IOException) throw error
            // The Admin screen explains this.
            emit(false)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = false)

    /** Forgets that there was a token. */
    fun dismissLostToken() {
        viewModelScope.launch {
            try {
                tokenStore.remove()
            } catch (e: IOException) {
                // The message stays, so the user can try again.
            }
        }
    }

    /** Reads the plate in a photo, and fills in the plate and state. */
    fun readPhoto(uri: Uri) = startReading { before ->
        val photo = try {
            loadPhoto(uri)
        } catch (e: IOException) {
            setPhoto(PlatePhoto.Failed)
            return@startReading
        }
        readNew(before, photo, photo.bounds())
    }

    /**
     * Reads the plate in a photo from the camera, and fills in the plate and state.
     *
     * @param area the part to read. The user can still crop the photo to another part.
     */
    fun readPhoto(photo: Bitmap, area: TextBox) =
        startReading { before -> readNew(before, photo, area) }

    private suspend fun readNew(before: ConfirmUiState, photo: Bitmap, area: TextBox) {
        val reading = read(photo.crop(area))
        // Do not keep the plate and state of an earlier photo.
        fillIn(before, reading.plates.firstOrNull() ?: "", reading.state ?: PlateState.NEW_YORK)
        val plate = reading.box?.withMargin()?.moveBy(photo.limit(area))
        setPhoto(PlatePhoto.Read(photo, plate ?: area, reading.plates))
    }

    /** Reads only part of the photo, and fills in the plate and state if they are there. */
    fun crop(area: TextBox) {
        val photo = (uiState.value.photo as? PlatePhoto.Read)?.photo ?: return
        startReading { before ->
            val reading = read(photo.crop(area))
            fillIn(before, reading.plates.firstOrNull(), reading.state)
            setPhoto(PlatePhoto.Read(photo, area, reading.plates))
        }
    }

    private fun startReading(block: suspend (before: ConfirmUiState) -> Unit) {
        readingPhoto?.cancel()
        val before = uiState.value
        setPhoto(PlatePhoto.Reading)
        readingPhoto = viewModelScope.launch { block(before) }
    }

    private suspend fun read(photo: Bitmap): PlateReading = try {
        val start = TimeSource.Monotonic.markNow()
        recognizer.read(photo).also {
            // Only the time: what was read is private.
            Log.i(TAG, "Read a photo in ${start.elapsedNow().inWholeMilliseconds} ms")
        }
    } catch (e: RecognitionException) {
        PlateReading(plates = emptyList(), state = null, box = null)
    }

    /** Sets what is not null, unless the user has changed it in the meantime. */
    private fun fillIn(before: ConfirmUiState, plate: String?, state: PlateState?) {
        if (plate != null && uiState.value.plate == before.plate) setPlate(plate)
        if (state != null && uiState.value.state == before.state) setState(state)
    }

    /** Forgets the photo, but keeps the plate and state. */
    fun discardPhoto() {
        readingPhoto?.cancel()
        setPhoto(PlatePhoto.None)
    }

    private fun setPhoto(photo: PlatePhoto) {
        mutableUiState.value = uiState.value.copy(photo = photo)
    }

    fun setPlate(plate: String) {
        savedState[PLATE] = plate
        mutableUiState.value = uiState.value.copy(plate = plate)
    }

    fun setState(state: PlateState) {
        savedState[STATE] = state.code
        mutableUiState.value = uiState.value.copy(state = state)
    }

    private companion object {
        const val TAG = "PlateScanner"
        const val PLATE = "plate"
        const val STATE = "state"
    }
}
