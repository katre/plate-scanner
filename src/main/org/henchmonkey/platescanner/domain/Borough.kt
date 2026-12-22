package org.henchmonkey.platescanner.domain

enum class Borough(val displayName: String) {
    BRONX("Bronx"),
    BROOKLYN("Brooklyn"),
    MANHATTAN("Manhattan"),
    QUEENS("Queens"),
    STATEN_ISLAND("Staten Island"),
    ;

    companion object {
        /**
         * Finds the borough for a value of the dataset's `county` field, which uses
         * several codes for each. Returns null for the rare values that are unclear.
         */
        fun fromCounty(county: String): Borough? = when (county.trim().uppercase()) {
            "BX", "BRONX" -> BRONX
            "K", "BK", "KINGS", "BROOK" -> BROOKLYN
            "NY", "MN", "MANHA", "NEWY" -> MANHATTAN
            "Q", "QN", "QNS", "QUEEN" -> QUEENS
            "R", "ST", "RICH", "RICHM" -> STATEN_ISLAND
            else -> null
        }
    }
}
