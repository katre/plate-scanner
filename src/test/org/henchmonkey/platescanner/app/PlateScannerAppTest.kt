package org.henchmonkey.platescanner.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.henchmonkey.platescanner.settings.FakeTokenStore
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

    private val queries = mutableListOf<PlateQuery>()

    private fun showApp() {
        compose.setContent {
            PlateScannerApp(
                findViolations = { query, _ ->
                    queries += query
                    LookupResult.Success(
                        listOf(Violation("1", type = "CROSSWALK"), Violation("2")),
                    )
                },
                testToken = { null },
                tokenStore = FakeTokenStore(),
            )
        }
    }

    @Test
    fun looksUpAPlateAndGoesBackToEditIt() {
        showApp()

        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performClick()
        compose.onNodeWithText("2 violations").assertIsDisplayed()

        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("ABC1234").assertIsDisplayed()
        compose.onNodeWithText("Look up").assertIsDisplayed()

        assertEquals(listOf(PlateQuery.of("ABC1234", "NY")), queries)
    }

    @Test
    fun opensATicketAndGoesBackWithoutAnotherLookup() {
        showApp()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performClick()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Due: Not available"))
        compose.onNode(hasClickAction() and hasText("CROSSWALK")).performClick()
        compose.onNodeWithText("Summons number").assertIsDisplayed()
        compose.onNodeWithText("1").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Summons number").assertDoesNotExist()
        compose.onNodeWithText("Edit").assertIsDisplayed()
        assertEquals(1, queries.size)
    }

    @Test
    fun opensAdminFromTheResultsAndGoesBackWithoutAnotherLookup() {
        showApp()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("Look up").performClick()

        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Admin").performClick()
        compose.onNodeWithText("No token saved").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("2 violations").assertIsDisplayed()
        assertEquals(1, queries.size)
    }
}
