package dev.anilbeesetti.nextplayer.feature.player.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrHeadroomControllerTest {
    private val controller = HdrHeadroomController()

    @Test
    fun hybridCurveStartsAtReadabilityFloorAndReachesSweetSpotAndPeak() {
        val floorBrightness = controller.sliderPercentToScreenBrightness(0)
        val floorNits = controller.brightnessToNits(floorBrightness)
        assertEquals(
            HdrHeadroomController.DEFAULT_READABILITY_FLOOR_NITS,
            floorNits,
            0.25f,
        )

        val sweetSpotBrightness = controller.sliderPercentToScreenBrightness(
            HdrHeadroomController.HDR_SWEET_SPOT_PERCENTAGE,
        )
        val sweetSpotNits = controller.brightnessToNits(sweetSpotBrightness)
        assertEquals(
            175.0f,
            sweetSpotNits,
            0.25f,
        )
        assertEquals(
            8.0f,
            HdrHeadroomController.DEFAULT_PANEL_HBM_MAX_NITS / sweetSpotNits,
            0.05f,
        )

        val peakBrightness = controller.sliderPercentToScreenBrightness(100)
        assertEquals(
            1.0f,
            peakBrightness,
            0.001f,
        )
        assertEquals(
            HdrHeadroomController.DEFAULT_PANEL_HBM_MAX_NITS,
            controller.brightnessToNits(peakBrightness),
            0.5f,
        )
    }

    @Test
    fun hybridCurveIsStrictlyMonotonicAcrossAllPercentages() {
        var previous = -1f
        for (percent in 0..100) {
            val current = controller.sliderPercentToScreenBrightness(percent)
            assertTrue(
                "Expected brightness at $percent% ($current) > previous ($previous)",
                current > previous,
            )
            previous = current
        }
    }

    @Test
    fun inverseMappingRoundTripsEverySliderPercentage() {
        for (percent in 0..100) {
            val brightness = controller.sliderPercentToScreenBrightness(percent)
            val roundTrip = controller.screenBrightnessToSliderPercent(brightness)
            assertEquals(
                percent,
                roundTrip,
            )
        }
    }

    @Test
    fun dimHdrSubtitleColorPreservesAlphaChannel() {
        assertEquals(
            0xFFB8B8B8.toInt(),
            HdrHeadroomController.dimHdrSubtitleColor(0xFFFFFFFF.toInt()),
        )
        assertEquals(
            0x80B8B8B8.toInt(),
            HdrHeadroomController.dimHdrSubtitleColor(0x80FFFFFF.toInt()),
        )
        assertEquals(
            0x00B8B8B8,
            HdrHeadroomController.dimHdrSubtitleColor(0x00123456),
        )
    }

    @Test
    fun dialogueBoostCombinesWithUserVolumeBoostAndCapsAtMax() {
        assertEquals(
            0,
            HdrHeadroomController.computeEffectiveEnhancerGainMb(
                userVolumeGainMb = 0,
                dialogueBoostEnabled = false,
            ),
        )
        assertEquals(
            450,
            HdrHeadroomController.computeEffectiveEnhancerGainMb(
                userVolumeGainMb = 0,
                dialogueBoostEnabled = true,
            ),
        )
        assertEquals(
            1050,
            HdrHeadroomController.computeEffectiveEnhancerGainMb(
                userVolumeGainMb = 600,
                dialogueBoostEnabled = true,
            ),
        )
        assertEquals(
            2000,
            HdrHeadroomController.computeEffectiveEnhancerGainMb(
                userVolumeGainMb = 1800,
                dialogueBoostEnabled = true,
            ),
        )
        assertEquals(
            450,
            HdrHeadroomController.computeEffectiveEnhancerGainMb(
                userVolumeGainMb = -100,
                dialogueBoostEnabled = true,
            ),
        )
    }
}
