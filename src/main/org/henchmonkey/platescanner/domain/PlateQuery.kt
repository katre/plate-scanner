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
         * Every state code in the dataset, except 88 and 99, which seem to stand for
         * an unknown state.
         */
        val STATES: Set<String> = (
            // US states, Washington DC and Puerto Rico
            "AL AK AZ AR CA CO CT DC DE FL GA HI IA ID IL IN KS KY LA MA MD ME MI MN MO " +
                "MS MT NC ND NE NH NJ NM NV NY OH OK OR PA PR RI SC SD TN TX UT VA VT WA " +
                "WI WV WY " +
                // Canadian provinces and territories
                "AB BC MB NB NF NS NT ON PE QB SK YT " +
                // Mexico, and codes that are not places, such as DP for diplomats
                "MX DP FO GV"
            ).split(" ").toSet()

        /**
         * Creates a query, or returns null if the plate or state is not valid. Ignores
         * case, and any spaces and hyphens in the plate.
         */
        fun of(plate: String, state: String): PlateQuery? {
            val cleanPlate = plate.replace(SEPARATORS, "").uppercase()
            val cleanState = state.trim().uppercase()
            if (!VALID_PLATE.matches(cleanPlate) || cleanState !in STATES) return null
            return PlateQuery(cleanPlate, cleanState)
        }
    }
}
