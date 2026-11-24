package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

interface IdentifiedRecord {
    val id: String
}

interface VersionedRecord : IdentifiedRecord {
    val created_at: String
    val updated_at: String
    val revision: Int
}

@Serializable
data class SettingsRecord(
    override val id: String,
    val pattern: String,
    override val created_at: String,
    override val updated_at: String,
    override val revision: Int,
) : VersionedRecord

@Serializable
data class CardField(val value: String, val quote: String)

@Serializable
data class CardFields(
    val number: CardField,
    val object_name: CardField,
    val date_received: CardField,
    val description: CardField,
    val location_note: CardField,
) {
    fun asMap(): Map<String, CardField> = mapOf(
        "number" to number, "object_name" to object_name, "date_received" to date_received,
        "description" to description, "location_note" to location_note,
    )
}

@Serializable
data class CardRecord(
    override val id: String,
    val transcript: String,
    val fields: CardFields,
    val donor_present: Boolean,
    val state: String,
    val side: String,
    val model: String?,
    val at: String,
    override val created_at: String,
    override val updated_at: String,
    override val revision: Int,
    val photo_local_id: String? = null,
    val image: String? = null,
    val picture: String? = null,
    val donor_text: String? = null,
) : VersionedRecord

@Serializable
enum class UnknownKind {
    @SerialName("no_card") NO_CARD,
    @SerialName("no_date") NO_DATE,
    @SerialName("no_place") NO_PLACE,
    @SerialName("no_donor_line") NO_DONOR_LINE,
}

interface NumberedRecord : IdentifiedRecord {
    val number: String
}

interface RegisterRow {
    val number: String
    val name: String
    val description: String
    val place_id: String?
}

@Serializable
data class ObjectRecord(
    override val id: String,
    override val number: String,
    override val name: String,
    override val description: String,
    val description_state: String,
    val status: String,
    val card_ids: List<String>,
    override val place_id: String?,
    val unknowns: List<UnknownKind>? = null,
    override val created_at: String,
    override val updated_at: String,
    override val revision: Int,
) : VersionedRecord, NumberedRecord, RegisterRow

@Serializable
data class PlaceRecord(
    override val id: String,
    val label: String,
    val parent_id: String?,
    override val created_at: String,
    override val updated_at: String,
    override val revision: Int,
) : VersionedRecord

@Serializable
data class HistoryRecord(
    override val id: String,
    val target: String,
    val action: String,
    val old: String,
    val new: String,
    val at: String,
) : IdentifiedRecord

@Serializable
data class WorkspaceRecords(
    val settings: List<SettingsRecord>,
    val cards: List<CardRecord>,
    val objects: List<ObjectRecord>,
    val places: List<PlaceRecord>,
    val history: List<HistoryRecord>,
)

fun compareText(left: String, right: String): Int = when {
    left < right -> -1
    left == right -> 0
    else -> 1
}
