package com.jarvis.tablet.domain.voice

class VoiceInfo(val name: String, val language: String, val country: String, val quality: Int, val needsNetwork: Boolean)

/**
 * Chooses the phone's own voice for the built-in speech: offline only, in the right language, highest quality.
 * English prefers British (the JARVIS accent) and then American; Arabic prefers Egyptian and then Saudi.
 */
object VoicePick {
    fun choose(voices: List<VoiceInfo>, arabic: Boolean): VoiceInfo? {
        val language = if (arabic) "ar" else "en"
        val pool = voices.filter { !it.needsNetwork && it.language.equals(language, ignoreCase = true) }
        if (pool.isEmpty()) return null
        val preferred = if (arabic) listOf("EG", "SA") else listOf("GB", "US")
        for (country in preferred) {
            val match = pool.filter { it.country.equals(country, ignoreCase = true) }
            if (match.isNotEmpty()) return match.maxByOrNull { it.quality }
        }
        return pool.maxByOrNull { it.quality }
    }
}
