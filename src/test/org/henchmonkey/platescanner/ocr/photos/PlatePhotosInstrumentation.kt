package org.henchmonkey.platescanner.ocr.photos

import android.app.Activity
import android.app.Instrumentation
import android.net.Uri
import android.os.Bundle
import android.util.Log
import java.io.File
import kotlinx.coroutines.runBlocking
import org.henchmonkey.platescanner.domain.PlateReading
import org.henchmonkey.platescanner.ocr.MlKitPlateRecognizer
import org.henchmonkey.platescanner.ocr.loadPhoto
import org.json.JSONArray
import org.json.JSONObject

/** Reads photos of real plates, and checks that enough of them are read correctly. */
class PlatePhotosInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        val results = Bundle()
        val passed = try {
            runBlocking { readPhotos(results) }
        } catch (e: Throwable) {
            results.putString("error", Log.getStackTraceString(e))
            false
        }
        finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, results)
    }

    private suspend fun readPhotos(results: Bundle): Boolean {
        val json = context.assets.open("photos.json").bufferedReader().use { it.readText() }
        val list = JSONArray(json)
        val photos = List(list.length()) { list.getJSONObject(it) }
        val recognizer = MlKitPlateRecognizer()
        var first = 0
        var suggested = 0
        var states = 0
        val report = StringBuilder()
        for (photo in photos) {
            val reading = recognizer.read(load(photo.getString("file")))
            val plate = photo.getString("plate")
            val state = photo.getString("state")
            if (reading.plates.firstOrNull() == plate) first++
            if (plate in reading.plates) suggested++
            if (reading.state?.code == state) states++
            report.append("\n").append(describe(photo, reading))
        }
        results.putString("photos", report.toString())
        results.putString(
            "summary",
            "Of ${photos.size} plates, $first were read first and $suggested were suggested. " +
                "$states states were read.",
        )
        return first >= MIN_FIRST && suggested >= MIN_SUGGESTED && states >= MIN_STATES
    }

    private fun describe(photo: JSONObject, reading: PlateReading): String {
        val plate = photo.getString("plate")
        val result = when (reading.plates.indexOf(plate)) {
            0 -> "first    "
            -1 -> "MISSED   "
            else -> "suggested"
        }
        return "$result $plate ${photo.getString("state")}: " +
            "read ${reading.plates} ${reading.state?.code} in ${photo.getString("file")}"
    }

    private suspend fun load(name: String) = File(targetContext.cacheDir, name).let { file ->
        context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
        loadPhoto(targetContext.contentResolver, Uri.fromFile(file))
    }

    private companion object {
        // Slightly below the results when these were set, to allow for small changes.
        const val MIN_FIRST = 23
        const val MIN_SUGGESTED = 24
        const val MIN_STATES = 19
    }
}
