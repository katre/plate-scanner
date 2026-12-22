package org.henchmonkey.platescanner.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * One row of the Open Parking and Camera Violations dataset, as the API returns it.
 *
 * Optional fields are any kind of JSON, so that one unexpected value does not stop the
 * whole response from being read. [toViolation] picks out the usable ones.
 */
@Serializable
data class ViolationDto(
    @SerialName("summons_number") val summonsNumber: String,
    val plate: JsonElement? = null,
    val state: JsonElement? = null,
    @SerialName("license_type") val licenseType: JsonElement? = null,
    @SerialName("issue_date") val issueDate: JsonElement? = null,
    @SerialName("violation_time") val violationTime: JsonElement? = null,
    val violation: JsonElement? = null,
    @SerialName("fine_amount") val fineAmount: JsonElement? = null,
    @SerialName("penalty_amount") val penaltyAmount: JsonElement? = null,
    @SerialName("interest_amount") val interestAmount: JsonElement? = null,
    @SerialName("reduction_amount") val reductionAmount: JsonElement? = null,
    @SerialName("payment_amount") val paymentAmount: JsonElement? = null,
    @SerialName("amount_due") val amountDue: JsonElement? = null,
    @SerialName("judgment_entry_date") val judgmentEntryDate: JsonElement? = null,
    @SerialName("violation_status") val violationStatus: JsonElement? = null,
    val precinct: JsonElement? = null,
    val county: JsonElement? = null,
    @SerialName("issuing_agency") val issuingAgency: JsonElement? = null,
    @SerialName("summons_image") val summonsImage: JsonElement? = null,
)
