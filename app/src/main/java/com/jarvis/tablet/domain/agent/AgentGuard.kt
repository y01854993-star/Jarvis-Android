package com.jarvis.tablet.domain.agent

/**
 * Stops the phone agent from repeating a step that does not work.
 * Same step 3 times in the last 6 -> skip it and tell the model to choose another; 5 times -> give up.
 * (Waiting is never skipped, because waiting for a page to load legitimately repeats.)
 */
class RepeatGuard(private val skipAt: Int = 3, private val abortAt: Int = 5, private val window: Int = 6) {
    enum class Verdict { PROCEED, SKIP, ABORT }

    private val recent = ArrayList<String>()

    fun check(stepKey: String, isWait: Boolean): Verdict {
        recent.add(stepKey)
        val repeats = recent.takeLast(window).count { it == stepKey }
        return when {
            repeats >= abortAt -> Verdict.ABORT
            repeats >= skipAt && !isWait -> Verdict.SKIP
            else -> Verdict.PROCEED
        }
    }
}

/** Detects that the last tap or typing did nothing: the screen fingerprint is identical to the one before the action. */
class ScreenChangeTracker {
    private var prev = 0
    private var valid = false
    private var wasUiAction = false

    /** true when the previous step was a UI action and the screen looks exactly the same now */
    fun unchanged(signature: Int): Boolean = valid && wasUiAction && signature == prev

    fun record(signature: Int, uiAction: Boolean) {
        prev = signature
        valid = true
        wasUiAction = uiAction
    }

    fun invalidate() { valid = false }

    companion object {
        val UI_ACTIONS = setOf("click", "long_click", "type", "tap_xy", "double_tap", "drag", "paste", "enter", "pinch_in", "pinch_out")
    }
}
