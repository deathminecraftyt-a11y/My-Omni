package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.model.ToolSpec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Lite mode: an optional switch (off by default, never turned on by itself) for small free quotas such as
 * Groq's free tier, where one full request (long prompt, every tool, a screenshot each step) is refused
 * outright. It sends a short prompt, only [TOOLS] with compacted schemas, the screen tree first (a screenshot
 * only when the model asks for one), a short history, and paces calls under a per-minute token ceiling.
 * The full mode stays the normal behaviour; lite is less capable on purpose (no files, memory, calendar,
 * photos or connectors) and says so in its prompt.
 */
object LiteMode {
    /** The only tools a lite run offers, and the only ones its executor runs. */
    val TOOLS: List<String> = listOf(
        "tap", "long_press", "type_text", "scroll", "swipe", "press_key", "open_app", "open_uri",
        "list_apps", "get_screen", "screenshot", "wait", "batch", "ask_user", "hand_to_user", "finish",
    )

    /** The tools a lite batch may contain: screen actions only, no two-finger gestures. */
    val BATCH_TOOLS: Set<String> = setOf(
        "tap", "long_press", "type_text", "scroll", "swipe", "press_key", "open_app", "open_uri", "wait",
    )

    /** History sent in lite mode: recent messages only, each cut short, no old images. */
    const val HISTORY_CHARS = 2_000
    const val HISTORY_MESSAGE_CHARS = 800

    /** AgentLoop budgets in lite mode (the full mode keeps its own defaults). */
    const val INPUT_BUDGET_CHARS = 12_000
    const val KEEP_STEPS = 2
    const val TRIM_HEAD_CHARS = 120

    /** Screen elements listed per observation in lite mode. */
    const val TREE_MAX_ELEMENTS = 60

    /** Pacing: estimated input tokens allowed per sliding minute (Groq free is about 7,000). */
    const val PACING_WINDOW_MS = 60_000L
    const val PACING_MAX_TOKENS = 6_500

    /** What one image costs in the estimate (Groq counts a screenshot as 2,048 input tokens). */
    const val IMAGE_TOKENS = 2_048

    /** Short descriptions where the first sentence alone would mislead or say too little. */
    private val DESCRIPTION_OVERRIDES = mapOf(
        "batch" to "Run safe steps in order; args.target names unseen elements; risk per step.",
        "type_text" to "Type into field index; submit=true = Enter. Never type secrets.",
        "finish" to "End task; summary is the reply, success=false if blocked.",
        "get_screen" to "Read screen as numbered element list.",
        "screenshot" to "Screenshot plus element list, only if list is not enough.",
    )

    /** Properties lite mode does not offer: get_screen never captures, the screenshot tool does. */
    private val DROPPED_PROPERTIES = mapOf("get_screen" to setOf("screenshot"))

    /** [specs] reduced to [TOOLS], in the order they were offered, each compacted. */
    fun compactTools(specs: List<ToolSpec>): List<ToolSpec> =
        specs.filter { it.name in TOOLS }.map(::compact)

    /** One spec with a one-line description and a schema stripped of every property description. */
    fun compact(spec: ToolSpec): ToolSpec = ToolSpec(
        spec.name,
        DESCRIPTION_OVERRIDES[spec.name] ?: firstSentence(spec.description),
        compactSchema(spec.parameters, DROPPED_PROPERTIES[spec.name].orEmpty()),
    )

    /** The first sentence of [description], at most about 52 characters. */
    internal fun firstSentence(description: String): String {
        val flat = description.replace(Regex("\\s+"), " ").trim()
        val end = flat.indexOf(". ")
        val sentence = if (end >= 0) flat.substring(0, end + 1) else flat
        if (sentence.length <= 52) return sentence
        val cut = sentence.take(49).substringBeforeLast(' ', sentence.take(49))
        return cut.trimEnd(',', ';', ':') + "…"
    }

    /** Only the schema keys the model needs to call correctly; descriptions go, recursively. */
    private val KEPT_KEYS = setOf("type", "properties", "required", "enum", "items")

