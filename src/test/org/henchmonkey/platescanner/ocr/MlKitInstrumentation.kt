package org.henchmonkey.platescanner.ocr

import android.app.Activity
import android.app.Instrumentation
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.runBlocking
import org.henchmonkey.platescanner.domain.PlateReading

/** Reads a drawing of a made-up plate with the real ML Kit, which Robolectric cannot run. */
class MlKitInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        val results = Bundle()
        val passed = try {
            runBlocking { checkRecognizer() }
            true
        } catch (e: Throwable) {
            results.putString("error", Log.getStackTraceString(e))
            false
        }
        finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }

    private suspend fun checkRecognizer() {
        val recognizer = MlKitPlateRecognizer()

        val reading = recognizer.read(drawPlate())
        check(reading.plates.firstOrNull() == "ABC1234") { "Read ${reading.plates}" }
        check(reading.state?.code == "NY") { "Read ${reading.state}" }

        val blank = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        blank.eraseColor(Color.WHITE)
        check(recognizer.read(blank) == PlateReading(emptyList(), null, null)) { "Read a blank photo" }

        // ML Kit refuses images this small.
        val tiny = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val error = runCatching { recognizer.read(tiny) }.exceptionOrNull()
        check(error is RecognitionException) { "Reading a tiny photo gave $error" }

        checkNothingToUpload()
    }

    /**
     * ML Kit saves usage data in a database before sending it. The app's manifest prevents
     * that, and so does not having the ACCESS_NETWORK_STATE permission, so this only fails
     * if both have changed. ManifestTest checks the manifest.
     */
    private fun checkNothingToUpload() {
        // It saves the data in the background.
        Thread.sleep(SAVE_WAIT_MS)
        val file = targetContext.getDatabasePath("com.google.android.datatransport.events")
        if (!file.exists()) return
        val events = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
            .use { DatabaseUtils.queryNumEntries(it, "events") }
        check(events == 0L) { "ML Kit saved $events pieces of usage data to send" }
    }

    private fun drawPlate(): Bitmap {
        val bitmap = Bitmap.createBitmap(1200, 700, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 0, 90)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        paint.textSize = 70f
        canvas.drawText("NEW YORK", 600f, 170f, paint)
        paint.textSize = 200f
        canvas.drawText("ABC 1234", 600f, 420f, paint)
        paint.textSize = 50f
        canvas.drawText("EXCELSIOR", 600f, 570f, paint)
        return bitmap
    }

    private companion object {
        const val SAVE_WAIT_MS = 3_000L
    }
}
