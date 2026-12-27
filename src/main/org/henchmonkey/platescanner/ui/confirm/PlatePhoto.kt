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
     * @property image the plate, or the whole photo if no plate was found
     * @property plates what the plate could be, with the best first
     */
    data class Read(val image: Bitmap, val plates: List<String>) : PlatePhoto
}

/** Cuts out the part inside the box, with a margin of half its height on each side. */
internal fun Bitmap.cropAround(box: TextBox): Bitmap {
    val margin = box.height / 2
    val left = (box.left - margin).coerceIn(0, width - 1)
    val top = (box.top - margin).coerceIn(0, height - 1)
    val right = (box.right + margin).coerceIn(left + 1, width)
    val bottom = (box.bottom + margin).coerceIn(top + 1, height)
    return Bitmap.createBitmap(this, left, top, right - left, bottom - top)
}
