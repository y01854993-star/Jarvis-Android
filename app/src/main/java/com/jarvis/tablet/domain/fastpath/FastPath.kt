package com.jarvis.tablet.domain.fastpath

/** What time it is, passed in so the logic stays pure. weekday: 1 = Sunday. */
class ClockSnapshot(val hour: Int, val minute: Int, val weekday: Int, val day: Int, val month: Int, val year: Int)

/** A command that can be carried out directly. [type] is an existing action name (or "answer" for a pure local reply). */
class FastAction(val type: String, val args: Map<String, Any>, val replyAr: String, val replyEn: String)

/**
 * Fast path: everyday commands ("timer 5 minutes", "mute", "flashlight on", "what time is it") are recognised by patterns
 * and executed at once, with no AI model call: instant, free, and no quota used. Anything not recognised (or ambiguous)
 * returns null and goes to the model as before. Pure Kotlin so every pattern is unit tested.
 */
object FastPath {
    private val weekdaysAr = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    private val weekdaysEn = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val monthsAr = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    private val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** lower-case, no diacritics, one Arabic spelling per letter family, ASCII digits, no punctuation */
    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (c in s.lowercase()) when {
            c in '\u064B'..'\u065F' || c == '\u0640' -> {}
            c in '\u0660'..'\u0669' -> sb.append('0' + (c - '\u0660'))
            c in '\u06F0'..'\u06F9' -> sb.append('0' + (c - '\u06F0'))
            c == 'أ' || c == 'إ' || c == 'آ' -> sb.append('ا')
            c == 'ى' -> sb.append('ي')
            c == 'ة' -> sb.append('ه')
            c == '؟' || c == '?' || c == '!' || c == '.' || c == ',' || c == '،' || c == '"' -> sb.append(' ')
            else -> sb.append(c)
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private val fillers = Regex("^(?:(?:يا )?جارفيس |hey jarvis |jarvis |ممكن |لو سمحت |من فضلك |please |can you |could you |would you |عايز |عاوز |عايزك |ياريت |يلا |طيب |ايوه |بقي )+")

    private fun strip(t: String) = fillers.replace("$t ", "").trim()

    fun match(raw: String, clock: ClockSnapshot): FastAction? {
        val t = strip(normalize(raw))
        if (t.isEmpty() || t.length > 70) return null
        return timer(t) ?: alarm(t) ?: volume(t) ?: media(t) ?: flashlight(t) ?: system(t) ?: info(t, clock) ?: openApp(t) ?: call(t)
    }

    // ---------------------------------------------------------------- timer / reminder
    private val numWords = mapOf(
        "واحد" to 1, "واحده" to 1, "اتنين" to 2, "اثنين" to 2, "تلاته" to 3, "ثلاثه" to 3, "تلات" to 3, "اربعه" to 4, "اربع" to 4,
        "خمسه" to 5, "خمس" to 5, "سته" to 6, "ست" to 6, "سبعه" to 7, "سبع" to 7, "تمانيه" to 8, "ثمانيه" to 8, "تمان" to 8,
        "تسعه" to 9, "تسع" to 9, "عشره" to 10, "عشر" to 10, "خمستاشر" to 15, "عشرين" to 20, "تلاتين" to 30, "ثلاثين" to 30,
        "اربعين" to 40, "خمسين" to 50, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30
    )
    private val unitSeconds = mapOf(
        "ثانيه" to 1, "ثواني" to 1, "ثانيتين" to 1, "second" to 1, "seconds" to 1, "sec" to 1, "secs" to 1,
        "دقيقه" to 60, "دقايق" to 60, "دقائق" to 60, "دقيقتين" to 60, "minute" to 60, "minutes" to 60, "min" to 60, "mins" to 60,
        "ساعه" to 3600, "ساعات" to 3600, "ساعتين" to 3600, "hour" to 3600, "hours" to 3600
    )
    private val dualUnits = setOf("ثانيتين", "دقيقتين", "ساعتين")
    private val singularUnits = setOf("ثانيه", "دقيقه", "ساعه", "second", "minute", "hour")
    private const val UNITS = "ثانيتين|ثانيه|ثواني|دقيقتين|دقيقه|دقايق|دقائق|ساعتين|ساعه|ساعات|seconds?|secs?|minutes?|mins?|hours?"
    private val timerRx = Regex("^(?:(?:اضبط|اعمل|ظبط|شغل|حط|set|start)\\s+)?(?:(?:لي|ليا)\\s+)?(?:an? )?(?:مؤقت|موقت|تايمر|عداد|timer)(?:\\s+(?:لمده|ل|for))?\\s+(?:(\\S+)\\s+)?($UNITS)$")
    private val remindRx = Regex("^(?:فكرني|remind me)\\s+(?:بعد|in)\\s+(?:(\\S+)\\s+)?($UNITS)$")
    private val fractionRx = Regex("^(?:(?:اضبط|اعمل|ظبط|set)\\s+)?(?:مؤقت|موقت|تايمر|timer|فكرني بعد)\\s+(?:لمده\\s+)?(ربع|نص|نصف)\\s+ساعه$")

    private fun timer(t: String): FastAction? {
        fractionRx.matchEntire(t)?.let {
            val secs = if (it.groupValues[1] == "ربع") 900 else 1800
            return timerAction(secs, "Jarvis")
        }
        val remind = remindRx.matchEntire(t)
        val m = remind ?: timerRx.matchEntire(t) ?: return null
        val unit = m.groupValues[2]
        val count = when {
            m.groupValues[1].isNotEmpty() -> m.groupValues[1].toIntOrNull() ?: numWords[m.groupValues[1]] ?: return null
            unit in dualUnits -> 2
            unit in singularUnits -> 1
            else -> return null
        }
        val secs = count * (unitSeconds[unit] ?: return null)
        if (secs !in 1..86400) return null
        return timerAction(secs, if (remind != null) "تذكير" else "Jarvis")
    }

    private fun timerAction(secs: Int, label: String): FastAction {
        val ar = durationAr(secs)
        val en = durationEn(secs)
        return FastAction("timer", mapOf("seconds" to secs, "label" to label), "تمام، " + (if (label == "تذكير") "هفكرك بعد $ar" else "مؤقت $ar"), if (label == "تذكير") "Okay, I'll remind you in $en" else "Timer set for $en")
    }

    private fun unitAr(n: Int, one: String, two: String, few: String, many: String) = when {
        n == 1 -> one
        n == 2 -> two
        n in 3..10 -> "$n $few"
        else -> "$n $many"
    }

    fun durationAr(secs: Int): String = when {
        secs % 3600 == 0 -> unitAr(secs / 3600, "ساعة", "ساعتين", "ساعات", "ساعة")
        secs % 60 == 0 -> unitAr(secs / 60, "دقيقة", "دقيقتين", "دقايق", "دقيقة")
        else -> unitAr(secs, "ثانية", "ثانيتين", "ثواني", "ثانية")
    }

    fun durationEn(secs: Int): String = when {
        secs % 3600 == 0 -> "${secs / 3600} hour" + (if (secs / 3600 == 1) "" else "s")
        secs % 60 == 0 -> "${secs / 60} minute" + (if (secs / 60 == 1) "" else "s")
        else -> "$secs second" + (if (secs == 1) "" else "s")
    }

    // ---------------------------------------------------------------- alarm (only when am/pm is unambiguous)
    private const val MARK = "(صباحا|الصبح|ص|مساء|المسا|بالليل|م|am|pm)?"
    private val alarmRx = Regex("^(?:(?:اضبط|اعمل|ظبط|حط|set)\\s+)?(?:منبه|alarm)\\s*(?:(?:علي|for|at)\\s+)?(?:(?:الساعه|at)\\s+)?(\\d{1,2})(?:[: ](\\d{2}))?\\s*$MARK$")
    private val wakeRx = Regex("^(?:صحيني|wake me(?: up)?)\\s*(?:(?:الساعه|at)\\s+)?(\\d{1,2})(?:[: ](\\d{2}))?\\s*$MARK$")
    private val pmMarks = setOf("مساء", "المسا", "بالليل", "م", "pm")
    private val amMarks = setOf("صباحا", "الصبح", "ص", "am")

    private fun alarm(t: String): FastAction? {
        val wake = wakeRx.matchEntire(t)
        val m = wake ?: alarmRx.matchEntire(t) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = if (m.groupValues[2].isEmpty()) 0 else m.groupValues[2].toIntOrNull() ?: return null
        val mark = m.groupValues[3]
        if (h > 23 || min > 59) return null
        val hour = when {
            mark in pmMarks -> if (h < 12) h + 12 else h
            mark in amMarks -> if (h == 12) 0 else h
            h == 0 || h >= 13 -> h
            wake != null && h in 1..11 -> h
            else -> return null   // "alarm at 7": morning or evening? the model decides or asks
        }
        val hh = hour.toString().padStart(2, '0')
        val mm = min.toString().padStart(2, '0')
        return FastAction("alarm", mapOf("hour" to hour, "minute" to min, "label" to "Jarvis"), "تمام، المنبه على $hh:$mm", "Alarm set for $hh:$mm")
    }

    // ---------------------------------------------------------------- volume
    private val volUp = Regex("^(?:(?:ارفع|علي|زود|زيد)\\s+(?:ال)?صوت|(?:ال)?صوت\\s+(?:اعلي|عالي|اكتر|فوق)|volume up|louder|turn (?:it )?up|raise (?:the )?volume)$")
    private val volDown = Regex("^(?:(?:وطي|اخفض|قلل|نزل)\\s+(?:ال)?صوت|(?:ال)?صوت\\s+(?:اقل|واطي|اوطي)|volume down|quieter|turn (?:it )?down|lower (?:the )?volume)$")
    private val volMute = Regex("^(?:(?:اكتم|كتم)\\s+(?:ال)?صوت|mute(?: the)?(?: sound| volume)?|silence)$")
    private val volMax = Regex("^(?:(?:ال)?صوت\\s+(?:علي الاخر|عالاخر|اقصي)|max(?:imum)? volume|full volume)$")

    private fun volume(t: String): FastAction? = when {
        volMute.matches(t) -> FastAction("volume", mapOf("level" to 0), "كتمت الصوت", "Muted")
        volMax.matches(t) -> FastAction("volume", mapOf("level" to 100), "الصوت على الآخر", "Volume at maximum")
        volUp.matches(t) -> FastAction("volume", mapOf("delta" to 15), "رفعت الصوت", "Volume up")
        volDown.matches(t) -> FastAction("volume", mapOf("delta" to -15), "وطّيت الصوت", "Volume down")
        else -> null
    }

    // ---------------------------------------------------------------- media
    private val mPause = Regex("^(?:(?:وقف|اوقف|ايقاف)\\s+(?:مؤقتا\\s+)?(?:ال)?(?:اغنيه|موسيقي|فيديو|ميديا)|pause(?: the)?(?: music| song| video)?)$")
    private val mPlay = Regex("^(?:كمل\\s+(?:ال)?(?:اغنيه|موسيقي|فيديو)|resume(?: music| playback)?|play)$")
    private val mNext = Regex("^(?:(?:ال)?(?:اغنيه|فيديو|مقطع)\\s+(?:اللي|الي)\\s+بعدها|(?:ال)?(?:اغنيه|فيديو|مقطع)\\s+(?:التاليه|الجايه)|التالي|next(?: song| track| video)?|skip(?: song| track)?)$")
    private val mPrev = Regex("^(?:(?:ال)?(?:اغنيه|فيديو|مقطع)\\s+(?:اللي|الي)\\s+قبلها|(?:ال)?(?:اغنيه|فيديو|مقطع)\\s+السابقه|السابق|previous(?: song| track| video)?)$")

    private fun media(t: String): FastAction? = when {
        mPause.matches(t) -> FastAction("media", mapOf("command" to "pause"), "وقفتها", "Paused")
        mPlay.matches(t) -> FastAction("media", mapOf("command" to "play"), "كمّلت", "Playing")
        mNext.matches(t) -> FastAction("media", mapOf("command" to "next"), "اللي بعدها", "Next")
        mPrev.matches(t) -> FastAction("media", mapOf("command" to "previous"), "اللي قبلها", "Previous")
        else -> null
    }

    // ---------------------------------------------------------------- flashlight
    private val torchOff = Regex("^(?:(?:اطفي|اقفل|طفي|وقف)\\s+(?:ال)?(?:فلاش|كشاف|اللمبه)|(?:flashlight|torch) off|turn off (?:the )?(?:flashlight|torch))$")
    private val torchOn = Regex("^(?:(?:شغل|افتح|ولع|نور)\\s+(?:ال)?(?:فلاش|كشاف|اللمبه)|(?:flashlight|torch)(?: on)?|turn on (?:the )?(?:flashlight|torch))$")

    private fun flashlight(t: String): FastAction? = when {
        torchOff.matches(t) -> FastAction("flashlight", mapOf("on" to false), "طفيت الفلاش", "Flashlight off")
        torchOn.matches(t) -> FastAction("flashlight", mapOf("on" to true), "شغلت الفلاش", "Flashlight on")
        else -> null
    }

    // ---------------------------------------------------------------- phone navigation and settings pages
    private val sysHome = Regex("^(?:(?:روح|ارجع)\\s+(?:ل|لل)?(?:ال)?(?:شاشه )?(?:الرئيسيه|الهوم|رئيسيه)|(?:ال)?شاشه الرئيسيه|الرئيسيه|home|go home|home screen)$")
    private val sysBack = Regex("^(?:ارجع|رجوع|back|go back)$")
    private val sysNotif = Regex("^(?:(?:افتح|اعرض|وريني|نزل)\\s+(?:ال)?اشعارات|اشعارات|notifications|open notifications)$")
    private val sysQuick = Regex("^(?:(?:افتح\\s+)?(?:ال)?اعدادات السريعه|quick settings)$")
    private val sysShot = Regex("^(?:(?:خد|اعمل|صور)\\s+(?:لقطه|سكرين ?شوت|سكرينشوت)(?: للشاشه)?|take (?:a )?screenshot|screenshot)$")
    private val sysLock = Regex("^(?:(?:اقفل|قفل)\\s+(?:ال)?(?:شاشه|موبايل|فون|تليفون)|lock (?:the )?(?:screen|phone))$")
    private val setWifi = Regex("^(?:(?:افتح|روح)\\s+(?:اعدادات\\s+)?(?:ال)?(?:واي ?فاي|وايفاي)|wi-?fi settings|open wi-?fi)$")
    private val setBt = Regex("^(?:(?:افتح|روح)\\s+(?:اعدادات\\s+)?(?:ال)?بلوتوث|bluetooth settings|open bluetooth)$")

    private fun system(t: String): FastAction? {
        fun sys(name: String, ar: String, en: String) = FastAction("system", mapOf("name" to name), ar, en)
        fun page(p: String, ar: String, en: String) = FastAction("settings", mapOf("page" to p), ar, en)
        return when {
            sysHome.matches(t) -> sys("home", "تمام", "Home")
            sysBack.matches(t) -> sys("back", "تمام", "Back")
            sysNotif.matches(t) -> sys("notifications", "تمام", "Notifications")
            sysQuick.matches(t) -> sys("quick_settings", "تمام", "Quick settings")
            sysShot.matches(t) -> sys("screenshot", "خدت لقطة", "Screenshot taken")
            sysLock.matches(t) -> sys("lock", "قفلت الشاشة", "Locked")
            setWifi.matches(t) -> page("wifi", "فتحت إعدادات الواي فاي", "Opening Wi-Fi settings")
            setBt.matches(t) -> page("bluetooth", "فتحت إعدادات البلوتوث", "Opening Bluetooth settings")
            else -> null
        }
    }

    // ---------------------------------------------------------------- local answers: time, date, device status
    private val askTime = Regex("^(?:الساعه كام(?: دلوقتي| الان)?|كام الساعه(?: دلوقتي)?|what time is it|what is the time|what's the time|time now|the time)$")
    private val askDate = Regex("^(?:النهارده كام|النهارده ايه|التاريخ|ايه التاريخ|انهي يوم|what is the date|what's the date|what day is it|today's date|the date)$")
    private val askBattery = Regex("^(?:(?:ال)?(?:بطاريه|شحن)(?: كام| كم| كامله)?|كام (?:ال)?(?:بطاريه|شحن)|battery(?: level| status| percentage)?|how much battery(?: do i have)?)$")
    private val askRam = Regex("^(?:(?:ال)?(?:رام|ذاكره)(?: كام| المتاحه| الفاضيه)?|ram|memory|free memory)$")
    private val askStorage = Regex("^(?:(?:ال)?(?:مساحه|تخزين)(?: كام| الفاضيه| المتاحه)?|storage|free storage|disk space)$")
    private val askAll = Regex("^(?:حاله (?:ال)?(?:جهاز|نظام)|system status|diagnostics|تشخيص (?:ال)?جهاز)$")

    private fun info(t: String, c: ClockSnapshot): FastAction? {
        if (askTime.matches(t)) {
            val h12 = (c.hour % 12).let { if (it == 0) 12 else it }
            val mm = c.minute.toString().padStart(2, '0')
            return FastAction("answer", emptyMap(), "الساعة دلوقتي $h12:$mm " + (if (c.hour < 12) "صباحًا" else "مساءً"), "It's $h12:$mm " + (if (c.hour < 12) "AM" else "PM"))
        }
        if (askDate.matches(t)) {
            val wd = (c.weekday - 1).coerceIn(0, 6)
            val mo = (c.month - 1).coerceIn(0, 11)
            return FastAction("answer", emptyMap(), "النهارده ${weekdaysAr[wd]} ${c.day} ${monthsAr[mo]} ${c.year}", "Today is ${weekdaysEn[wd]}, ${monthsEn[mo]} ${c.day}, ${c.year}")
        }
        fun status(what: String) = FastAction("system_status", mapOf("what" to what), "", "")
        return when {
            askBattery.matches(t) -> status("battery")
            askRam.matches(t) -> status("ram")
            askStorage.matches(t) -> status("storage")
            askAll.matches(t) -> status("all")
            else -> null
        }
    }

    // ---------------------------------------------------------------- open an app / call someone (only short, clear requests)
    private val openRx = Regex("^(?:افتح|شغل|روح علي|open|launch|start)\\s+(.+)$")
    private val notAnApp = Regex("^(?:اغنيه|اغاني|موسيقي|فيديو|فيديوهات|قناه|مقطع|اول|اخر|song|music|video|channel|next|first|last)\\b")
    private val connectors = setOf("و", "ثم", "بعدين", "وبعدين", "وبعدها", "وكمان", "بعد", "and", "then", "after", "also")
    private val knownWaw = setOf("واتساب", "واتس", "وايز", "ويندوز", "ويكيبيديا", "واتسب")

    private fun clearName(raw: String, drop: List<String>): String? {
        var name = raw.trim()
        for (p in drop) if (name.startsWith("$p ")) name = name.removePrefix("$p ").trim()
        val tokens = name.split(" ")
        if (name.isEmpty() || tokens.size > 3) return null
        if (tokens.any { it in connectors }) return null
        if (tokens.any { it.length > 3 && it.startsWith("و") && it !in knownWaw }) return null
        return name
    }

    private fun openApp(t: String): FastAction? {
        val m = openRx.matchEntire(t) ?: return null
        val name = clearName(m.groupValues[1], listOf("تطبيق", "برنامج", "app", "the")) ?: return null
        if (notAnApp.containsMatchIn(name)) return null
        return FastAction("open_app", mapOf("app" to name), "فتحت $name", "Opening $name")
    }

    private val callRx = Regex("^(?:كلم|كلمي|call|phone|ring)\\s+(.+)$")
    private val callRx2 = Regex("^اتصل\\s+(?:ب\\s*)?(.+)$")

    private fun call(t: String): FastAction? {
        val raw = (callRx.matchEntire(t) ?: callRx2.matchEntire(t))?.groupValues?.get(1) ?: return null
        val name = clearName(raw, emptyList()) ?: return null
        return FastAction("call", mapOf("contact" to name), "بتصل بـ $name", "Calling $name")
    }
}
