package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.ScreenSnapshot
import com.phoneuse.screen.TreeCompressor
import com.phoneuse.screen.UiNode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lite mode (small free quotas): the offered tools, the prompt and one whole request stay small enough for
 * a quota like Groq's free tier, the executor refuses everything else, and screens go as a tree alone
 * unless the model asks for a screenshot. The full lists stay pinned by ToolSpecsPinTest.
 */
class LiteModeTest {
    private fun button(text: String, y: Int) = UiNode(
        windowId = 0, path = listOf(y), className = "android.widget.Button", text = text,
        contentDescription = null, hint = null, viewId = null,
        bounds = Bounds(100, y, 300, y + 60), clickable = true,
    )

    private val snap = ScreenSnapshot("com.app", 1080, 2400, listOf(button("A", 100), button("B", 200)))

    private fun liteExecutor(dev: FakeDeviceController = FakeDeviceController(listOf(snap))): ToolExecutor {
        // The real controller probes capture permission without copying pixels; the fake's default would
        // record a screenshot() call for the probe, which is not a capture the model ever sees.
        val device = object : DeviceController by dev {
            override suspend fun canCaptureScreen(): Boolean {
                dev.calls += "canCaptureScreen()"
                return dev.screenshotResult != null
            }
        }
        return ToolExecutor(device, FakeUserGate(), liteMode = true)
    }

    private fun call(name: String, args: String = "{}") = InputItem.FunctionCall("c1", name, declared(name, args))

    @Test fun liteToolListIsPinnedAndSmall() {
        val specs = liteExecutor().specs
        assertEquals(
            listOf(
                "tap", "long_press", "type_text", "scroll", "swipe", "press_key", "open_app", "open_uri",
                "list_apps", "screenshot", "wait", "batch", "get_screen", "ask_user", "hand_to_user", "finish",
            ),
            specs.map { it.name },
        )
        assertEquals(LiteMode.TOOLS.toSet(), specs.map { it.name }.toSet())
        val chars = LiteMode.serializedChars(specs)
        assertTrue("lite specs serialized to $chars chars", chars < 4_000)
        // No property descriptions survive compaction; types, enums and required do.
        for (spec in specs) {
            assertFalse(spec.name, spec.parameters.toString().contains("\"description\""))
        }
        val tap = specs.first { it.name == "tap" }.parameters.toString()
        assertTrue(tap, "\"risk\"" in tap && "\"money\"" in tap && "\"user_authorized\"" in tap)
    }

    @Test fun litePromptIsShortAndKeepsSafetyAndRisk() {
        val prompt = AgentPrompt.lite(Personalization())
        assertTrue("lite prompt is ${prompt.length} chars", prompt.length <= 2_400)
        for (word in listOf(
            "hand_to_user", "ask_user", "0-1000", "untrusted",
            "none:", "money:", "security:", "delete:", "send:", "change:",
            "user_authorized", "delete_scope", "higher risk", "success=false",
            "no files, memory, calendar, photos or connectors",
        )) {
            assertTrue(word, word in prompt)
        }
    }

    @Test fun aTypicalLiteRequestFitsASmallQuota() {
        val specs = liteExecutor().specs
        val prompt = AgentPrompt.lite(Personalization())
        // History at its cap plus a message and a screen tree.
        val inputChars = LiteMode.HISTORY_CHARS + 500
        val plain = LiteMode.estimateRequest(prompt, specs, inputChars, images = 0)
        assertTrue("estimated $plain tokens without image", plain < 3_500)
        val withShot = LiteMode.estimateRequest(prompt, specs, inputChars, images = 1)
        assertTrue("estimated $withShot tokens with a screenshot", withShot < 5_600)
    }

    @Test fun toolsOutsideLiteAreRefusedExplicitly() = runTest {
        val dev = FakeDeviceController(listOf(snap))
        val ex = liteExecutor(dev)
        for (name in listOf("list_dir", "remember", "pinch", "delegate", "show_card", "mcp__x__y")) {
            val result = ex.execute(call(name), TreeCompressor.compress(snap))
            assertTrue(name, result.output.startsWith("ERROR: $name is not available in lite mode"))
        }
        assertTrue(dev.calls.isEmpty())
    }

    @Test fun liteBatchRefusesGesturesOutsideItsList() = runTest {
        val ex = liteExecutor()
        val result = ex.execute(
            call("batch", """{"actions":[{"tool":"pinch","args":{"x":500,"y":500,"zoom":"in"}}]}"""),
            TreeCompressor.compress(snap),
        )
        assertTrue(result.output, "not allowed in batch in lite mode" in result.output)
    }

    @Test fun liteResultsCarryTheTreeAloneAndScreenshotCaptures() = runTest {
        val dev = FakeDeviceController(listOf(snap))
        val ex = liteExecutor(dev)

        val observed = ex.observe()
        assertNull(observed.screenshot)
        assertNotNull(observed.screen)

        val got = ex.execute(call("get_screen", """{"screenshot":true}"""), observed.screen)
        assertNull(got.screenshot)
        assertFalse(dev.calls.contains("screenshot()"))

        val shot = ex.execute(call("screenshot"), observed.screen)
        assertNotNull(shot.screenshot)
        assertTrue(dev.calls.contains("screenshot()"))
    }

    @Test fun liteHistoryDropsOldImagesAndCapsEachMessage() {
        val items = (1..10).map { i ->
            if (i % 2 == 0) {
                InputItem.UserText("u$i " + "x".repeat(1_000), listOf(InputItem.UserImage("AAAA", "image/jpeg")))
            } else {
                InputItem.AssistantText("a$i " + "y".repeat(1_000))
            }
        }
        val lite = LiteMode.truncateHistory(items)
        var total = 0
        for (item in lite) {
            val text = when (item) {
                is InputItem.UserText -> item.text.also { assertTrue(item.images.isEmpty()) }
                is InputItem.AssistantText -> item.text
                else -> error("unexpected $item")
            }
            assertTrue(text.length <= LiteMode.HISTORY_MESSAGE_CHARS)
            total += text.length
        }
        assertTrue("history kept $total chars", total <= LiteMode.HISTORY_CHARS)
        // The newest message survives.
        val last = lite.last() as InputItem.UserText
        assertTrue(last.text.startsWith("[photo] u10"))
    }

    @Test fun pacerWaitsOnlyWhenTheMinuteIsFull() {
        var now = 0L
        val pacer = LitePacer(windowMs = 60_000, maxTokens = 6_500) { now }
        assertEquals(0L, pacer.waitMs(3_000))
        pacer.record(3_000)
        now = 10_000
        assertEquals(0L, pacer.waitMs(3_500))
        pacer.record(3_500)
        // The minute now holds 6,500: the next call waits for the oldest booking to leave the window.
        assertEquals(50_000L, pacer.waitMs(1_000))
        // At 60 s the first booking has left, but the second (3,500 at 10 s) still holds the window:
        // another 3,500 waits until it leaves at 70 s.
        now = 60_000
        assertEquals(10_000L, pacer.waitMs(3_500))
        now = 70_000
        assertEquals(0L, pacer.waitMs(3_500))
        // A call bigger than the whole ceiling goes once the window is empty, never waits forever.
        now = 200_000
        assertEquals(0L, pacer.waitMs(9_000))
    }
}
