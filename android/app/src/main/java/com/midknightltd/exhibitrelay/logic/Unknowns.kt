package com.midknightltd.exhibitrelay.logic

fun checkObjectProof(cards: List<CardRecord>, places: List<IdentifiedRecord>): (ObjectRecord) -> List<UnknownKind> {
    val cardsById = cards.associateBy { it.id }
    val placeIds = places.mapTo(mutableSetOf()) { it.id }
    return { record ->
        val linked = record.card_ids.mapNotNull(cardsById::get)
        buildList {
            if (linked.isEmpty()) add(UnknownKind.NO_CARD)
            if (linked.none { it.fields.date_received.value.isNotEmpty() }) add(UnknownKind.NO_DATE)
            if (record.place_id !in placeIds) add(UnknownKind.NO_PLACE)
            if (linked.none { it.donor_present }) add(UnknownKind.NO_DONOR_LINE)
        }
    }
}

fun objectUnknowns(record: ObjectRecord, cards: List<CardRecord>, places: List<IdentifiedRecord>): List<UnknownKind> =
    checkObjectProof(cards, places)(record)
