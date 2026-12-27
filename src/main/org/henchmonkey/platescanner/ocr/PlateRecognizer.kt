package org.henchmonkey.platescanner.ocr

import android.graphics.Bitmap
import org.henchmonkey.platescanner.domain.PlateReading

/** Reads a license plate in a photo. */
fun interface PlateRecognizer {
    /**
     * Reads the plate on the phone, without sending the photo anywhere.
     *
     * @param photo the photo, the right way up
     * @throws RecognitionException if the photo could not be read at all. A photo without
     *   any text is not an error.
     */
    suspend fun read(photo: Bitmap): PlateReading
}

class RecognitionException(cause: Throwable) : Exception("Could not read the photo", cause)
