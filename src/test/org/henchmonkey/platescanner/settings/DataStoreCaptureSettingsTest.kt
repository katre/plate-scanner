package org.henchmonkey.platescanner.settings

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataStoreCaptureSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(folder.root, "test.preferences_pb")
    }

    /** Runs a block as if the app had just started. */
    private fun withSettings(block: suspend (CaptureSettings) -> Unit) = runBlocking {
        val job = Job()
        try {
            block(DataStoreCaptureSettings(file, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun recognizesAutomaticallyAtFirst() = withSettings {
        assertTrue(it.recognizesAutomatically.first())
    }

    @Test
    fun remembersTheChoiceAfterARestart() {
        withSettings { it.setRecognizesAutomatically(false) }
        withSettings {
            assertFalse(it.recognizesAutomatically.first())
            it.setRecognizesAutomatically(true)
        }
        withSettings { assertTrue(it.recognizesAutomatically.first()) }
    }

    @Test
    fun startsAgainIfTheFileIsDamaged() {
        file.writeText("not a preferences file")

        withSettings {
            assertTrue(it.recognizesAutomatically.first())
            it.setRecognizesAutomatically(false)
            assertFalse(it.recognizesAutomatically.first())
        }
    }

    @Test
    fun usesTheDefaultIfTheFileCannotBeRead() {
        file.mkdir()

        withSettings { assertTrue(it.recognizesAutomatically.first()) }
    }
}
