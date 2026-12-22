package org.henchmonkey.platescanner.domain

import java.math.BigDecimal
import java.time.LocalDate

/** Totals for all the tickets of one plate. */
data class ViolationSummary(
    val count: Int,
    val amountDue: AmountDue,
    /** Has an entry for every category, even if there are no tickets. */
    val cameras: Map<CameraCategory, CameraCount>,
    /** Starts with the most common type. */
    val types: List<TypeCount>,
) {
    /**
     * @property total the sum of the known amounts, or null if there are tickets but
     *     none has a known amount
     * @property unknownCount how many tickets are left out because they have no amount
     */
    data class AmountDue(val total: BigDecimal?, val unknownCount: Int)

    data class CameraCount(val allTime: Int, val last12Months: Int)

    /** @property type null for tickets that do not say what they are for */
    data class TypeCount(val type: String?, val count: Int, val amountDue: AmountDue)

    companion object {
        /** @param today the current date in New York */
        fun of(violations: List<Violation>, today: LocalDate): ViolationSummary {
            val byCamera = violations.groupBy(CameraCategory::of)
            return ViolationSummary(
                count = violations.size,
                amountDue = amountDue(violations),
                cameras = CameraCategory.entries.associateWith { category ->
                    val tickets = byCamera[category].orEmpty()
                    CameraCount(tickets.size, tickets.count { it.isInLast12Months(today) })
                },
                types = violations.groupBy { it.type }
                    .map { (type, tickets) -> TypeCount(type, tickets.size, amountDue(tickets)) }
                    .sortedWith(
                        compareByDescending(TypeCount::count)
                            .thenBy(nullsLast(), TypeCount::type),
                    ),
            )
        }

        private fun amountDue(violations: List<Violation>): AmountDue {
            val known = violations.mapNotNull { it.amountDue }
            return AmountDue(
                total = if (known.isEmpty() && violations.isNotEmpty()) {
                    null
                } else {
                    known.fold(BigDecimal.ZERO, BigDecimal::add)
                },
                unknownCount = violations.size - known.size,
            )
        }

        /** Leaves out tickets with an unknown date, and with a date in the future. */
        private fun Violation.isInLast12Months(today: LocalDate) =
            issueDate != null && issueDate > today.minusMonths(12) && issueDate <= today
    }
}

/** Sorts by date and time. Tickets without a known date come last. */
fun List<Violation>.newestFirst(): List<Violation> = sortedWith(
    compareBy<Violation, LocalDate?>(nullsLast(reverseOrder())) { it.issueDate }
        .thenBy(nullsLast(reverseOrder())) { it.time }
        .thenBy { it.summonsNumber },
)
