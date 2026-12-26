package org.henchmonkey.platescanner.domain

/** A rectangle in an image, in pixels, with the origin at the top left. */
data class TextBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2.0
    val centerY get() = (top + bottom) / 2.0

    /** The smallest rectangle that contains both. */
    fun union(other: TextBox) = TextBox(
        left = minOf(left, other.left),
        top = minOf(top, other.top),
        right = maxOf(right, other.right),
        bottom = maxOf(bottom, other.bottom),
    )
}

/** Text without spaces, usually a word, and where it is in the image. */
data class TextElement(val text: String, val box: TextBox)

/** The words of one line, from left to right. */
data class TextLine(val elements: List<TextElement>)

/** All the text in an image. */
data class RecognizedText(val lines: List<TextLine>, val imageWidth: Int, val imageHeight: Int)
