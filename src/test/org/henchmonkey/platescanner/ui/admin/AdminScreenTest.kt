package org.henchmonkey.platescanner.ui.admin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import org.henchmonkey.platescanner.data.LookupError
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.settings.FakeTokenStore
import org.henchmonkey.platescanner.settings.TokenState
import org.henchmonkey.platescanner.settings.TokenStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdminScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val links = mutableListOf<String>()
    private val testedTokens = mutableListOf<String>()

    /** The results of the first and second test. */
    private val testResults = List(2) { CompletableDeferred<LookupError?>() }

    private fun show(store: TokenStore) {
        val viewModel = AdminViewModel(
            store,
            testToken = {
                testedTokens += it
                testResults[testedTokens.size - 1].await()
            },
        )
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                links += uri
            }
        }
        compose.setContent {
            val uiState by viewModel.uiState.collectAsState()
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                AdminScreen(
                    uiState,
                    viewModel.input,
                    viewModel::save,
                    viewModel::remove,
                    viewModel::test,
                    onBack = {},
                )
            }
        }
    }

    private fun assertShown(text: String) {
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun assertAnnounced(text: String) {
        compose.onNodeWithText(text)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, text))
    }

    private fun assertNotShown(text: String) {
        compose.onNodeWithText(text).assertDoesNotExist()
    }

    /** The text as it is drawn. The other test functions see the text that was typed. */
    private fun drawnToken(): String {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("App token")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayouts ->
                assertTrue(getLayouts(layouts))
            }
        return layouts.single().layoutInput.text.text
    }

    @Test
    fun savesAToken() {
        val store = FakeTokenStore()
        show(store)
        assertShown("No token saved")
        assertNotShown("Remove token")
        compose.onNodeWithText("Save").assertIsNotEnabled()

        compose.onNodeWithText("App token").performTextInput(" made-up-token-1234 ")
        compose.onNodeWithText("Save").performClick()

        assertEquals(TokenState.Saved("made-up-token-1234"), store.state.value)
        assertShown("Token saved, ending in 1234")
        // The field is empty again.
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun hidesTheTokenUntilAsked() {
        show(FakeTokenStore())

        compose.onNodeWithText("App token").performTextInput("made-up-token")
        assertEquals("•".repeat(13), drawnToken())
        compose.onNodeWithText("Show").performClick()
        assertEquals("made-up-token", drawnToken())
        compose.onNodeWithText("Hide").performClick()
        assertEquals("•".repeat(13), drawnToken())
    }

    @Test
    fun refusesATokenThatCannotBeSent() {
        show(FakeTokenStore())

        compose.onNodeWithText("App token").performTextInput("made up")

        assertShown("A token cannot have spaces or special characters")
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun testsATypedTokenWithoutSavingIt() {
        val store = FakeTokenStore(TokenState.Saved("made-up-token-1234"))
        show(store)

        compose.onNodeWithText("App token").performTextInput(" made-up-token-5678 ")
        compose.onNodeWithText("Test").performClick()
        assertShown("Testing the token…")
        compose.onNodeWithText("Test").assertIsNotEnabled()

        testResults[0].complete(null)
        assertShown("This token works. Tap Save to use it.")
        assertEquals(listOf("made-up-token-5678"), testedTokens)
        assertEquals(TokenState.Saved("made-up-token-1234"), store.state.value)
    }

    @Test
    fun testsTheSavedTokenIfTheFieldIsEmpty() {
        testResults[0].complete(null)
        show(FakeTokenStore(TokenState.Saved("made-up-token-1234")))

        compose.onNodeWithText("Test").performClick()

        assertShown("The saved token works.")
        assertAnnounced("The saved token works.")
        assertEquals(listOf("made-up-token-1234"), testedTokens)
    }

    @Test
    fun needsATokenToTest() {
        show(FakeTokenStore())
        compose.onNodeWithText("Test").assertIsNotEnabled()

        compose.onNodeWithText("App token").performTextInput("made up")
        compose.onNodeWithText("Test").assertIsNotEnabled()
    }

    @Test
    fun explainsWhyATestFailed() {
        testResults[0].complete(LookupResult.TokenRejected)
        testResults[1].complete(LookupResult.NetworkError)
        show(FakeTokenStore(TokenState.Saved("made-up-token-1234")))

        compose.onNodeWithText("Test").performClick()
        assertShown("NYC Open Data did not accept this token.")

        compose.onNodeWithText("Test").performClick()
        assertShown(
            "Could not reach NYC Open Data to test the token. Check your connection and try again.",
        )
    }

    @Test
    fun forgetsATestWhenTheTokenChanges() {
        show(FakeTokenStore())
        compose.onNodeWithText("App token").performTextInput("made-up-token-1")
        compose.onNodeWithText("Test").performClick()
        compose.onNodeWithText("App token").performTextInput("2")
        assertNotShown("Testing the token…")

        // This is about the old text.
        testResults[0].complete(LookupResult.TokenRejected)
        assertNotShown("NYC Open Data did not accept this token.")

        testResults[1].complete(LookupResult.TokenRejected)
        compose.onNodeWithText("Test").performClick()
        assertShown("NYC Open Data did not accept this token.")
        compose.onNodeWithText("Save").performClick()
        assertNotShown("NYC Open Data did not accept this token.")
    }

    @Test
    fun removesATokenAfterConfirmation() {
        val store = FakeTokenStore(TokenState.Saved("made-up-token-1234"))
        show(store)

        compose.onNodeWithText("Remove token").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertShown("Token saved, ending in 1234")

        compose.onNodeWithText("Remove token").performClick()
        compose.onNodeWithText("Remove").performClick()
        assertShown("No token saved")
        assertEquals(TokenState.None, store.state.value)
    }

    @Test
    fun doesNotShowTheEndOfAShortToken() {
        show(FakeTokenStore(TokenState.Saved("made-up")))

        assertShown("Token saved")
    }

    @Test
    fun asksForALostTokenAgain() {
        show(FakeTokenStore(TokenState.Lost))

        assertShown("The saved token could not be read, so it was deleted. Please enter it again.")
        assertNotShown("Remove token")
    }

    @Test
    fun explainsErrorsAndKeepsTheText() {
        val store = FakeTokenStore(TokenState.Saved("made-up-token-1234")).apply { isBroken = true }
        show(store)

        compose.onNodeWithText("Remove token").performClick()
        compose.onNodeWithText("Remove").performClick()
        assertShown("Could not remove the token. Try again.")
        assertAnnounced("Could not remove the token. Try again.")

        compose.onNodeWithText("App token").performTextInput("made-up-token-5678")
        compose.onNodeWithText("Save").performClick()
        assertShown("Could not save the token. Try again.")

        store.isBroken = false
        compose.onNodeWithText("Save").performClick()
        assertShown("Token saved, ending in 5678")
        assertAnnounced("Token saved, ending in 5678")
        assertNotShown("Could not save the token. Try again.")
    }

    @Test
    fun explainsThatTheTokenCannotBeRead() {
        show(
            object : TokenStore by FakeTokenStore() {
                override val state = flow<TokenState> { throw IOException("made up") }
            },
        )

        assertShown("Could not check for a saved token")
    }

    @Test
    fun opensTheInstructions() {
        show(FakeTokenStore())

        compose.onNodeWithText("How to create a token").performClick()

        assertEquals(listOf("https://dev.socrata.com/docs/app-tokens"), links)
    }
}
