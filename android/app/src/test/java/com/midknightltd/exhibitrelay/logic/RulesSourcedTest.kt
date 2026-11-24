package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class RulesSourcedTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun bothRuleTablesHaveSourcesAndSupplyLimits() {
        for ((file, read) in listOf("register_rules" to RegisterRules::registerLimit, "ai_rules" to RegisterRules::aiLimit)) {
            val rules = Shared.json("rules/$file.json")
            assertTrue(rules.isNotEmpty())
            for ((key, entry) in rules) {
                val row = entry.jsonObject
                assertTrue(row.str("source").isNotBlank(), key)
                assertEquals(row.getValue("value").jsonPrimitive.int, read(key), key)
            }
        }
    }

    @Test fun noBareNumbersExceptZeroAndOne() {
        val logic = TestShared.dir.resolve("../android/app/src/main/java/com/midknightltd/exhibitrelay/logic")
        val names = "Records Numbers Duplicates Unknowns CardValues Places History Csv RoundTrip Tiles AiChecks DonorLines CloudBody RegisterRules"
        assertEquals(listOf("0x3c", ".5", "2", "3"), bareNumbers(
            "/* 42 */ val f3 = \"50\" // 60\n val n = 0x3c + .5 + 0 + 1 + 2\n val s = \"\${3}\"",
        ))
        for (name in names.split(' ')) assertEquals(emptyList(), bareNumbers(logic.resolve("$name.kt").readText()), name)
    }

    private val tokens = Regex("""/\*[\s\S]*?\*/|//[^\r\n]*|"{3}[\s\S]*?"{3}|"(?:\\[\s\S]|[^"\\])*"|'(?:\\[\s\S]|[^'\\])*'|`[^`]*`|(?:\d[\w.]*(?:[eE][+-]\d[\d_]*)?|\.\d[\w.]*)|[A-Za-z_]\w*""")
    private val interpolation = Regex("""(?<!\\)\$\{([^{}]*)\}""")

    private fun bareNumbers(source: String): List<String> = tokens.findAll(source).flatMap { token ->
        when {
            token.value.startsWith('"') -> interpolation.findAll(token.value)
                .flatMap { bareNumbers(it.groupValues[1]).asSequence() }
            token.value.trimStart('.').first().isDigit() && token.value !in setOf("0", "1") -> sequenceOf(token.value)
            else -> emptySequence()
        }
    }.toList()
}
