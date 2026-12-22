package org.henchmonkey.platescanner.domain

/**
 * Tickets issued by cameras, with the names that the dataset's `violation` field uses.
 *
 * The names come from a list of every value in the dataset, fetched on December 22,
 * 2026. Similar names that are not here, such as "NO STANDING-BUS LANE", are ordinary
 * parking tickets.
 */
enum class CameraCategory(private vararg val types: String) {
    SCHOOL_ZONE_SPEED("PHTO SCHOOL ZN SPEED VIOLATION"),
    RED_LIGHT("FAILURE TO STOP AT RED LIGHT"),
    BUS_LANE("BUS LANE VIOLATION", "MOBILE BUS LANE VIOLATION"),
    MTA_BUS(
        "MTA CAMERA VIOLATION - DOUBLE PARKING",
        "MTA CAMERA VIOLATION - PARKING IN A BIKE LANE",
        "MTA CAMERA VIOLATION - PARKING IN A BUS STOP",
    ),
    ;

    companion object {
        private val BY_TYPE =
            entries.flatMap { category -> category.types.map { it to category } }.toMap()

        /** Returns null for tickets that were not issued by a camera. */
        fun of(violation: Violation): CameraCategory? = BY_TYPE[violation.type]
    }
}
