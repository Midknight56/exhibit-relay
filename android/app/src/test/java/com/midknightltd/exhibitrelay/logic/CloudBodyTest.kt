package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class CloudBodyTest {
    @BeforeTest fun install() = TestShared.install()

    private val privateFields = buildJsonObject {
        put("donor_text", "Given by A. Sample\nFrom B. Sample")
        put("donor_present", true)
        put("photo_local_id", "local-file")
        put("image", "private-bitmap")
        put("picture", "private-scan")
    }

    @Test fun onlyAllowedFieldsAndNoMarkedDonorLines() {
        val card = JsonObject(privateFields + buildJsonObject {
            put("consent", true)
            put("transcript", "Loop handle\nGIVEN  BY A.Sample!\nShelf 8\nFrom B. Sample")
        })
        val approved = ApprovedFields("1987.4.8", "Loop handle", "1987-06-04", "Flat top", "Shelf 8").encode().jsonObject
        val limit = RegisterRules.aiLimit("batch_max")
        val records = List(limit + 1) { BatchRecord("handle-$it", "1987.4.$it", "Loop handle", "Flat top").encode().jsonObject }
        val batch = buildJsonObject { put("records", JsonArray(records.map { JsonObject(it + privateFields) })) }
        val bodies = listOf(
            cloudBody("F2", card) to buildJsonObject { put("transcript", "Loop handle\nShelf 8") },
            cloudBody("F4", JsonObject(approved + privateFields)) to approved,
            cloudBody("F5", batch) to buildJsonObject { put("records", JsonArray(records.take(limit))) },
        )
        val deviceKeys = Shared.element("tables/device_only.json").jsonArray.map { it.jsonPrimitive.content }
        for ((actual, expected) in bodies) {
            assertEquals(expected, actual)
            for (private in deviceKeys + listOf("donor_present", "Given by A. Sample", "From B. Sample",
                "GIVEN  BY A.Sample!", "local-file", "private-bitmap", "private-scan")) {
                assertFalse(private in actual.toString(), private)
            }
        }
    }

    @Test fun f2RequiresExplicitConsentAndF1CannotUseCloud() {
        assertFails { cloudBody("F1", JsonObject(privateFields + ("consent" to JsonPrimitive(true)))) }
        assertFails { cloudBody("F2", privateFields) }
        assertFails { cloudBody("F2", JsonObject(privateFields + ("consent" to JsonPrimitive(false)))) }
    }
}
