package com.jarvis.tablet.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentGuardTest {
    private val P = RepeatGuard.Verdict.PROCEED
    private val S = RepeatGuard.Verdict.SKIP
    private val A = RepeatGuard.Verdict.ABORT

    @Test fun firstTwoRepeatsProceedThirdIsSkippedFifthAborts() {
        val g = RepeatGuard()
        assertEquals(listOf(P, P, S, S, A), (1..5).map { g.check("click|3", false) })
    }

    @Test fun differentStepsNeverTrigger() {
        val g = RepeatGuard()
        assertTrue((1..20).all { g.check("step$it", false) == P })
    }

    @Test fun waitingIsNeverSkippedButStillAborts() {
        val g = RepeatGuard()
        assertEquals(listOf(P, P, P, P, A), (1..5).map { g.check("wait", true) })
    }

    @Test fun onlyTheLastSixStepsCount() {
        val g = RepeatGuard()
        g.check("a", false); g.check("a", false)
        repeat(6) { g.check("b$it", false) }
        assertEquals(P, g.check("a", false))
    }

    @Test fun unchangedScreenAfterAUiActionIsDetected() {
        val t = ScreenChangeTracker()
        assertFalse(t.unchanged(7))
        t.record(7, true)
        assertTrue(t.unchanged(7))
        assertFalse(t.unchanged(8))
    }

    @Test fun nonUiActionsAndInvalidationNeverReportUnchanged() {
        val t = ScreenChangeTracker()
        t.record(7, false)
        assertFalse(t.unchanged(7))
        t.record(7, true)
        t.invalidate()
        assertFalse(t.unchanged(7))
    }

    @Test fun uiActionListCoversTheGestures() {
        assertTrue(ScreenChangeTracker.UI_ACTIONS.containsAll(listOf("click", "type", "tap_xy", "drag", "pinch_out")))
        assertFalse("wait" in ScreenChangeTracker.UI_ACTIONS)
    }
}
