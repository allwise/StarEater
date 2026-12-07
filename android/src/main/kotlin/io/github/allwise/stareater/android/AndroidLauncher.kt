package io.github.allwise.stareater.android

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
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

    /** Tablets, foldables and desktop windows: Play wants these left free to turn and resize. */
    private val bigScreen: Boolean get() = resources.configuration.smallestScreenWidthDp >= 600

    private val playGames = lazy { PlayGamesBoards(this) }

    private val platform = object : Platform {
        override val store: Store get() = playStore.value
        override val games: Games get() = playGames.value

        /**
         * While a level is being played the screen stays whichever way up it is: tilt steering leans
         * the phone about, and that must not flip the picture. Everywhere else it follows the phone
         * between the two landscape ways round. On a big screen it is never held to landscape, and the
         * system may ignore the lock too (from Android 16 it does).
         */
        override fun lockOrientation(locked: Boolean) {
            runOnUiThread {
                requestedOrientation = when {
                    locked -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
                    bigScreen -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // A phone plays in landscape from the first frame (the manifest used to say so).
        if (!bigScreen) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        super.onCreate(savedInstanceState)
        playStore.value
        playGames.value.init()
        val config = AndroidApplicationConfiguration().apply {
            useImmersiveMode = true
            // Tilt steering reads the accelerometer.
            useAccelerometer = true
            useCompass = false
        }
        // Steering by tilt means nobody touches the screen for minutes on end: do not let it doze off.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        initialize(StarEaterGame(platform = platform), config)
    }

    override fun onDestroy() {
        if (playStore.isInitialized()) playStore.value.close()
        super.onDestroy()
    }
}
