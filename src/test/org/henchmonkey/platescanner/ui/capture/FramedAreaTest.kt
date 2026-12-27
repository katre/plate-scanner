package org.henchmonkey.platescanner.ui.capture

import androidx.compose.ui.geometry.Size
import org.henchmonkey.platescanner.domain.TextBox
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FramedAreaTest {
    @Test
    fun allowsForWhatATallPreviewCutsOffAtTheSides() {
        // The preview shows 2250 of the 3000 pixels across. The frame is 2025 by 1012.5 of them.
        assertEquals(
            TextBox(184, 1342, 2816, 2658),
            framedArea(photoWidth = 3000, photoHeight = 4000, preview = Size(900f, 1600f)),
        )
    }

    @Test
    fun allowsForWhatAWidePreviewCutsOffAtTheTopAndBottom() {
        // The preview shows 1000 of the 3000 pixels down. The frame is 1800 by 900 of them.
        assertEquals(
            TextBox(830, 915, 3170, 2085),
            framedArea(photoWidth = 4000, photoHeight = 3000, preview = Size(1600f, 400f)),
        )
    }
}
