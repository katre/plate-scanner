package org.henchmonkey.platescanner.settings

import kotlinx.coroutines.flow.Flow

/** Remembers how the user wants the capture screen to work. */
interface CaptureSettings {
    /**
     * Whether to use a plate as soon as the camera sees it, without waiting for the user to take
     * a photo. This is the current value, and then every change. It is true until the user
     * turns it off, or if it cannot be read.
     */
    val recognizesAutomatically: Flow<Boolean>

    /** @throws java.io.IOException if it could not be written */
    suspend fun setRecognizesAutomatically(isOn: Boolean)
}
