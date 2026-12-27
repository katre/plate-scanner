package org.henchmonkey.platescanner.ui.frame

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

/** US plates are 12 by 6 inches. */
const val PLATE_ASPECT_RATIO = 2f

/** Where the frame is on a canvas: in the middle, and as large as fits with some space around it. */
fun plateFrame(canvas: Size): Rect {
    val width = 0.9f * minOf(canvas.width, canvas.height * PLATE_ASPECT_RATIO)
    val size = Size(width, width / PLATE_ASPECT_RATIO)
    return Rect(canvas.center - size.center, size)
}

/** Draws a frame that is shaped like a plate, and darkens everything around it. */
fun DrawScope.drawPlateFrame() {
    val frame = plateFrame(size)
    clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
        drawRect(Color.Black, alpha = 0.6f)
    }
    drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(2.dp.toPx()))
}
