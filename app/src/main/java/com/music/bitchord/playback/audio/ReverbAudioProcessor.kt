package com.music.bitchord.playback.audio

import kotlin.math.abs

/**
 * Pure-Kotlin stereo Schroeder/Freeverb processor running in Float32 inside
 * [DspChain]. Allocates delay buffers only during [configure]; the audio thread
 * path inside [process] is strictly allocation-free and glides wet/dry mix to
 * prevent zipper clicks during live slider adjustments.
 */
class ReverbAudioProcessor : FloatAudioProcessor {

    @Volatile
    private var targetAmount: Float = 0f

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var currentMix: Float = 0f
    private var glideCoeff: Float = 0.01f
    private var tailActive: Boolean = false

    private var combL = Array(COMB_DELAYS_44K.size) { FloatArray(0) }
    private var combR = Array(COMB_DELAYS_44K.size) { FloatArray(0) }
    private var combIdxL = IntArray(COMB_DELAYS_44K.size)
    private var combIdxR = IntArray(COMB_DELAYS_44K.size)
    private var combFilterL = FloatArray(COMB_DELAYS_44K.size)
    private var combFilterR = FloatArray(COMB_DELAYS_44K.size)

    private var allpassL = Array(ALLPASS_DELAYS_44K.size) { FloatArray(0) }
    private var allpassR = Array(ALLPASS_DELAYS_44K.size) { FloatArray(0) }
    private var allpassIdxL = IntArray(ALLPASS_DELAYS_44K.size)
    private var allpassIdxR = IntArray(ALLPASS_DELAYS_44K.size)

    var amount: Float
        get() = targetAmount
        set(value) {
            targetAmount = value.coerceIn(0f, 1f)
        }

    val isActive: Boolean
        get() = targetAmount > BYPASS_EPSILON || currentMix > BYPASS_EPSILON || tailActive

    override fun configure(sampleRate: Int, channelCount: Int) {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val safeChannels = channelCount.coerceAtLeast(1)
        if (this.sampleRate == safeRate && this.channelCount == safeChannels && combL[0].isNotEmpty()) {
            return
        }
        this.sampleRate = safeRate
        this.channelCount = safeChannels
        // ~15 ms exponential glide constant
        glideCoeff = (1f / (safeRate * 0.015f)).coerceIn(0.0001f, 0.25f)

        val scale = safeRate / BASE_SAMPLE_RATE
        for (i in COMB_DELAYS_44K.indices) {
            val lenL = (COMB_DELAYS_44K[i] * scale).toInt().coerceAtLeast(16)
            val lenR = ((COMB_DELAYS_44K[i] + STEREO_SPREAD) * scale).toInt().coerceAtLeast(16)
            combL[i] = FloatArray(lenL)
            combR[i] = FloatArray(lenR)
        }
        for (i in ALLPASS_DELAYS_44K.indices) {
            val lenL = (ALLPASS_DELAYS_44K[i] * scale).toInt().coerceAtLeast(8)
            val lenR = ((ALLPASS_DELAYS_44K[i] + STEREO_SPREAD) * scale).toInt().coerceAtLeast(8)
            allpassL[i] = FloatArray(lenL)
            allpassR[i] = FloatArray(lenR)
        }
        clearBuffers()
    }

