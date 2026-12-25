package com.applemusicktv.lyrics.spicy.romanization

// Upstream pinyin.txt is absent from the release tree. Use Android ICU on API 29+.
object PinyinRomanizer : Romanizer {
    override val script = Script.CHINESE
    override fun isAvailable() = android.os.Build.VERSION.SDK_INT >= 29
    override fun romanize(text: String): String =
        if (android.os.Build.VERSION.SDK_INT >= 29) Icu.read(text) else text

    @androidx.annotation.RequiresApi(29)
    private object Icu {
        private val reader by lazy { android.icu.text.Transliterator.getInstance("Han-Latin") }
        @Synchronized fun read(text: String): String = reader.transliterate(text)
    }
}
