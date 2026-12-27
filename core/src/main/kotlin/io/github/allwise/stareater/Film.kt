package io.github.allwise.stareater

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.utils.BufferUtils
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * The `film` developer switch: every frame between [from] and [to] seconds goes to `film.rgb` in [out] (raw
 * RGB, bottom row first, 60 to the second however long each takes to draw), and what would have been heard
 * goes to `film.log` with the time it happened. Then the game exits. `tools/film.py` makes a clip of the two.
 */
class Film(private val from: Float, private val to: Float, out: String) {
    private val log = File(out, "film.log").printWriter()
    private val video = if (to > from) FileOutputStream(File(out, "film.rgb")).channel else null
    private val w = Gdx.graphics.backBufferWidth
    private val h = Gdx.graphics.backBufferHeight
    private val pixels = BufferUtils.newByteBuffer(w * h * 3)
    private var frames = 0

    init {
        Gdx.graphics.setVSync(false)
        Gdx.graphics.setForegroundFPS(0)
    }

    fun note(what: String) = log.println(String.format(Locale.ROOT, "%.4f %s", frames / 60f, what))

    fun frame(dt: Float) {
        val time = frames++ * dt
        if (time >= to) {
            Gdx.app.exit()
            return
        }
        if (video == null || time < from) return
        Gdx.gl.glPixelStorei(GL20.GL_PACK_ALIGNMENT, 1)
        pixels.clear()
        Gdx.gl.glReadPixels(0, 0, w, h, GL20.GL_RGB, GL20.GL_UNSIGNED_BYTE, pixels)
        while (pixels.hasRemaining()) video.write(pixels)
    }

    fun close() {
        log.close()
        video?.close()
    }
}
