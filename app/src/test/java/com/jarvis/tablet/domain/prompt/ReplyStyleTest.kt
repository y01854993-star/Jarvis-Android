package com.jarvis.tablet.domain.prompt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyStyleTest {
    @Test fun offByDefaultMeansNoChangeToTheOriginalPrompt() {
        assertEquals("", ReplyStyle.notes(false, false, false))
        assertEquals("", ReplyStyle.notes(true, false, false))
    }

    @Test fun tashkeelAppliesToArabicOnly() {
        assertTrue(ReplyStyle.notes(false, true, false).contains("بالتشكيل الكامل"))
        assertEquals("", ReplyStyle.notes(true, true, false))
    }

    @Test fun conciseWorksInBothLanguages() {
        assertTrue(ReplyStyle.notes(true, false, true).contains("short"))
        assertTrue(ReplyStyle.notes(false, false, true).contains("قصيرة"))
    }
}
