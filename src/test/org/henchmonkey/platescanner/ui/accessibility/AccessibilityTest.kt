package org.henchmonkey.platescanner.ui.accessibility

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val manager = shadowOf(
        RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java),
    )

    /** Compose tells Android nothing unless a service such as TalkBack is on. */
    @Before
    fun turnOnAScreenReader() {
        manager.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    @Test
    fun announcesMessagesThatAppearOrChange() {
        var message by mutableStateOf<String?>(null)
        compose.setContent {
            Text("Always here")
            message?.let { Text(it, Modifier.announce(it)) }
        }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), announced())

        for (next in listOf("Reading", "Done", null, "Done")) {
            compose.runOnIdle { message = next }
            compose.waitForIdle()
        }

        assertEquals(listOf("Reading", "Done", "Done"), announced())
    }

    private fun announced(): List<String> = manager.sentAccessibilityEvents
        .filter { it.contentChangeTypes in PANE_CHANGES }
        .flatMap { event -> event.text.map { it.toString() } }

    private companion object {
        val PANE_CHANGES = setOf(
            AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED,
            AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_TITLE,
        )
    }
}
