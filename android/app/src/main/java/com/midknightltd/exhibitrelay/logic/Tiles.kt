package com.midknightltd.exhibitrelay.logic

data class WorkspaceTiles(
    val cards_waiting: Int,
    val records_in_review: Int,
    val duplicates_to_check: Int,
    val unknowns: Int,
)

fun workspaceTiles(
    cards: List<CardRecord>, objects: List<ObjectRecord>, places: List<IdentifiedRecord>,
    history: List<HistoryRecord> = emptyList(),
): WorkspaceTiles {
    val missingProof = checkObjectProof(cards, places)
    return WorkspaceTiles(
        cards.count { it.state == "new" || it.state == "read" },
        objects.count { it.status == "draft" || it.status == "reviewed" },
        unresolvedDuplicateGroups(objects, history).size,
        objects.count { missingProof(it).isNotEmpty() },
    )
}
