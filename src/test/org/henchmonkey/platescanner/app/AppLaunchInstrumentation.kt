package org.henchmonkey.platescanner.app

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Starts the app on a device or emulator, and checks that it shows its name and the camera,
 * keeps running, and takes photos.
 */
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

        val shown = waitFor("Plate Scanner") != null &&
            waitFor("Camera preview, with a frame for the plate") != null

        // Some libraries do their setup in the background a few seconds after the app starts.
        // This runs in the app's process, so if the app crashes, the test fails.
        SystemClock.sleep(SETTLE_MS)

        val photoTimes = List(PHOTOS) { if (shown) takePhoto() else null }

        val results = Bundle()
        results.putString("app_and_camera_shown", shown.toString())
        // Only to notice large changes: a phone is much faster or slower than an emulator.
        results.putString("shutter_to_photo_read_ms", photoTimes.toString())
        val passed = null !in photoTimes
        finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }

    /**
     * Takes a photo of the emulator's made-up scene, which has no plate, and goes back.
     *
     * @return how long it took until the photo had been read, or null if that did not happen
     */
    private fun takePhoto(): Long? {
        val shutter = waitFor("Take photo") ?: return null
        val start = SystemClock.uptimeMillis()
        if (!shutter.click()) return null
        waitFor("Photo of the plate") ?: return null
        val time = SystemClock.uptimeMillis() - start
        return time.takeIf { waitFor("Retake")?.click() == true }
    }

    /**
     * Waits for the app to show some text, or an image with that description. This reads the
     * screen as an accessibility service does, because Compose is not in the view hierarchy.
     */
    private fun waitFor(text: String): AccessibilityNodeInfo? {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            val window = uiAutomation.rootInActiveWindow
            if (window?.packageName == targetContext.packageName) {
                window.find(text)?.let { return it }
            }
            SystemClock.sleep(POLL_MS)
        }
        return null
    }

    /** Searches one node at a time, because Compose does not support searching by text. */
    private fun AccessibilityNodeInfo.find(text: String): AccessibilityNodeInfo? =
        if (isVisibleToUser && text in listOf(this.text?.toString(), contentDescription?.toString())) {
            this
        } else {
            (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(text) }
        }

    /** Taps the button that this is in. */
    private fun AccessibilityNodeInfo.click(): Boolean =
        generateSequence(this) { it.parent }.firstOrNull { it.isClickable }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true

    private companion object {
        const val TIMEOUT_MS = 20_000L
        const val SETTLE_MS = 10_000L
        const val POLL_MS = 50L

        /** The first one is slower, because ML Kit has to load its model. */
        const val PHOTOS = 3
    }
}
