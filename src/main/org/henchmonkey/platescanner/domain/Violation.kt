package org.henchmonkey.platescanner.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/**
 * One parking or camera ticket.
 *
 * Everything except the summons number may be missing. Where there is both a parsed
 * value and its text, the parsed value is null if the text could not be understood,
 * so that the app can still show the text.
 */
data class Violation(
    val summonsNumber: String,
    val plate: String? = null,
    val state: String? = null,
    val licenseType: String? = null,
    val issueDate: LocalDate? = null,
    val issueDateText: String? = null,
    val time: LocalTime? = null,
    val timeText: String? = null,
    val type: String? = null,
    val fineAmount: BigDecimal? = null,
    val penaltyAmount: BigDecimal? = null,
    val interestAmount: BigDecimal? = null,
    val reductionAmount: BigDecimal? = null,
    val paymentAmount: BigDecimal? = null,
    val amountDue: BigDecimal? = null,
    val judgmentDate: LocalDate? = null,
    val judgmentDateText: String? = null,
    val status: String? = null,
    val precinct: String? = null,
    val borough: Borough? = null,
    val countyText: String? = null,
    val issuingAgency: String? = null,
    /** Always an HTTPS address. */
    val imageUrl: String? = null,
)
