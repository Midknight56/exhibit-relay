package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.Serializable

@Serializable
data class CsvColumns(val number: Int, val name: Int, val description: Int? = null, val place: Int? = null)

@Serializable
data class CsvRegisterRow(
    override val number: String,
    override val name: String,
    override val description: String,
    override val place_id: String?,
) : RegisterRow

@Serializable
data class CsvIssue(val line: Int, val reason: String)

data class CsvImport(val good: List<CsvRegisterRow>, val bad: List<CsvIssue>)

private data class CsvRow(val line: Int, val cells: List<String>, val malformed: Boolean)
private enum class CellState { PLAIN, QUOTED, CLOSED }

private val csvSpecial = Regex("[\",\r\n]")

private fun csvCell(text: String): String =
    if (csvSpecial.containsMatchIn(text)) "\"${text.replace("\"", "\"\"")}\"" else text

fun exportCsv(objects: List<RegisterRow>, places: List<PlaceRecord>): String = buildString {
    val labels = places.associate { it.id to it.label }
    append("number,name,description,place\r\n")
    for (record in objects) {
        val cells = listOf(record.number, record.name, record.description, labels[record.place_id].orEmpty())
        append(cells.joinToString(",", transform = ::csvCell))
        append("\r\n")
    }
}

private fun readCsv(text: String): Sequence<CsvRow> = sequence {
    var line = 1
    var start = line
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    var state = CellState.PLAIN
    var malformed = false
    var hasInput = false
    var index = 0

    while (index < text.length) {
        val char = text[index]
        val next = text.getOrNull(index + 1)
        val lineBreak = char == '\r' || char == '\n'
        hasInput = true
        when {
            state == CellState.QUOTED -> when {
                char == '"' && next == '"' -> {
                    cell.append(char)
                    index++
                }
                char == '"' -> state = CellState.CLOSED
                else -> {
                    cell.append(char)
                    if (lineBreak) {
                        if (char == '\r' && next == '\n') {
                            cell.append(next)
                            index++
                        }
                        line++
                    }
                }
            }
            lineBreak -> {
                yield(CsvRow(start, cells + cell.toString(), malformed))
                if (char == '\r' && next == '\n') index++
                line++
                start = line
                cells.clear()
                cell.clear()
                state = CellState.PLAIN
                malformed = false
                hasInput = false
            }
            char == ',' -> {
                cells += cell.toString()
                cell.clear()
                state = CellState.PLAIN
            }
            char == '"' && state == CellState.PLAIN && cell.isEmpty() -> state = CellState.QUOTED
            else -> {
                if (state == CellState.CLOSED || char == '"') malformed = true
                cell.append(char)
            }
        }
        index++
    }

    if (hasInput) yield(CsvRow(start, cells + cell.toString(), malformed || state == CellState.QUOTED))
}

private fun rowReason(row: CsvRegisterRow, place: String, numberKey: String, seen: Set<String>): String? = when {
    row.number.trimJs().exhibitLength() < RegisterRules.registerLimit("object_number_min") -> "missing_number"
    row.number.exhibitLength() > RegisterRules.registerLimit("object_number_max") -> "number_too_long"
    row.name.trimJs().exhibitLength() < RegisterRules.registerLimit("object_name_min") -> "name_missing"
    row.name.exhibitLength() > RegisterRules.registerLimit("object_name_max") -> "name_too_long"
    row.description.exhibitLength() > RegisterRules.registerLimit("object_description_max") -> "description_too_long"
    place.isNotEmpty() && row.place_id == null -> "unknown_place"
    numberKey in seen -> "duplicate_in_file"
    else -> null
}

fun importCsv(csv: String, columns: CsvColumns, places: List<PlaceRecord>): CsvImport {
    val good = mutableListOf<CsvRegisterRow>()
    val bad = mutableListOf<CsvIssue>()
    val placeIds = places.mapTo(mutableSetOf()) { it.id }
    val labelIds = places.groupBy { it.label }.mapValues { (_, matches) -> matches.singleOrNull()?.id }
    val seen = mutableSetOf<String>()
    val rows = readCsv(csv.removePrefix("\uFEFF")).iterator()
    val limit = RegisterRules.registerLimit("csv_rows_max")

    if (rows.hasNext()) {
        val header = rows.next()
        if (header.malformed) bad += CsvIssue(header.line, "malformed_csv")
    }
    for ((index, parsed) in rows.withIndex()) {
        if (index >= limit || parsed.malformed) {
            bad += CsvIssue(parsed.line, if (index >= limit) "row_limit" else "malformed_csv")
            continue
        }
        fun get(column: Int?): String = column?.let(parsed.cells::getOrNull).orEmpty()
        val place = get(columns.place).trimJs()
        val row = CsvRegisterRow(
            get(columns.number), get(columns.name), get(columns.description),
            if (place in placeIds) place else labelIds[place],
        )
        val numberKey = normalise(row.number)
        val reason = rowReason(row, place, numberKey, seen)
        if (reason != null) {
            bad += CsvIssue(parsed.line, reason)
        } else {
            good += row
            seen += numberKey
        }
    }
    return CsvImport(good, bad)
}

internal fun csvHeaders(csv: String): List<String> =
    readCsv(csv.removePrefix("\uFEFF")).firstOrNull()?.cells.orEmpty()
