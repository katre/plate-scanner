package org.henchmonkey.platescanner.settings

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow

/** Keeps the settings in memory. */
class FakeCaptureSettings(isOn: Boolean = true) : CaptureSettings {
    override val recognizesAutomatically = MutableStateFlow(isOn)

    /** Makes changing a setting fail. */
    var isBroken = false

    override suspend fun setRecognizesAutomatically(isOn: Boolean) {
        if (isBroken) throw IOException("made up")
        recognizesAutomatically.value = isOn
    }
}
