package org.henchmonkey.platescanner.ui.menu

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppMenuTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun opensHowsMyDrivingAndCloses() {
        val links = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                links += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { AppMenu(onOpenAdmin = {}) }
        }

        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Open How’s My Driving NY").performClick()

        assertEquals(listOf("https://howsmydrivingny.nyc/"), links)
        compose.onNodeWithText("Open How’s My Driving NY").assertDoesNotExist()
    }

    @Test
    fun opensAdminAndCloses() {
        var count = 0
        compose.setContent { AppMenu(onOpenAdmin = { count++ }) }

        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Admin").performClick()

        assertEquals(1, count)
        compose.onNodeWithText("Admin").assertDoesNotExist()
    }
}
