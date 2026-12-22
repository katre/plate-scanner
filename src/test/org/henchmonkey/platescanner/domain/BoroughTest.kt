package org.henchmonkey.platescanner.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoroughTest {
    @Test
    fun mapsTheDatasetsCodes() {
        val codes = mapOf(
            Borough.BRONX to listOf("BX", "Bronx", "BRONX"),
            Borough.BROOKLYN to listOf("K", "BK", "Kings", "KINGS"),
            Borough.MANHATTAN to listOf("NY", "MN"),
            Borough.QUEENS to listOf("Q", "q", "QN", "Qns"),
            Borough.STATEN_ISLAND to listOf("R", "ST", "Rich"),
        )

        for ((borough, counties) in codes) {
            for (county in counties) assertEquals(county, borough, Borough.fromCounty(county))
        }
    }

    @Test
    fun returnsNullForUnclearCodes() {
        for (county in listOf("RF", "VN", "108", "")) assertNull(county, Borough.fromCounty(county))
    }
}
