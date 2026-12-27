package org.henchmonkey.platescanner.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Checks the code for Android 8. MlKitInstrumentation checks the code for later versions,
 * because Robolectric cannot open files with ImageDecoder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoLoaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun load(file: File): Bitmap = decodePhotoBeforeAndroid9 { file.inputStream() }

    @Test
    fun turnsThePhotoTheRightWayUp() {
        // Where the red corner of the stored image, its top left, should be.
        val corners = mapOf(
            ExifInterface.ORIENTATION_NORMAL to "top left",
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to "top right",
            ExifInterface.ORIENTATION_ROTATE_180 to "bottom right",
            ExifInterface.ORIENTATION_FLIP_VERTICAL to "bottom left",
            ExifInterface.ORIENTATION_TRANSPOSE to "top left",
            ExifInterface.ORIENTATION_ROTATE_90 to "top right",
            ExifInterface.ORIENTATION_TRANSVERSE to "bottom right",
            ExifInterface.ORIENTATION_ROTATE_270 to "bottom left",
        )
        for ((orientation, corner) in corners) {
            val photo = load(photo(400, 200, orientation))

            val isSideways = orientation >= ExifInterface.ORIENTATION_TRANSPOSE
            val size = if (isSideways) 200 to 400 else 400 to 200
            assertEquals("$orientation", size, photo.width to photo.height)
            assertEquals("$orientation", corner, redCorner(photo))
        }
    }

    @Test
    fun makesLargePhotosSmaller() {
        val photo = load(photo(6400, 1600))

        assertEquals(1600 to 400, photo.width to photo.height)
    }

    @Test
    fun refusesFilesThatAreNotImages() {
        val text = folder.newFile().apply { writeText("not an image") }

        assertThrows(IOException::class.java) { load(text).recycle() }
        assertThrows(IOException::class.java) { load(File(folder.root, "missing")).recycle() }
    }

    /** A white photo with a red top left corner. */
    private fun photo(
        width: Int,
        height: Int,
        orientation: Int = ExifInterface.ORIENTATION_NORMAL,
    ): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        Canvas(bitmap).drawRect(0f, 0f, 100f, 100f, Paint().apply { color = Color.RED })
        val file = folder.newFile()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file
    }

    private fun redCorner(photo: Bitmap): String {
        val corners = mapOf(
            "top left" to photo.getPixel(40, 40),
            "top right" to photo.getPixel(photo.width - 40, 40),
            "bottom left" to photo.getPixel(40, photo.height - 40),
            "bottom right" to photo.getPixel(photo.width - 40, photo.height - 40),
        )
        return corners.filterValues { Color.green(it) < 128 }.keys.joinToString()
    }
}
