package org.henchmonkey.platescanner.ui.results

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.CompletableDeferred
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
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
        val viewModel = ResultsViewModel(query) {
            queries += it
            results[queries.size - 1].await()
        }
        compose.setContent {
            val uiState by viewModel.uiState.collectAsState()
            ResultsScreen(viewModel.query, uiState, onEdit = {}, onRetry = viewModel::retry)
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
