package com.applemusicktv.data.datasource

import android.util.Log
import com.applemusicktv.data.network.LyricBackground
import com.applemusicktv.data.network.LyricLine
import com.applemusicktv.data.network.LyricWord
import com.applemusicktv.media.AppleDirectClient
import com.applemusicktv.media.awaitTextResponse
import kotlinx.coroutines.CancellationException
import com.applemusicktv.data.MutPreferences
import com.applemusicktv.data.network.DirectAppleApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import javax.inject.Named

@Singleton
class DirectLyricsSource @Inject constructor(
    private val appleClient: AppleDirectClient,
    private val mutPrefs: MutPreferences,
    @Named("direct") private val httpClient: OkHttpClient,
) {

    // Third-party lyrics must never share Apple credentials or the Apple interceptor.
    private val publicHttp = OkHttpClient()
    private val translations = android.util.LruCache<String, String>(2000)

    suspend fun translate(lines: List<String>, to: String): List<String> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, String>()
        val missing = lines.distinct().filter { it.isNotBlank() }.filter { line ->
            val hit = translations.get("$to\n$line")
            if (hit != null) result[line] = hit
            hit == null
        }
        // Limit encoded URL length and discard malformed batches instead of shifting timestamps.
        for (batch in missing.chunked(10)) {
            val joined = batch.joinToString("\n␞\n")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=" +
                java.net.URLEncoder.encode(to, "UTF-8") + "&dt=t&q=" + java.net.URLEncoder.encode(joined, "UTF-8")
            try {
                val response = publicHttp.newCall(Request.Builder().url(url).build()).awaitTextResponse()
                if (response.code != 200) break
                val chunks = JSONArray(response.body).getJSONArray(0)
                val parts = buildString {
                    for (i in 0 until chunks.length()) append(chunks.getJSONArray(i).optString(0, ""))
                }.split("␞").map { it.trim() }
                if (parts.size != batch.size) continue
                batch.zip(parts).forEach { (original, translated) ->
                    if (translated.isNotBlank()) {
                        translations.put("$to\n$original", translated)
                        result[original] = translated
                    }
                }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { break }
        }
        if (result.isEmpty()) emptyList() else lines.map { result[it].orEmpty() }
    }

    // Prefetched / previously-resolved lyrics, keyed by songId. Lets the N+1
    // prefetch warm the next song's lyrics so they appear instantly on switch.
    // Each entry carries the fetch time and expires after 24h so stale lyrics
    // (corrections, re-syncs) get re-pulled.
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<LyricLine>>>()
    private val cacheTtlMs = 24L * 60 * 60 * 1000
    private fun cached(songId: String): List<LyricLine>? {
        val (ts, lines) = cache[songId] ?: return null
        if (System.currentTimeMillis() - ts > cacheTtlMs) { cache.remove(songId); return null }
        return lines
    }
    private fun store(songId: String, lines: List<LyricLine>) { cache[songId] = System.currentTimeMillis() to lines }

    suspend fun getLyrics(
        songId: String,
        storefront: String,
        title: String = "",
        artist: String = "",
        durationSec: Long = 0,
    ): List<LyricLine> = withContext(Dispatchers.IO) {
        val cacheKey = "${mutPrefs.accountGeneration}:$storefront:$songId"
        cached(cacheKey)?.let { return@withContext it }
        if (!mutPrefs.hasMUT() || appleClient.getBearer().isEmpty()) return@withContext emptyList()

        // 1. Try Apple TTML (syllable-lyrics then lyrics)
        val isLibrary = songId.startsWith("i.")
        val sf = storefront.ifEmpty { "us" }

        // Apple's lyrics relationships live ONLY on the CATALOG song. A library id (i.*) 400s
        // ("No relationship found matching 'syllable-lyrics'") on both the library endpoint and
        // the catalog endpoint (the i.* id isn't a catalog id), so word-sync silently died and we
        // always fell to lrclib. Resolve i.* → catalog id first, exactly like the proxy does.
        val catalogId = if (isLibrary) resolveCatalogId(songId) else songId

        val ttmlLines = if (catalogId.isNotEmpty()) tryAppleTtml(catalogId, sf) else emptyList()
        if (ttmlLines.isNotEmpty()) return@withContext ttmlLines.also { store(cacheKey, it) }

        // 2. lrclib fallback
        if (title.isNotEmpty() && artist.isNotEmpty()) {
            val lrc = tryLrclib(title, artist, durationSec)
            if (lrc.isNotEmpty()) return@withContext lrc.also { store(cacheKey, it) }
        }

        emptyList()
    }

    /** User-initiated, Apple-only checks. No response text goes to UI, logs or disk. */
    internal suspend fun probeLyrics(songId: String, storefront: String,
                                     report: (String) -> Unit) = withContext(Dispatchers.IO) {
        if (mutPrefs.getMUT().isBlank()) {
            report("请先完成 Apple Music 授权")
            return@withContext
        }
        if (!songId.matches(Regex("""(?:i[.][a-zA-Z0-9_-]+|[0-9]+)"""))) {
            report("请选择普通曲库歌曲")
            return@withContext
        }
        val id = if (songId.startsWith("i.")) resolveCatalogId(songId) else songId
        if (!id.matches(Regex("[0-9]+"))) {
            report("未找到目录歌曲，请从搜索结果播放")
            return@withContext
        }
        val sf = storefront.lowercase().takeIf { it.matches(Regex("[a-z]{2}")) } ?: "us"
        val base = "https://amp-api-edge.music.apple.com/v1/catalog/$sf/songs/$id"
        val client = httpClient.newBuilder().followRedirects(false).retryOnConnectionFailure(false).build()
        val rows = mutableListOf<String>()
        val variants = listOf("原始" to "", "扩展" to "?extend=ttmlLocalizations",
            "中文" to "?l=zh-Hans-CN", "同时" to "?extend=ttmlLocalizations&l=zh-Hans-CN")
        for ((label, suffix) in listOf("逐字" to "syllable-lyrics", "逐行" to "lyrics")) {
            val analyzer = LyricProbe()
            for ((mode, query) in variants) {
                val name = "$label · $mode"
                report((rows + "$name|…").joinToString("\n"))
                val request = Request.Builder().url("$base/$suffix$query").apply {
                    if ("l=zh" in query) header("Accept-Language", "zh-Hans-CN")
                }.build()
                val response = try {
                    kotlinx.coroutines.withTimeoutOrNull(8000L) { client.newCall(request).awaitTextResponse() }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                val result = when {
                    response == null -> "网络异常或超时"
                    response.code != 200 -> "HTTP ${response.code}"
                    else -> try {
                        val c = analyzer.inspect(response.body, requestedChinese = "l=zh" in query)
                        val field = if (c.extended) "有" else "无"
                        val rate = c.percent?.let { "$it%" } ?: "—"
                        "200|$field / ${c.documents}|${c.original}|${c.chinese}|${c.matched} ($rate)|${c.localized}|${c.readings}" +
                            if (c.invalid > 0) " ⚠" else ""
                    } catch (_: Exception) { "200    响应格式未识别" }
                }
                rows += "$name|$result"
                if (response == null || response.code in listOf(401,403,429)) {
                    report(rows.joinToString("\n") + "\n已停止，请检查网络或授权。若为 429，请稍后再试。")
                    return@withContext
                }
                kotlinx.coroutines.delay(250)
            }
        }
        report(rows.joinToString("\n"))
    }

    /** Library song (i.*) → its catalog song id via the catalog relationship. "" if none. */
    private suspend fun resolveCatalogId(libraryId: String): String {
        return try {
            val url = "https://amp-api-edge.music.apple.com/v1/me/library/songs/$libraryId?include=catalog"
            val resp = httpClient.newCall(Request.Builder().url(url).build()).awaitTextResponse()
            val body = resp.body
            val id = JSONObject(body).optJSONArray("data")
                ?.optJSONObject(0)?.optJSONObject("relationships")
                ?.optJSONObject("catalog")?.optJSONArray("data")
                ?.optJSONObject(0)?.optString("id") ?: ""
            Log.i("DirectLyrics", "resolveCatalogId $libraryId → '$id' (http=${resp.code})")
            id
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Log.i("DirectLyrics", "resolveCatalogId $libraryId failed: ${e.message}")
            ""
        }
    }

    private suspend fun tryAppleTtml(songId: String, sf: String): List<LyricLine> {
        val base = "https://amp-api-edge.music.apple.com/v1/catalog/$sf/songs/$songId"
        for (suffix in listOf("syllable-lyrics", "lyrics")) {
            // The localized response includes the timed original. Some storefronts or
            // tracks only support the plain relationship, so retain that fallback.
            for (query in listOf("?extend=ttmlLocalizations&l=zh-Hans-CN", "")) {
                try {
                    val req = Request.Builder().url("$base/$suffix$query").build()
                    val resp = httpClient.newCall(req).awaitTextResponse()
                    if (resp.code in listOf(401, 403, 429)) return emptyList()
                    if (resp.code != 200) continue
                    val attrs = JSONObject(resp.body).optJSONArray("data")
                        ?.optJSONObject(0)?.optJSONObject("attributes") ?: continue
                    for (field in listOf("ttmlLocalizations", "ttml")) {
                        val xml = attrs.opt(field) as? String ?: continue
                        if (xml.isBlank()) continue
                        val lines = parseTtml(xml)
                        if (lines.isNotEmpty()) {
                            if (com.applemusicktv.BuildConfig.DEBUG) Log.i("DirectLyrics",
                                "Apple sf=$sf $suffix $field rows=${lines.size} zh=${lines.count { it.appleChinese != null }}")
                            return lines
                        }
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
        }
        return emptyList()
    }

    internal suspend fun tryLrclib(title: String, artist: String, durationSec: Long): List<LyricLine> {
        val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
        // 1. exact /api/get with duration, 2. /api/get without duration (dur mismatch 404s)
        val getUrls = buildList {
            if (durationSec > 0)
                add("https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}&duration=$durationSec")
            add("https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}")
        }
        for (url in getUrls) {
            try {
                val resp = publicHttp.newCall(
                    Request.Builder().url(url).addHeader("User-Agent", "AppleMusicTV (github.com/applemusicktv)").build()
                ).awaitTextResponse()
                val body = resp.body
                if (resp.code != 200) { Log.i("DirectLyrics", "lrclib get http=${resp.code}"); continue }
                val synced = JSONObject(body).optString("syncedLyrics").takeIf { it.isNotBlank() }
                Log.i("DirectLyrics", "lrclib get http=${resp.code} synced=${synced != null} title='$title'")
                if (synced != null) return parseLrc(synced)
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
        // 3. fuzzy /api/search — pick first hit with synced lyrics
        try {
            val resp = publicHttp.newCall(
                Request.Builder()
                    .url("https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(artist)}")
                    .addHeader("User-Agent", "AppleMusicTV (github.com/applemusicktv)").build()
            ).awaitTextResponse()
            val body = resp.body
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val synced = arr.optJSONObject(i)?.optString("syncedLyrics")?.takeIf { it.isNotBlank() } ?: continue
                Log.i("DirectLyrics", "lrclib search hit=$i title='$title'")
                return parseLrc(synced)
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return emptyList()
    }

    // ── TTML parser ───────────────────────────────────────────────────────

    private data class Node(val tag: String, val attrs: String, val children: MutableList<Any> = mutableListOf())

    private fun parseTtml(ttml: String): List<LyricLine> {
        val tree = buildTree(tokenize(ttml))
        val translated = if ("translation" in ttml)
            runCatching { LyricProbe().chineseByKey(ttml) }.getOrDefault(emptyMap()) else emptyMap()
        val pNodes = findAll(tree, "p")
        val lines = mutableListOf<LyricLine>()
        for (p in pNodes) {
            val begin = attr(p.attrs, "begin") ?: continue
            val startMs = parseTime(begin)
            val endMs = attr(p.attrs, "end")?.let { parseTime(it) } ?: (startMs + 5000)
            val words = mutableListOf<LyricWord>()
            var background: LyricBackground? = null
            for (span in childSpans(p)) {
                if (isBgSpan(span.attrs)) {
                    val bgWords = childSpans(span).mapNotNull { spanToWord(it) }.toMutableList()
                    if (bgWords.isEmpty()) spanToWord(span)?.let { bgWords.add(it) }
                    if (bgWords.isNotEmpty()) {
                        val bgBegin = attr(span.attrs, "begin")?.let { parseTime(it) } ?: bgWords.first().startMs
                        val bgEnd = attr(span.attrs, "end")?.let { parseTime(it) } ?: bgWords.last().endMs
                        background = LyricBackground(bgBegin, bgEnd, paragraphText(span).replace(Regex("\\s+"), " ").trim(), bgWords)
                    }
                } else {
                    // Word-timed TTML nests differently per song: sometimes each word is a
                    // direct <span> under <p>, sometimes they're wrapped in a line-level
                    // <span>. Recurse to the LEAF timed spans so we always get per-word
                    // timing instead of collapsing the whole line into one "word".
                    val leaves = mutableListOf<Node>()
                    collectLeafSpans(span, leaves)
                    if (leaves.isEmpty()) spanToWord(span)?.let { words.add(it) }
                    else leaves.forEach { s -> spanToWord(s)?.let { words.add(it) } }
                }
            }
            // Timing spans can be syllables ("ma" + "ture"), not complete words.
            // Keep the original paragraph spacing instead of inserting a space per timestamp.
            val text = paragraphText(p, omitBackground = true).replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) continue
            val id = attr(p.attrs, "key") ?: attr(p.attrs, "id")
            lines.add(LyricLine(startMs, endMs, text, words, background, appleChinese = translated[id]))
        }
        return lines
    }

    private fun tokenize(xml: String): List<Any> {
        val tokens = mutableListOf<Any>()
        val re = Regex("""<(/?)([a-zA-Z0-9:_\-]+)([^<>]*?)(/?)\s*>|([^<]+)""")
        for (m in re.findAll(xml)) {
            val (closing, tag, attrs, selfClose, text) = m.destructured
            when {
                text.isNotEmpty() -> tokens.add(text)
                closing == "/" -> tokens.add(Triple("close", tag, ""))
                else -> tokens.add(Triple(if (selfClose == "/" || attrs.trimEnd().endsWith("/")) "self" else "open", tag, attrs))
            }
        }
        return tokens
    }

    private fun buildTree(tokens: List<Any>): Node {
        val root = Node("root", "")
        val stack = ArrayDeque<Node>().also { it.addLast(root) }
        for (t in tokens) {
            val top = stack.last()
            when (t) {
                is String -> top.children.add(t)
                is Triple<*, *, *> -> {
                    val (type, tag, attrs) = t as Triple<String, String, String>
                    when (type) {
                        "open" -> { val n = Node(tag, attrs); top.children.add(n); stack.addLast(n) }
                        "self" -> top.children.add(Node(tag, attrs))
                        "close" -> { val i = stack.indexOfLast { it.tag == tag }; if (i > 0) repeat(stack.size - i) { stack.removeLast() } }
                    }
                }
            }
        }
        return root
    }

    private fun findAll(node: Node, tag: String, out: MutableList<Node> = mutableListOf()): List<Node> {
        for (c in node.children) { if (c is Node) { if (c.tag == tag) out.add(c); findAll(c, tag, out) } }
        return out
    }

    private fun attr(attrs: String, name: String) =
        Regex("""(?:^|[\s:])$name="([^"]+)"""").find(attrs)?.groupValues?.get(1)

    private fun paragraphText(node: Node, omitBackground: Boolean = false): String =
        node.children.joinToString("") { child ->
            when (child) {
                is String -> child
                is Node -> if (omitBackground && isBgSpan(child.attrs)) "" else paragraphText(child, omitBackground)
                else -> ""
            }
        }

    private fun flatText(node: Node): String =
        node.children.joinToString("") { if (it is String) it else flatText(it as Node) }.trim()

    private fun childSpans(node: Node) =
        node.children.filterIsInstance<Node>().filter { it.tag == "span" || it.tag.endsWith(":span") }

    // Descend to the innermost timed spans (one per word). A span with no child spans is a
    // leaf word; otherwise recurse into its children.
    private fun collectLeafSpans(node: Node, out: MutableList<Node>) {
        for (span in childSpans(node)) {
            val inner = childSpans(span)
            if (inner.isEmpty()) out.add(span) else collectLeafSpans(span, out)
        }
    }

    private fun isBgSpan(attrs: String) =
        attrs.contains("""ttm:role="x-bg"""") || attrs.contains("""role="x-bg"""")

    private fun spanToWord(span: Node): LyricWord? {
        val begin = attr(span.attrs, "begin") ?: return null
        val text = flatText(span).trim()
        if (text.isEmpty()) return null
        val end = attr(span.attrs, "end")?.let { parseTime(it) } ?: (parseTime(begin) + 500)
        return LyricWord(parseTime(begin), end, text)
    }

    private fun parseTime(t: String): Long {
        val clean = t.trimEnd('s')
        val parts = clean.split(":").map { it.toDoubleOrNull() ?: 0.0 }
        return when (parts.size) {
            3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000).toLong()
            2 -> ((parts[0] * 60 + parts[1]) * 1000).toLong()
            else -> (parts[0] * 1000).toLong()
        }
    }

    // ── LRC parser ────────────────────────────────────────────────────────

    private fun parseLrc(lrc: String): List<LyricLine> {
        val tagRe = Regex("""\[(\d{1,2}):(\d{2})(?:[.:]([\d]{1,3}))?\]""")
        val out = mutableListOf<Pair<Long, String>>()
        for (raw in lrc.lines()) {
            val text = raw.replace(tagRe, "").trim()
            if (text.isEmpty()) continue
            for (m in tagRe.findAll(raw)) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                out.add((min * 60000 + sec * 1000 + frac) to text)
            }
        }
        out.sortBy { it.first }
        return out.mapIndexed { i, (startMs, text) ->
            val endMs = if (i + 1 < out.size) out[i + 1].first else startMs + 5000
            LyricLine(startMs, endMs, text, emptyList(), null)
        }
    }
}
