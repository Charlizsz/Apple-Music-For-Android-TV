package com.applemusicktv.data.network

import org.junit.Assert.*
import org.junit.Test

class LyricDisplayTest {
    private val line = LyricLine(0, text = "Testing", background = LyricBackground(1, text = "(echo)"),
        appleChinese = "测试 (回声)")
    @Test fun separateEcho() {
        for (echo in listOf("(回声)", "（回声）")) {
            val shown = listOf(line.copy(appleChinese = "测试$echo")).displayTranslations(true).single()
            assertEquals("测试", shown.annotation)
            assertEquals(echo, shown.backgroundAnnotation)
            assertEquals(line.background, shown.background)
        }
    }
    @Test fun preserveLeadParentheses() {
        val shown = listOf(line.copy(background = null), line.copy(text = "Test (note)")).displayTranslations(true)
        shown.forEach { assertEquals(line.appleChinese, it.annotation) }
    }
    @Test fun disabled() {
        assertEquals(line, listOf(line).displayTranslations(false).single())
    }
    @Test fun traditionalAndEnglish() {
        val zh = line.copy(text = "雲朵測試", appleChinese = "云朵测试", background = null)
        val shown = listOf(zh, zh.copy(sourceLanguage = "zh-Hant-TW"), line.copy(sourceLanguage = "zh-Hant"))
            .displayTranslations(true)
        assertEquals(listOf("", "", "测试"), shown.map { it.annotation })
        assertEquals(zh.text, shown.first().text)
    }
    @Test fun japanese() {
        val ja = line.copy(text = "試験", appleChinese = "考试")
        listOf(ja, ja.copy(text = "試験です"), ja.copy(sourceLanguage = "ja")).displayTranslations(true)
            .forEach { assertEquals("考试", it.annotation) }
    }
}
