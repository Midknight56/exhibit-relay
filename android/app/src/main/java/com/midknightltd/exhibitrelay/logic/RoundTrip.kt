package com.midknightltd.exhibitrelay.logic

import com.midknightltd.hybridkit.guard.SchemaGuard
import kotlinx.serialization.json.*

private val workspaceJson = Json { ignoreUnknownKeys = true }

private fun omittedKeys(): Set<String> =
    Shared.element("tables/device_only.json").jsonArray.mapTo(mutableSetOf("unknowns")) { it.jsonPrimitive.content }

fun exportJson(workspace: WorkspaceRecords): String {
    val sorted = WorkspaceRecords(
        workspace.settings.sortedBy { it.id },
        workspace.cards.sortedBy { it.id },
        workspace.objects.sortedBy { it.id },
        workspace.places.sortedBy { it.id },
        workspace.history.sortedBy { it.id },
    )
    return canonical(Json.encodeToJsonElement(sorted), omittedKeys()).toString()
}

private fun canonical(value: JsonElement, omitted: Set<String>): JsonElement = when (value) {
    is JsonObject -> JsonObject(value.toSortedMap().filterKeys { it !in omitted }.mapValues { canonical(it.value, omitted) })
    is JsonArray -> JsonArray(value.map { canonical(it, omitted) })
    else -> value
}

private fun registerSchema(file: String): JsonObject {
    val schema = Shared.json("schemas/$file")
    val rec = file.substringBefore('.')
    val boundedText = when (rec) {
        "object" -> listOf("number", "name", "description")
        "place" -> listOf("label")
        "history" -> listOf("target", "action", "old", "new")
        else -> return schema
    }
    val properties = schema.schemaObject("properties")
    val overrides = boundedText.associateWith { key ->
        properties.schemaObject(key).withLimits(
            "minLength" to RegisterRules.registerLimit("${rec}_${key}_min"),
            "maxLength" to RegisterRules.registerLimit("${rec}_${key}_max"),
        )
    }.toMutableMap()
    if (rec == "object" || rec == "place") {
        overrides["revision"] = properties.schemaObject("revision").withLimits(
            "minimum" to RegisterRules.registerLimit("${rec}_revision_min"),
            "maximum" to RegisterRules.registerLimit("${rec}_revision_max"),
        )
    }
    if (rec == "object") {
        overrides["card_ids"] = properties.schemaObject("card_ids").withLimits(
            "maxItems" to RegisterRules.registerLimit("object_card_ids_max"),
        )
    }
    return schema.withSchema("properties", JsonObject(properties + overrides))
}

fun importJson(json: String): WorkspaceRecords {
    val workspace = Json.parseToJsonElement(json) as? JsonObject ?: error("Invalid workspace")
    val guard = SchemaGuard { file -> registerSchema(file).toString() }
    val omitted = omittedKeys()

    fun read(collection: String, file: String): JsonArray {
        val rows = workspace[collection] as? JsonArray ?: error("Missing $collection list")
        val seen = mutableSetOf<String>()
        return JsonArray(rows.map { row ->
            require(row is JsonObject) { "Invalid $collection record" }
            val fields = row.filterKeys { it !in omitted }.toMutableMap()
            if (collection == "objects") fields["unknowns"] = JsonNull
            val validation = guard.check(file, JsonObject(fields))
            require(validation.ok) { "Invalid $collection record: ${validation.errors}" }
            val id = fields.getValue("id").jsonPrimitive.content
            require(seen.add(id)) { "Duplicate $collection id: $id" }
            fields["revision"]?.let { revision ->
                fields["revision"] = JsonPrimitive(revision.jsonPrimitive.content.toBigDecimal().intValueExact())
            }
            JsonObject(fields)
        })
    }

    return workspaceJson.decodeFromJsonElement(JsonObject(mapOf(
        "settings" to read("settings", "settings.schema.json"),
        "cards" to read("cards", "card.schema.json"),
        "objects" to read("objects", "object.schema.json"),
        "places" to read("places", "place.schema.json"),
        "history" to read("history", "history.schema.json"),
    )))
}
