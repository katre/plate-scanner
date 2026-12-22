package org.henchmonkey.platescanner.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Checks moving between the screens, without using the network. */
@RunWith(RobolectricTestRunner::class)
class PlateScannerAppTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun looksUpAPlateAndGoesBackToEditIt() {
        val queries = mutableListOf<PlateQuery>()
        compose.setContent {
            PlateScannerApp(
                findViolations = {
                    queries += it
                    LookupResult.Success(listOf(Violation("1")))
                },
            )
        }

        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performClick()
        compose.onNodeWithText("1 violation").assertIsDisplayed()

        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("ABC1234").assertIsDisplayed()
        compose.onNodeWithText("Look up").assertIsDisplayed()

        assertEquals(listOf(PlateQuery.of("ABC1234", "NY")), queries)
    }
}
