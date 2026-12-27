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
     * @property area the part of it to show: the plate, or all that was read if none was found
     * @property plates what the plate could be, with the best first
     */
    data class Read(val photo: Bitmap, val area: TextBox, val plates: List<String>) : PlatePhoto {
        val image: Bitmap = photo.crop(area)
    }
}

internal fun Bitmap.bounds() = TextBox(0, 0, width, height)

/** Cuts out the part inside the box, or as much of it as is in the photo. */
internal fun Bitmap.crop(box: TextBox): Bitmap {
    val inside = limit(box)
    return Bitmap.createBitmap(this, inside.left, inside.top, inside.width, inside.height)
}

/** The part of the box that is in the photo. */
internal fun Bitmap.limit(box: TextBox): TextBox {
    val left = box.left.coerceIn(0, width - 1)
    val top = box.top.coerceIn(0, height - 1)
    return TextBox(
        left = left,
        top = top,
        right = box.right.coerceIn(left + 1, width),
        bottom = box.bottom.coerceIn(top + 1, height),
    )
}

/** Where the box is in a photo, if it is now relative to a part cut out of that photo. */
internal fun TextBox.moveBy(part: TextBox) =
    TextBox(left + part.left, top + part.top, right + part.left, bottom + part.top)

/** Adds a margin of half the height of the box on each side. */
internal fun TextBox.withMargin(): TextBox {
    val margin = height / 2
    return TextBox(left - margin, top - margin, right + margin, bottom + margin)
}
