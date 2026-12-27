package org.henchmonkey.platescanner.ocr

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Enough to read a plate that is a small part of the photo, using up to about 40 MB. */
internal const val MAX_PHOTO_SIZE = 3072

/**
 * Loads a photo the right way up, and makes it smaller if it is very large.
 *
 * @throws IOException if the photo cannot be opened, or is not an image
 */
suspend fun loadPhoto(resolver: ContentResolver, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodePhoto(resolver, uri)
        } else {
            decodePhotoBeforeAndroid9 { resolver.openInputStream(uri) }
        }
    } catch (e: SecurityException) {
        throw IOException("No longer allowed to open the photo", e)
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodePhoto(resolver: ContentResolver, uri: Uri): Bitmap =
    // This also rotates the photo.
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        // ML Kit cannot read bitmaps in graphics memory, which is the default.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = MAX_PHOTO_SIZE.toDouble() / max(info.size.width, info.size.height)
        if (scale < 1) {
            decoder.setTargetSize(
                (info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1),
            )
        }
    }

/** @param open opens the photo from the start each time it is called */
internal fun decodePhotoBeforeAndroid9(open: () -> InputStream?): Bitmap {
    fun <T> read(block: (InputStream) -> T): T =
        (open() ?: throw IOException("Could not open the photo")).use(block)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    read { BitmapFactory.decodeStream(it, null, bounds) }
    val size = max(bounds.outWidth, bounds.outHeight)
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (size / inSampleSize > MAX_PHOTO_SIZE) inSampleSize *= 2
    }
    val bitmap = read { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IOException("The photo is not an image")

    val matrix = read { orientation(ExifInterface(it)) }
    if (matrix.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

private fun orientation(exif: ExifInterface) = Matrix().apply {
    val value = exif.getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
    )
    when (value) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            postRotate(90f)
            postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            postRotate(270f)
            postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
    }
}
