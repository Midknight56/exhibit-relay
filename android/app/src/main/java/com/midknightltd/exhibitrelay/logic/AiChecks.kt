package com.midknightltd.exhibitrelay.logic

import com.midknightltd.hybridkit.guard.SchemaGuard
import java.text.BreakIterator
import java.time.Month
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal val cardFieldNames = listOf("number", "object_name", "date_received", "description", "location_note")
internal val batchFieldNames = listOf("id", "number", "name", "description")

@Serializable
data class ApprovedFields(
    val number: String,
    val object_name: String,
    val date_received: String,
    val description: String,
    val location_note: String,
) {
    internal fun values(): List<String> = listOf(number, object_name, date_received, description, location_note)
}

@Serializable
data class BatchRecord(
    override val id: String,
    override val number: String,
    val name: String,
    val description: String,
) : NumberedRecord

private const val CARD_TEXT_SCHEMA = "ai/f1_card_text.schema.json"
private const val FIELDS_SCHEMA = "ai/f2_fields.schema.json"
private const val DRAFT_SCHEMA = "ai/f4_description.schema.json"
private const val PAIRS_SCHEMA = "ai/f5_pairs.schema.json"
private const val FIELD_SCHEMA = "ai/f2_field.schema.json"

private fun aiSchema(file: String): JsonObject {
    if (file == FIELD_SCHEMA) return buildJsonObject { put("\$ref", "f2_fields.schema.json#/\$defs/field") }
    val schema = Shared.json("schemas/$file")

    fun boundProperties(node: JsonObject, vararg caps: Pair<String, String>): JsonObject {
        val properties = node.schemaObject("properties")
        val overrides = caps.associate { (key, rule) ->
            key to properties.schemaObject(key).withLimits("maxLength" to RegisterRules.aiLimit(rule))
        }
        return node.withSchema("properties", JsonObject(properties + overrides))
    }

    return when (file) {
        CARD_TEXT_SCHEMA -> boundProperties(schema, "text" to "card_text_max_length")
        DRAFT_SCHEMA -> boundProperties(schema, "draft" to "description_max_length")
        FIELDS_SCHEMA -> {
            val defs = schema.schemaObject("\$defs")
            val field = boundProperties(defs.schemaObject("field"),
                "value" to "field_value_max_length", "quote" to "field_quote_max_length")
            schema.withSchema("\$defs", defs.withSchema("field", field))
        }
        PAIRS_SCHEMA -> {
            val defs = schema.schemaObject("\$defs")
            val quote = defs.schemaObject("quote").withLimits("maxLength" to RegisterRules.aiLimit("description_max_length"))
            schema.withSchema("\$defs", defs.withSchema("quote", quote))
        }
        else -> schema
    }
}

private fun aiGuard(): SchemaGuard = SchemaGuard { file -> aiSchema(file).toString() }

private val fullMonths = Month.entries.map { it.name.lowercase() }
private val monthWord = (fullMonths + fullMonths.map { it.take("Jan".length) } + "sept").distinct().joinToString("|")
private const val DAY_WORD = "[0-9]+(?:st|nd|rd|th)?"
private const val YEAR_WORD = "[0-9]{4}"
private val dayFirst = Regex("($DAY_WORD)[$JS_SPACE]+($monthWord)\\.?[$JS_SPACE]+($YEAR_WORD)", RegexOption.IGNORE_CASE)
private val monthFirst = Regex("($monthWord)\\.?[$JS_SPACE]+($DAY_WORD)[$JS_SPACE,]+($YEAR_WORD)", RegexOption.IGNORE_CASE)
private val shortIso = Regex("($YEAR_WORD)-([0-9]{1,2})-([0-9]{1,2})")
private const val DOTTED_DATE = "$YEAR_WORD\\.[0-9]{2}\\.[0-9]{2}"
private val dottedDate = Regex(DOTTED_DATE)
private val ordinal = Regex("(?:st|nd|rd|th)$", RegexOption.IGNORE_CASE)

