package com.jarvis.tablet.domain.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceFxTest {
    private fun tone(n: Int = 2400, amp: Int = 9000) = ShortArray(n) { (amp * Math.sin(it * 0.2)).toInt().toShort() }

    @Test fun lengthIsPreservedAndNothingOverflows() {
        val out = VoiceFx.robotize(tone(), 24000, 1.0)
        assertEquals(2400, out.size)
        assertTrue(out.all { it in Short.MIN_VALUE..Short.MAX_VALUE })
    }

    @Test fun silenceStaysSilent() {
        assertTrue(VoiceFx.robotize(ShortArray(500), 22050, 0.5).all { it.toInt() == 0 })
    }

    @Test fun quietSpeechIsLiftedByAtMost1Point8Times() {
        // the gain is capped at 1.8x so background noise is never blown up: 3000 -> about 5400
        val peak = VoiceFx.robotize(tone(amp = 3000), 24000, 0.0).maxOf { Math.abs(it.toInt()) }
        assertTrue("peak $peak", peak in 5000..5800)
    }

    @Test fun loudSpeechIsNormalisedJustBelowFullScale() {
        val peak = VoiceFx.robotize(tone(amp = 20000), 24000, 0.0).maxOf { Math.abs(it.toInt()) }
        assertTrue("peak $peak", peak in 29800..30400)
    }

    @Test fun cleanAmountKeepsTheShapeAndRoboticAmountChangesIt() {
        val x = tone()
        val clean = VoiceFx.robotize(x, 24000, 0.0)
        val robot = VoiceFx.robotize(x, 24000, 1.0)
        assertFalse(clean.contentEquals(robot))
        assertEquals(x.size, clean.size)
    }

    @Test fun deterministic() {
        assertArrayEquals(VoiceFx.robotize(tone(), 16000, 0.4), VoiceFx.robotize(tone(), 16000, 0.4))
    }
}

class VoicePickTest {
    private fun v(name: String, lang: String, country: String, q: Int, net: Boolean = false) = VoiceInfo(name, lang, country, q, net)

    @Test fun englishPrefersBritishOffline() {
        val list = listOf(v("us-hq", "en", "US", 500), v("gb", "en", "GB", 300), v("gb-net", "en", "GB", 500, true))
        assertEquals("gb", VoicePick.choose(list, false)!!.name)
    }

    @Test fun fallsBackToAmericanThenAnyEnglish() {
        assertEquals("us", VoicePick.choose(listOf(v("us", "en", "US", 300), v("au", "en", "AU", 500)), false)!!.name)
        assertEquals("au", VoicePick.choose(listOf(v("au", "en", "AU", 500)), false)!!.name)
    }

    @Test fun arabicPrefersEgyptianThenSaudiThenBestQuality() {
        assertEquals("eg", VoicePick.choose(listOf(v("sa", "ar", "SA", 500), v("eg", "ar", "EG", 200)), true)!!.name)
        assertEquals("sa", VoicePick.choose(listOf(v("sa", "ar", "SA", 300), v("jo", "ar", "JO", 500)), true)!!.name)
        assertEquals("jo", VoicePick.choose(listOf(v("jo", "ar", "JO", 500), v("ae", "ar", "AE", 300)), true)!!.name)
    }

    @Test fun neverPicksAVoiceThatNeedsTheInternet() {
        assertNull(VoicePick.choose(listOf(v("net", "ar", "EG", 500, true)), true))
    }

    @Test fun picksTheHigherQualityWithinACountry() {
        assertEquals("b", VoicePick.choose(listOf(v("a", "en", "GB", 200), v("b", "en", "GB", 400)), false)!!.name)
    }

    @Test fun wrongLanguageGivesNothing() {
        assertNull(VoicePick.choose(listOf(v("fr", "fr", "FR", 500)), false))
        assertNotNull(VoicePick.choose(listOf(v("ar", "ar", "SA", 100)), true))
    }
}
