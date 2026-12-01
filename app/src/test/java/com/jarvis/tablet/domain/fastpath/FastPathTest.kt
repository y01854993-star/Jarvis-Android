package com.jarvis.tablet.domain.fastpath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastPathTest {
    private val clock = ClockSnapshot(22, 5, 2, 24, 11, 2026)
    private fun m(s: String) = FastPath.match(s, clock)
    private fun type(s: String) = m(s)?.type

    @Test fun timerInArabicAndEnglish() {
        assertEquals(300, m("مؤقت 5 دقايق")!!.args["seconds"])
        assertEquals(300, m("اضبط مؤقت خمس دقايق")!!.args["seconds"])
        assertEquals(120, m("تايمر دقيقتين")!!.args["seconds"])
        assertEquals(60, m("مؤقت دقيقة")!!.args["seconds"])
        assertEquals(1800, m("مؤقت نص ساعة")!!.args["seconds"])
        assertEquals(300, m("timer 5 minutes")!!.args["seconds"])
        assertEquals(600, m("set a timer for ten minutes")!!.args["seconds"])
        assertEquals(3600, m("مؤقت ساعة")!!.args["seconds"])
    }

    @Test fun arabicIndicDigitsAndDiacriticsAndPolitenessAreUnderstood() {
        assertEquals(300, m("مُؤَقِّت ٥ دقايق")!!.args["seconds"])
        assertEquals(300, m("لو سمحت يا جارفيس مؤقت 5 دقايق")!!.args["seconds"])
        assertEquals(300, m("Hey Jarvis, please set a timer for 5 minutes")!!.args["seconds"])
    }

    @Test fun reminderBecomesATimerWithALabel() {
        val a = m("فكرني بعد 10 دقايق")!!
        assertEquals("timer", a.type)
        assertEquals(600, a.args["seconds"])
        assertEquals("تذكير", a.args["label"])
        assertEquals(60, m("remind me in 1 minute")!!.args["seconds"])
    }

    @Test fun timerWithAnExtraMessageGoesToTheModel() {
        assertNull(m("فكرني بعد 5 دقايق اني اتصل بماما"))
        assertNull(m("مؤقت 5"))
        assertNull(m("مؤقت 100000 ثانية"))
    }

    @Test fun alarmNeedsAnUnambiguousHour() {
        val a = m("منبه الساعة 7 الصبح")!!
        assertEquals(7, a.args["hour"]); assertEquals(0, a.args["minute"])
        assertEquals(19, m("منبه الساعة 7 مساء")!!.args["hour"])
        assertEquals(7, m("صحيني الساعة 7")!!.args["hour"])
        assertEquals(6, m("wake me at 6:30 am")!!.args["hour"]); assertEquals(30, m("wake me at 6:30 am")!!.args["minute"])
        assertEquals(15, m("alarm at 15:45")!!.args["hour"])
        assertNull(m("منبه الساعة 7"))
        assertNull(m("منبه الساعة 25"))
    }

    @Test fun volumeCommands() {
        assertEquals(15, m("ارفع الصوت")!!.args["delta"])
        assertEquals(-15, m("وطي الصوت")!!.args["delta"])
        assertEquals(0, m("اكتم الصوت")!!.args["level"])
        assertEquals(0, m("mute")!!.args["level"])
        assertEquals(100, m("الصوت على الآخر")!!.args["level"])
        assertEquals(15, m("volume up")!!.args["delta"])
    }

    @Test fun mediaCommands() {
        assertEquals("pause", m("وقف الأغنية")!!.args["command"])
        assertEquals("next", m("الأغنية اللي بعدها")!!.args["command"])
        assertEquals("next", m("skip")!!.args["command"])
        assertEquals("previous", m("الأغنية السابقة")!!.args["command"])
        assertEquals("play", m("resume")!!.args["command"])
        assertNull(m("وقف"))
    }

    @Test fun flashlight() {
        assertEquals(true, m("شغل الفلاش")!!.args["on"])
        assertEquals(false, m("اطفي الفلاش")!!.args["on"])
        assertEquals(true, m("flashlight")!!.args["on"])
        assertEquals(false, m("turn off the torch")!!.args["on"])
    }

    @Test fun navigationAndSettingsPages() {
        assertEquals("home", m("ارجع للشاشة الرئيسية")!!.args["name"])
        assertEquals("back", m("ارجع")!!.args["name"])
        assertEquals("screenshot", m("خد سكرين شوت")!!.args["name"])
        assertEquals("lock", m("اقفل الشاشة")!!.args["name"])
        assertEquals("wifi", m("افتح الواي فاي")!!.args["page"])
        assertEquals("bluetooth", m("افتح البلوتوث")!!.args["page"])
    }

    @Test fun timeAndDateAreAnsweredLocally() {
        val t = m("الساعة كام؟")!!
        assertEquals("answer", t.type)
        assertEquals("الساعة دلوقتي 10:05 مساءً", t.replyAr)
        assertEquals("It's 10:05 PM", m("what time is it")!!.replyEn)
        assertTrue(m("النهارده كام")!!.replyAr.contains("الاثنين") && m("النهارده كام")!!.replyAr.contains("نوفمبر"))
    }

    @Test fun deviceStatus() {
        assertEquals("battery", m("البطارية كام")!!.args["what"])
        assertEquals("battery", m("battery")!!.args["what"])
        assertEquals("ram", m("الرام")!!.args["what"])
        assertEquals("storage", m("المساحة الفاضية")!!.args["what"])
        assertEquals("all", m("حالة الجهاز")!!.args["what"])
    }

    @Test fun openAnAppOnlyWhenTheRequestIsShortAndClear() {
        assertEquals("يوتيوب", m("افتح يوتيوب")!!.args["app"])
        assertEquals("واتساب", m("افتح واتساب")!!.args["app"])
        assertEquals("youtube", m("open youtube")!!.args["app"])
        assertEquals("كاميرا", m("افتح تطبيق كاميرا")!!.args["app"])
        assertNull(m("افتح قناة ابو فله وشغل اول فيديو"))
        assertNull(m("افتح يوتيوب وشغل اول فيديو"))
        assertNull(m("شغل اغنية فرق خبرة"))
        assertNull(m("open youtube and then play the first video"))
    }

    @Test fun callSomeone() {
        assertEquals("ماما", m("كلم ماما")!!.args["contact"])
        assertEquals("ماما", m("اتصل بماما")!!.args["contact"])
        assertEquals("ahmed", m("call ahmed")!!.args["contact"])
        assertNull(m("كلم ماما وقولها اني هتأخر"))
    }

    @Test fun everythingElseGoesToTheModel() {
        assertNull(m("ازيك عامل ايه"))
        assertNull(m("احكيلي نكتة"))
        assertNull(m("ايه اخبار الطقس"))
        assertNull(m(""))
        assertNull(m("a".repeat(200)))
    }

    @Test fun normalizeHandlesTheArabicVariants() {
        assertEquals("مؤقت 5 دقيقه", FastPath.normalize("مُؤَقِّت ٥ دقيقة؟"))
        assertEquals("الاغنيه", FastPath.normalize("الأغنية"))
        assertNotNull(m("إيقاف مؤقتا الأغنية"))
    }

    @Test fun durationsAreSpokenNaturally() {
        assertEquals("دقيقتين", FastPath.durationAr(120))
        assertEquals("5 دقايق", FastPath.durationAr(300))
        assertEquals("ساعة", FastPath.durationAr(3600))
        assertEquals("5 minutes", FastPath.durationEn(300))
    }
}
