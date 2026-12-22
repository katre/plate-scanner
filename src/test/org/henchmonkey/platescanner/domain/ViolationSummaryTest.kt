package org.henchmonkey.platescanner.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import org.henchmonkey.platescanner.domain.ViolationSummary.AmountDue
import org.henchmonkey.platescanner.domain.ViolationSummary.CameraCount
import org.henchmonkey.platescanner.domain.ViolationSummary.TypeCount
import org.junit.Assert.assertEquals
import org.junit.Test

class ViolationSummaryTest {
    private val today = LocalDate.of(2026, 12, 22)
    private var lastNumber = 1000000000

    private fun ticket(type: String? = "FIRE HYDRANT", due: String? = null, date: LocalDate? = null) =
        Violation(
            summonsNumber = "${++lastNumber}",
            type = type,
            amountDue = due?.toBigDecimal(),
            issueDate = date,
        )

    private fun summarize(vararg violations: Violation) =
        ViolationSummary.of(violations.toList(), today)

    @Test
    fun summarizesNoTickets() {
        val summary = summarize()

        assertEquals(0, summary.count)
        assertEquals(AmountDue(BigDecimal.ZERO, unknownCount = 0), summary.amountDue)
        assertEquals(CameraCategory.entries.toSet(), summary.cameras.keys)
        assertEquals(setOf(CameraCount(0, 0)), summary.cameras.values.toSet())
        assertEquals(emptyList<TypeCount>(), summary.types)
    }

    @Test
    fun addsAmountsAndCountsMissingOnes() {
        val summary = summarize(ticket(due = "115.10"), ticket(due = "0.2"), ticket(due = null))

        assertEquals(3, summary.count)
        assertEquals(AmountDue(BigDecimal("115.30"), unknownCount = 1), summary.amountDue)
    }

    @Test
    fun totalIsUnknownIfEveryAmountIs() {
        assertEquals(AmountDue(null, unknownCount = 2), summarize(ticket(), ticket()).amountDue)
    }

    @Test
    fun countsCameraTicketsInTheLast12Months() {
        val speed = "PHTO SCHOOL ZN SPEED VIOLATION"
        val summary = summarize(
            ticket(speed, date = today),
            ticket(speed, date = LocalDate.of(2025, 12, 23)),
            // Too old, in the future, and unknown.
            ticket(speed, date = LocalDate.of(2025, 12, 22)),
            ticket(speed, date = LocalDate.of(2026, 12, 23)),
            ticket(speed, date = null),
            ticket("FAILURE TO STOP AT RED LIGHT", date = LocalDate.of(2020, 1, 1)),
            ticket("FIRE HYDRANT", date = today),
        )

        assertEquals(CameraCount(5, 2), summary.cameras[CameraCategory.SCHOOL_ZONE_SPEED])
        assertEquals(CameraCount(1, 0), summary.cameras[CameraCategory.RED_LIGHT])
        assertEquals(CameraCount(0, 0), summary.cameras[CameraCategory.BUS_LANE])
    }

    @Test
    fun groupsByTypeStartingWithTheMostCommon() {
        val summary = summarize(
            ticket(type = null),
            ticket("FIRE HYDRANT", due = "115"),
            ticket("DOUBLE PARKING", due = "50"),
            ticket("CROSSWALK", due = "0"),
            ticket("DOUBLE PARKING", due = "65"),
        )

        assertEquals(
            listOf(
                TypeCount("DOUBLE PARKING", 2, AmountDue(BigDecimal("115"), 0)),
                TypeCount("CROSSWALK", 1, AmountDue(BigDecimal("0"), 0)),
                TypeCount("FIRE HYDRANT", 1, AmountDue(BigDecimal("115"), 0)),
                TypeCount(null, 1, AmountDue(null, 1)),
            ),
            summary.types,
        )
    }

    @Test
    fun sortsNewestFirst() {
        val unknownDate = ticket(date = null)
        val old = ticket(date = LocalDate.of(2025, 12, 31))
        val unknownTime = ticket(date = today)
        val morning = ticket(date = today).copy(time = LocalTime.of(8, 0))
        val evening = ticket(date = today).copy(time = LocalTime.of(20, 0))

        assertEquals(
            listOf(evening, morning, unknownTime, old, unknownDate),
            listOf(unknownDate, old, unknownTime, morning, evening).newestFirst(),
        )
    }
}
