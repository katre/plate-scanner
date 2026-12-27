package org.henchmonkey.platescanner.ui.confirm

import androidx.compose.ui.geometry.Offset
import kotlin.math.max
import kotlin.math.roundToInt
import org.henchmonkey.platescanner.domain.TextBox

/**
 * The part of a photo that is inside the frame of the crop screen, in pixels of the photo.
 * It can reach past the edges of the photo.
 */
internal data class CropArea(val centerX: Float, val centerY: Float, val width: Float) {
    val height get() = width / ASPECT_RATIO

    fun toBox() = TextBox(
        left = (centerX - width / 2).roundToInt(),
        top = (centerY - height / 2).roundToInt(),
        right = (centerX + width / 2).roundToInt(),
        bottom = (centerY + height / 2).roundToInt(),
    )

    /**
     * The area after the user moves or zooms the photo with their fingers.
     *
     * @param frameWidth the width of the frame on the screen
     * @param fingers the point between the fingers, relative to the center of the frame
     * @param pan how far the fingers moved
     * @param zoom how much larger to make the photo; the point between the fingers stays there
     */
    fun transform(
        photoWidth: Int,
        photoHeight: Int,
        frameWidth: Float,
        fingers: Offset,
        pan: Offset,
        zoom: Float,
    ): CropArea {
        val largest = largestWidth(photoWidth, photoHeight)
        val newWidth = (width / zoom).coerceIn(minOf(SMALLEST_WIDTH, largest), largest)
        val scale = width / frameWidth
        val newScale = newWidth / frameWidth
        return CropArea(
            centerX = (centerX + fingers.x * scale - (fingers.x + pan.x) * newScale)
                .coerceIn(0f, photoWidth.toFloat()),
            centerY = (centerY + fingers.y * scale - (fingers.y + pan.y) * newScale)
                .coerceIn(0f, photoHeight.toFloat()),
            width = newWidth,
        )
    }

    companion object {
        /** US plates are 12 by 6 inches. */
        const val ASPECT_RATIO = 2f

        private const val SMALLEST_WIDTH = 100f

        /** Enough to fit the whole photo in the frame. */
        private fun largestWidth(photoWidth: Int, photoHeight: Int) =
            max(photoWidth.toFloat(), photoHeight * ASPECT_RATIO)

        /** The smallest area that contains the box. */
        fun around(box: TextBox) = CropArea(
            centerX = box.centerX.toFloat(),
            centerY = box.centerY.toFloat(),
            width = largestWidth(box.width, box.height),
        )
    }
}
