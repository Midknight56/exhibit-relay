package com.midknightltd.exhibitrelay.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfLabelCaptureWordsTest {
    @Test fun anUnreadableShelfLabelOffersRetryOrTypingOnThePlacesScreen() {
        val screen = File("src/main/java/com/midknightltd/exhibitrelay/ui/ScreensPlaces.kt").readText()
        val strings = File("../../shared/tables/strings.domain.en.json").readText()
        val failureBranch = screen.substringAfter("is CardReading.Type ->").substringBefore("} finally")
        val key = Regex(""""reason\.picture_refused"\s*->\s*"([^"]+)"""").find(failureBranch)?.groupValues?.get(1)
            ?: "reason.picture_refused"
        val message = Regex(""""\Q$key\E"\s*:\s*"([^"]+)"""").find(strings)?.groupValues?.get(1)
        assertEquals("This device could not read it. Try again or type it.", message)
        assertTrue(screen.contains("""HintField(label = S("locations.place_name"), value = label"""))
        assertTrue(screen.contains("""S("locations.shelf_label_picture"), enabled = !reading, onClick = camera"""))
        assertTrue(screen.contains("ErrorLine(registerReason(it))"))
    }
}
