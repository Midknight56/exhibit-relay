package com.midknightltd.exhibitrelay.logic

sealed interface MoveResult {
    val ok: Boolean
}

data class MoveRefusal(val reason: String) : MoveResult {
    override val ok: Boolean get() = false
}

data class ObjectMove(val objectRecord: ObjectRecord, val history: HistoryRecord) : MoveResult {
    override val ok: Boolean get() = true
}

data class PlaceMove(val place: PlaceRecord) : MoveResult {
    override val ok: Boolean get() = true
}

fun moveObject(
    record: ObjectRecord,
    places: List<IdentifiedRecord>,
    place_id: String?,
    id: String,
    at: String,
): MoveResult {
    if (place_id != null && places.none { it.id == place_id }) return MoveRefusal("unknown_place")
    if (record.revision >= RegisterRules.registerLimit("object_revision_max")) return MoveRefusal("revision_limit")

    return ObjectMove(
        record.copy(place_id = place_id, updated_at = at, revision = record.revision + 1),
        HistoryRecord(id, record.id, "move", record.place_id.orEmpty(), place_id.orEmpty(), at),
    )
}

fun movePlace(places: List<PlaceRecord>, id: String, parent_id: String?, at: String): MoveResult {
    val byId = places.associateBy { it.id }
    val place = byId[id] ?: return MoveRefusal("unknown_place")
    val visited = mutableSetOf(id)
    var ancestor = parent_id
    while (ancestor != null) {
        if (!visited.add(ancestor)) return MoveRefusal("place_loop")
        val parent = byId[ancestor] ?: return MoveRefusal("unknown_place")
        ancestor = parent.parent_id
    }

    val labelRange = RegisterRules.registerLimit("place_label_min")..RegisterRules.registerLimit("place_label_max")
    if (place.label.exhibitLength() !in labelRange) return MoveRefusal("invalid_label")
    if (place.revision >= RegisterRules.registerLimit("place_revision_max")) return MoveRefusal("revision_limit")
    return PlaceMove(place.copy(parent_id = parent_id, updated_at = at, revision = place.revision + 1))
}
