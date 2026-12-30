package org.henchmonkey.platescanner.domain

/**
 * Decides when a plate has been read well enough in the camera's preview to use it without
 * waiting for the user to take a photo.
 *
 * A single frame can be blurred and misread, so several in a row have to agree on a plate that
 * matches a known pattern. Call this from one thread at a time.
 */
class PlateWatcher {
    private var candidate: String? = null
    private var count = 0
    private var lastAccepted: String? = null

    /**
     * Checks the next frame.
     *
     * @return whether to use its first plate. This never accepts the same plate twice in a
     *   row: if the user goes back to the camera, it still sees the plate they came back from.
     */
    fun accept(reading: PlateReading): Boolean {
        val plate = reading.certainPlate
        count = if (plate != null && plate == candidate) count + 1 else 1
        candidate = plate
        if (plate == null || plate == lastAccepted || count < FRAMES) return false
        lastAccepted = plate
        return true
    }

    private companion object {
        const val FRAMES = 3
    }
}
