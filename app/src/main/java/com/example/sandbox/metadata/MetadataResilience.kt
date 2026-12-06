package com.example.sandbox.metadata

import com.example.core.model.MediaCategory
import com.example.core.model.MetadataNetworkProfile
import com.example.core.model.VideoMetadataDraft
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

enum class MetadataProviderKey(val label: String) {
    WIKIPEDIA_ES("Wikipedia ES"),
    ITUNES_ES("iTunes ES"),
    TVMAZE("TVMaze"),
    JIKAN("Jikan MAL"),
    ANILIST("AniList"),
    GEMINI("Gemini IA"),
}

data class ProviderHealthSnapshot(
    val provider: MetadataProviderKey,
    val isAvailable: Boolean,
    val cooldownRemainingSec: Long,
    val lastErrorNote: String? = null,
)

/**
 * Pure normalization, anti-injection sanitization, query variation, and fuzzy similarity scorer
 * used across free Spanish catalogs and Gemini post-validation.
 */
object MetadataTitleMatcher {

    private val bracketTagRegex = Regex("""\[[^\]]*]""")
    private val parenYearTagRegex = Regex("""\((?:19\d{2}|20\d{2})\)""")
    private val parenMiscRegex = Regex("""\([^)]*\)""")
    private val noiseTokensRegex = Regex(
        """(?i)\b(2160p|1080p|720p|480p|360p|4k|uhd|fhd|hd|hdr10\+?|hdr|dolby|atmos|dts|aac|ac3|eac3|flac|x265|x264|h265|h264|hevc|av1|10bit|8bit|webrip|web-dl|webdl|bluray|bdrip|brrip|dvdrip|hdrip|remux|repack|proper|extended|uncut|dual|multi|latino|lat|castellano|espa[ñn]ol|esp|sub|subtitulado|vose|subsplease|erai-raws|horriblesubs|yify|rarbg)\b""",
    )
    private val seasonEpStripRegex = Regex(
        """(?i)\b(s\d{1,2}\s?[ex]\d{1,3}|\d{1,2}x\d{2,3}|ep?\.?\s?\d{1,3}|episodio\s?\d{1,3}|cap[íi]?tulo\s?\d{1,3}|temporada\s?\d{1,2}|season\s?\d{1,2})\b.*""",
    )
    private val trailingDashNumberRegex = Regex("""\s+[-–—]\s*\d{1,4}(?:\s|$).*""")

