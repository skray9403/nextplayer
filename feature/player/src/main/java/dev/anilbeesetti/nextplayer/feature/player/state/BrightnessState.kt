package dev.anilbeesetti.nextplayer.feature.player.state

import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.DisposableEffectResult
import androidx.compose.runtime.DisposableEffectScope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import dev.anilbeesetti.nextplayer.feature.player.PlayerActivity
import dev.anilbeesetti.nextplayer.feature.player.extensions.brightnessPercentage
import dev.anilbeesetti.nextplayer.feature.player.extensions.currentBrightness
import kotlin.math.abs

@Composable
fun rememberBrightnessState(): BrightnessState {
    val activity = LocalActivity.current
    val brightnessState = remember { BrightnessState(activity = activity as PlayerActivity) }
    DisposableEffect(key1 = activity) {
        brightnessState.handleListeners(disposableEffectScope = this)
    }
    return brightnessState
}

@Stable
class BrightnessState(private val activity: PlayerActivity) {
    val maxBrightness: Float = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
    var currentBrightness: Float by mutableFloatStateOf(activity.currentBrightness)
        private set

    var brightnessPercentage: Int by mutableIntStateOf(activity.brightnessPercentage)
        private set

    private val hdrHeadroomController = HdrHeadroomController()
    var isHdrActive: Boolean = false
        private set
    private var lastRequestedHdrPercentage: Int? = null
    private var brightnessBeforeHdr: Float? = null

    private var isInPictureInPictureMode = false
    private var brightnessBeforePictureInPicture =
        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    fun setHdrActive(active: Boolean) {
        if (isHdrActive == active) return
        isHdrActive = active
        if (active) {
            if (isInPictureInPictureMode) {
                brightnessBeforeHdr = brightnessBeforePictureInPicture
                val sweetSpotPercent = HdrHeadroomController.HDR_SWEET_SPOT_PERCENTAGE
                val sweetSpotBrightness =
                    hdrHeadroomController.sliderPercentToScreenBrightness(sweetSpotPercent)
                lastRequestedHdrPercentage = sweetSpotPercent
                brightnessBeforePictureInPicture = sweetSpotBrightness
                currentBrightness = sweetSpotBrightness
                brightnessPercentage = sweetSpotPercent
            } else {
                brightnessBeforeHdr = activity.window.attributes.screenBrightness
                applyHdrWindowAttributes(enabled = true)
                updateBrightnessPercentage(
                    percentage = HdrHeadroomController.HDR_SWEET_SPOT_PERCENTAGE,
                )
            }
        } else {
            lastRequestedHdrPercentage = null
            applyHdrWindowAttributes(enabled = false)
            val restoreBrightness = brightnessBeforeHdr
            brightnessBeforeHdr = null
            if (restoreBrightness != null) {
                if (isInPictureInPictureMode) {
                    brightnessBeforePictureInPicture = restoreBrightness
                } else {
                    setWindowBrightness(brightness = restoreBrightness)
                }
            }
        }
    }

    fun updateBrightnessPercentage(percentage: Int) {
        val clamped = percentage.coerceIn(
            minimumValue = 0,
            maximumValue = 100,
        )
        if (isHdrActive) {
            lastRequestedHdrPercentage = clamped
            val mappedBrightness = hdrHeadroomController.sliderPercentToScreenBrightness(clamped)
            setBrightness(brightness = mappedBrightness)
            brightnessPercentage = clamped
        } else {
            setBrightness(brightness = clamped * maxBrightness / 100)
        }
    }

    fun setBrightness(brightness: Float) {
        val playerBrightness = brightness.coerceIn(
            minimumValue = 0f,
            maximumValue = maxBrightness,
        )
        if (isInPictureInPictureMode) {
            brightnessBeforePictureInPicture = playerBrightness
            currentBrightness = playerBrightness
            brightnessPercentage = if (isHdrActive) {
                lastRequestedHdrPercentage
                    ?: hdrHeadroomController.screenBrightnessToSliderPercent(playerBrightness)
            } else {
                (playerBrightness / maxBrightness * 100).toInt()
            }
        } else {
            setWindowBrightness(brightness = playerBrightness)
        }
    }

    private fun setWindowBrightness(brightness: Float) {
        val windowAttributes = activity.window.attributes
        windowAttributes.screenBrightness = brightness
        activity.window.attributes = windowAttributes
    }

    private fun applyHdrWindowAttributes(enabled: Boolean) {
        val window = activity.window ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val targetColorMode = if (enabled) {
                ActivityInfo.COLOR_MODE_HDR
            } else {
                ActivityInfo.COLOR_MODE_DEFAULT
            }
            if (window.colorMode != targetColorMode) {
                window.colorMode = targetColorMode
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val targetHeadroom = if (enabled) {
                HdrHeadroomController.DEFAULT_TARGET_HDR_SDR_RATIO
            } else {
                0f
            }
            val windowAttributes = window.attributes
            if (windowAttributes.desiredHdrHeadroom != targetHeadroom) {
                windowAttributes.desiredHdrHeadroom = targetHeadroom
                window.attributes = windowAttributes
            }
        }
    }

    private fun updatePictureInPictureMode(isInPictureInPictureMode: Boolean) {
        if (this.isInPictureInPictureMode == isInPictureInPictureMode) return
        if (isInPictureInPictureMode) {
            brightnessBeforePictureInPicture = activity.window.attributes.screenBrightness
        }
        this.isInPictureInPictureMode = isInPictureInPictureMode
        if (isHdrActive) {
            applyHdrWindowAttributes(enabled = !isInPictureInPictureMode)
        }
        // PiP shares the display with other apps, so let the system control its brightness.
        setWindowBrightness(
            brightness = if (isInPictureInPictureMode) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                brightnessBeforePictureInPicture
            },
        )
    }

    fun handleListeners(disposableEffectScope: DisposableEffectScope): DisposableEffectResult =
        with(receiver = disposableEffectScope) {
            val windowAttributesChangedListener: Consumer<WindowManager.LayoutParams?> = Consumer {
                // System brightness in PiP must not replace the player's remembered brightness.
                if (!isInPictureInPictureMode) {
                    val actualBrightness = activity.currentBrightness
                    currentBrightness = actualBrightness
                    brightnessPercentage = if (isHdrActive) {
                        val cached = lastRequestedHdrPercentage
                        if (cached != null &&
                            abs(
                                actualBrightness -
                                    hdrHeadroomController.sliderPercentToScreenBrightness(cached),
                            ) < 0.002f
                        ) {
                            cached
                        } else {
                            hdrHeadroomController.screenBrightnessToSliderPercent(actualBrightness)
                        }
                    } else {
                        activity.brightnessPercentage
                    }
                }
            }
            val pictureInPictureModeChangedListener = Consumer<PictureInPictureModeChangedInfo> {
                updatePictureInPictureMode(it.isInPictureInPictureMode)
            }
            activity.addOnWindowAttributesChangedListener(
                listener = windowAttributesChangedListener,
            )
            activity.addOnPictureInPictureModeChangedListener(pictureInPictureModeChangedListener)
            updatePictureInPictureMode(activity.isInPictureInPictureMode)

            onDispose {
                if (isHdrActive) {
                    applyHdrWindowAttributes(enabled = false)
                }
                activity.removeOnWindowAttributesChangedListener(
                    listener = windowAttributesChangedListener,
                )
                activity.removeOnPictureInPictureModeChangedListener(
                    pictureInPictureModeChangedListener,
                )
            }
        }
}
