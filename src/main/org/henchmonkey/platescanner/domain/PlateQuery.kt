package org.henchmonkey.platescanner.domain

/**
 * A plate and state to look up.
 *
 * These become part of the query sent to the server, so this can only be created
 * with [of], which allows nothing that could change the query's meaning.
 */
class PlateQuery private constructor(val plate: String, val state: String) {
    override fun equals(other: Any?) =
        other is PlateQuery && plate == other.plate && state == other.state

    override fun hashCode() = 31 * plate.hashCode() + state.hashCode()

    override fun toString() = "$plate ($state)"

    companion object {
        private val VALID_PLATE = Regex("[A-Z0-9]{1,10}")
        private val SEPARATORS = Regex("[ -]")

        /**
         * Creates a query, or returns null if the plate or state is not valid. Ignores
         * case, and any spaces and hyphens in the plate.
         */
        fun of(plate: String, state: String): PlateQuery? {
            val cleanPlate = plate.replace(SEPARATORS, "").uppercase()
            val cleanState = state.trim().uppercase()
            if (!VALID_PLATE.matches(cleanPlate) || PlateState.fromCode(cleanState) == null) return null
            return PlateQuery(cleanPlate, cleanState)
        }
    }
}
