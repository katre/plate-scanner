package org.henchmonkey.platescanner.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlateQueryTest {
    @Test
    fun ignoresCaseSpacesAndHyphens() {
        val query = PlateQuery.of(" abc-12 34 ", "ny")!!

        assertEquals("ABC1234", query.plate)
        assertEquals("NY", query.state)
        assertEquals(PlateQuery.of("ABC1234", "NY"), query)
    }

    @Test
    fun allowsOneToTenCharacters() {
        assertNull(PlateQuery.of("", "NY"))
        assertNotNull(PlateQuery.of("A", "NY"))
        assertNotNull(PlateQuery.of("ABCDE12345", "NY"))
        assertNull(PlateQuery.of("ABCDE123456", "NY"))
    }

    @Test
    fun refusesTextThatCouldChangeTheQuery() {
        for (plate in listOf("A' OR '1'='1", "A%", "A_", "A&B", "ÀBC123", "ABC\n123", "ABC١٢٣")) {
            assertNull(plate, PlateQuery.of(plate, "NY"))
        }
        assertNull(PlateQuery.of("ABC1234", "NY' OR '1'='1"))
    }

    @Test
    fun allowsOnlyKnownStates() {
        for (state in listOf("NY", "NJ", "DC", "ON", "DP")) {
            assertNotNull(state, PlateQuery.of("ABC1234", state))
        }
        for (state in listOf("", "XX", "88", "99")) {
            assertNull(state, PlateQuery.of("ABC1234", state))
        }
    }

    @Test
    fun everyListedStateIsDifferentAndAllowed() {
        assertEquals(68, PlateState.ALL.size)
        assertEquals(68, PlateState.ALL.map { it.code }.toSet().size)
        assertEquals(68, PlateState.ALL.map { it.name }.toSet().size)
        for (state in PlateState.ALL) {
            assertNotNull(state.code, PlateQuery.of("ABC1234", state.code))
        }
    }

    @Test
    fun listsPlacesByName() {
        val places = PlateState.ALL.map { it.name }.dropLast(3)

        assertEquals(places.sorted(), places)
    }
}
