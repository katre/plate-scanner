package org.henchmonkey.platescanner.ui.results

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.henchmonkey.platescanner.domain.Violation

// Created each time, because they keep using the language they were created with.
private val DATE get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val TIME get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val DATE_TIME
    get() = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

/** Shows an amount in dollars, whatever the phone's language is. */
internal fun BigDecimal.formatDollars(): String =
    NumberFormat.getCurrencyInstance(Locale.US).format(this)

/** Shows a time in the phone's time zone. */
internal fun Instant.format(): String = atZone(ZoneId.systemDefault()).format(DATE_TIME)

/** The original text if the date is unclear, or null if there is none. */
internal fun Violation.formatDate(): String? = issueDate?.format(DATE) ?: issueDateText

/** The original text if the date is unclear, or null if there is none. */
internal fun Violation.formatJudgmentDate(): String? = judgmentDate?.format(DATE) ?: judgmentDateText

/** The original text if the time is unclear, or null if there is none. */
internal fun Violation.formatTime(): String? = time?.format(TIME) ?: timeText

/** The original text if the borough is unclear, or null if there is none. */
internal fun Violation.formatBorough(): String? = borough?.displayName ?: countyText
