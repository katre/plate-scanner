package org.henchmonkey.platescanner.app

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Uses the app on an emulator as a person would. It checks that the app starts and keeps
 * running, reads what the camera sees, takes and reads photos, saves a token, and explains that it is offline.
 *
 * It sees only what is on the screen, so it also works with the release app, whose code
 * R8 has changed.
 */
class AppLaunchInstrumentation : Instrumentation() {
    private val results = Bundle()

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        val passed = try {
            useApp()
            true
        } catch (e: IllegalStateException) {
            results.putString("error", e.message)
            false
        }
        finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }

    private fun useApp() {
        // Otherwise Android asks for it, in front of the app.
        uiAutomation.grantRuntimePermission(APP, Manifest.permission.CAMERA)
        // The lookup below must not reach the real server.
        shell("cmd connectivity airplane-mode enable")
        context.startActivity(
            Intent()
                .setClassName(APP, "$APP.app.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        waitFor("Plate Scanner")
        waitFor("Camera preview, with a frame for the plate")
        val process = shell("pidof $APP")

        // Some libraries do their setup in the background a few seconds after the app starts.
        SystemClock.sleep(SETTLE_MS)

        checkPreviewIsRead()
        takePhotos()
        saveToken()
        lookUpOffline()

        check(shell("pidof $APP") == process) { "The app stopped and started again" }
    }

    /** The made-up scene has no plate, so the app reads it but stays on this screen. */
    private fun checkPreviewIsRead() {
        waitFor("Recognize plates automatically")
        val frame = shell("logcat -d -s PlateScanner").lines().find { "Read a frame of" in it }
        checkNotNull(frame) { "ML Kit did not read the preview" }
        results.putString("first_frame", frame.substringAfter("PlateScanner: "))
        waitFor("Take photo")
    }

    /** Takes zoomed photos of the emulator's made-up scene, which has no plate. */
    private fun takePhotos() {
        tap("Zoom to 2 times")
        waitFor("Zoom to 4 times")
        val times = List(PHOTOS) {
            tap("Take photo")
            val start = SystemClock.uptimeMillis()
            waitFor("Photo of the plate")
            val time = SystemClock.uptimeMillis() - start
            tap("Retake")
            waitUntilGone("Retake")
            time
        }
        // Only to notice large changes: a phone is much faster or slower than an emulator.
        results.putString("shutter_to_photo_read_ms", times.toString())
        // The app also says that there is no plate if ML Kit fails, but then does not log this.
        val log = shell("logcat -d -s PlateScanner").lines()
        val read = log.count { "Read a photo in" in it }
        check(read == PHOTOS) { "ML Kit read $read photos" }
        // CameraX forgets the zoom after each photo, so the app has to set it again.
        val zoomed = log.count { "Took a photo" in it && "zoom 2.0," in it }
        check(zoomed == PHOTOS) { "The camera zoomed for $zoomed photos" }
    }

    /** Uses Keystore and DataStore. */
    private fun saveToken() {
        tap("Menu")
        tap("Admin")
        waitFor("No token saved")
        type("made-up-token-1234")
        tap("Save")
        waitFor("Token saved, ending in 1234")
        tap("Back")
        waitUntilGone("Token saved, ending in 1234")
    }

    /** Uses Retrofit, which prepares to read the response before it sends the request. */
    private fun lookUpOffline() {
        tap("Type a plate")
        waitFor("Plate and state")
        type("MADEUP1234")
        tap("Look up")
        waitFor("Could not reach NYC Open Data. Check your connection and try again.")
    }

    /**
     * Waits for the app to show some text, or something with that description. This reads the
     * screen as an accessibility service does, because Compose is not in the view hierarchy.
     */
    private fun waitFor(text: String) =
        waitUntil("\"$text\" is not on the screen") { screen -> screen.find(text) }

    /** The old screen stays while the new one slides in, and both can have the same buttons. */
    private fun waitUntilGone(text: String) {
        waitUntil("\"$text\" is still on the screen") { screen ->
            true.takeIf { screen.find(text) == null }
        }
    }

    /** Taps the button with this text or description, once it is there and enabled. */
    private fun tap(text: String) {
        waitUntil("Could not tap \"$text\"") { screen ->
            screen.find(text)
                ?.let { found -> generateSequence(found) { it.parent }.firstOrNull { it.isClickable } }
                ?.takeIf { it.isEnabled && it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
        }
    }

    /** Fills in the first text field on the screen. */
    private fun type(text: String) {
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        waitUntil("Could not type \"$text\"") { screen ->
            screen.find { it.isEditable }
                ?.takeIf { it.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments) }
        }
    }

    private fun <T : Any> waitUntil(error: String, block: (AccessibilityNodeInfo) -> T?): T {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            uiAutomation.rootInActiveWindow
                // Other apps can be in front, such as one that says that this one crashed.
                ?.takeIf { it.packageName == APP }
                ?.let(block)
                ?.let { return it }
            SystemClock.sleep(POLL_MS)
        }
        error(error)
    }

    private fun AccessibilityNodeInfo.find(text: String) =
        find { text in listOf(it.text?.toString(), it.contentDescription?.toString()) }

    /** Searches one node at a time, because Compose does not support searching by text. */
    private fun AccessibilityNodeInfo.find(
        matches: (AccessibilityNodeInfo) -> Boolean,
    ): AccessibilityNodeInfo? =
        if (isVisibleToUser && matches(this)) {
            this
        } else {
            (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(matches) }
        }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }

    private companion object {
        const val APP = "org.henchmonkey.platescanner"
        const val TIMEOUT_MS = 20_000L
        const val SETTLE_MS = 10_000L
        const val POLL_MS = 50L

        /** The first one is slower, because ML Kit has to load its model. */
        const val PHOTOS = 3
    }
}
