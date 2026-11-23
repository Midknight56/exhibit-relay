package com.midknightltd.exhibitrelay.logic

import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeParseException

private val isoCardDate = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val writtenCardDate = Regex("([0-9]{1,2})[$JS_SPACE]+([a-z]+)[$JS_SPACE]+([0-9]{4})", RegexOption.IGNORE_CASE)
private val receivedPrefix = Regex("^Received[$JS_SPACE]+", RegexOption.IGNORE_CASE)
internal val numberPrefix = Regex("^(?:No\\.|#)[$JS_SPACE]*", RegexOption.IGNORE_CASE)
private val accessionNumber = Regex("[a-z0-9]+(?:[./-][a-z0-9]+)*", RegexOption.IGNORE_CASE)
private val digit = Regex("[0-9]")
private val cardWord = Regex("[\\p{L}\\p{M}\\p{N}_]")
internal val blankCardField = CardField("", "")

private fun dateText(text: String): String? {
    val date = text.replace(receivedPrefix, "")
    if (isoCardDate.matches(date)) return date
    val (day, month, year) = writtenCardDate.matchEntire(date)?.destructured ?: return null
    val monthNumber = Month.entries.firstOrNull { it.name.equals(month, ignoreCase = true) }?.value ?: return null
    return "$year-${monthNumber.toString().padStart("MM".length, '0')}-${day.padStart("DD".length, '0')}"
}

internal fun validIsoDate(text: String): Boolean = try {
    isoCardDate.matches(text) && LocalDate.parse(text).toString() == text
} catch (_: DateTimeParseException) {
    false
}

private fun sameNumber(value: String, quote: String): Boolean {
    val withoutPrefix = quote.replace(numberPrefix, "")
    val compactValue = value.replace(jsSpaces, "")
    val compactQuote = withoutPrefix.replace(jsSpaces, "")
    if (!accessionNumber.matches(compactValue) || !accessionNumber.matches(compactQuote)) return false
    if (withoutPrefix == quote && !digit.containsMatchIn(compactValue + compactQuote)) return false
    return normalise(value) == normalise(withoutPrefix)
}

private fun containsCardQuote(transcript: String, quote: String): Boolean {
    val startsWithWord = cardWord.matches(quote.first().toString())
    val endsWithWord = cardWord.matches(quote.last().toString())
    var start = transcript.indexOf(quote)
    while (start >= 0) {
        val end = start + quote.length
        val cutsStart = startsWithWord && start > 0 && cardWord.matches(transcript[start - 1].toString())
        val cutsEnd = endsWithWord && end < transcript.length && cardWord.matches(transcript[end].toString())
        if (!cutsStart && !cutsEnd) return true
        start = transcript.indexOf(quote, start + 1)
    }
    return false
}

fun checkField(transcript: String, field: CardField): CardField {
    val (value, quote) = field
    if (value.trimJs().isEmpty() || quote.trimJs().isEmpty() ||
        value.exhibitLength() > RegisterRules.registerLimit("card_field_value_max") ||
        quote.exhibitLength() > RegisterRules.registerLimit("card_field_quote_max") ||
        !containsCardQuote(transcript, quote)
    ) return blankCardField

    if (value == quote) return field
    if (numberPrefix.containsMatchIn(quote)) return if (sameNumber(value, quote)) field else blankCardField
    val quotedDate = dateText(quote)
    val valueDate = dateText(value)
    val matches = if (quotedDate != null || valueDate != null) {
        quotedDate != null && quotedDate == valueDate && validIsoDate(quotedDate)
    } else {
        sameNumber(value, quote)
    }
    return if (matches) field else blankCardField
}
