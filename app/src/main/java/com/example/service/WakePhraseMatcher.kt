package com.example.service

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin wake phrase matcher, adaptive Voice Activity Detector (VAD),
 * WAV encoder, and lightweight MFCC-band DTW voiceprint matcher for "HELLO JARVIS".
 */
object WakePhraseMatcher {

    private val acceptedNormalizedPhrases = setOf(
        "hello jarvis",
        "halo jarvis",
        "helo jarvis",
        "hellow jarvis",
        "hello jarvish",
        "hello jarvice",
        "hello jarviz",
        "hey jarvis",
        "hi jarvis",
        "हेलो जार्विस",
        "हे जार्विस",
        "হ্যালো জার্ভিস",
        "হ্যালো জারভিস",
        "হেই জার্ভিস"
    )

    fun isHelloJarvisPhrase(transcript: String): Boolean {
        val cleaned = transcript
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{M}\\p{Nd}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return false
        if (acceptedNormalizedPhrases.any { cleaned.contains(it) }) return true

        val tokens = cleaned.split(' ')
        for (i in tokens.indices) {
            if (tokens[i] in setOf("hello", "helo", "halo", "hellow", "hey", "hi", "हेलो", "हे", "হ্যালো", "হেই")) {
                val windowEnd = min(tokens.lastIndex, i + 2)
                for (j in (i + 1)..windowEnd) {
                    if (tokens[j] in setOf(
                            "jarvis", "jarvish", "jarvice", "jarviz", "jarves",
                            "जार्विस", "জার্ভিস", "জারভিস"
                        )
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    fun pcm16ToWav(pcmSamples: ShortArray, sampleRate: Int = 16_000): ByteArray {
        val dataSize = pcmSamples.size * 2
        val totalSize = 44 + dataSize
        val out = ByteArrayOutputStream(totalSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        out.write(header.array())
        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcmSamples) {
            pcmBytes.putShort(s)
        }
        out.write(pcmBytes.array())
        return out.toByteArray()
    }

    fun computeRmsAndZcr(frame: ShortArray, length: Int): Pair<Float, Float> {
        if (length <= 0) return 0f to 0f
        var sumSq = 0.0
        var zeroCrossings = 0
        var prevPositive = frame[0] >= 0
        for (i in 0 until length) {
            val s = frame[i].toDouble()
            sumSq += s * s
            val curPositive = frame[i] >= 0
            if (curPositive != prevPositive) {
                zeroCrossings++
                prevPositive = curPositive
            }
        }
        val rms = sqrt(sumSq / length).toFloat()
        val zcr = zeroCrossings.toFloat() / length.toFloat()
        return rms to zcr
    }

    fun extractSpectralFeatures(samples: ShortArray, sampleRate: Int = 16_000): List<FloatArray> {
        if (samples.size < 800) return emptyList()
        val winSize = (sampleRate * 0.025f).toInt()
        val step = (sampleRate * 0.015f).toInt()
        val bands = 8
        val frames = mutableListOf<FloatArray>()

        val binFreqs = intArrayOf(250, 450, 750, 1150, 1650, 2250, 2950, 3800)
        var pos = 0
        while (pos + winSize <= samples.size) {
            val feat = FloatArray(bands)
            var frameEnergy = 0f
            for (b in 0 until bands) {
                val freq = binFreqs[b].toDouble()
                val omega = 2.0 * PI * freq / sampleRate
                val coeff = 2.0 * cos(omega)
                var q0: Double
                var q1 = 0.0
                var q2 = 0.0
                for (i in 0 until winSize) {
                    val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))
                    val sample = samples[pos + i].toDouble() * hann
                    q0 = coeff * q1 - q2 + sample
                    q2 = q1
                    q1 = q0
                }
                val power = max(1e-6, q1 * q1 + q2 * q2 - q1 * q2 * coeff)
                val logE = ln(1.0 + power).toFloat()
                feat[b] = logE
                frameEnergy += logE
            }
            val mean = frameEnergy / bands
            for (b in 0 until bands) {
                feat[b] = feat[b] - mean
            }
            frames.add(feat)
            pos += step
        }
        return frames
    }

    fun dtwDistance(seqA: List<FloatArray>, seqB: List<FloatArray>): Float {
        if (seqA.isEmpty() || seqB.isEmpty()) return Float.MAX_VALUE
        val lenRatio = max(seqA.size, seqB.size).toFloat() / min(seqA.size, seqB.size).toFloat()
        if (lenRatio > 1.85f) return Float.MAX_VALUE

        val n = seqA.size
        val m = seqB.size
        val dp = Array(n + 1) { FloatArray(m + 1) { Float.MAX_VALUE } }
        dp[0][0] = 0f
        for (i in 1..n) {
            val a = seqA[i - 1]
            for (j in 1..m) {
                val b = seqB[j - 1]
                var dist = 0f
                for (k in a.indices) {
                    val d = a[k] - b[k]
                    dist += d * d
                }
                val cost = sqrt(dist)
                val prev = min(dp[i - 1][j], min(dp[i][j - 1], dp[i - 1][j - 1]))
                dp[i][j] = cost + prev
            }
        }
        return dp[n][m] / (n + m).toFloat()
    }
}

class AdaptiveVadGate(
    private val sampleRate: Int = 16_000,
    private val preRollMs: Int = 450,
    private val maxUtteranceMs: Int = 2500,
    private val minUtteranceMs: Int = 420,
    private val silenceHangoverMs: Int = 260
) {
    private val ringCapacity = (sampleRate * preRollMs) / 1000
    private val ringBuffer = ShortArray(ringCapacity)
    private var ringWritePos = 0
    private var ringFilled = false

    private var ambientRms = 140f
    private var inSpeech = false
    private var speechBuffer = mutableListOf<Short>()
    private var silenceSamples = 0
    private val maxSamples = (sampleRate * maxUtteranceMs) / 1000
    private val minSamples = (sampleRate * minUtteranceMs) / 1000
    private val hangoverSamples = (sampleRate * silenceHangoverMs) / 1000

    fun reset() {
        inSpeech = false
        speechBuffer.clear()
        silenceSamples = 0
        ringWritePos = 0
        ringFilled = false
    }

    fun feed(frame: ShortArray, length: Int): ShortArray? {
        if (length <= 0) return null
        val (rms, zcr) = WakePhraseMatcher.computeRmsAndZcr(frame, length)
        val speechThreshold = max(340f, ambientRms * 2.7f)
        val isVocalZcr = zcr in 0.016f..0.36f
        val isVoiceActive = rms >= speechThreshold && isVocalZcr

        if (!inSpeech) {
            if (rms < speechThreshold * 0.85f) {
                ambientRms = (ambientRms * 0.96f + rms * 0.04f).coerceIn(60f, 1200f)
            }
            appendToRing(frame, length)
            if (isVoiceActive) {
                inSpeech = true
                silenceSamples = 0
                speechBuffer = mutableListOf()
                drainRingInto(speechBuffer)
                for (i in 0 until length) speechBuffer.add(frame[i])
            }
            return null
        }

        for (i in 0 until length) {
            if (speechBuffer.size < maxSamples) {
                speechBuffer.add(frame[i])
            }
        }

        if (isVoiceActive) {
            silenceSamples = 0
        } else {
            silenceSamples += length
        }

        if (silenceSamples >= hangoverSamples || speechBuffer.size >= maxSamples) {
            val captured = if (speechBuffer.size >= minSamples) {
                speechBuffer.toShortArray()
            } else null
            inSpeech = false
            speechBuffer.clear()
            silenceSamples = 0
            return captured
        }
        return null
    }

    private fun appendToRing(frame: ShortArray, length: Int) {
        for (i in 0 until length) {
            ringBuffer[ringWritePos] = frame[i]
            ringWritePos = (ringWritePos + 1) % ringCapacity
            if (ringWritePos == 0) ringFilled = true
        }
    }

    private fun drainRingInto(out: MutableList<Short>) {
        if (!ringFilled) {
            for (i in 0 until ringWritePos) out.add(ringBuffer[i])
        } else {
            for (i in ringWritePos until ringCapacity) out.add(ringBuffer[i])
            for (i in 0 until ringWritePos) out.add(ringBuffer[i])
        }
    }
}

class VoiceprintStore(private val file: File) {

    fun hasEnrolledTemplates(): Boolean = loadTemplates().isNotEmpty()

    fun templateCount(): Int = loadTemplates().size

    fun saveTemplates(templates: List<List<FloatArray>>) {
        val serialized = templates.joinToString("\n") { seq ->
            seq.joinToString("|") { vec ->
                vec.joinToString(",") { it.toString() }
            }
        }
        file.writeText(serialized)
    }

    fun addTemplateFromPcm(samples: ShortArray): Int {
        val features = WakePhraseMatcher.extractSpectralFeatures(samples)
        if (features.size < 12) return loadTemplates().size
        val existing = loadTemplates().toMutableList()
        existing.add(features)
        while (existing.size > 5) existing.removeAt(0)
        saveTemplates(existing)
        return existing.size
    }

    fun clear() {
        if (file.exists()) file.delete()
    }

    fun matches(samples: ShortArray, maxNormalizedDistance: Float = 2.85f): Boolean {
        val templates = loadTemplates()
        if (templates.isEmpty()) return false
        val candidate = WakePhraseMatcher.extractSpectralFeatures(samples)
        if (candidate.size < 12) return false
        val bestDist = templates.minOfOrNull { tpl -> WakePhraseMatcher.dtwDistance(candidate, tpl) }
            ?: Float.MAX_VALUE
        return bestDist <= maxNormalizedDistance
    }

    fun loadTemplates(): List<List<FloatArray>> {
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines()
                .filter { it.isNotBlank() }
                .map { line ->
                    line.split('|').map { frameStr ->
                        frameStr.split(',').map { it.toFloat() }.toFloatArray()
                    }
                }
        }.getOrDefault(emptyList())
    }
}
