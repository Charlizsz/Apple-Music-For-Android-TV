package com.applemusicktv.data.datasource

import com.squareup.moshi.Moshi
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

/** Only counts leave the analyzer. Never retain lyrics, language strings from the server or credentials. */
internal data class ProbeCounts(
    val extended: Boolean, val documents: Int, val original: Int, val chinese: Int,
    val matched: Int, val readings: Int, val localized: Int, val invalid: Int,
) {
    val percent get() = if (original == 0) null else matched * 100 / original
}

internal class LyricProbe {
    private val adapter = Moshi.Builder().build().adapter(Any::class.java)
    private data class Line(val key: String, val begin: String, val text: String)
    private data class Doc(val lines: List<Line>, val chinese: Map<String,String>,
                           val readings: Set<String>, val zh: Boolean)
    private var baseline: List<Line> = emptyList()

    fun inspect(body: String, requestedChinese: Boolean = false): ProbeCounts {
        val data = (adapter.fromJson(body) as? Map<*, *>)?.get("data") as? List<*> ?: error("data")
        val attrs = (data.firstOrNull() as? Map<*, *>)?.get("attributes") as? Map<*, *>
        val docs = mutableListOf<Doc>()
        var invalid = 0
        fun visit(item: Any?, lang: String = "", depth: Int = 0) {
            if (depth > 8 || docs.size + invalid >= 20) return
            when (item) {
                is List<*> -> item.forEach { visit(it, lang, depth+1) }
                is Map<*, *> -> {
                    val hint = listOf("language","languageTag","locale","lang").firstNotNullOfOrNull { item[it] as? String } ?: lang
                    item.forEach { (k,v) -> visit(v, if (isZh(k.toString())) k.toString() else hint, depth+1) }
                }
                is String -> if (item.trimStart().startsWith("<")) {
                    try { docs += parse(item, lang) } catch (_: Exception) { invalid++ }
                }
            }
        }
        visit(attrs?.get("ttml"))
        visit(attrs?.get("ttmlLocalizations"))
        val extended = attrs?.containsKey("ttmlLocalizations") == true
        if (docs.isEmpty()) return ProbeCounts(extended,0,0,0,0,0,0,invalid)
        if (baseline.isEmpty() && !requestedChinese)
            baseline = docs.firstOrNull { it.lines.isNotEmpty() && !it.zh }?.lines.orEmpty()
        val base = baseline.ifEmpty { docs.firstOrNull()?.lines.orEmpty() }
        val ids = base.groupBy { it.key }.filter { it.key.isNotBlank() && it.value.size == 1 }
        val times = base.groupBy { it.begin }.filter { it.key.isNotBlank() && it.value.size == 1 }
        val matched = mutableSetOf<Line>()
        val keys = mutableSetOf<String>()
        var localized = 0
        for (doc in docs) {
            doc.chinese.forEach { (id,text) ->
                keys += id
                ids[id]?.single()?.takeIf { it.text != text }?.let { matched += it }
            }
            // A Chinese document without explicit translation metadata is only a candidate.
            if ((doc.zh || requestedChinese) && baseline.isNotEmpty()) {
                localized = maxOf(localized, doc.lines.count { l ->
                    val original = ids[l.key]?.single() ?: times[l.begin]?.single()
                    original != null && original.text != l.text && hasHan(l.text)
                })
            }
        }
        return ProbeCounts(extended, docs.size, base.size,
            keys.size, matched.size, docs.flatMap { it.readings }.distinct().size, localized, invalid)
    }

    /** Bind only explicit Chinese translations within this same timed document. */
    fun chineseByKey(xml: String): Map<String,String> {
        val doc = parse(xml, "")
        val unique = doc.lines.groupBy { it.key }.filterValues { it.size == 1 }
        return doc.chinese.filter { (key, value) ->
            key.isNotBlank() && unique[key]?.single()?.let { it.text != value } == true
        }
    }

    private fun isZh(lang: String) = lang.substringBefore('-').substringBefore('_').equals("zh",true)
    private fun hasHan(s: String) = s.any { it in '㐀'..'鿿' }
    private fun Element.attr(name: String): String {
        for (i in 0 until attributes.length) {
            val a = attributes.item(i)
            if (a.nodeName.substringAfter(':') == name) return a.nodeValue.trim()
        }
        return ""
    }

    private fun parse(xml: String, hint: String): Doc {
        require(xml.length <= 2_000_000 && !xml.contains("<!DOCTYPE", true) && !xml.contains("<!ENTITY",true))
        val builder = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }.newDocumentBuilder()
        val root = builder.parse(InputSource(StringReader(xml))).documentElement
        require(root.localName == "tt")
        val lines = mutableListOf<Line>()
        val translations = mutableMapOf<String,String>()
        val readings = mutableSetOf<String>()
        val elements = root.getElementsByTagName("*")
        for (i in 0 until elements.length) {
            val e = elements.item(i) as Element
            val name = e.localName
            if (name == "p" && e.attr("begin").isNotBlank()) {
                val content = e.textContent.trim()
                if (content.isNotBlank()) lines += Line(e.attr("key").ifEmpty { e.attr("id") }, e.attr("begin"), content)
            }
            if (name != "text" && name != "span") continue
            val role = e.attr("role").lowercase()
            if (name == "span" && role !in listOf("x-translation","x-transliteration","x-roman")) continue
            var lang = e.attr("lang")
            var id = e.attr("for")
            var reading = role == "x-transliteration" || role == "x-roman"
            var translation = role == "x-translation"
            var parent = e.parentNode as? Element
            while (parent != null && parent != root) {
                if (parent.localName == "translation") translation = true
                if (parent.localName == "transliteration") reading = true
                if (lang.isBlank()) lang = parent.attr("lang")
                if (id.isBlank() && parent.localName == "p") {
                    id = parent.attr("key")
                    if (id.isBlank()) id = parent.attr("id")
                }
                parent = parent.parentNode as? Element
            }
            val content = e.textContent.trim()
            if (content.isBlank()) continue
            id = id.removePrefix("#").ifBlank { "unlinked-$i" }
            if (reading) readings += id
            if (translation && isZh(lang) && hasHan(content)) translations[id] = content
        }
        return Doc(lines, translations, readings, isZh(root.attr("lang")) || isZh(hint))
    }
}
