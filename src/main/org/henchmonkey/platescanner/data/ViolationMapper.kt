package org.henchmonkey.platescanner.data

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.henchmonkey.platescanner.domain.Borough
import org.henchmonkey.platescanner.domain.Violation

// "uuuu" is the year. Strict parsing refuses dates such as 02/30/2026.
private val DATE_FORMAT =
    DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT)
private val TIME_FORMAT = Regex("(\\d{2}):(\\d{2})([AP])")

/** Converts a row for use in the app. Values that cannot be understood become null. */
fun ViolationDto.toViolation() = Violation(
    summonsNumber = summonsNumber,
    plate = plate.text(),
    state = state.text(),
    licenseType = licenseType.text(),
    issueDate = issueDate.text()?.let(::parseDate),
    issueDateText = issueDate.text(),
    time = violationTime.text()?.let(::parseTime),
    timeText = violationTime.text(),
    type = violation.text(),
    fineAmount = fineAmount.amount(),
    penaltyAmount = penaltyAmount.amount(),
    interestAmount = interestAmount.amount(),
    reductionAmount = reductionAmount.amount(),
    paymentAmount = paymentAmount.amount(),
    amountDue = amountDue.amount(),
    judgmentDate = judgmentEntryDate.text()?.let(::parseDate),
    judgmentDateText = judgmentEntryDate.text(),
    status = violationStatus.text(),
    precinct = precinct.text(),
    borough = county.text()?.let(Borough::fromCounty),
    countyText = county.text(),
    issuingAgency = issuingAgency.text(),
    imageUrl = (summonsImage as? JsonObject)?.get("url").text()?.let(::httpsUrl),
)

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }

private fun JsonElement?.amount(): BigDecimal? = text()?.toBigDecimalOrNull()

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text, DATE_FORMAT)
} catch (e: DateTimeException) {
    null
}

/** Parses times such as "02:32P". Refuses unclear ones, such as "23:00P" and "00:30P". */
private fun parseTime(text: String): LocalTime? {
    val (hourText, minuteText, half) = TIME_FORMAT.matchEntire(text)?.destructured ?: return null
    val hour = hourText.toInt()
    val minute = minuteText.toInt()
    // Midnight is written as both 12:00A and 00:00A.
    if (minute > 59 || hour > 12 || (hour == 0 && half == "P")) return null
    return LocalTime.of(hour % 12 + if (half == "P") 12 else 0, minute)
}

/** The dataset's links use HTTP, but the app only uses HTTPS, which the server supports. */
private fun httpsUrl(url: String): String? = when {
    url.startsWith("https://") -> url
    url.startsWith("http://") -> "https://" + url.removePrefix("http://")
    else -> null
}