private fun normalizeDate(value: String): String? {
    val text = value.trimJs()
    if (dottedDate.matches(text)) return text.replace('.', '-').takeIf(::validIsoDate)
    val dayMatch = dayFirst.matchEntire(text)?.destructured
    val monthMatch = monthFirst.matchEntire(text)?.destructured
    val isoMatch = shortIso.matchEntire(text)?.destructured
    val (year, month, day) = when {
        dayMatch != null -> Triple(dayMatch.component3(), dayMatch.component2(), dayMatch.component1())
        monthMatch != null -> Triple(monthMatch.component3(), monthMatch.component1(), monthMatch.component2())
        isoMatch != null -> Triple(isoMatch.component1(), isoMatch.component2(), isoMatch.component3())
        else -> return text
    }
    val monthNumber = month.toIntOrNull() ?: (fullMonths.indexOfFirst { it.startsWith(month.lowercase()) } + 1)
    val monthText = monthNumber.toString().padStart("MM".length, '0')
    val dayText = day.replace(ordinal, "").padStart("DD".length, '0')
    val normalized = "$year-$monthText-$dayText"
    return if (validIsoDate(normalized)) normalized else text
}

private val quoteEdge = Regex("[\\p{L}\\p{M}\\p{N}]")
private fun isQuoteEdge(point: Int): Boolean = quoteEdge.matches(String(Character.toChars(point)))

private fun exactQuote(source: String, quote: String, wholeCode: Boolean = false): Boolean {
    if (quote.trimJs().isEmpty()) return false
    val startsWithWord = isQuoteEdge(quote.codePointAt(0))
    val endsWithWord = isQuoteEdge(quote.codePointBefore(quote.length))
    var start = source.indexOf(quote)
    while (start >= 0) {
        val end = start + quote.length
        val cutsStart = startsWithWord && start > 0 && isQuoteEdge(source.codePointBefore(start))
        val cutsEnd = endsWithWord && end < source.length && isQuoteEdge(source.codePointAt(end))
        val cutsPipeStart = wholeCode && startsWithWord && start > 1 &&
            source[start - 1] == '|' && isQuoteEdge(source.codePointBefore(start - 1))
        val cutsPipeEnd = wholeCode && endsWithWord && end + 1 < source.length &&
            source[end] == '|' && isQuoteEdge(source.codePointAt(end + 1))
        if (!cutsStart && !cutsEnd && !cutsPipeStart && !cutsPipeEnd) return true
        start = source.indexOf(quote, start + 1)
    }
    return false
}

private val nonAccession = Regex(
    """\b(?:packing[ \t]+slip|not[ \t]+(?:accessioned|(?:an?[ \t]+|the[ \t]+)?accession(?:[ \t]+(?:number|no\.?))?)|crossed[ \t]+out)\b|(?:^|[ \t]{2,}|[\u2022|])[ \t]*(?:received|recieved|rec['\u2019]?d|recv\.?|receipt(?:[ \t]+date)?)(?=[ \t:]|$)""",
    RegexOption.IGNORE_CASE,
)
private val accessionDivider = Regex("""([;\r\n\u0085\u2028\u2029]|[ \t]+\|[ \t]+)""")

private fun accessionEvidence(transcript: String): String {
    val parts = accessionDivider.split(transcript)
    val dividers = accessionDivider.findAll(transcript).iterator()
    return buildString {
        for (part in parts) {
            append(if (nonAccession.containsMatchIn(part)) "\n" else part)
            if (dividers.hasNext()) append(dividers.next().value)
        }
    }
}

/** The one date a quote holds, as written. A model may keep the words around it: "Received 20 November 2026". */
private fun onlyDate(quote: String, pattern: Regex = receivedDatePattern): String? =
    pattern.findAll(quote).map { it.value }.singleOrNull()
        ?.takeUnless { dottedDate.matches(it) && normalizeDate(it) == null }

fun checkF1(answer: JsonElement): JsonElement {
    if (!aiGuard().check(CARD_TEXT_SCHEMA, answer).ok) return JsonNull
    if (answer.jsonObject.stringValue("text").orEmpty().trimJs().isEmpty()) return JsonNull
    return buildJsonObject { put("proposal", answer) }
}

fun checkF2(answer: JsonElement, transcript: String): JsonObject =
    checkCardFields(answer, transcript, accessionEvidence(transcript))

private val fieldWhitespace = Regex("[$JS_SPACE\\u0085]+")
private fun foldWhitespace(text: String): String = text.replace(fieldWhitespace, " ")

