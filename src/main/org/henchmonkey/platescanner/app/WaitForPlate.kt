package org.henchmonkey.platescanner.app

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.geometry.Size
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.henchmonkey.platescanner.domain.PlateWatcher
import org.henchmonkey.platescanner.ocr.PlateRecognizer
import org.henchmonkey.platescanner.ocr.RecognitionException
import org.henchmonkey.platescanner.ui.capture.framedArea
import org.henchmonkey.platescanner.ui.confirm.crop

/**
 * Reads what is inside the frame of the preview, until the watcher accepts a plate.
 *
 * @param frames what the camera sees
 * @param preview the size of the preview on the screen
 * @return the camera's picture of the plate
 */
internal suspend fun waitForPlate(
    frames: Flow<Bitmap>,
    preview: Size,
    recognizer: PlateRecognizer,
    watcher: PlateWatcher,
): Bitmap {
    var isFirst = true
    return frames.first { frame ->
        val start = TimeSource.Monotonic.markNow()
        val reading = try {
            recognizer.read(frame.crop(framedArea(frame.width, frame.height, preview)))
        } catch (e: RecognitionException) {
            null
        }
        if (reading != null && isFirst) {
            isFirst = false
            // Only the first, because there are several each second.
            val time = start.elapsedNow().inWholeMilliseconds
            Log.i(TAG, "Read a frame of ${frame.width} x ${frame.height} in $time ms")
        }
        val isAccepted = reading != null && watcher.accept(reading)
        if (!isAccepted) delay(PAUSE)
        isAccepted
    }
}

private const val TAG = "PlateScanner"

/** Leaves the phone some time for other work, and saves power. */
private val PAUSE = 100.milliseconds
