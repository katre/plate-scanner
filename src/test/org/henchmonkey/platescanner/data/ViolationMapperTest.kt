package org.henchmonkey.platescanner.data

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.Json
import org.henchmonkey.platescanner.domain.Borough
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The rows have the same format as real ones, but made-up values. */
class ViolationMapperTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun parse(row: String) = json.decodeFromString<ViolationDto>(row).toViolation()

    /** Parses a row with one field besides the summons number. */
    private fun parseField(name: String, value: String) =
        parse("""{"summons_number": "1000000001", "$name": $value}""")

    @Test
    fun readsEveryField() {
        val violation = parse(
            """
            {
              "plate": "ABC1234",
              "state": "NY",
              "license_type": "PAS",
              "summons_number": "1000000001",
              "issue_date": "03/09/2026",
              "violation_time": "02:32P",
              "violation": "FIRE HYDRANT",
              "judgment_entry_date": "07/01/2026",
              "fine_amount": "115",
              "penalty_amount": "60",
              "interest_amount": "1.5",
              "reduction_amount": "0",
              "payment_amount": "100.25",
              "amount_due": "76.25",
              "precinct": "001",
              "county": "BK",
              "issuing_agency": "TRAFFIC",
              "violation_status": "HEARING PENDING",
              "summons_image": {
                "url": "http://images.example/ShowImage?searchID=abc%3D",
                "description": "View Summons"
              },
              "a_new_field": 1
            }
            """,
        )

        assertEquals(
            Violation(
                summonsNumber = "1000000001",
                plate = "ABC1234",
                state = "NY",
                licenseType = "PAS",
                issueDate = LocalDate.of(2026, 3, 9),
                issueDateText = "03/09/2026",
                time = LocalTime.of(14, 32),
                timeText = "02:32P",
                type = "FIRE HYDRANT",
                fineAmount = BigDecimal("115"),
                penaltyAmount = BigDecimal("60"),
                interestAmount = BigDecimal("1.5"),
                reductionAmount = BigDecimal("0"),
                paymentAmount = BigDecimal("100.25"),
                amountDue = BigDecimal("76.25"),
                judgmentDate = LocalDate.of(2026, 7, 1),
                judgmentDateText = "07/01/2026",
                status = "HEARING PENDING",
                precinct = "001",
                borough = Borough.BROOKLYN,
                countyText = "BK",
                issuingAgency = "TRAFFIC",
                imageUrl = "https://images.example/ShowImage?searchID=abc%3D",
            ),
            violation,
        )
    }

    @Test
    fun treatsMissingFieldsAsNull() {
        assertEquals(Violation("1000000001"), parse("""{"summons_number": "1000000001"}"""))
    }

    @Test
    fun parsesTimes() {
        val times = mapOf(
            "12:05A" to LocalTime.of(0, 5),
            "00:05A" to LocalTime.of(0, 5),
            "11:59A" to LocalTime.of(11, 59),
            "12:00P" to LocalTime.of(12, 0),
            "11:59P" to LocalTime.of(23, 59),
        )

        for ((text, time) in times) {
            assertEquals(text, time, parseField("violation_time", "\"$text\"").time)
        }
    }

    @Test
    fun keepsTheTextOfUnclearTimesAndDates() {
        for (text in listOf("23:00P", "00:30P", "10:75A", "0232P", "soon")) {
            val violation = parseField("violation_time", "\"$text\"")
            assertNull(text, violation.time)
            assertEquals(text, violation.timeText)
        }
        for (text in listOf("02/30/2026", "2026-03-09", "3/9/2026")) {
            val violation = parseField("issue_date", "\"$text\"")
            assertNull(text, violation.issueDate)
            assertEquals(text, violation.issueDateText)
        }
    }

    @Test
    fun keepsTheTextOfUnclearCounties() {
        val violation = parseField("county", "\"VN\"")

        assertNull(violation.borough)
        assertEquals("VN", violation.countyText)
    }

    @Test
    fun oneBadValueDoesNotAffectTheOthers() {
        val violation = parse(
            """
            {
              "summons_number": "1000000001",
              "plate": "ABC1234",
              "fine_amount": "unknown",
              "amount_due": 50,
              "violation": {"unexpected": true},
              "violation_status": " ",
              "precinct": null,
              "summons_image": "none"
            }
            """,
        )

        assertEquals(
            Violation("1000000001", plate = "ABC1234", amountDue = BigDecimal("50")),
            violation,
        )
    }

    @Test
    fun ignoresImageLinksThatAreNotWebAddresses() {
        assertNull(parseField("summons_image", """{"url": "file:///example"}""").imageUrl)
    }
}
