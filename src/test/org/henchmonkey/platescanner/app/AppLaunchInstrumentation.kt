package org.henchmonkey.platescanner.app

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/** Starts the app on a device or emulator, and checks that it shows its name and the camera, and keeps running. */
class AppLaunchInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        // Otherwise Android asks for it, in front of the app.
        uiAutomation.grantRuntimePermission(
            targetContext.packageName,
            Manifest.permission.CAMERA,
        )
        val intent = Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivitySync(intent)

        val shown = waitForText("Plate Scanner") &&
            waitForText("Camera preview, with a frame for the plate")

        // Some libraries do their setup in the background a few seconds after the app starts.
        // This runs in the app's process, so if the app crashes, the test fails.
        SystemClock.sleep(SETTLE_MS)

        val results = Bundle()
        results.putString("app_and_camera_shown", shown.toString())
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
        (isVisibleToUser && text in listOf(this.text?.toString(), contentDescription?.toString())) ||
            (0 until childCount).any { getChild(it)?.shows(text) == true }

    private companion object {
        const val TIMEOUT_MS = 20_000L
        const val SETTLE_MS = 10_000L
        const val POLL_MS = 200L
    }
}
