package com.midknightltd.exhibitrelay.logic

private val donorLineBreak = Regex("\\r\\n|[\\r\\n\\u0085\\u2028\\u2029]")
private val donorSeparators = Regex("[$JS_SPACE\\p{P}]")

private fun lineKey(line: String): String = line.lowercase().replace(donorSeparators, "")

fun removeDonorLines(transcript: String, donorText: String?): String {
    if (donorText.isNullOrEmpty()) return transcript
    val marked = donorText.split(donorLineBreak).map(::lineKey).filter(String::isNotEmpty).toSet()
    return buildString {
        var start = 0
        var separator = ""
        fun keep(line: String, after: String) {
            val key = lineKey(line)
            if (marked.any { it in key }) return
            append(separator)
            append(line)
            separator = after
        }

        for (match in donorLineBreak.findAll(transcript)) {
            keep(transcript.substring(start, match.range.first), match.value)
            start = match.range.last + 1
        }
        keep(transcript.substring(start), "")
    }
}
