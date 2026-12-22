package org.henchmonkey.platescanner.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraCategoryTest {
    private fun categoryOf(type: String?) = CameraCategory.of(Violation("1000000001", type = type))

    @Test
    fun recognizesEachCamera() {
        assertEquals(
            CameraCategory.SCHOOL_ZONE_SPEED,
            categoryOf("PHTO SCHOOL ZN SPEED VIOLATION"),
        )
        assertEquals(CameraCategory.RED_LIGHT, categoryOf("FAILURE TO STOP AT RED LIGHT"))
        assertEquals(CameraCategory.BUS_LANE, categoryOf("BUS LANE VIOLATION"))
        assertEquals(CameraCategory.BUS_LANE, categoryOf("MOBILE BUS LANE VIOLATION"))
        assertEquals(CameraCategory.MTA_BUS, categoryOf("MTA CAMERA VIOLATION - DOUBLE PARKING"))
    }

    @Test
    fun otherTicketsHaveNoCategory() {
        for (type in listOf("NO STANDING-BUS LANE", "FIRE HYDRANT", null)) {
            assertNull(type, categoryOf(type))
        }
    }
}
