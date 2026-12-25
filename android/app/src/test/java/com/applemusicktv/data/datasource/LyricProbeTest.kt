package com.applemusicktv.data.datasource

import com.squareup.moshi.Moshi
import org.junit.Assert.*
import org.junit.Test

class LyricProbeTest {
    private val adapter = Moshi.Builder().build().adapter(Any::class.java)
    private fun json(vararg attrs: Pair<String,Any>) =
        adapter.toJson(mapOf("data" to listOf(mapOf("attributes" to mapOf(*attrs)))))
    private fun doc(head: String = "", lang: String = "en", first: String = "A", second: String = "B") =
        """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:i="urn:itunes" xml:lang="$lang">
            <head><metadata>$head</metadata></head>
            <body><div><p i:key="L1" begin="0s">$first</p><p i:key="L2" begin="1s">$second</p></div></body></tt>"""

    @Test fun explicitLabelsMatchByIdNotOrder() {
        val meta = """<translations><translation xml:lang="zh-Hans-CN">
            <text for="L2">测试</text><text for="L2">测试</text><text for="L9">缺失</text>
            </translation><translation xml:lang="ja"><text for="L1">日本</text></translation></translations>
            <transliterations><transliteration xml:lang="ja-Latn"><text for="L1">a</text></transliteration></transliterations>"""
        val result = LyricProbe().inspect(json("ttml" to doc(meta)))
        assertEquals(ProbeCounts(false,1,2,2,1,1,0,0),result)
        assertEquals(50,result.percent)
        assertFalse(result.toString().contains("测试"))
    }

    @Test fun localizedDocumentOnlySuggestsTranslation() {
        val p = LyricProbe()
        p.inspect(json("ttml" to doc()))
        val changed = doc(lang="zh-Hans",first="中文",second="示例")
        val result = p.inspect(json("ttmlLocalizations" to listOf(mapOf("ttml" to changed))))
        assertTrue(result.extended)
        assertEquals(2,result.localized)
        assertEquals(0,result.matched)
        assertEquals(0,result.chinese)
    }

    @Test fun inlineTranslationAndBlankLines() {
        val xml = doc(first="""A<span role="x-translation" xml:lang="zh">示例</span>""",second="")
        val result = LyricProbe().inspect(json("ttml" to xml))
        assertEquals(1,result.original)
        assertEquals(100,result.percent)
    }

    @Test fun emptyResponseIsNotSuccessfulTranslation() {
        val r = LyricProbe().inspect("""{"data":[]}""")
        assertNull(r.percent)
        assertEquals(0,r.documents)
    }

    @Test fun duplicateKeysAreNotMatched() {
        val xml = doc("""<translation xml:lang="zh"><text for="L1">测试</text></translation>""")
            .replace("L2","L1")
        assertEquals(0,LyricProbe().inspect(json("ttml" to xml)).matched)
    }

    @Test fun rejectsDeclarationsAndUnknownDocuments() {
        val r = LyricProbe().inspect(json("ttml" to "<!DOCTYPE tt><tt/>",
            "ttmlLocalizations" to mapOf("zh" to "<other/>")))
        assertEquals(2,r.invalid)
        assertEquals(0,r.documents)
    }

    @Test fun missingLocalizedBodyDoesNotReuseOriginalCounts() {
        val p = LyricProbe()
        p.inspect(json("ttml" to doc()))
        val result = p.inspect(json("ttmlLocalizations" to emptyList<String>()))
        assertTrue(result.extended)
        assertEquals(0,result.original)
        assertNull(result.percent)
    }

    @Test fun unlabelledHanOnlyCountsAsCandidateWhenRequested() {
        val p = LyricProbe()
        p.inspect(json("ttml" to doc()))
        val body = json("ttml" to doc(first="测试"))
        assertEquals(0,p.inspect(body).localized)
        val candidate = p.inspect(body, requestedChinese = true)
        assertEquals(1,candidate.localized)
        assertEquals(0,candidate.matched)
    }

    @Test fun explicitChineseUsesUniqueIdsEvenWhenReordered() {
        val xml = doc("""<translations><translation xml:lang="zh-Hans-CN">
            <text for="L2">第二行</text><text for="L3">不存在</text><text for="L1">第一行</text>
            </translation></translations>""")
        assertEquals(mapOf("L1" to "第一行","L2" to "第二行"), LyricProbe().chineseByKey(xml))
        assertTrue(LyricProbe().chineseByKey(xml.replace("L2","L1")).isEmpty())
    }

    @Test fun nativeMappingNeverPromotesAnUnmarkedCandidate() {
        assertTrue(LyricProbe().chineseByKey(doc(lang="zh",first="原文")).isEmpty())
        assertTrue(LyricProbe().chineseByKey(doc("""<translation xml:lang="ja">
            <text for="L2">東京</text></translation>""")).isEmpty())
    }
}
