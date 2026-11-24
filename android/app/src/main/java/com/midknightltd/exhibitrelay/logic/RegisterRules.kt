package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object RegisterRules {
    fun registerLimit(key: String): Int = limit("register_rules", key)
    fun aiLimit(key: String): Int = limit("ai_rules", key)

    private fun limit(table: String, key: String): Int =
        Shared.json("rules/$table.json").getValue(key).jsonObject.getValue("value").jsonPrimitive.int
}

internal fun String.exhibitLength(): Int = codePointCount(0, length)

internal const val JS_SPACE = "\\p{Zs}\\uFEFF\\t\\n\\x0B\\f\\r\\u2028\\u2029"
internal val jsSpaces = Regex("[$JS_SPACE]+")
internal val jsTrim = Regex("^[$JS_SPACE]+|[$JS_SPACE]+$")
internal fun String.trimJs(): String = replace(jsTrim, "")

internal fun JsonObject.schemaObject(key: String): JsonObject = getValue(key).jsonObject

internal fun JsonObject.withSchema(key: String, value: JsonObject): JsonObject = JsonObject(this + (key to value))

internal fun JsonObject.withLimits(vararg limits: Pair<String, Int>): JsonObject =
    JsonObject(this + limits.associate { (key, value) -> key to JsonPrimitive(value) })

internal fun domainPattern(name: String): Regex =
    Regex(Shared.json("schemas/domain_enums.json").schemaObject("\$defs").schemaObject(name)
        .getValue("pattern").jsonPrimitive.content)

internal fun JsonObject.stringValue(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
