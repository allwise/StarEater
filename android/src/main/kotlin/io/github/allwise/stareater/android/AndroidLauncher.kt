package io.github.allwise.stareater.android

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import io.github.allwise.stareater.Games
import io.github.allwise.stareater.Platform
import io.github.allwise.stareater.StarEaterGame
import io.github.allwise.stareater.Store

/** Android entry point. All the game code lives in :core; this only boots it. */
class AndroidLauncher : AndroidApplication() {
    // Made in onCreate, on the UI thread, before the game asks for it.
    private val playStore = lazy { PlayStore(this) }

    private val playGames = lazy { PlayGamesBoards(this) }

    private val platform = object : Platform {
        override val store: Store get() = playStore.value
        override val games: Games get() = playGames.value

        override fun lockOrientation(locked: Boolean) {
            runOnUiThread {
                held = locked
                requestLandscape()
            }
        }
    }

    /** True while a level is being played: the picture must not flip over when the phone is tilted. */
    private var held = false

    private val uiThread = Handler(Looper.getMainLooper())
    private var nudges = 0
    private val checkLandscape = Runnable { nudgeIfPortrait() }

    /**
     * Never portrait, on any size of screen: the picture is a fixed 16:9 landscape canvas, and in a
     * portrait window it shrinks to a thin strip. Held, it asks for the landscape way round the screen
     * has now, by name; otherwise it follows the phone between the two.
     *
     * Not SCREEN_ORIENTATION_LOCKED, which this used to be: that means "as the screen is now", and
     * Android works it out again when the game comes back from another app, when "now" is that app's portrait.
     */
    private fun requestLandscape() {
        val want = if (held && !isPortrait()) heldLandscape() else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        if (requestedOrientation != want) requestedOrientation = want
    }

    /** A phone's two landscapes are 90 and 270 degrees, those of a tablet built lying down 0 and 180. */
    @Suppress("DEPRECATION") // Activity.getDisplay needs Android 11.
    private fun heldLandscape(): Int = when (windowManager.defaultDisplay.rotation) {
        Surface.ROTATION_180, Surface.ROTATION_270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }

    private fun isPortrait() = resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    /** Looks at which way up the window is once Android has had a moment to turn it. */
    private fun watchLandscape() {
        nudges = 0
        uiThread.removeCallbacks(checkLandscape)
        uiThread.postDelayed(checkLandscape, CHECK_MS)
    }

    /**
     * Still upright: ask again, a few times at most. Asking for what is already asked for does
     * nothing, so it goes by way of the other landscape request. In split screen the shape of the
     * window is the player's choice, and Android would not listen anyway.
     */
    private fun nudgeIfPortrait() {
        if (!isPortrait()) {
            // It may have come back upright and been let go of: hold it again if a level is on.
            requestLandscape()
            return
        }
        if (isInMultiWindowMode || nudges >= MAX_NUDGES) return
        nudges++
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        uiThread.postDelayed(checkLandscape, CHECK_MS)
    }

    override fun onResume() {
        super.onResume()
        if (playStore.isInitialized()) playStore.value.recheck()
        watchLandscape()
    }

    override fun onPause() {
        uiThread.removeCallbacks(checkLandscape)
        super.onPause()
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        // Not watchLandscape: a change is no reason to start counting the nudges afresh.
        uiThread.removeCallbacks(checkLandscape)
        uiThread.postDelayed(checkLandscape, CHECK_MS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Landscape from the first frame, whatever the screen (the manifest says so too).
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        super.onCreate(savedInstanceState)
        playStore.value
        playGames.value.init()
        val config = AndroidApplicationConfiguration().apply {
            // Off: libGDX's own immersive mode uses the system-UI flags Android 15 deprecates. See hideSystemBars.
            useImmersiveMode = false
            // Tilt steering reads the accelerometer.
            useAccelerometer = true
            useCompass = false
        }
        // Steering by tilt means nobody touches the screen for minutes on end: do not let it doze off.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        initialize(StarEaterGame(platform = platform), config)
        hideSystemBars()
    }

    /**
     * Full screen with no status or navigation bar, the current way (WindowInsetsController, which
     * is also what edge-to-edge on Android 15 expects) instead of libGDX's deprecated flags. A swipe
     * from the edge brings the bars back for a moment.
     */
    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** The bars come back after a dialog, the notification shade or the app switcher: hide them again. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            watchLandscape()
        }
    }

    override fun onDestroy() {
        if (playStore.isInitialized()) playStore.value.close()
        super.onDestroy()
    }

    private companion object {
        /** How long Android gets to turn the window before it is asked again, and how many times. */
        const val CHECK_MS = 600L
        const val MAX_NUDGES = 4
    }
}
