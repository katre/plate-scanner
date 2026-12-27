package org.henchmonkey.platescanner.ui.confirm

import android.graphics.Bitmap
import org.henchmonkey.platescanner.domain.TextBox

/** The photo that the plate is read from. */
sealed interface PlatePhoto {
    data object None : PlatePhoto

    data object Reading : PlatePhoto

    /** The photo could not be opened. */
    data object Failed : PlatePhoto

    /**
     * @property photo the whole photo
     * @property area the part of it to show: the plate, or the whole photo if none was found
     * @property plates what the plate could be, with the best first
     */
    data class Read(val photo: Bitmap, val area: TextBox, val plates: List<String>) : PlatePhoto {
        val image: Bitmap = photo.crop(area)
    }
}

internal fun Bitmap.bounds() = TextBox(0, 0, width, height)

/** Cuts out the part inside the box, or as much of it as is in the photo. */
internal fun Bitmap.crop(box: TextBox): Bitmap {
    val left = box.left.coerceIn(0, width - 1)
    val top = box.top.coerceIn(0, height - 1)
    val right = box.right.coerceIn(left + 1, width)
    val bottom = box.bottom.coerceIn(top + 1, height)
    return Bitmap.createBitmap(this, left, top, right - left, bottom - top)
}

/** Adds a margin of half the height of the box on each side. */
internal fun TextBox.withMargin(): TextBox {
    val margin = height / 2
    return TextBox(left - margin, top - margin, right + margin, bottom + margin)
}
