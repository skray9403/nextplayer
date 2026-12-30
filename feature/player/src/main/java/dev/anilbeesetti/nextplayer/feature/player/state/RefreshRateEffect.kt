package dev.anilbeesetti.nextplayer.feature.player.state

import android.app.Activity
import android.view.Display
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView

@Composable
internal fun PlayerRefreshRateEffect(
    videoFrameRate: Float?,
    isInPictureInPictureMode: Boolean,
) {
    val activity = LocalActivity.current ?: return
    val playbackDisplay = rememberPlaybackDisplay()
    val display = LocalView.current.display

    LaunchedEffect(
        activity,
        playbackDisplay.id,
        display,
        videoFrameRate,
        isInPictureInPictureMode,
    ) {
        val targetModeId = if (isInPictureInPictureMode ||
            videoFrameRate == null ||
            videoFrameRate <= 0f ||
            display == null
        ) {
            0
        } else {
            val active = display.mode.toModeOption()
            val supported = display.supportedModes.map(Display.Mode::toModeOption)
            RefreshRateMatcher.selectBestMode(
                videoFps = videoFrameRate,
                activeMode = active,
                supportedModes = supported,
            )?.modeId ?: 0
        }
        activity.setPreferredDisplayModeId(targetModeId)
    }

    DisposableEffect(activity) {
        onDispose {
            activity.setPreferredDisplayModeId(0)
        }
    }
}

private fun Display.Mode.toModeOption(): RefreshRateMatcher.ModeOption =
    RefreshRateMatcher.ModeOption(
        modeId = modeId,
        physicalWidth = physicalWidth,
        physicalHeight = physicalHeight,
        refreshRate = refreshRate,
    )

private fun Activity.setPreferredDisplayModeId(modeId: Int) {
    val currentWindow = window ?: return
    val attributes = currentWindow.attributes
    if (attributes.preferredDisplayModeId == modeId) return
    attributes.preferredDisplayModeId = modeId
    currentWindow.attributes = attributes
}
