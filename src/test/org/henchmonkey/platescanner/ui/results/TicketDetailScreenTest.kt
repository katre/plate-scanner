package org.henchmonkey.platescanner.ui.results

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import org.henchmonkey.platescanner.domain.Borough
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TicketDetailScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val links = mutableListOf<String>()
    private var backCount = 0

    private fun show(violation: Violation) {
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                links += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                TicketDetailScreen(violation, onBack = { backCount++ })
            }
        }
    }

    @Test
    fun showsEveryField() {
        show(
            Violation(
                summonsNumber = "1000000001",
                plate = "ABC1234",
                state = "NJ",
                licenseType = "PAS",
                issueDate = LocalDate.of(2026, 3, 9),
                time = LocalTime.of(14, 32),
                type = "FIRE HYDRANT",
                fineAmount = BigDecimal("115"),
                penaltyAmount = BigDecimal("60"),
                interestAmount = BigDecimal("1.5"),
                reductionAmount = BigDecimal("0"),
                paymentAmount = BigDecimal("100.25"),
                amountDue = BigDecimal("76.25"),
                judgmentDate = LocalDate.of(2026, 7, 1),
                status = "HEARING PENDING",
                precinct = "071",
                borough = Borough.BROOKLYN,
                issuingAgency = "TRAFFIC",
            ),
        )

        val values = listOf(
            "FIRE HYDRANT", "1000000001", "Mar 9, 2026", "2:32 PM", "Brooklyn", "071", "TRAFFIC",
            "ABC1234", "New Jersey", "PAS", "HEARING PENDING", "Jul 1, 2026",
            "$115.00", "$60.00", "$1.50", "$0.00", "$100.25", "$76.25",
        )
        for (value in values) compose.onNodeWithText(value).performScrollTo()
    }

    @Test
    fun leavesOutMissingFieldsButNotAmounts() {
        show(Violation("1000000001"))

        compose.onNodeWithText("Unknown").assertExists()
        for (name in listOf("Date", "Time", "Borough", "Status", "Open summons image")) {
            compose.onNodeWithText(name).assertDoesNotExist()
        }
        compose.onAllNodesWithText("Not available").assertCountEquals(6)
    }

    @Test
    fun readsNamesAndValuesTogether() {
        show(Violation("1000000001", fineAmount = BigDecimal("115")))

        compose.onNode(hasText("Fine") and hasText("$115.00")).assertExists()
    }

    @Test
    fun opensTheImage() {
        show(Violation("1000000001", imageUrl = "https://images.example/1"))

        compose.onNodeWithText("Open summons image").performScrollTo().performClick()

        assertEquals(listOf("https://images.example/1"), links)
    }

    @Test
    fun goesBack() {
        show(Violation("1000000001"))

        compose.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backCount)
    }
}