    override fun process(block: AudioBlock) {
        val frames = block.frameCount
        val channels = block.channelCount
        if (frames <= 0 || channels <= 0) return

        val goal = targetAmount
        if (goal <= BYPASS_EPSILON && currentMix <= BYPASS_EPSILON && !tailActive) {
            return
        }
        if (combL[0].isEmpty() || channels != channelCount || sampleRate <= 0) {
            configure(if (sampleRate > 0) sampleRate else 48000, channels)
        }

        val samples = block.samples
        val glide = glideCoeff
        var mix = currentMix
        var maxWet = 0f

        for (frame in 0 until frames) {
            mix += (goal - mix) * glide
            val base = frame * channels
            val inL = samples[base]
            val inR = if (channels > 1) samples[base + 1] else inL

            val monoDrive = (inL + inR) * FIXED_INPUT_GAIN
            var outL = 0f
            var outR = 0f

            for (i in COMB_DELAYS_44K.indices) {
                val bufL = combL[i]
                var idxL = combIdxL[i]
                val delayedL = bufL[idxL]
                val dampedL = delayedL * (1f - DAMPING) + combFilterL[i] * DAMPING
                combFilterL[i] = undenormal(dampedL)
                bufL[idxL] = undenormal(monoDrive + dampedL * FEEDBACK)
                idxL++
                if (idxL >= bufL.size) idxL = 0
                combIdxL[i] = idxL
                outL += delayedL

                val bufR = combR[i]
                var idxR = combIdxR[i]
                val delayedR = bufR[idxR]
                val dampedR = delayedR * (1f - DAMPING) + combFilterR[i] * DAMPING
                combFilterR[i] = undenormal(dampedR)
                bufR[idxR] = undenormal(monoDrive + dampedR * FEEDBACK)
                idxR++
                if (idxR >= bufR.size) idxR = 0
                combIdxR[i] = idxR
                outR += delayedR
            }

            for (i in ALLPASS_DELAYS_44K.indices) {
                val bufL = allpassL[i]
                var idxL = allpassIdxL[i]
                val bufferedL = bufL[idxL]
                val apOutL = -outL + bufferedL
                bufL[idxL] = undenormal(outL + bufferedL * ALLPASS_FEEDBACK)
                idxL++
                if (idxL >= bufL.size) idxL = 0
                allpassIdxL[i] = idxL
                outL = apOutL

                val bufR = allpassR[i]
                var idxR = allpassIdxR[i]
                val bufferedR = bufR[idxR]
                val apOutR = -outR + bufferedR
                bufR[idxR] = undenormal(outR + bufferedR * ALLPASS_FEEDBACK)
                idxR++
                if (idxR >= bufR.size) idxR = 0
                allpassIdxR[i] = idxR
                outR = apOutR
            }

            val wetMix = mix * WET_OUTPUT_SCALE
            val dryMix = 1f - mix * DRY_ATTENUATION
            val wetL = outL * wetMix
            val wetR = outR * wetMix

            val absWet = maxOf(abs(wetL), abs(wetR))
            if (absWet > maxWet) maxWet = absWet

            if (channels == 1) {
                samples[base] = inL * dryMix + (wetL + wetR) * 0.5f
            } else {
                samples[base] = inL * dryMix + wetL
                samples[base + 1] = inR * dryMix + wetR
            }
        }

        currentMix = if (goal <= BYPASS_EPSILON && mix < BYPASS_EPSILON) 0f else mix
        tailActive = maxWet > TAIL_EPSILON || (goal > BYPASS_EPSILON)
        if (!tailActive && goal <= BYPASS_EPSILON) {
            clearBuffers()
        }
    }

    override fun flush() {
        clearBuffers()
        currentMix = targetAmount
        tailActive = targetAmount > BYPASS_EPSILON
    }

    override fun reset() {
        clearBuffers()
        sampleRate = 0
        channelCount = 0
        currentMix = 0f
        tailActive = false
        for (i in combL.indices) {
            combL[i] = FloatArray(0)
            combR[i] = FloatArray(0)
        }
        for (i in allpassL.indices) {
            allpassL[i] = FloatArray(0)
            allpassR[i] = FloatArray(0)
        }
    }

    private fun clearBuffers() {
        for (i in combL.indices) {
            combL[i].fill(0f)
            combR[i].fill(0f)
            combIdxL[i] = 0
            combIdxR[i] = 0
            combFilterL[i] = 0f
            combFilterR[i] = 0f
        }
        for (i in allpassL.indices) {
            allpassL[i].fill(0f)
            allpassR[i].fill(0f)
            allpassIdxL[i] = 0
            allpassIdxR[i] = 0
        }
        tailActive = false
    }

    private inline fun undenormal(v: Float): Float =
        if (v > -DENORMAL_THRESHOLD && v < DENORMAL_THRESHOLD) 0f else v

    private companion object {
        const val BASE_SAMPLE_RATE = 44100f
        const val STEREO_SPREAD = 23
        val COMB_DELAYS_44K = intArrayOf(1116, 1188, 1277, 1356)
        val ALLPASS_DELAYS_44K = intArrayOf(556, 441)
        const val FIXED_INPUT_GAIN = 0.028f
        const val FEEDBACK = 0.80f
        const val DAMPING = 0.25f
        const val ALLPASS_FEEDBACK = 0.50f
        const val WET_OUTPUT_SCALE = 0.52f
        const val DRY_ATTENUATION = 0.28f
        const val BYPASS_EPSILON = 0.001f
        const val TAIL_EPSILON = 1e-4f
        const val DENORMAL_THRESHOLD = 1e-18f
    }
}
