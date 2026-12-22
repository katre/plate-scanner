package org.henchmonkey.platescanner.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/** Starts the app on a device or emulator, and checks that its name is on the screen. */
class AppLaunchInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivitySync(intent)

        val shown = waitForText("Plate Scanner")

        val results = Bundle()
        results.putString("app_name_shown", shown.toString())
        finish(if (shown) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }

    /**
     * Waits for the app to show some text. This reads the screen as an accessibility service
     * does, because Compose text is not in the view hierarchy.
     */
    private fun waitForText(text: String): Boolean {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            val window = uiAutomation.rootInActiveWindow
            if (window?.packageName == targetContext.packageName &&
                window.shows(text)
            ) {
                return true
            }
            SystemClock.sleep(POLL_MS)
        }
        return false
    }

    /** Searches one node at a time, because Compose does not support searching by text. */
    private fun AccessibilityNodeInfo.shows(text: String): Boolean =
        (isVisibleToUser && this.text?.toString() == text) ||
            (0 until childCount).any { getChild(it)?.shows(text) == true }

    private companion object {
        const val TIMEOUT_MS = 20_000L
        const val POLL_MS = 200L
    }
}
