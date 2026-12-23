package com.zallxdpe.fpsfloat

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Choreographer
import android.view.Display
import java.io.File

/**
 * Mengukur FPS di layar:
 *  - Utamakan VSYNC lewat Choreographer (hitung callback tiap 500 ms).
 *  - Kalau file sysfs `measured_fps` (Qualcomm sde-crtc) terbaca dan nilainya valid,
 *    angka dari driver itu yang dipakai (tanda "SYS").
 */
class FpsMeter(private val context: Context, private val onSample: (Sample) -> Unit) {
    data class Sample(val fps: Double, val frameMs: Double, val hz: Float, val source: String)

    private val choreographer: Choreographer = Choreographer.getInstance()
    private val sysfs = SysfsFpsReader()
    private var running = false
    private var frames = 0
    private var windowStartNs = 0L

    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            frames++
            if (windowStartNs == 0L) windowStartNs = frameTimeNanos
            val elapsed = frameTimeNanos - windowStartNs
            if (elapsed >= 500_000_000L) {
                val vsyncFps = frames * 1_000_000_000.0 / elapsed
                val sysVal = sysfs.readFps()
                val useSys = sysVal != null && sysVal in 5.0..240.0
                val fps = if (useSys) sysVal!! else vsyncFps
                onSample(
                    Sample(
                        fps = fps,
                        frameMs = if (fps > 0.0) 1000.0 / fps else 0.0,
                        hz = readHz(),
                        source = if (useSys) "SYS" else "VSYNC",
                    )
                )
                frames = 0
                windowStartNs = frameTimeNanos
            }
            choreographer.postFrameCallback(this)
        }
    }

    fun start() {
        if (running) return
        running = true
        frames = 0
        windowStartNs = 0L
        choreographer.postFrameCallback(callback)
    }

    fun stop() {
        running = false
        choreographer.removeFrameCallback(callback)
    }

    private fun readHz(): Float = try {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f
    } catch (t: Throwable) {
        60f
    }
}

class SysfsFpsReader {
    private val paths = listOf(
        "/sys/class/drm/sde-crtc-0/measured_fps",
        "/sys/class/drm/sde-crtc-1/measured_fps",
        "/sys/class/drm/sde-crtc-2/measured_fps",
        "/sys/class/drm/sde-crtc-3/measured_fps",
        "/sys/class/graphics/fb0/measured_fps",
        "/sys/class/graphics/fb1/measured_fps",
        "/sys/class/drm/card0/device/measured_fps",
    )
    private var probed = false
    private var path: String? = null

    fun readFps(): Double? {
        if (!probed) {
            probed = true
            path = paths.firstOrNull { runCatching { File(it).canRead() }.getOrDefault(false) }
        }
        val p = path ?: return null
        return try {
            val txt = File(p).readText().trim()
            txt.split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }.firstOrNull { it > 0.0 }
        } catch (t: Throwable) {
            null
        }
    }
}
