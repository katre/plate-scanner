package org.henchmonkey.platescanner.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One row of the Open Parking and Camera Violations dataset, as the API returns it. */
@Serializable
data class ViolationDto(
    @SerialName("summons_number") val summonsNumber: String,
    val plate: String? = null,
    val state: String? = null,
)
