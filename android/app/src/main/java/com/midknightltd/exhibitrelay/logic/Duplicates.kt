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