    private fun compactSchema(element: JsonElement, dropped: Set<String> = emptySet()): JsonObject = when (element) {
        is JsonObject -> JsonObject(
            element.entries
                .filter { it.key in KEPT_KEYS }
                // An empty required or properties list says nothing; dropping it saves real tokens.
                .filterNot { (key, value) ->
                    (key == "required" && value is JsonArray && value.isEmpty()) ||
                        (key == "properties" && value is JsonObject &&
                            value.keys.all { it in dropped })
                }
                .associate { (key, value) ->
                    key to when {
                        key == "properties" && value is JsonObject ->
                            JsonObject(
                                value.filterKeys { it !in dropped }
                                    .mapValues { (_, prop) -> compactSchema(prop) },
                            )
                        key == "items" -> compactSchema(value)
                        else -> value
                    }
                },
        )
        else -> JsonObject(emptyMap())
    }

    /** Rough serialized size of [specs] as the provider counts them (name, description, schema). */
    fun serializedChars(specs: List<ToolSpec>): Int =
        specs.sumOf { it.name.length + it.description.length + it.parameters.toString().length + 16 }

    /** Estimated input tokens for [chars] of text and [images] images: about 4 characters per token. */
    fun estimateTokens(chars: Int, images: Int = 0): Int = chars / 4 + images * IMAGE_TOKENS

    /** Estimated input tokens of one whole request: prompt, tools and conversation input. */
    fun estimateRequest(prompt: String, specs: List<ToolSpec>, inputChars: Int, images: Int = 0): Int =
        estimateTokens(prompt.length + serializedChars(specs) + inputChars, images)

    /**
     * [items] as lite history: no old images (a "[photo]" mark instead), each message at most
     * [HISTORY_MESSAGE_CHARS] characters, the newest ones kept within [HISTORY_CHARS] in total.
     */
    fun truncateHistory(items: List<InputItem>): List<InputItem> {
        val kept = ArrayList<InputItem>()
        var used = 0
        for (item in items.asReversed()) {
            val lite = when (item) {
                is InputItem.UserText -> InputItem.UserText(
                    (if (item.images.isEmpty()) item.text else "[photo] ${item.text}").trim()
                        .take(HISTORY_MESSAGE_CHARS),
                )
                is InputItem.AssistantText -> InputItem.AssistantText(item.text.take(HISTORY_MESSAGE_CHARS))
                is InputItem.DeveloperText -> InputItem.DeveloperText(item.text.take(HISTORY_MESSAGE_CHARS))
                else -> continue
            }
            val length = when (lite) {
                is InputItem.UserText -> lite.text.length
                is InputItem.AssistantText -> lite.text.length
                is InputItem.DeveloperText -> lite.text.length
                else -> 0
            }
            if (kept.isNotEmpty() && used + length > HISTORY_CHARS) break
            used += length
            kept += lite
        }
        return kept.asReversed()
    }
}

/**
 * A sliding-window token pacer for lite mode: [waitMs] says how long to wait before a call estimated at
 * that many input tokens fits under [maxTokens] per [windowMs]; [record] then books the call.
 * A single call bigger than the whole ceiling never waits forever: it goes once the window is empty.
 */
class LitePacer(
    private val windowMs: Long = LiteMode.PACING_WINDOW_MS,
    private val maxTokens: Int = LiteMode.PACING_MAX_TOKENS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val booked = ArrayDeque<Pair<Long, Int>>()

    private fun prune(at: Long) {
        while (booked.isNotEmpty() && at - booked.first().first >= windowMs) booked.removeFirst()
    }

    fun waitMs(estimate: Int): Long {
        val at = now()
        prune(at)
        var total = booked.sumOf { it.second }
        if (total + estimate <= maxTokens) return 0
        for ((time, tokens) in booked) {
            total -= tokens
            if (total + estimate <= maxTokens) return (time + windowMs - at).coerceAtLeast(0)
        }
        // The call alone is over the ceiling: wait for an empty window, then let it go anyway.
        return booked.lastOrNull()?.let { (it.first + windowMs - at).coerceAtLeast(0) } ?: 0
    }

    fun record(estimate: Int) {
        val at = now()
        prune(at)
        booked.addLast(at to estimate)
    }
}
