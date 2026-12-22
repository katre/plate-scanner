package org.henchmonkey.platescanner.domain

/** A place, or other authority, that issues plates. */
data class PlateState(val code: String, val name: String) {
    companion object {
        /**
         * Every code in the dataset, except 88 and 99, which seem to stand for an unknown
         * state. In the order to show them: by name, with the codes that are not places at
         * the end.
         */
        val ALL: List<PlateState> = listOf(
            PlateState("AL", "Alabama"),
            PlateState("AK", "Alaska"),
            PlateState("AB", "Alberta"),
            PlateState("AZ", "Arizona"),
            PlateState("AR", "Arkansas"),
            PlateState("BC", "British Columbia"),
            PlateState("CA", "California"),
            PlateState("CO", "Colorado"),
            PlateState("CT", "Connecticut"),
            PlateState("DE", "Delaware"),
            PlateState("DC", "District of Columbia"),
            PlateState("FL", "Florida"),
            PlateState("GA", "Georgia"),
            PlateState("HI", "Hawaii"),
            PlateState("ID", "Idaho"),
            PlateState("IL", "Illinois"),
            PlateState("IN", "Indiana"),
            PlateState("IA", "Iowa"),
            PlateState("KS", "Kansas"),
            PlateState("KY", "Kentucky"),
            PlateState("LA", "Louisiana"),
            PlateState("ME", "Maine"),
            PlateState("MB", "Manitoba"),
            PlateState("MD", "Maryland"),
            PlateState("MA", "Massachusetts"),
            PlateState("MX", "Mexico"),
            PlateState("MI", "Michigan"),
            PlateState("MN", "Minnesota"),
            PlateState("MS", "Mississippi"),
            PlateState("MO", "Missouri"),
            PlateState("MT", "Montana"),
            PlateState("NE", "Nebraska"),
            PlateState("NV", "Nevada"),
            PlateState("NB", "New Brunswick"),
            PlateState("NH", "New Hampshire"),
            PlateState("NJ", "New Jersey"),
            PlateState("NM", "New Mexico"),
            PlateState("NY", "New York"),
            PlateState("NF", "Newfoundland and Labrador"),
            PlateState("NC", "North Carolina"),
            PlateState("ND", "North Dakota"),
            PlateState("NT", "Northwest Territories"),
            PlateState("NS", "Nova Scotia"),
            PlateState("OH", "Ohio"),
            PlateState("OK", "Oklahoma"),
            PlateState("ON", "Ontario"),
            PlateState("OR", "Oregon"),
            PlateState("PA", "Pennsylvania"),
            PlateState("PE", "Prince Edward Island"),
            PlateState("PR", "Puerto Rico"),
            PlateState("QB", "Quebec"),
            PlateState("RI", "Rhode Island"),
            PlateState("SK", "Saskatchewan"),
            PlateState("SC", "South Carolina"),
            PlateState("SD", "South Dakota"),
            PlateState("TN", "Tennessee"),
            PlateState("TX", "Texas"),
            PlateState("UT", "Utah"),
            PlateState("VT", "Vermont"),
            PlateState("VA", "Virginia"),
            PlateState("WA", "Washington"),
            PlateState("WV", "West Virginia"),
            PlateState("WI", "Wisconsin"),
            PlateState("WY", "Wyoming"),
            PlateState("YT", "Yukon"),
            PlateState("DP", "Diplomatic"),
            PlateState("FO", "Foreign"),
            PlateState("GV", "US government"),
        )

        private val BY_CODE = ALL.associateBy { it.code }

        /** The state to select at first. */
        val NEW_YORK: PlateState = BY_CODE.getValue("NY")

        fun fromCode(code: String): PlateState? = BY_CODE[code]
    }
}
