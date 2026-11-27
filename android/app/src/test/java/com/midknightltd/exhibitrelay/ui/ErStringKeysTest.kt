package com.midknightltd.exhibitrelay.ui

import com.midknightltd.exhibitrelay.logic.Shared
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.logic.UnknownKind
import java.io.File
import java.util.Locale
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class ErStringKeysTest {
    @Test fun oldAndUnknownTasksHaveReadableNames() {
        TestShared.install()
        assertEquals("Task", featureWords("retired_task"))
        assertEquals("Read again", featureWords("second_reader"))
        assertEquals("Draft a letter", featureWords("f6_letter"))
    }

    @Test fun registerScreensUseKeysFromTheSharedTables() {
        TestShared.install()
        val words = Shared.joinedTable("tables/strings.en.json", "tables/strings.domain.en.json", "string key")
        val ui = File("src/main/java/com/midknightltd/exhibitrelay/ui")
        val expected = listOf("Setup", "Home", "Capture", "Review", "Object", "Source", "Duplicates",
            "Places", "Unknowns", "Register", "Import", "History")
        val call = Regex("""\bS\(\s*"([^"$]+)"""")
        for (screen in expected) {
            val file = ui.resolve("Screens$screen.kt")
            assertTrue(file.isFile, file.name)
            val used = call.findAll(file.readText()).map { it.groupValues[1] }.toList()
            assertTrue(used.isNotEmpty(), file.name)
            assertEquals(emptyList(), used.filterNot(words::containsKey), file.name)
        }
        for (feature in listOf("f1_card_text", "f2_fields", "f4_description", "f5_pairs")) {
            assertTrue("up.feature_$feature" in words)
        }
        for (field in registerFieldKeys) {
            assertEquals(words.getValue("field.$field").jsonPrimitive.content, registerFieldTitle(field))
        }
        for (kind in UnknownKind.entries) {
            assertEquals(words.getValue("unknown.kind.${kind.name.lowercase(Locale.ROOT)}").jsonPrimitive.content,
                registerProof(kind))
        }
        for (status in listOf("draft", "reviewed", "approved")) {
            assertEquals(words.getValue("object.$status").jsonPrimitive.content, registerStatus(status))
        }
    }
}
