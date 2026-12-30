package org.henchmonkey.platescanner.ui.capture

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.StateFlow

/** The camera on the back of the phone. */
interface PlateCamera {
    val state: StateFlow<PlateCameraState>

    /**
     * Uses the camera whenever the owner is started, until this is cancelled or the camera
     * fails. The app needs permission to use the camera first.
     */
    suspend fun run(owner: LifecycleOwner)

    /**
     * Takes a photo and keeps it only in memory.
     *
     * @return everything the camera saw, the right way up, including what the preview cuts off
     * @throws CaptureException if the photo could not be taken
     */
    suspend fun takePhoto(): Bitmap

    fun setTorch(isOn: Boolean)

    /**
     * Zooms both the preview and the photo, as far as the camera can. The zoom stays the same
     * when the camera is used again.
     *
     * @param factor how much larger to make what the camera sees, compared to now
     */
    fun zoomBy(factor: Float)

    /** Shows what the camera sees, cut off at the edges to fill the space. */
    @Composable
    fun Preview(modifier: Modifier)
}

class CaptureException(cause: Throwable?) : Exception("Could not take the photo", cause)

sealed interface PlateCameraState {
    data object Starting : PlateCameraState

    /**
     * @property isTorchOn null if the phone has no torch
     * @property zoom how much larger everything is than without zooming, or null if the camera
     *     cannot zoom
     */
    data class Running(val isTorchOn: Boolean?, val zoom: Float?) : PlateCameraState

    /** There is no camera, or it cannot be used. */
    data object Failed : PlateCameraState
}
