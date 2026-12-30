package org.henchmonkey.platescanner.app

import android.util.TypedValue
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun startsWithCapture() {
        compose.onNodeWithText("Plate Scanner").assertIsDisplayed()
        compose.onNodeWithText("Pick a photo").assertIsDisplayed()
    }

    @Test
    fun startsInTheColorOfTheLightTheme() {
        assertEquals(lightColorScheme().background.toArgb(), windowBackground())
    }

    @Test
    @Config(qualifiers = "night")
    fun startsInTheColorOfTheDarkTheme() {
        assertEquals(darkColorScheme().background.toArgb(), windowBackground())
    }

    /** What Android shows before the first screen is ready. */
    private fun windowBackground(): Int {
        val value = TypedValue()
        compose.activity.theme.resolveAttribute(android.R.attr.windowBackground, value, true)
        return value.data
    }
}