private fun checkCardFields(answer: JsonElement, transcript: String, numberSource: String): JsonObject {
    val supplied = answer as? JsonObject
    val guard = aiGuard()
    val fieldEvidence = foldWhitespace(transcript)
    val numberEvidence = foldWhitespace(numberSource)
    return buildJsonObject {
        for (name in cardFieldNames) {
            val proposal = supplied?.get(name)
            val field = if (proposal != null && guard.check(FIELD_SCHEMA, proposal).ok) {
                Json.decodeFromJsonElement<CardField>(proposal)
            } else {
                blankCardField
            }
            val (value, quote) = field
            val isNumber = name == "number"
            val exact = exactQuote(if (isNumber) numberSource else transcript, quote, wholeCode = isNumber)
            val foldedValue = foldWhitespace(value)
            val foldedQuote = foldWhitespace(quote)
            val shownValue = if (isNumber || name == "date_received" || (exact && value == quote)) value else foldedValue
            val hasProof = foldedValue.trimJs().isNotEmpty() &&
                (exact || exactQuote(if (isNumber) numberEvidence else fieldEvidence, foldedQuote, wholeCode = isNumber))
            val date = if (hasProof && name == "date_received") normalizeDate(value) else null
            val matches = hasProof && when (name) {
                "date_received" -> date != null && date == normalizeDate(quote)
                "number" -> value == quote.trimJs().replace(numberPrefix, "")
                else -> foldedValue == foldedQuote
            }
            val dated = if (matches || date == null) null else
                onlyDate(quote)?.takeIf { date == normalizeDate(it) }?.let { field.copy(quote = it) }
            put(name, Json.encodeToJsonElement(if (matches) field.copy(value = shownValue) else dated ?: blankCardField))
        }
        put("donor_present", supplied?.get("donor_present") == JsonPrimitive(true) && transcript.trimJs().isNotEmpty())
    }
}

private val accessionLabel = Regex("""(?:^|[|;\r\n]|[ \t]{2,})[ \t]*(?:(?:accession[ \t]+)?no\.|accession(?:[ \t]+number)?[ \t]*:|cat\.|#)[ \t]*((?:[A-Z]{1,8}[ \t]+)?[A-Z0-9]+(?:[./|-][A-Z0-9]+)*)(?![\p{L}\p{M}\p{N}_./-]|\|[\p{L}\p{M}\p{N}])""", RegexOption.IGNORE_CASE)
private val receivedLabel = Regex("""(?:^|[|;\r\n]|[ \t]{2,})[ \t]*(?:received|rec['\u2019]?d)[ \t:]+([^\r\n;|]+?)(?=[ \t]{2,}|[|;\r\n]|$)""", RegexOption.IGNORE_CASE)
private val locationLabel = Regex("""(?:^|[|;\r\n]|[ \t]{2,})[ \t]*(?:location|storage(?:[ \t]+location)?)[ \t]*:[ \t]*([^\r\n;|]+?)(?=[ \t]{2,}|[|;\r\n]|$)""", RegexOption.IGNORE_CASE)
private val numericSlash = Regex("""(?:(\d{4})/(\d{1,2})/(\d{1,2})|(\d{1,2})/(\d{1,2})/\d{2,4})""")
private fun ambiguousSlash(value: String): Boolean {
    val match = numericSlash.matchEntire(value) ?: return false
    val (_, monthFirst, dayFirst, reversedFirst, reversedSecond) = match.destructured
    val first = monthFirst.ifEmpty { reversedFirst }.toInt()
    val second = dayFirst.ifEmpty { reversedSecond }.toInt()
    return first <= fullMonths.size && second <= fullMonths.size
}

internal data class CheckedCardRead(val fields: JsonObject, val refused: List<String>)

