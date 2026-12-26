package com.zallxdpe.fpsfloat

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.GestureDescription

/**
 * Layanan aksesibilitas untuk menyuntikkan gestur makro ke aplikasi lain
 * (tanpa root: memakai dispatchGesture API).
 */
class MacroAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: MacroAccessibilityService? = null

        /** True kalau layanan aksesibilitas GameSpace Lite sudah diaktifkan di Setelan. */
        fun isAvailable(ctx: Context): Boolean {
            val enabled = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val me = "${ctx.packageName}/${MacroAccessibilityService::class.java.name}"
            return enabled.split(':').any {
                it.equals(me, ignoreCase = true) ||
                    it.equals(MacroAccessibilityService::class.java.name, ignoreCase = true)
            }
        }

        /** Jalankan makro; false kalau layanan belum aktif. */
        fun dispatch(m: Macro): Boolean {
            val svc = instance ?: return false
            svc.runMacro(m)
            return true
        }

        fun cancelAll() {
            instance?.cancelPending()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pending = HashMap<Long, Runnable>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        cancelPending()
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun cancelPending() {
        synchronized(pending) {
            pending.values.forEach { handler.removeCallbacks(it) }
            pending.clear()
        }
    }

    /** Jalankan sekali; kalau repeat, jadwalkan ulang tiap repeatMs. */
    fun runMacro(m: Macro) {
        synchronized(pending) { pending.remove(m.id)?.let { handler.removeCallbacks(it) } }
        val cycle = object : Runnable {
            override fun run() {
                runSteps(m, m.steps.iterator())
                if (m.repeat && m.steps.isNotEmpty()) {
                    synchronized(pending) { pending[m.id] = this }
                    handler.postDelayed(this, m.repeatMs.coerceAtLeast(50L))
                }
            }
        }
        cycle.run()
    }

    private fun runSteps(m: Macro, it: Iterator<MacroStep>) {
        while (true) {
            if (!it.hasNext()) return
            val s = it.next()
            if (s.type == "wait") {
                handler.postDelayed({ runSteps(m, it) }, s.ms.coerceAtLeast(10L))
                return
            }
            val stroke = strokeOf(s) ?: continue
            val cb = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (it.hasNext()) runSteps(m, it)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (it.hasNext()) runSteps(m, it)
                }
            }
            dispatchGesture(
                GestureDescription.Builder().addStroke(stroke).build(),
                cb, handler,
            )
            return
        }
    }

    private fun strokeOf(s: MacroStep): GestureDescription.StrokeDescription? {
        val path = Path()
        return when (s.type) {
            "tap" -> {
                path.moveTo(s.x1.toFloat(), s.y1.toFloat())
                path.lineTo(s.x1 + 0.1f, s.y1 + 0.1f)
                GestureDescription.StrokeDescription(path, 0, 50L)
            }
            "swipe" -> {
                path.moveTo(s.x1.toFloat(), s.y1.toFloat())
                path.lineTo(s.x2.toFloat(), s.y2.toFloat())
                GestureDescription.StrokeDescription(path, 0, s.ms.coerceIn(80L, 60000L))
            }
            else -> null
        }
    }
}
