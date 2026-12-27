package org.henchmonkey.platescanner.ui.capture

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import kotlin.math.max
import kotlin.math.roundToInt
import org.henchmonkey.platescanner.domain.TextBox
import org.henchmonkey.platescanner.ui.frame.plateFrame

/** Allows for a plate that is not quite inside the frame. */
private const val MARGIN = 0.15f

/**
 * The part of a photo that was inside the frame of the preview, and a margin around it. It can
 * reach past the edges of the photo.
 *
 * The photo and the preview show the same scene, but the preview is cut off at the edges to
 * fill its space on the screen.
 *
 * @param preview the size of the preview on the screen
 */
fun framedArea(photoWidth: Int, photoHeight: Int, preview: Size): TextBox {
    val frame = plateFrame(preview)
    val scale = max(preview.width / photoWidth, preview.height / photoHeight)
    fun x(screen: Float) = ((screen - preview.center.x) / scale + photoWidth / 2f).roundToInt()
    fun y(screen: Float) = ((screen - preview.center.y) / scale + photoHeight / 2f).roundToInt()
    return TextBox(
        left = x(frame.left - MARGIN * frame.width),
        top = y(frame.top - MARGIN * frame.height),
        right = x(frame.right + MARGIN * frame.width),
        bottom = y(frame.bottom + MARGIN * frame.height),
    )
}
