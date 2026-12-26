package org.henchmonkey.platescanner.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateCandidateParserTest {
    @Test
    fun findsNothingWithoutText() {
        assertEquals(PlateReading(emptyList(), null, null), parse())
        assertEquals(PlateReading(emptyList(), null, null), parse(line("- •", top = 400)))
    }

    @Test
    fun cleansThePlate() {
        assertEquals(listOf("ABC1234"), parse(line("abc-1234", top = 400)).plates)
        assertEquals(listOf("ABC1234"), parse(line("ABC•1234", top = 400)).plates)
    }

    @Test
    fun joinsAPlateSplitIntoWords() {
        val reading = parse(line("ABC 1234", top = 400, left = 300))

        assertEquals(listOf("ABC1234"), reading.plates)
        assertEquals(TextBox(300, 400, 300 + 8 * 50, 500), reading.box)
    }

    @Test
    fun joinsAPlateSplitIntoLines() {
        // The halves are not in order, and not quite level.
        val reading = parse(
            line("1234", top = 410, left = 520),
            line("ABC", top = 400, left = 300),
        )

        assertEquals(listOf("ABC1234"), reading.plates)
    }

    @Test
    fun doesNotJoinLinesThatAreNotSideBySide() {
        for (other in listOf(
            line("1234", top = 600, left = 300),
            line("1234", top = 400, left = 900),
            line("1234", top = 400, left = 470, height = 30),
        )) {
            assertFalse("ABC1234" in parse(line("ABC", top = 400, left = 300), other).plates)
        }
    }

    @Test
    fun findsATaxiPlate() {
        val reading = parse(
            line("NEW YORK", top = 300, height = 40),
            line("T123456C", top = 400),
            line("T&LC", top = 550, height = 40),
        )

        assertEquals(listOf("T123456C"), reading.plates)
        assertEquals("NY", reading.state?.code)
    }

    @Test
    fun dropsSlogansAndStateNames() {
        val reading = parse(
            line("NEW YORK", top = 300, height = 60),
            line("ABC 1234", top = 400),
            line("EXCELSIOR", top = 550, height = 30),
            line("EMPIRE STATE", top = 600, height = 30),
        )

        assertEquals(listOf("ABC1234"), reading.plates)
        assertEquals("NY", reading.state?.code)
        assertEquals(emptyList<String>(), parse(line("GARDEN STATE", top = 400)).plates)
        assertEquals(emptyList<String>(), parse(line("OHIO", top = 400)).plates)
    }

    @Test
    fun dropsDealerFrames() {
        val reading = parse(
            line("HONDA OF NEW JERSEY", top = 200, height = 200),
            line("ABC 1234", top = 400),
            line("(212) 555-0123", top = 550),
            line("www.example.com", top = 700),
        )

        assertEquals(listOf("ABC1234"), reading.plates)
        assertNull("A dealer's name is not the state", reading.state)
    }

    @Test
    fun prefersAPatternToTallerText() {
        val reading = parse(line("ABC1234", top = 400), line("4X4", top = 600, height = 200))

        assertEquals(listOf("ABC1234", "4X4"), reading.plates)
    }

    @Test
    fun prefersTallerTextAndThenTheCenter() {
        assertEquals(
            listOf("77XY", "88WV", "99PQ"),
            parse(
                line("99PQ", top = 450, height = 40),
                line("88WV", top = 0),
                line("77XY", top = 400, height = 98),
            ).plates,
        )
    }

    @Test
    fun offersACorrectionButKeepsTheTextAsRead() {
        assertEquals("ABC12O4", parse(line("ABC12O4", top = 400)).plates.first())
        assertEquals("ABC1204", parse(line("ABC12O4", top = 400)).plates[1])
        assertEquals("A8C1234", parse(line("A8C1234", top = 400)).plates.first())
        assertEquals("ABC1234", parse(line("A8C1234", top = 400)).plates[1])
        assertEquals("T1Z34S6C", parse(line("T1Z34S6C", top = 400)).plates.first())
        assertEquals("T123456C", parse(line("T1Z34S6C", top = 400)).plates[1])
    }

    @Test
    fun offersEachConfusableCharacter() {
        val pairs = listOf("0" to "O", "1" to "I", "8" to "B", "5" to "S", "2" to "Z")
        for ((digit, letter) in pairs) {
            assertEquals(listOf("X4$digit", "X4$letter"), parse(line("X4$digit", top = 400)).plates)
            assertEquals(listOf("X4$letter", "X4$digit"), parse(line("X4$letter", top = 400)).plates)
        }
    }

    @Test
    fun offersAtMostThreeOthers() {
        val reading = parse(line("0158", top = 400), line("44XY", top = 600), line("LOVE", top = 800))

        assertEquals(4, reading.plates.size)
        assertEquals("0158", reading.plates.first())
        assertTrue("44XY" in reading.plates)
        assertEquals(4, reading.plates.toSet().size)
    }

    @Test
    fun keepsOnlyTwoToEightCharacters() {
        assertEquals(emptyList<String>(), parse(line("X", top = 400)).plates)
        assertEquals(listOf("XY"), parse(line("XY", top = 400)).plates)
        assertEquals(listOf("ACDEFGHJ"), parse(line("ACDEFGHJ", top = 400)).plates)
        assertEquals(emptyList<String>(), parse(line("ACDEFGHJK", top = 400)).plates)
    }

    @Test
    fun readsTheState() {
        val names = mapOf(
            "New Jersey" to "NJ",
            "NEWYORK" to "NY",
            "West Virginia" to "WV",
            "NEW MEXICO" to "NM",
            "Québec" to "QB",
            "WASHINGTON, DC" to "DC",
            "WASHINGTON" to "WA",
        )
        for ((name, code) in names) {
            val reading = parse(line(name, top = 300, height = 40), line("ABC1234", top = 400))
            assertEquals(name, code, reading.state?.code)
        }
        assertNull(parse(line("NY ABC1234", top = 400)).state)
    }

    private fun parse(vararg lines: TextLine) =
        PlateCandidateParser.parse(RecognizedText(lines.toList(), imageWidth = 1000, imageHeight = 1000))

    /** A line whose characters are half as wide as they are tall. */
    private fun line(text: String, top: Int, left: Int = 100, height: Int = 100): TextLine {
        val width = height / 2
        var x = left
        return TextLine(
            text.split(" ").map { word ->
                val box = TextBox(x, top, x + word.length * width, top + height)
                x = box.right + width
                TextElement(word, box)
            },
        )
    }
}
