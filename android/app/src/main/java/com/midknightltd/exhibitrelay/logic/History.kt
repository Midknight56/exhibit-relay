package com.midknightltd.exhibitrelay.logic

fun appendHistory(history: List<HistoryRecord>, row: HistoryRecord): List<HistoryRecord> {
    require(domainPattern("record_id").containsMatchIn(row.id) && history.none { it.id == row.id }) {
        "Invalid or duplicate history id"
    }
    require(domainPattern("stamp").containsMatchIn(row.at)) { "Invalid history time" }
    for ((key, text) in mapOf("target" to row.target, "action" to row.action, "old" to row.old, "new" to row.new)) {
        val min = RegisterRules.registerLimit("history_${key}_min")
        val max = RegisterRules.registerLimit("history_${key}_max")
        require(text.exhibitLength() in min..max) { "Invalid history $key length" }
    }
    return history + row
}
