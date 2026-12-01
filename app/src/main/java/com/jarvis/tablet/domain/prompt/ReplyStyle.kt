package com.jarvis.tablet.domain.prompt

/**
 * Optional reply style. Both switches are OFF by default, so the assistant speaks exactly as it always did;
 * the owner turns them on by voice (style_set). Kept as pure text logic so it can be tested.
 */
object ReplyStyle {
    fun notes(english: Boolean, tashkeel: Boolean, concise: Boolean): String {
        val sb = StringBuilder()
        if (concise) sb.append(if (english) " Reply in short, direct, natural sentences (one or two)." else " رد بجمل قصيرة ومباشرة وطبيعية (جملة أو اتنين).")
        if (!english && tashkeel) sb.append(" اكتب الكلام العربي بالتشكيل الكامل (فتحة وضمة وكسرة وسكون وشدة وتنوين) عشان النطق يطلع صح، في حقلي reply و speak.")
        return sb.toString()
    }
}
