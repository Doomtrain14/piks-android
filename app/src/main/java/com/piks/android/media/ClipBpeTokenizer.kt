package com.piks.android.media

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-Kotlin OpenAI CLIP Byte-Level BPE tokenizer compatible with HuggingFace `tokenizer.json`
 * (49,408 vocab, context length 77, BOS = 49406, EOS = 49407, PAD = 0).
 */
class ClipBpeTokenizer(tokenizerFile: File) {
    private val encoder: Map<String, Long>
    private val bpeRanks: Map<String, Int>
    private val byteEncoder: Map<Int, Char> = buildByteEncoder()
    private val cache = ConcurrentHashMap<String, List<String>>()

    init {
        val root = Json.parseToJsonElement(tokenizerFile.readText(Charsets.UTF_8)).jsonObject
        val model = root["model"]?.jsonObject
            ?: throw IllegalArgumentException("Invalid tokenizer.json: missing model")
        val rawVocab = model["vocab"]?.jsonObject
            ?: throw IllegalArgumentException("Invalid tokenizer.json: missing vocab")
        val rawMerges = model["merges"]?.jsonArray
            ?: throw IllegalArgumentException("Invalid tokenizer.json: missing merges")

        val encMap = HashMap<String, Long>(rawVocab.size * 2)
        for ((k, v) in rawVocab) {
            if (v is JsonPrimitive) {
                encMap[k] = v.int.toLong()
            }
        }
        encoder = encMap

        val ranksMap = HashMap<String, Int>(rawMerges.size * 2)
        rawMerges.forEachIndexed { idx, el ->
            when (el) {
                is JsonPrimitive -> ranksMap[el.content] = idx
                is JsonArray -> if (el.size == 2) {
                    val a = (el[0] as? JsonPrimitive)?.content
                    val b = (el[1] as? JsonPrimitive)?.content
                    if (a != null && b != null) ranksMap["$a $b"] = idx
                }
                is JsonObject -> Unit
            }
        }
        bpeRanks = ranksMap
    }

    /** Returns fixed-length 77 `input_ids` and matching `attention_mask` arrays for MobileCLIP-S0. */
    fun tokenize(text: String): Pair<LongArray, LongArray> {
        val normalized = text
            .trim()
            .lowercase()
            .replace(WHITESPACE_REGEX, " ")

        val ids = LongArray(CONTEXT_LENGTH) { PAD_TOKEN_ID }
        val mask = LongArray(CONTEXT_LENGTH) { 0L }
        var pos = 0
        ids[pos] = BOS_TOKEN_ID
        mask[pos] = 1L
        pos++

        for (match in TOKEN_REGEX.findAll(normalized)) {
            if (pos >= CONTEXT_LENGTH - 1) break
            val rawWord = match.value
            val sb = StringBuilder(rawWord.length * 2)
            for (b in rawWord.toByteArray(Charsets.UTF_8)) {
                byteEncoder[b.toInt() and 0xFF]?.let { sb.append(it) }
            }
            for (piece in bpe(sb.toString())) {
                if (pos >= CONTEXT_LENGTH - 1) break
                val id = encoder[piece] ?: continue
                ids[pos] = id
                mask[pos] = 1L
                pos++
            }
        }

        ids[pos] = EOS_TOKEN_ID
        mask[pos] = 1L
        return ids to mask
    }

    private fun bpe(token: String): List<String> {
        cache[token]?.let { return it }
        if (token.isEmpty()) return emptyList()

        val word = ArrayList<String>(token.length)
        for (i in 0 until token.length - 1) {
            word.add(token[i].toString())
        }
        word.add(token[token.length - 1].toString() + "</w>")

        while (word.size > 1) {
            var bestIdx = -1
            var bestRank = Int.MAX_VALUE
            for (i in 0 until word.size - 1) {
                val rank = bpeRanks["${word[i]} ${word[i + 1]}"]
                if (rank != null && rank < bestRank) {
                    bestRank = rank
                    bestIdx = i
                }
            }
            if (bestIdx == -1) break

            val first = word[bestIdx]
            val second = word[bestIdx + 1]
            val merged = first + second
            val next = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == first && word[i + 1] == second) {
                    next.add(merged)
                    i += 2
                } else {
                    next.add(word[i])
                    i += 1
                }
            }
            word.clear()
            word.addAll(next)
        }

        val result = word.toList()
        if (cache.size > 4096) cache.clear()
        cache[token] = result
        return result
    }

    companion object {
        const val CONTEXT_LENGTH = 77
        const val BOS_TOKEN_ID = 49406L
        const val EOS_TOKEN_ID = 49407L
        const val PAD_TOKEN_ID = 0L

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val TOKEN_REGEX = Regex(
            "'s|'t|'re|'ve|'m|'ll|'d|[\\p{L}]+|[\\p{N}]|[^\\s\\p{L}\\p{N}]+",
            RegexOption.IGNORE_CASE,
        )

        private fun buildByteEncoder(): Map<Int, Char> {
            val bs = ArrayList<Int>(256)
            for (b in 33..126) bs.add(b)
            for (b in 161..172) bs.add(b)
            for (b in 174..255) bs.add(b)
            val cs = ArrayList<Int>(bs)
            var n = 0
            for (b in 0..255) {
                if (b !in bs) {
                    bs.add(b)
                    cs.add(256 + n)
                    n++
                }
            }
            val map = HashMap<Int, Char>(256)
            for (i in bs.indices) {
                map[bs[i]] = cs[i].toChar()
            }
            return map
        }
    }
}
