package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.Serializable

@Serializable
data class DuplicateGroup(val number: String, val kind: String, val object_ids: List<String>)

fun duplicateGroups(objects: List<NumberedRecord>): List<DuplicateGroup> {
    val byNumber = mutableMapOf<String, MutableMap<String, String>>()
    for (record in objects) {
        byNumber.getOrPut(normalise(record.number)) { mutableMapOf() }[record.id] = record.number
    }
    return byNumber.entries.filter { it.value.size > 1 }.sortedBy { it.key }.map { (number, group) ->
        DuplicateGroup(number, if (group.values.toSet().size == 1) "exact" else "near", group.keys.sorted())
    }
}

internal fun keptPairs(history: List<HistoryRecord>): (String, String) -> Boolean {
    val sets = history.filter { it.action == "keep" }.map {
        if (it.old.isNotEmpty()) setOf(it.target, it.new) else it.new.split(',').toSet()
    }
    return { a, b -> sets.any { a in it && b in it } }
}

internal fun unresolvedDuplicateGroups(objects: List<NumberedRecord>, history: List<HistoryRecord>): List<DuplicateGroup> {
    val isKept = keptPairs(history)
    return duplicateGroups(objects).filter { group ->
        group.object_ids.withIndex().any { (index, a) ->
            group.object_ids.drop(index + 1).any { b -> !isKept(a, b) }
        }
    }
}
