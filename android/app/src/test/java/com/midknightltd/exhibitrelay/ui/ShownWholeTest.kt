package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The control of the keyboard tests: the check they share fails a box squeezed, clipped or out of the room. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h568dp-xxhdpi")
class ShownWholeTest {
    @get:Rule val rule = createComposeRule()

    @Test fun onlyAWholeBoxInTheRoomPasses() {
        rule.setContent {
            Column {
                Box(Modifier.fillMaxWidth().height(60.dp).testTag("whole"))
                Box(Modifier.fillMaxWidth().height(0.dp).testTag("nothing"))
                Column(Modifier.height(30.dp).verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("half"))
                }
                Column(Modifier.height(0.dp).verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("squeezed"))
                }
                Box(Modifier.fillMaxWidth().height(250.dp))
                Box(Modifier.fillMaxWidth().height(60.dp).testTag("under"))
            }
        }
        fun why(tag: String) = shortfall(rule.onNodeWithTag(tag).fetchSemanticsNode(), rule.density.density, FIELD_FLOOR, 0f, 308f)
        assertNull(why("whole"))
        for (tag in listOf("nothing", "half", "squeezed", "under")) assertNotNull(why(tag), tag)
    }
}