internal fun checkDeviceCardFields(answer: JsonObject, transcript: String, leftOut: List<String>): CheckedCardRead {
    val original = checkCardFields(answer, transcript, transcript)
    fun originalField(name: String) = original.getValue(name).jsonObject
    fun wasProposed(name: String): Boolean {
        val field = answer[name] as? JsonObject
        return name in leftOut || !field?.stringValue("value").isNullOrEmpty() || !field?.stringValue("quote").isNullOrEmpty()
    }
    fun canRecover(name: String) = !originalField(name).stringValue("value").isNullOrEmpty() || !wasProposed(name)
    val originalNumber = originalField("number")
    val codes = accessionLabel.findAll(accessionEvidence(transcript)).map { it.groupValues[1] }
        .filter { code -> code.any { it in '0'..'9' } && onlyDate(code, datePattern) == null }.distinct().toList()
    val labelledCode = codes.singleOrNull()
    fun verbatim(value: String) = buildJsonObject {
        put("value", value)
        put("quote", value)
    }
    val number = when {
        labelledCode != null && canRecover("number") ->
            if (labelledCode == originalNumber.stringValue("value")) originalNumber else verbatim(labelledCode)
        codes.isNotEmpty() || !exactQuote(
            foldWhitespace(transcript.replace(datePattern, " ")),
            foldWhitespace(originalNumber.stringValue("quote").orEmpty()),
        ) -> JsonNull
        else -> originalNumber
    }
    val received = receivedLabel.findAll(transcript).map { it.groupValues[1].trim() }
        .filter { onlyDate(it) == it && !ambiguousSlash(it) }.distinct().singleOrNull()
    val originalDate = originalField("date_received")
    val originalDateQuote = originalDate.stringValue("quote").orEmpty()
    val writtenDate = onlyDate(originalDateQuote)
    val date = when {
        writtenDate != null && !ambiguousSlash(writtenDate) ->
            if (writtenDate == originalDateQuote) originalDate else verbatim(writtenDate)
        received != null && canRecover("date_received") -> verbatim(received)
        else -> JsonNull
    }
    val writtenLocation = locationLabel.findAll(transcript).map { it.groupValues[1].trim() }
        .filter(String::isNotEmpty).distinct().singleOrNull()
    val checked = checkF2(JsonObject(answer + mapOf(
        "number" to number,
        "date_received" to date,
        "location_note" to if (writtenLocation != null && !wasProposed("location_note")) verbatim(writtenLocation)
            else originalField("location_note"),
    )), transcript)
    val refused = cardFieldNames.filter { name ->
        checked.getValue(name).jsonObject.stringValue("value").isNullOrEmpty() && wasProposed(name)
    }
    return CheckedCardRead(checked, refused)
}

private const val WORD_START = "(?<![A-Za-z0-9_])"
private const val WORD_END = "(?![A-Za-z0-9_])"
private val dateParts = listOf(
    "$YEAR_WORD[-/][0-9]{1,2}[-/][0-9]{1,2}",
    "[0-9]{1,2}[-/][0-9]{1,2}[-/](?:$YEAR_WORD|[0-9]{2})",
    "$DAY_WORD[$JS_SPACE]+(?:$monthWord)(?:\\.?[$JS_SPACE,]+$YEAR_WORD)?",
    "(?:$monthWord)\\.?[$JS_SPACE]+(?:$YEAR_WORD|$DAY_WORD(?:[$JS_SPACE,]+$YEAR_WORD)?)",
)
private fun dateRegex(parts: List<String>) =
    Regex(parts.joinToString("|", "$WORD_START(?:", ")$WORD_END"), RegexOption.IGNORE_CASE)

private val datePattern = dateRegex(dateParts)
private val receivedDatePattern = dateRegex(dateParts + "(?<![0-9]\\.)$DOTTED_DATE(?!\\.[0-9])")

private val numberPattern = Regex(
    "[+\\-−]?(?:\\p{N}+(?:[.,/:-]\\p{N}+)*|[.,]\\p{N}+)(?:e[+\\-]?[0-9]+)?",
    RegexOption.IGNORE_CASE,
)
private val numberWords = listOf(
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
    "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety",
    "hundred", "thousand", "million", "billion",
    "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth",
    "tenth", "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth",
    "eighteenth", "nineteenth", "twentieth", "thirtieth", "fortieth", "fiftieth", "sixtieth", "seventieth",
    "eightieth", "ninetieth",
).joinToString("|", "(?:", ")")
private val writtenNumberPattern = Regex(
    "$WORD_START$numberWords(?:[$JS_SPACE-]+$numberWords)*$WORD_END", RegexOption.IGNORE_CASE,
)
private val wordPattern = Regex("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}]*")
private val fieldNamesOnly = Regex("""(?:(?:number|object name|date received|description|location note)(?: |$))+""", RegexOption.IGNORE_CASE)
private val draftSentenceBreak = Regex("(?<=[.!?])(?=[$JS_SPACE])")
private val capital = Regex("^[\\p{Lu}\\p{Lt}]")

private fun factKey(value: String): String = value.lowercase().replace(jsSpaces, " ")

private fun facts(values: List<String>, vararg patterns: Regex): Set<String> = buildSet {
    for (value in values) {
        for (pattern in patterns) {
            for (match in pattern.findAll(value)) add(factKey(match.value))
        }
    }
}

