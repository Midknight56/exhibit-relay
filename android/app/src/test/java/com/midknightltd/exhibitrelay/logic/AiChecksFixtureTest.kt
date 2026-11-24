package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.*

@RunWith(Parameterized::class)
class AiChecksFixtureTest(private val file: String, private val caseName: String, private val row: JsonObject) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0} {1}")
        fun cases(): List<Array<Any>> = TestShared.dir.resolve("fixtures/ai").listFiles()!!
            .filter { it.extension == "json" }.sortedBy { it.name }.flatMap { file ->
                TestShared.cases(TestShared.fixture("ai/${file.name}"), "cases").map { row ->
                    arrayOf<Any>(file.nameWithoutExtension, row.str("name"), row)
                }
            }
    }

    @BeforeTest fun install() = TestShared.install()

    @Test fun matchesSharedAnswer() {
        val answer = row.getValue("answer")
        val actual = when (file) {
            "f1_texts" -> checkF1(answer)
            "f2_cards" -> checkF2(answer, row.str("transcript"))
            "f4_drafts" -> checkF4(answer, row.getValue("fields").decode())
            "f5_batches" -> checkF5(answer, row.getValue("records").decode())
            else -> error(file)
        }
        assertEquals(row.getValue("expected"), actual, caseName)
    }
}
