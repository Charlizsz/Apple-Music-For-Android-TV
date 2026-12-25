package com.applemusicktv.data.network

private val echoSuffix = Regex("""(?:\([^()]+\)|（[^（）]+）)$""")
private fun Char.isKanaOrHangul() = this in 'ぁ'..'ヿ' || this in '가'..'힣'
private fun String.isChineseLine(language: String?, hasOtherScript: Boolean): Boolean {
    val han = count { it in '㐀'..'鿿' }
    if (han == 0 || any { it.isKanaOrHangul() }) return false
    return when (language?.lowercase()?.substringBefore('-')?.substringBefore('_')) {
        "ja", "ko" -> false
        "zh", "yue", "cmn" -> true
        else -> !hasOtherScript && han * 2 >= count { it.isLetter() }
    }
}

// Resolve display text after cache lookup. Keep the original Apple payload and timing intact.
internal fun List<LyricLine>.displayTranslations(enabled: Boolean): List<LyricLine> {
    if (!enabled) return this
    val other = any { line -> line.text.any { it.isKanaOrHangul() } }
    return map { line ->
        var lead = line.appleChinese?.trim() ?: return@map line
        val bg = line.background?.text.orEmpty().trim()
        var echo = ""
        if (bg.isNotEmpty() && !echoSuffix.containsMatchIn(line.text.trim())) {
            val suffix = echoSuffix.find(lead)
            if (suffix != null && suffix.range.first > 0) {
                echo = suffix.value
                lead = lead.substring(0, suffix.range.first).trimEnd()
            }
        }
        line.copy(
            annotation = lead.takeUnless { line.text.isChineseLine(line.sourceLanguage, other) ||
                it.equals(line.text.trim(), true) }.orEmpty(),
            backgroundAnnotation = echo.takeUnless { bg.isChineseLine(line.sourceLanguage, other) ||
                it.equals(bg, true) }.orEmpty()
        )
    }
}
