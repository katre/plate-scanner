package org.henchmonkey.platescanner.data

import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation

/** Looks up the tickets of a plate. */
class ViolationsRepository(private val api: ViolationsApi) {
    /** Returns every ticket, in no particular order. */
    suspend fun findViolations(query: PlateQuery): List<Violation> {
        // The dataset can change between two pages, which can repeat a ticket.
        val violations = LinkedHashMap<String, Violation>()
        var offset = 0
        do {
            val page = api.getViolations(
                // PlateQuery only allows characters that are safe here.
                where = "plate='${query.plate}' AND state='${query.state}'",
                order = "summons_number",
                limit = PAGE_SIZE,
                offset = offset,
            )
            page.associateByTo(violations, { it.summonsNumber }, { it.toViolation() })
            offset += PAGE_SIZE
        } while (page.size == PAGE_SIZE)
        return violations.values.toList()
    }

    private companion object {
        const val PAGE_SIZE = 1000
    }
}
