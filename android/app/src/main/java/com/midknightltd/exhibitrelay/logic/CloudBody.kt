package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*

private fun JsonObject.requiredText(key: String): String =
    requireNotNull(stringValue(key)) { "Expected text for $key" }

fun cloudBody(feature: String, input: JsonObject = JsonObject(emptyMap())): JsonObject = when (feature) {
    "F1" -> error("F1 is ONLY_ON_DEVICE")
    "F2" -> {
        require(input["consent"] == JsonPrimitive(true)) { "F2 cloud fallback requires consent" }
        val donorText = if (input["donor_text"] == JsonNull) null else input.requiredText("donor_text")
        buildJsonObject { put("transcript", removeDonorLines(input.requiredText("transcript"), donorText)) }
    }
    "F4" -> buildJsonObject {
        for (key in cardFieldNames) put(key, input.requiredText(key))
    }
    "F5" -> buildJsonObject {
        val records = input.getValue("records").jsonArray.take(RegisterRules.aiLimit("batch_max"))
        put("records", JsonArray(records.map { record ->
            val fields = record.jsonObject
            buildJsonObject {
                for (key in batchFieldNames) put(key, fields.requiredText(key))
            }
        }))
    }
    else -> error("Unknown cloud feature $feature")
}
