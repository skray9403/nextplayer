package dev.anilbeesetti.nextplayer.feature.player.state

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin HDR headroom & perceptual brightness controller.
 *
 * Uses a hybrid smear-safe HDR curve when HDR playback is active:
 * - Slider 0..2/3 (0..67%): perceptual gamma (u^2.2) across
 *   [readabilityFloorNits, max8xCeilingNits] (default 70..175 nits on Pixel 8a),
 *   staying above the OLED black-smear zone while preserving full 8.0x HDR headroom.
 * - Slider 2/3..1 (68..100%): smooth perceptual boost (v^2.2) from
 *   max8xCeilingNits (175 nits) up to full panel peak (1400 nits / screenBrightness = 1.0)
 *   so dark scenes can always reach true max brightness.
 */
class HdrHeadroomController(
    panelMinNits: Float = DEFAULT_PANEL_MIN_NITS,
    panelNbmMaxNits: Float = DEFAULT_PANEL_NBM_MAX_NITS,
    panelNbmTransition: Float = DEFAULT_PANEL_NBM_TRANSITION,
    panelHbmMaxNits: Float = DEFAULT_PANEL_HBM_MAX_NITS,
    targetHdrSdrRatio: Float = DEFAULT_TARGET_HDR_SDR_RATIO,
    readabilityFloorNits: Float = DEFAULT_READABILITY_FLOOR_NITS,
) {
    private val panelMinNits: Float = panelMinNits.coerceAtLeast(0.1f)
    private val panelNbmMaxNits: Float = panelNbmMaxNits.coerceAtLeast(this.panelMinNits + 1.0f)
    private val panelNbmTransition: Float = panelNbmTransition.coerceIn(
        minimumValue = 0.05f,
        maximumValue = 0.95f,
    )
    private val panelHbmMaxNits: Float = panelHbmMaxNits.coerceAtLeast(this.panelNbmMaxNits)
    private val targetHdrSdrRatio: Float = targetHdrSdrRatio.coerceAtLeast(1.0f)
    private val readabilityFloorNits: Float = readabilityFloorNits.coerceIn(
        minimumValue = this.panelMinNits,
        maximumValue = this.panelHbmMaxNits,
    )

    /** Unthrottled 8.0x HDR sweet-spot SDR ceiling in nits at slider 2/3 (67%). */
    fun getEffectiveMaxSdrNits(): Float {
        val unclippedCeiling = panelHbmMaxNits / targetHdrSdrRatio
        return unclippedCeiling
            .coerceAtMost(panelHbmMaxNits)
            .coerceAtLeast(readabilityFloorNits)
    }

    /**
     * Maps a normalized slider position [0.0, 1.0] to linear window screenBrightness [0.0, 1.0].
     */
    fun sliderFractionToScreenBrightness(
        sliderFraction: Float,
        hdrHeadroomLockEnabled: Boolean = true,
    ): Float {
        val clamped = sliderFraction.coerceIn(
            minimumValue = 0f,
            maximumValue = 1f,
        )
        if (!hdrHeadroomLockEnabled) {
            return clamped
        }

        val sweetSpotNits = getEffectiveMaxSdrNits()
        val targetNits = if (clamped <= HDR_SWEET_SPOT_FRACTION) {
            val u = (clamped / HDR_SWEET_SPOT_FRACTION).coerceIn(
                minimumValue = 0f,
                maximumValue = 1f,
            )
            val perceptual = u.toDouble().pow(PERCEPTUAL_GAMMA)
            (readabilityFloorNits + perceptual * (sweetSpotNits - readabilityFloorNits)).toFloat()
        } else {
            val v = ((clamped - HDR_SWEET_SPOT_FRACTION) / (1f - HDR_SWEET_SPOT_FRACTION)).coerceIn(
                minimumValue = 0f,
                maximumValue = 1f,
            )
            val boost = v.toDouble().pow(PERCEPTUAL_GAMMA)
            (sweetSpotNits + boost * (panelHbmMaxNits - sweetSpotNits)).toFloat()
        }
        return nitsToBrightness(targetNits).coerceIn(
            minimumValue = 0f,
            maximumValue = 1f,
        )
    }

    /**
     * Maps a discrete brightness slider percentage [0..100] to window screenBrightness [0.0, 1.0].
     */
    fun sliderPercentToScreenBrightness(percentage: Int): Float {
        val clamped = percentage.coerceIn(
            minimumValue = 0,
            maximumValue = 100,
        )
        val fraction = if (clamped == HDR_SWEET_SPOT_PERCENTAGE) {
            HDR_SWEET_SPOT_FRACTION
        } else {
            clamped / 100f
        }
        return sliderFractionToScreenBrightness(
            sliderFraction = fraction,
            hdrHeadroomLockEnabled = true,
        )
    }

    /**
     * Inverse mapping from linear window screenBrightness [0.0, 1.0] to normalized slider fraction.
     */
    fun screenBrightnessToSliderFraction(screenBrightness: Float): Float {
        val nits = brightnessToNits(screenBrightness)
        val sweetSpotNits = getEffectiveMaxSdrNits()
        if (nits <= readabilityFloorNits) return 0f
        if (nits >= panelHbmMaxNits) return 1f
        return if (nits <= sweetSpotNits) {
            val span = (sweetSpotNits - readabilityFloorNits).coerceAtLeast(1e-4f)
            val normalized = ((nits - readabilityFloorNits) / span).coerceIn(
                minimumValue = 0f,
                maximumValue = 1f,
            )
            val u = normalized.toDouble().pow(1.0 / PERCEPTUAL_GAMMA).toFloat()
            (u * HDR_SWEET_SPOT_FRACTION).coerceIn(
                minimumValue = 0f,
                maximumValue = HDR_SWEET_SPOT_FRACTION,
            )
        } else {
            val span = (panelHbmMaxNits - sweetSpotNits).coerceAtLeast(1e-4f)
            val normalized = ((nits - sweetSpotNits) / span).coerceIn(
                minimumValue = 0f,
                maximumValue = 1f,
            )
            val v = normalized.toDouble().pow(1.0 / PERCEPTUAL_GAMMA).toFloat()
            (HDR_SWEET_SPOT_FRACTION + v * (1f - HDR_SWEET_SPOT_FRACTION)).coerceIn(
                minimumValue = HDR_SWEET_SPOT_FRACTION,
                maximumValue = 1f,
            )
        }
    }

    /**
     * Inverse mapping from linear window screenBrightness [0.0, 1.0] to slider percentage [0..100].
     */
    fun screenBrightnessToSliderPercent(screenBrightness: Float): Int =
        (screenBrightnessToSliderFraction(screenBrightness) * 100f)
            .roundToInt()
            .coerceIn(
                minimumValue = 0,
                maximumValue = 100,
            )

    /** Piecewise-linear panel spline: linear backlight [0.0, 1.0] -> luminance in nits. */
    fun brightnessToNits(brightness: Float): Float {
        val b = brightness.coerceIn(
            minimumValue = 0f,
            maximumValue = 1f,
        )
        return if (b <= panelNbmTransition) {
            val t = b / panelNbmTransition
            panelMinNits + t * (panelNbmMaxNits - panelMinNits)
        } else {
            val t = (b - panelNbmTransition) / (1f - panelNbmTransition)
            panelNbmMaxNits + t * (panelHbmMaxNits - panelNbmMaxNits)
        }
    }

    /** Inverse piecewise-linear panel spline: luminance in nits -> linear backlight [0.0, 1.0]. */
    fun nitsToBrightness(nits: Float): Float {
        val n = nits.coerceIn(
            minimumValue = panelMinNits,
            maximumValue = panelHbmMaxNits,
        )
        return if (n <= panelNbmMaxNits) {
            val t = (n - panelMinNits) / (panelNbmMaxNits - panelMinNits)
            (t * panelNbmTransition).coerceIn(
                minimumValue = 0f,
                maximumValue = 1f,
            )
        } else {
            val t = (n - panelNbmMaxNits) / (panelHbmMaxNits - panelNbmMaxNits)
            (panelNbmTransition + t * (1f - panelNbmTransition)).coerceIn(
                minimumValue = 0f,
                maximumValue = 1f,
            )
        }
    }

    companion object {
        const val MAX_STEPS = 30
        const val HDR_SWEET_SPOT_STEP = 20
        const val HDR_SWEET_SPOT_FRACTION = HDR_SWEET_SPOT_STEP / MAX_STEPS.toFloat()
        const val HDR_SWEET_SPOT_PERCENTAGE = 67

        const val DEFAULT_PANEL_MIN_NITS = 2.0f
        const val DEFAULT_PANEL_NBM_MAX_NITS = 800.0f
        const val DEFAULT_PANEL_NBM_TRANSITION = 0.57f
        const val DEFAULT_PANEL_HBM_MAX_NITS = 1400.0f
        const val DEFAULT_TARGET_HDR_SDR_RATIO = 8.0f
        const val DEFAULT_READABILITY_FLOOR_NITS = 70.0f
        const val PERCEPTUAL_GAMMA = 2.2

        const val HDR_DIMMED_SUBTITLE_RGB = 0x00B8B8B8
        const val DIALOGUE_BOOST_FLOOR_MB = 450
        const val MAX_ENHANCER_GAIN_MB = 2000

        /**
         * Dims subtitle foreground RGB to #B8B8B8 during HDR playback while preserving alpha.
         */
        fun dimHdrSubtitleColor(argb: Int): Int =
            (argb and 0xFF000000.toInt()) or HDR_DIMMED_SUBTITLE_RGB

        /**
         * Combines user volume boost with Dialogue Boost (+450 mB), capped at 2000 mB.
         */
        fun computeEffectiveEnhancerGainMb(
            userVolumeGainMb: Int,
            dialogueBoostEnabled: Boolean,
        ): Int {
            val baseGain = userVolumeGainMb.coerceAtLeast(0)
            val dialogueFloor = if (dialogueBoostEnabled) DIALOGUE_BOOST_FLOOR_MB else 0
            return (baseGain + dialogueFloor).coerceAtMost(MAX_ENHANCER_GAIN_MB)
        }
    }
}