    fun normalizeForComparison(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""[^\p{Alnum}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun cleanSearchTitle(raw: String): String {
        val withoutExt = raw.substringBeforeLast('.')
        var work = withoutExt
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(bracketTagRegex, " ")
            .replace(parenYearTagRegex, " ")
            .replace(parenMiscRegex, " ")
            .replace(seasonEpStripRegex, "")
            .replace(trailingDashNumberRegex, "")
            .replace(noiseTokensRegex, " ")
            .replace(Regex("""[-–—:|/]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        // Strip leading track numbers like "01 - Title"
        work = work.replace(Regex("""^\d{1,2}\s*[-–.]\s*"""), "").trim()
        return work
    }

    fun buildQueryVariants(cleanQuery: String): List<String> {
        val base = cleanQuery.trim()
        if (base.isBlank()) return emptyList()
        val variants = linkedSetOf(base)
        // Drop subtitle after ":" or " - "
        base.substringBefore(':').trim().takeIf { it.length >= 3 }?.let { variants.add(it) }
        base.substringBefore(" - ").trim().takeIf { it.length >= 3 }?.let { variants.add(it) }
        // Drop trailing Part/Season roman numerals if query is long
        val noTrailingNumeral = base.replace(Regex("""(?i)\s+(?:part|parte|vol|ii|iii|iv|\d)$"""), "").trim()
        if (noTrailingNumeral.length >= 3) variants.add(noTrailingNumeral)
        return variants.toList()
    }

    fun scoreCandidate(
        query: String,
        candidateTitles: List<String>,
        queryYear: Int? = null,
        candidateYear: Int? = null,
    ): Float {
        val normQ = normalizeForComparison(query)
        if (normQ.isBlank()) return 0f
        val qTokens = normQ.split(' ').filter { it.length >= 2 || it.all(Char::isDigit) }.toSet()

        var bestTitleScore = 0f
        for (rawCandidate in candidateTitles) {
            val normC = normalizeForComparison(rawCandidate)
            if (normC.isBlank()) continue
            if (normQ == normC) {
                bestTitleScore = 1.0f
                break
            }

            val editScore = normalizedLevenshtein(normQ, normC)
            val cTokens = normC.split(' ').filter { it.length >= 2 || it.all(Char::isDigit) }.toSet()
            val tokenOverlap = if (qTokens.isEmpty() || cTokens.isEmpty()) {
                0f
            } else {
                val intersection = qTokens.intersect(cTokens).size.toFloat()
                val union = qTokens.union(cTokens).size.toFloat()
                if (union > 0f) intersection / union else 0f
            }

            val prefixBonus = when {
                normC.startsWith(normQ) || normQ.startsWith(normC) -> 0.12f
                normC.contains(normQ) || normQ.contains(normC) -> 0.06f
                else -> 0f
            }

            val combined = ((editScore * 0.56f) + (tokenOverlap * 0.44f) + prefixBonus).coerceIn(0f, 0.99f)
            if (combined > bestTitleScore) bestTitleScore = combined
        }

        if (bestTitleScore <= 0f) return 0f

        val yearAdjustment = when {
            queryYear == null || candidateYear == null -> 0f
            queryYear == candidateYear -> 0.08f
            kotlin.math.abs(queryYear - candidateYear) == 1 -> 0.03f
            kotlin.math.abs(queryYear - candidateYear) >= 4 -> -0.18f
            else -> -0.05f
        }

        return (bestTitleScore + yearAdjustment).coerceIn(0f, 1f)
    }

    fun sanitizeForPrompt(raw: String, maxLength: Int): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("""[\u0000-\u001F\u007F]"""), " ")
            .replace("```", "")
            .replace(Regex("""(?i)(ignore\s+previous|system\s+prompt|developer\s+instruction)"""), "[texto]")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(maxLength)
    }

    private fun normalizedLevenshtein(a: String, b: String): Float {
        if (a == b) return 1f
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1f
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return (1f - (prev[b.length].toFloat() / maxLen.toFloat())).coerceIn(0f, 1f)
    }
}

/**
 * Per-provider circuit breaker protecting free endpoints and Gemini from rate-limit storms (429),
 * upstream outages (5xx), and invalid API keys (401/403).
 */
class SourceCircuitBreaker(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class CircuitState(
        val openUntilMs: Long = 0L,
        val consecutiveFailures: Int = 0,
        val lastErrorNote: String? = null,
    )

    private val states = ConcurrentHashMap<MetadataProviderKey, CircuitState>()

    fun isAvailable(provider: MetadataProviderKey): Boolean {
        val current = states[provider] ?: return true
        return clockMs() >= current.openUntilMs
    }

    fun recordSuccess(provider: MetadataProviderKey) {
        states.remove(provider)
    }

    fun recordFailure(
        provider: MetadataProviderKey,
        httpCode: Int?,
        retryAfterSec: Long? = null,
        profile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
        note: String? = null,
    ) {
        val now = clockMs()
        val prev = states[provider]
        val failures = (prev?.consecutiveFailures ?: 0) + 1
        val cooldownMs = when {
            httpCode == 401 || httpCode == 403 -> 300_000L // Invalid key: 5 min guard until edited
            httpCode == 429 -> {
                val retryMs = (retryAfterSec ?: profile.rateLimitCooldownSec.toLong()) * 1000L
                retryMs.coerceIn(15_000L, 600_000L)
            }
            httpCode != null && httpCode >= 500 -> (profile.rateLimitCooldownSec * 1000L / 2L).coerceAtLeast(15_000L)
            failures >= 3 -> (profile.rateLimitCooldownSec * 1000L).coerceAtLeast(20_000L)
            else -> 0L
        }
        val cleanNote = note ?: when (httpCode) {
            429 -> "Límite temporal (HTTP 429)"
            401, 403 -> "Clave sin permiso (HTTP $httpCode)"
            in 500..599 -> "Servidor ocupado (HTTP $httpCode)"
            else -> "Error de red"
        }
        states[provider] = CircuitState(
            openUntilMs = if (cooldownMs > 0L) now + cooldownMs else (prev?.openUntilMs ?: 0L),
            consecutiveFailures = failures,
            lastErrorNote = cleanNote,
        )
    }

    fun reset(provider: MetadataProviderKey? = null) {
        if (provider == null) {
            states.clear()
        } else {
            states.remove(provider)
        }
    }

    fun snapshots(): List<ProviderHealthSnapshot> {
        val now = clockMs()
        return MetadataProviderKey.entries.map { key ->
            val st = states[key]
            val remainingMs = ((st?.openUntilMs ?: 0L) - now).coerceAtLeast(0L)
            ProviderHealthSnapshot(
                provider = key,
                isAvailable = remainingMs == 0L,
                cooldownRemainingSec = (remainingMs + 999L) / 1000L,
                lastErrorNote = if (remainingMs > 0L) st?.lastErrorNote else null,
            )
        }
    }
}

/**
 * Bounded LRU-style cache avoiding redundant HTTP lookups across episodes of the same series/anime.
 */
class MetadataQueryCache(
    private val maxEntries: Int = 120,
    private val ttlMs: Long = 30 * 60 * 1000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class CacheSlot(
        val draft: VideoMetadataDraft,
        val storedAtMs: Long,
    )

    private val map = object : LinkedHashMap<String, CacheSlot>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheSlot>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(
        query: String,
        category: MediaCategory,
        languageKey: String,
        videoUri: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
    ): VideoMetadataDraft? {
        val key = buildKey(query, category, languageKey, season, episode)
        val slot = map[key] ?: return null
        if (clockMs() - slot.storedAtMs > ttlMs) {
            map.remove(key)
            return null
        }
        return slot.draft.copy(
            videoUri = videoUri,
            customFileName = originalFileName,
        )
    }

    @Synchronized
    fun put(
        query: String,
        category: MediaCategory,
        languageKey: String,
        season: Int?,
        episode: Int?,
        draft: VideoMetadataDraft,
    ) {
        val key = buildKey(query, category, languageKey, season, episode)
        map[key] = CacheSlot(draft = draft, storedAtMs = clockMs())
    }

    @Synchronized
    fun size(): Int = map.size

    @Synchronized
    fun clear() {
        map.clear()
    }

    private fun buildKey(
        query: String,
        category: MediaCategory,
        languageKey: String,
        season: Int?,
        episode: Int?,
    ): String {
        val norm = MetadataTitleMatcher.normalizeForComparison(query)
        return "${category.name}|$languageKey|$norm|s${season ?: -1}|e${episode ?: -1}"
    }
}
