package io.github.allwise.stareater.android

import android.content.pm.ActivityInfo
import android.os.Bundle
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

        /**
         * While a level is being played the screen stays whichever way up it is: tilt steering leans
         * the phone about, and that must not flip the picture. Everywhere else it follows the phone
         * between the two landscape ways round. Never portrait, on any size of screen: the picture is
         * a fixed 16:9 landscape canvas, and in a portrait window it shrinks to a thin strip.
         */
        override fun lockOrientation(locked: Boolean) {
            runOnUiThread {
                requestedOrientation = if (locked) ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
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
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        if (playStore.isInitialized()) playStore.value.close()
        super.onDestroy()
    }
}