private fun hasNewName(draft: String, inputWords: Set<String>): Boolean {
    val boundaries = BreakIterator.getSentenceInstance(Locale.ENGLISH)
    boundaries.setText(draft)
    var start = boundaries.first()
    var end = boundaries.next()
    while (end != BreakIterator.DONE) {
        val sentence = draft.substring(start, end)
        if (wordPattern.findAll(sentence).drop(1).any {
                capital.containsMatchIn(it.value) && it.value.lowercase() !in inputWords
            }) return true
        start = end
        end = boundaries.next()
    }
    return false
}

fun checkF4(answer: JsonElement, fields: ApprovedFields): JsonObject {
    fun refuse(reason: String) = buildJsonObject { put("reason", reason) }
    fun words(text: String) = wordPattern.findAll(text).joinToString(" ") { it.value }

    if (!aiGuard().check(DRAFT_SCHEMA, answer).ok) return refuse("invalid_answer")
    val original = answer.jsonObject.stringValue("draft").orEmpty()
    if (original.trimJs().isEmpty()) return refuse("invalid_answer")
    val pieces = original.split(draftSentenceBreak)
    val kept = pieces.filterNot { fieldNamesOnly.matches(words(it)) }
    val removedFieldName = kept.size != pieces.size
    val draft = if (removedFieldName) kept.joinToString("").trimJs() else original
    val draftWords = words(draft)
    val input = fields.values()
    if ((removedFieldName && draftWords.isEmpty()) || fieldNamesOnly.matches(draftWords) ||
        input.all { it.trimJs().isEmpty() }
    ) return refuse("invalid_answer")
    val dateSources = input.map(::factKey)
    if (facts(listOf(draft), datePattern).any { date -> dateSources.none { exactQuote(it, date) } }) {
        return refuse("new_date")
    }

    val inputNumbers = facts(input, numberPattern, writtenNumberPattern)
    if (facts(listOf(draft), numberPattern, writtenNumberPattern).any { it !in inputNumbers }) {
        return refuse("new_number")
    }

    if (hasNewName(draft, facts(input, wordPattern))) return refuse("new_name")
    return buildJsonObject {
        put("draft", draft)
        put("state", "draft")
    }
}

private val clauseSeparator = Regex(""";|[.!?](?:\s+|$)""")

/** A number keeps its written unit and context. A clause can also join complete approved fields. */
internal fun checkDeviceDraft(answer: JsonElement, fields: ApprovedFields): JsonObject {
    val checked = checkF4(answer, fields)
    val draft = checked.stringValue("draft") ?: return checked
    fun asWritten(text: String) = text.replace(jsSpaces, " ").trimJs()
    fun clauses(text: String) = asWritten(text).split(clauseSeparator).map(String::trim).filter(String::isNotEmpty)
    val source = fields.values().map(::asWritten).filter(String::isNotEmpty)
    val numericFields = source.filter(::containsDraftNumber)
    val sourceClauses = source.flatMap(::clauses).toSet()
    fun exactCopies(text: String, remaining: List<String>): Boolean = remaining.any { field ->
        text == field || text.startsWith("$field ") &&
            exactCopies(text.drop(field.length + 1), remaining.filterNot { it == field })
    }
    if (clauses(draft).any { piece ->
            containsDraftNumber(piece) && piece !in sourceClauses && !exactCopies(piece, numericFields)
        }) return buildJsonObject { put("reason", "new_number") }
    return checked
}

internal fun containsDraftNumber(text: String): Boolean =
    numberPattern.containsMatchIn(text) || writtenNumberPattern.containsMatchIn(text) || datePattern.containsMatchIn(text)

private fun quotesRecord(record: BatchRecord, quote: String): Boolean =
    listOf(record.number, record.name, record.description).any { exactQuote(it, quote) }

fun checkF5(answer: JsonElement, batch: List<BatchRecord>): JsonObject {
    val records = batch.take(RegisterRules.aiLimit("batch_max")).associateBy { it.id }
    val validPairs = aiGuard().checkItems(PAIRS_SCHEMA, answer, "pairs").kept
    val candidates = validPairs.mapNotNull { item ->
        val pair = item.jsonObject
        val a = records[pair.stringValue("a")] ?: return@mapNotNull null
        val b = records[pair.stringValue("b")] ?: return@mapNotNull null
        if (a.id == b.id || !quotesRecord(a, pair.stringValue("quote_a").orEmpty()) ||
            !quotesRecord(b, pair.stringValue("quote_b").orEmpty())
        ) return@mapNotNull null
        JsonObject(pair + ("kind" to JsonPrimitive("candidate")))
    }
    return buildJsonObject { put("pairs", JsonArray(candidates)) }
}
