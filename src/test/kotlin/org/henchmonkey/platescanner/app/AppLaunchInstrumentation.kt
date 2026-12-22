package org.henchmonkey.platescanner.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.view.View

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
        val activity = startActivitySync(intent)
        waitForIdleSync()

        val matches = ArrayList<View>()
        runOnMainSync {
            activity.window.decorView.findViewsWithText(
                matches,
                "Plate Scanner",
                View.FIND_VIEWS_WITH_TEXT,
            )
        }
        val shown = matches.any { it.isShown }

        val results = Bundle()
        results.putString("app_name_shown", shown.toString())
        finish(if (shown) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }
}
