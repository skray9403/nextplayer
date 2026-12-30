package dev.anilbeesetti.nextplayer.feature.player.state

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Pure-Kotlin display refresh-rate selector for video playback.
 *
 * Selects the lowest display mode (matching current physical resolution) whose refresh rate is
 * an integer multiple of the video frame rate within a 0.2% relative cadence tolerance (covering
 * exact rates and NTSC 1000/1001 rates like 23.976, 29.97, and 59.94 fps). When no mode is an
 * integer multiple (e.g. 25/48/50 fps on a 60/120 Hz panel), falls back to the highest refresh
 * rate at the current resolution to minimize frame-hold judder step.
 */
object RefreshRateMatcher {

    /**
     * Relative cadence tolerance (0.2%): accepts NTSC 1000/1001 drift (~0.1001%) while
     * rejecting false matches such as 24 fps @ 60 Hz (25%) or 25 fps @ 120 Hz (4%).
     */
    const val RELATIVE_TOLERANCE = 0.002

    data class ModeOption(
        val modeId: Int,
        val physicalWidth: Int,
        val physicalHeight: Int,
        val refreshRate: Float,
    )

    /**
     * Returns true if [refreshRate] is an integer multiple of [videoFps]
     * within [RELATIVE_TOLERANCE].
     */
    fun isCadenceMatch(refreshRate: Float, videoFps: Float): Boolean {
        if (!refreshRate.isFinite() ||
            !videoFps.isFinite() ||
            refreshRate <= 0f ||
            videoFps <= 0f
        ) {
            return false
        }
        if (refreshRate < videoFps * (1.0 - RELATIVE_TOLERANCE)) {
            return false
        }
        val ratio = refreshRate.toDouble() / videoFps.toDouble()
        val k = max(
            1L,
            ratio.roundToLong(),
        )
        val relErr = abs(ratio - k.toDouble()) / k.toDouble()
        return relErr <= RELATIVE_TOLERANCE
    }

    /**
     * Computes relative cadence error |modeHz / fps - k| / k for the nearest integer k >= 1.
     */
    fun relativeCadenceError(refreshRate: Float, videoFps: Float): Double {
        if (!refreshRate.isFinite() ||
            !videoFps.isFinite() ||
            refreshRate <= 0f ||
            videoFps <= 0f
        ) {
            return Double.POSITIVE_INFINITY
        }
        val ratio = refreshRate.toDouble() / videoFps.toDouble()
        val k = max(
            1L,
            ratio.roundToLong(),
        )
        return abs(ratio - k.toDouble()) / k.toDouble()
    }

    /**
     * Picks the optimal display mode from [supportedModes] matching [activeMode]'s
     * physical resolution. Never returns null when [activeMode] is non-null.
     */
    fun selectBestMode(
        videoFps: Float,
        activeMode: ModeOption?,
        supportedModes: List<ModeOption>?,
    ): ModeOption? {
        if (activeMode == null) return null
        if (!videoFps.isFinite() || videoFps <= 0f || supportedModes.isNullOrEmpty()) {
            return activeMode
        }

        val sameResModes = ArrayList<ModeOption>()
        var modeTop: ModeOption = activeMode

        for (mode in supportedModes) {
            if (!mode.refreshRate.isFinite() || mode.refreshRate <= 0f) continue
            if (mode.physicalWidth == activeMode.physicalWidth &&
                mode.physicalHeight == activeMode.physicalHeight
            ) {
                sameResModes.add(mode)
                if (mode.refreshRate > modeTop.refreshRate) {
                    modeTop = mode
                }
            }
        }

        if (sameResModes.size <= 1) return activeMode

        var bestMatch: ModeOption? = null
        var bestErr = Double.POSITIVE_INFINITY

        for (mode in sameResModes) {
            if (isCadenceMatch(
                    refreshRate = mode.refreshRate,
                    videoFps = videoFps,
                )
            ) {
                val err = relativeCadenceError(
                    refreshRate = mode.refreshRate,
                    videoFps = videoFps,
                )
                val currentBest = bestMatch
                if (currentBest == null ||
                    mode.refreshRate < currentBest.refreshRate - 0.05f ||
                    (abs(mode.refreshRate - currentBest.refreshRate) <= 0.05f && err < bestErr)
                ) {
                    bestMatch = mode
                    bestErr = err
                }
            }
        }

        return bestMatch ?: modeTop
    }
}
