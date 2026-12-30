package dev.anilbeesetti.nextplayer.feature.player.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshRateMatcherTest {
    private val mode60 = RefreshRateMatcher.ModeOption(
        modeId = 1,
        physicalWidth = 1080,
        physicalHeight = 2400,
        refreshRate = 60.0f,
    )
    private val mode120 = RefreshRateMatcher.ModeOption(
        modeId = 2,
        physicalWidth = 1080,
        physicalHeight = 2400,
        refreshRate = 120.00001f,
    )
    private val pixel8aModes = listOf(
        mode60,
        mode120,
    )

    @Test
    fun selects120HzFor24FpsAndNtsc23976Fps() {
        assertEquals(
            mode120,
            RefreshRateMatcher.selectBestMode(
                videoFps = 23.976f,
                activeMode = mode60,
                supportedModes = pixel8aModes,
            ),
        )
        assertEquals(
            mode120,
            RefreshRateMatcher.selectBestMode(
                videoFps = 24.0f,
                activeMode = mode60,
                supportedModes = pixel8aModes,
            ),
        )
    }

    @Test
    fun selects60HzFor30FpsAnd60Fps() {
        assertEquals(
            mode60,
            RefreshRateMatcher.selectBestMode(
                videoFps = 29.97f,
                activeMode = mode120,
                supportedModes = pixel8aModes,
            ),
        )
        assertEquals(
            mode60,
            RefreshRateMatcher.selectBestMode(
                videoFps = 59.94f,
                activeMode = mode120,
                supportedModes = pixel8aModes,
            ),
        )
        assertEquals(
            mode60,
            RefreshRateMatcher.selectBestMode(
                videoFps = 60.0f,
                activeMode = mode120,
                supportedModes = pixel8aModes,
            ),
        )
    }

    @Test
    fun fallsBackToHighestHzForNonIntegerMultiples() {
        assertEquals(
            mode120,
            RefreshRateMatcher.selectBestMode(
                videoFps = 25.0f,
                activeMode = mode60,
                supportedModes = pixel8aModes,
            ),
        )
        assertEquals(
            mode120,
            RefreshRateMatcher.selectBestMode(
                videoFps = 50.0f,
                activeMode = mode60,
                supportedModes = pixel8aModes,
            ),
        )
    }

    @Test
    fun cadenceMatchRespectsToleranceAndRejectsInvalidInputs() {
        assertTrue(
            RefreshRateMatcher.isCadenceMatch(
                refreshRate = 120.00001f,
                videoFps = 23.976f,
            ),
        )
        assertFalse(
            RefreshRateMatcher.isCadenceMatch(
                refreshRate = 60.0f,
                videoFps = 24.0f,
            ),
        )
        assertFalse(
            RefreshRateMatcher.isCadenceMatch(
                refreshRate = 120.0f,
                videoFps = 0f,
            ),
        )
        assertNull(
            RefreshRateMatcher.selectBestMode(
                videoFps = 24.0f,
                activeMode = null,
                supportedModes = pixel8aModes,
            ),
        )
    }
}
