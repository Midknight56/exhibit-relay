package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tour's first page, as on web, has no small app mark above its title: that area is plain background. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-xxhdpi")
class TourMarkTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun theTourFirstPageHasNoAppMarkAboveItsTitle() {
        val core = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(online = true, deviceAvailable = true), online = true).core
        rule.setContent { ExhibitRelayApp(core) }
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("From a box to a register.", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        val density = rule.density.density
        val title = rule.onNodeWithText("From a box to a register.", substring = true).fetchSemanticsNode().boundsInRoot
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val reference = bmp.getPixel(8, (title.top - 40 * density).toInt())
        val cx = bmp.width / 2
        val odd = mutableListOf<String>()
        for (y in (title.top - 76 * density).toInt()..(title.top - 8 * density).toInt() step 2) {
            for (x in (cx - 40 * density).toInt()..(cx + 40 * density).toInt() step 2) {
                if (bmp.getPixel(x, y) != reference) odd += "($x,$y)"
            }
        }
        assertEquals("pixels above the title that are not background: ${odd.take(5)}", 0, odd.size)
    }
}
