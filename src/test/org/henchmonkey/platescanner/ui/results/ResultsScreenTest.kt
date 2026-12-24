package org.henchmonkey.platescanner.ui.results

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.Borough
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResultsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val query = PlateQuery.of("ABC1234", "NY")!!
    private val queries = mutableListOf<PlateQuery>()

    /** The results of the first and second lookup. */
    private val results = List(2) { CompletableDeferred<LookupResult>() }

    private fun showScreen() {
        val viewModel = ResultsViewModel(
            query,
            // Still December 21 in New York.
            clock = Clock.fixed(Instant.parse("2026-12-22T03:00:00Z"), ZoneOffset.UTC),
            findViolations = {
                queries += it
                results[queries.size - 1].await()
            },
        )
        compose.setContent {
            val uiState by viewModel.uiState.collectAsState()
            ResultsScreen(
                viewModel.query,
                uiState,
                onEdit = {},
                onRetry = viewModel::retry,
                onOpenTicket = {},
                onOpenAdmin = {},
            )
        }
    }

    private fun showResult(result: LookupResult) {
        results[0].complete(result)
        showScreen()
    }

    @Test
    fun showsProgressAndThenTheNumberOfTickets() {
        showScreen()
        compose.onNodeWithText("ABC1234 (NY)").assertIsDisplayed()
        compose.onNodeWithContentDescription("Looking up tickets").assertIsDisplayed()

        results[0].complete(LookupResult.Success(listOf(Violation("1"), Violation("2"))))

        compose.onNodeWithText("2 violations").assertIsDisplayed()
        compose.onNodeWithContentDescription("Looking up tickets").assertDoesNotExist()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        assertEquals(listOf(query), queries)
    }

    /** Scrolls to some text, because only the visible part of the list exists. */
    private fun assertInList(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun summarizesTickets() {
        val speed = Violation("1", type = "PHTO SCHOOL ZN SPEED VIOLATION")
        showResult(
            LookupResult.Success(
                listOf(
                    // Exactly a year old in New York, and then one day less.
                    speed.copy(issueDate = LocalDate.of(2025, 12, 21), amountDue = BigDecimal("50")),
                    speed.copy("2", issueDate = LocalDate.of(2025, 12, 22), amountDue = BigDecimal("1200.5")),
                    Violation("3", type = "FAILURE TO STOP AT RED LIGHT"),
                ),
            ),
        )

        assertInList("3 violations")
        assertInList("Total due: $1,250.50")
        assertInList("Not counting 1 violation with no amount available")
        assertInList("2 in total, 1 in the last 12 months")
        assertInList("1 in total, 0 in the last 12 months")
        compose.onNodeWithText("Looked up Dec 2", substring = true).assertIsDisplayed()
        assertInList("Tickets are issued to a vehicle. They do not show who was driving.")
    }

    @Test
    fun listsTicketsStartingWithTheNewest() {
        val old = Violation("1", issueDate = LocalDate.of(2025, 3, 9), type = "CROSSWALK")
        val new = Violation(
            "2",
            issueDate = LocalDate.of(2026, 3, 9),
            time = LocalTime.of(14, 32),
            borough = Borough.BROOKLYN,
            amountDue = BigDecimal("115"),
            type = "FIRE HYDRANT",
        )
        showResult(LookupResult.Success(listOf(old, new)))

        assertInList("Mar 9, 2025")
        assertInList("Mar 9, 2026 · 2:32 PM · Brooklyn")
        assertInList("Due: $115.00")
        assertInList("Due: Not available")
        val newTop = compose.onNodeWithText("Mar 9, 2026", substring = true).getUnclippedBoundsInRoot().top
        val oldTop = compose.onNodeWithText("Mar 9, 2025").getUnclippedBoundsInRoot().top
        assertTrue(newTop < oldTop)
    }

    @Test
    fun showsTheOriginalTextOfUnclearValues() {
        showResult(
            LookupResult.Success(
                listOf(
                    Violation(
                        "1",
                        issueDateText = "02/30/2026",
                        timeText = "23:00P",
                        countyText = "VN",
                    ),
                ),
            ),
        )

        assertInList("Total due: Not available")
        assertInList("02/30/2026 · 23:00P · VN")
        // Once in the list of types, and once in the list of tickets.
        compose.onAllNodesWithText("Unknown").assertCountEquals(2)
    }

    @Test
    fun suggestsCheckingThePlateIfThereAreNoTickets() {
        showResult(LookupResult.Success(emptyList()))

        compose
            .onNodeWithText(
                "No NYC violations found for ABC1234 (NY). Check the plate and state.",
            )
            .assertIsDisplayed()
    }

    @Test
    fun triesAgainAfterAnError() {
        showResult(LookupResult.NetworkError)
        compose.onNodeWithText("Could not reach NYC Open Data", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithContentDescription("Looking up tickets").assertIsDisplayed()
        results[1].complete(LookupResult.Success(listOf(Violation("1"))))

        compose.onNodeWithText("1 violation").assertIsDisplayed()
        assertEquals(listOf(query, query), queries)
    }

    @Test
    fun explainsRateLimits() {
        showResult(LookupResult.RateLimited(usedToken = false))

        compose.onNodeWithText("too busy", substring = true).assertIsDisplayed()
    }

    @Test
    fun explainsServerErrors() {
        showResult(LookupResult.ServerError)

        compose.onNodeWithText("had a problem", substring = true).assertIsDisplayed()
    }
}
