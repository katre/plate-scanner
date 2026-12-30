package org.henchmonkey.platescanner.ui.capture

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.Flow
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

    /**
     * What the camera sees while [run] uses it, the right way up and including what the preview
     * cuts off. The frames are smaller than a photo. Whoever collects them gets the next one
     * when they are ready for it, and the camera does no extra work if nobody does.
     */
    val frames: Flow<Bitmap>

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

/**
 * @property ratio how much larger everything is than without zooming
 * @property max the largest [ratio] of this camera
 */
data class CameraZoom(val ratio: Float, val max: Float) {
    /** The next of a few useful ratios, or 1 after the last one. */
    val next: Float
        get() = listOf(2f, 4f).filter { it <= max }.ifEmpty { listOf(max) }
            // Pinching can end just below one of them.
            .firstOrNull { it > ratio * 1.05f } ?: 1f
}

sealed interface PlateCameraState {
    data object Starting : PlateCameraState

    /**
     * @property isTorchOn null if the phone has no torch
     * @property zoom null if the camera cannot zoom
     */
    data class Running(val isTorchOn: Boolean?, val zoom: CameraZoom?) : PlateCameraState

    /** There is no camera, or it cannot be used. */
    data object Failed : PlateCameraState
}
