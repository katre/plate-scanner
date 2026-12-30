package org.henchmonkey.platescanner.domain

import java.text.Normalizer
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * What the text in a photo says about the plate.
 *
 * @property plates possible plates with the best first, or empty if there are none. The
 *   first is always exactly as it was read.
 * @property state the state whose name was read, if any
 * @property box where the first plate is in the image
 */
data class PlateReading(val plates: List<String>, val state: PlateState?, val box: TextBox?) {
    /** The first plate, but only if it matches a known pattern, so that it is probably right. */
    val certainPlate: String?
        get() = plates.firstOrNull()?.takeIf(PlateCandidateParser::matchesPattern)
}

/** Picks out the text that could be a plate, and ranks it. */
object PlateCandidateParser {
    private const val MAX_PLATES = 4
    private val PLATE_LENGTH = 2..8

    /** NY passenger plates. */
    private val PASSENGER = Regex("[A-Z]{3}[0-9]{4}")

    /** NYC taxis and for-hire vehicles. */
    private val TAXI = Regex("T[0-9]{6}C")

    private val PHONE_NUMBER = Regex("""(?<!\d)\(?\d{3}\)?[ .-]*\d{3}[ .-]*\d{4}(?!\d)""")
    private val WEB_ADDRESS = Regex("""WWW\.|\.(COM|NET|ORG)\b""")

    private val DIGIT_TO_LETTER = mapOf('0' to 'O', '1' to 'I', '8' to 'B', '5' to 'S', '2' to 'Z')
    private val LETTER_TO_DIGIT = DIGIT_TO_LETTER.entries.associate { (digit, letter) -> letter to digit }
    private val CONFUSABLE = DIGIT_TO_LETTER + LETTER_TO_DIGIT

    /** Names as they are on plates, without spaces. */
    private val STATES_BY_NAME: Map<String, PlateState> =
        PlateState.ALL.filter { it.code !in setOf("DP", "FO", "GV") }.associateBy { clean(it.name) } +
            ("WASHINGTONDC" to requireNotNull(PlateState.fromCode("DC")))

    private val LONGEST_STATE_NAME = PlateState.ALL.maxOf { it.name.split(" ").size }

    /** Words in slogans and other small text on plates. */
    private val PLATE_WORDS = setOf(
        "EXCELSIOR", "EMPIRE", "STATE", "GARDEN", "CONSTITUTION", "SUNSHINE", "KEYSTONE", "LIBERTY",
        "INDEPENDENCE", "AMERICA", "AMERICAS", "FREEDOM", "BEAUTIFUL", "COMMERCIAL", "TAXI", "TLC",
        "REGISTERED", "VISITPA", "VACATIONLAND",
    )

    /** Words on dealers' frames. */
    private val DEALER_WORDS = setOf(
        "ACURA", "AUDI", "BMW", "BUICK", "CADILLAC", "CHEVROLET", "CHEVY", "CHRYSLER", "DODGE",
        "FORD", "GMC", "HONDA", "HYUNDAI", "INFINITI", "JEEP", "KIA", "LEXUS", "LINCOLN", "MAZDA",
        "MERCEDES", "BENZ", "MITSUBISHI", "NISSAN", "PORSCHE", "SUBARU", "TESLA", "TOYOTA",
        "VOLKSWAGEN", "VOLVO", "AUTO", "AUTOS", "AUTOMALL", "AUTOMOTIVE", "CARS", "DEALER",
        "GROUP", "LEASING", "MOTOR", "MOTORS", "SALES", "SERVICE",
    )

    /** @property quality 2 for a known plate pattern, 1 if it could be one that was misread */
    private class Candidate(
        val text: String,
        val box: TextBox,
        val quality: Int,
        val relativeHeight: Int,
        val distanceToCenter: Double,
    )

    private class Row(val elements: List<TextElement>) {
        val box = elements.map { it.box }.reduce(TextBox::union)
        val height = elements.maxOf { it.box.height }
        val words = elements.map { clean(it.text) }
        private val rawText = elements.joinToString(" ") { it.text }.uppercase()

        val isAdvertisement = words.any { it in DEALER_WORDS } ||
            PHONE_NUMBER.containsMatchIn(rawText) || WEB_ADDRESS.containsMatchIn(rawText)
        val states = findStates(words)
        val hasPlateWords = states.isNotEmpty() || words.any { it in PLATE_WORDS }
    }

    fun parse(text: RecognizedText): PlateReading {
        val rows = joinRows(text.lines).filterNot { it.isAdvertisement }
        val candidates = findCandidates(rows, text)
        val best = candidates.firstOrNull()
        return PlateReading(
            plates = best?.let { listPlates(it, candidates.drop(1)) }.orEmpty(),
            state = rows.sortedByDescending { it.height }.firstNotNullOfOrNull { it.states.firstOrNull() },
            box = best?.box,
        )
    }

