package org.henchmonkey.platescanner.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.TimeSource
import kotlinx.coroutines.suspendCancellableCoroutine
import org.henchmonkey.platescanner.domain.PlateCandidateParser
import org.henchmonkey.platescanner.domain.PlateReading
import org.henchmonkey.platescanner.domain.RecognizedText
import org.henchmonkey.platescanner.domain.TextBox
import org.henchmonkey.platescanner.domain.TextElement
import org.henchmonkey.platescanner.domain.TextLine

private const val TAG = "PlateScanner"

/** Reads plates with ML Kit, whose model is part of the app. */
class MlKitPlateRecognizer : PlateRecognizer {
    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun read(photo: Bitmap): PlateReading {
        val start = TimeSource.Monotonic.markNow()
        val text = try {
            client.process(InputImage.fromBitmap(photo, 0)).await()
        } catch (e: MlKitException) {
            throw RecognitionException(e)
        }
        return PlateCandidateParser.parse(text.toRecognizedText(photo.width, photo.height)).also {
            // Only the time: what was read is private.
            Log.i(TAG, "Read a photo in ${start.elapsedNow().inWholeMilliseconds} ms")
        }
    }
}

internal fun Text.toRecognizedText(imageWidth: Int, imageHeight: Int) = RecognizedText(
    lines = textBlocks.flatMap { it.lines }.map { line ->
        TextLine(
            line.elements.mapNotNull { element ->
                element.boundingBox?.let { TextElement(element.text, it.toTextBox()) }
            },
        )
    },
    imageWidth = imageWidth,
    imageHeight = imageHeight,
)

private fun Rect.toTextBox() = TextBox(left, top, right, bottom)

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    // Runs on whichever thread finished the task, because resuming is quick.
    addOnCompleteListener(Runnable::run) { task ->
        val error = task.exception
        when {
            task.isCanceled -> continuation.cancel()
            error != null -> continuation.resumeWithException(error)
            else -> continuation.resume(task.result)
        }
    }
}
