package org.henchmonkey.platescanner.ui.confirm

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import java.io.IOException
import kotlinx.coroutines.flow.flow
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateState
import org.henchmonkey.platescanner.settings.FakeTokenStore
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfirmScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val savedState = SavedStateHandle()
    private val queries = mutableListOf<PlateQuery>()
    private var openedAdmin = 0

    private fun showScreen(store: TokenStore = FakeTokenStore()) {
        val viewModel = ConfirmViewModel(savedState, store)
        compose.setContent {
            val uiState by viewModel.uiState.collectAsState()
            val isTokenLost by viewModel.isTokenLost.collectAsState()
            ConfirmScreen(
                uiState,
                isTokenLost,
                viewModel::dismissLostToken,
                viewModel::setPlate,
                viewModel::setState,
                queries::add,
                onOpenAdmin = { openedAdmin++ },
            )
        }
    }

    private fun query(plate: String, state: String) = PlateQuery.of(plate, state)!!

    @Test
    fun looksUpATypedPlateInNewYork() {
        showScreen()
        compose.onNodeWithText("Look up").assertIsNotEnabled()

        compose.onNodeWithText("Plate").performTextInput("abc 1234")
        compose.onNodeWithText("Look up").assertIsEnabled().performClick()

        assertEquals(listOf(query("ABC1234", "NY")), queries)
    }

    @Test
    fun looksUpAPlateFromAnotherState() {
        showScreen()
        compose.onNodeWithText("Plate").performTextInput("ABC1234")

        compose.onNodeWithText("New York (NY)").performClick()
        compose.onNodeWithText("Vermont (VT)").performScrollTo().performClick()
        compose.onNodeWithText("Vermont (VT)").assertIsDisplayed()
        compose.onNodeWithText("Look up").performClick()

        assertEquals(listOf(query("ABC1234", "VT")), queries)
    }

    @Test
    fun looksUpFromTheKeyboard() {
        showScreen()

        compose.onNodeWithText("Plate").performTextInput("ABC1234")
        compose.onNodeWithText("ABC1234").performImeAction()

        assertEquals(listOf(query("ABC1234", "NY")), queries)
    }

    @Test
    fun explainsWhyAPlateIsNotValid() {
        showScreen()

        compose.onNodeWithText("Plate").performTextInput("ABC'1234")
        compose.onNodeWithText("ABC'1234").performImeAction()

        compose.onNodeWithText("Use up to 10 letters and digits").assertIsDisplayed()
        compose.onNodeWithText("Look up").assertIsNotEnabled()
        assertEquals(emptyList<PlateQuery>(), queries)
    }

    @Test
    fun restoresThePlateAndState() {
        ConfirmViewModel(savedState, FakeTokenStore()).apply {
            setPlate("ABC1234")
            setState(PlateState.fromCode("NJ")!!)
        }

        showScreen()

        compose.onNodeWithText("ABC1234").assertIsDisplayed()
        compose.onNodeWithText("New Jersey (NJ)").assertIsDisplayed()
    }

    @Test
    fun asksForALostTokenUntilDismissed() {
        val store = FakeTokenStore(TokenState.Lost).apply { isBroken = true }
        showScreen(store)
        val message = compose.onNodeWithText("Your saved app token could not be read", substring = true)
        message.assertIsDisplayed()
        compose.onNodeWithText("Open Admin").performClick()
        assertEquals(1, openedAdmin)

        compose.onNodeWithText("Dismiss").performClick()
        message.assertIsDisplayed()

        store.isBroken = false
        compose.onNodeWithText("Dismiss").performClick()
        message.assertDoesNotExist()
        assertEquals(TokenState.None, store.state.value)
    }

    @Test
    fun worksIfTheTokenCannotBeRead() {
        showScreen(
            object : TokenStore by FakeTokenStore() {
                override val state = flow<TokenState> { throw IOException("made up") }
            },
        )

        compose.onNodeWithText("Dismiss").assertDoesNotExist()
        compose.onNodeWithText("Look up").assertIsDisplayed()
    }
}