    /** Removes accents, and then everything except letters and digits. */
    private fun clean(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).uppercase()
            .filter { it in 'A'..'Z' || it in '0'..'9' }

    /**
     * Joins lines that are side by side, because the two halves of a plate can be far
     * enough apart to be read as separate lines.
     */
    private fun joinRows(lines: List<TextLine>): List<Row> {
        val rows = mutableListOf<MutableList<TextElement>>()
        val sorted = lines.map { line -> line.elements.filter { clean(it.text).isNotEmpty() } }
            .filter { it.isNotEmpty() }
            .sortedBy { it.first().box.left }
        for (line in sorted) {
            val row = rows.firstOrNull { areSideBySide(it.last().box, line.first().box) }
            if (row != null) row += line else rows += line.toMutableList()
        }
        return rows.map(::Row)
    }

    private fun areSideBySide(left: TextBox, right: TextBox): Boolean {
        val smaller = minOf(left.height, right.height)
        val larger = maxOf(left.height, right.height)
        val overlap = minOf(left.bottom, right.bottom) - maxOf(left.top, right.top)
        val gap = right.left - left.right
        return smaller * 3 >= larger * 2 && overlap * 2 >= smaller && gap in -smaller / 2..larger * 2
    }

    private fun findStates(words: List<String>): List<PlateState> = buildList {
        var start = 0
        while (start < words.size) {
            // The longest name first, so that West Virginia is not read as Virginia.
            val length = (minOf(LONGEST_STATE_NAME, words.size - start) downTo 1).firstOrNull {
                words.subList(start, start + it).joinToString("") in STATES_BY_NAME
            }
            if (length != null) {
                add(STATES_BY_NAME.getValue(words.subList(start, start + length).joinToString("")))
            }
            start += length ?: 1
        }
    }

    /** Lists every run of words that could be a plate, best first. */
    private fun findCandidates(rows: List<Row>, image: RecognizedText): List<Candidate> {
        val tallest = rows.maxOfOrNull { it.height }?.coerceAtLeast(1) ?: return emptyList()
        val candidates = rows.flatMap { row ->
            val distance = hypot(
                row.box.centerX - image.imageWidth / 2.0,
                row.box.centerY - image.imageHeight / 2.0,
            )
            row.words.indices.flatMap { start ->
                (start until row.words.size).mapNotNull { end ->
                    val text = row.words.subList(start, end + 1).joinToString("")
                    val isPlate = text.length in PLATE_LENGTH &&
                        (!row.hasPlateWords || text.any { it.isDigit() })
                    if (!isPlate) return@mapNotNull null
                    Candidate(
                        text = text,
                        box = row.elements.subList(start, end + 1).map { it.box }.reduce(TextBox::union),
                        quality = quality(text),
                        // In fifths, so that small differences in height do not matter.
                        relativeHeight = (row.height * 5.0 / tallest).roundToInt(),
                        distanceToCenter = distance,
                    )
                }
            }
        }
        return candidates.sortedWith(
            compareByDescending<Candidate> { it.quality }
                .thenByDescending { it.relativeHeight }
                .thenBy { it.distanceToCenter }
                .thenByDescending { it.text.length },
        ).distinctBy { it.text }
    }

    private fun quality(text: String) = when {
        matchesPattern(text) -> 2
        correctToPattern(text) != null -> 1
        else -> 0
    }

    internal fun matchesPattern(text: String) = PASSENGER.matches(text) || TAXI.matches(text)

    /** Swaps confusable characters to match a known pattern, or returns null if that fails. */
    private fun correctToPattern(text: String): String? {
        val corrected = when (text.length) {
            7 -> swapAll(text.take(3), DIGIT_TO_LETTER) + swapAll(text.drop(3), LETTER_TO_DIGIT)
            8 -> text.take(1) + swapAll(text.substring(1, 7), LETTER_TO_DIGIT) + text.takeLast(1)
            else -> return null
        }
        return corrected.takeIf { it != text && matchesPattern(it) }
    }

    private fun swapAll(text: String, swaps: Map<Char, Char>) =
        text.map { swaps[it] ?: it }.joinToString("")

    /** Every way to swap one confusable character. */
    private fun swapOne(text: String): List<String> = text.indices.mapNotNull { index ->
        CONFUSABLE[text[index]]?.let { text.replaceRange(index, index + 1, it.toString()) }
    }

    private fun listPlates(best: Candidate, others: List<Candidate>): List<String> {
        val isCertain = best.quality == 2
        // Half of a complete plate is not a useful suggestion.
        val (withDigits, withoutDigits) = others.map { it.text }
            .filterNot { isCertain && it in best.text }
            .partition { text -> text.any { it.isDigit() } }
        val swapped = if (isCertain) emptyList() else swapOne(best.text)
        val corrected = listOfNotNull(correctToPattern(best.text))
        return (listOf(best.text) + corrected + withDigits + swapped + withoutDigits)
            .distinct()
            .take(MAX_PLATES)
    }
}
