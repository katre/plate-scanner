package org.henchmonkey.platescanner.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PlateWatcherTest {
    private val watcher = PlateWatcher()

    /** Shows one frame for each plate, and returns the numbers of the frames it accepts. */
    private fun watch(vararg plates: String?): List<Int> = plates.indices.filter { index ->
        watcher.accept(PlateReading(listOfNotNull(plates[index]), state = null, box = null))
    }

    @Test
    fun acceptsAPlateThatThreeFramesAgreeOn() {
        assertEquals(listOf(2), watch("ABC1234", "ABC1234", "ABC1234"))
    }

    @Test
    fun acceptsATaxiPlate() {
        assertEquals(listOf(2), watch("T123456C", "T123456C", "T123456C"))
    }

    @Test
    fun startsAgainWhenAFrameDisagrees() {
        assertEquals(
            listOf(8),
            watch(
                "ABC1234", "ABC1234", "ABC1284",
                "ABC1234", "ABC1234", null,
                "ABC1234", "ABC1234", "ABC1234",
            ),
        )
    }

    @Test
    fun ignoresPlatesWithoutAKnownPattern() {
        for (plate in listOf("A8C1234", "AB12CD", "PARKING", null)) {
            assertEquals("$plate", emptyList<Int>(), watch(plate, plate, plate, plate))
        }
    }

    @Test
    fun ignoresOtherSuggestions() {
        val reading = PlateReading(listOf("AB12CD", "ABC1234"), state = null, box = null)

        assertEquals(List(4) { false }, List(4) { watcher.accept(reading) })
    }

    @Test
    fun ignoresAPlateThatTheUserHasSeen() {
        watcher.ignore("ABC1234")

        assertEquals(emptyList<Int>(), watch("ABC1234", "ABC1234", "ABC1234"))
        assertEquals(listOf(2), watch("XYZ9876", "XYZ9876", "XYZ9876"))
    }

    @Test
    fun doesNotAcceptTheSamePlateAgain() {
        watch("ABC1234", "ABC1234", "ABC1234")

        assertEquals(emptyList<Int>(), watch("ABC1234", "ABC1234", "ABC1234", "ABC1234"))
        assertEquals(emptyList<Int>(), watch(null, "ABC1234", "ABC1234", "ABC1234"))
        assertEquals(listOf(2), watch("XYZ9876", "XYZ9876", "XYZ9876"))
        assertEquals("Another plate since", listOf(2), watch("ABC1234", "ABC1234", "ABC1234"))
    }
}
