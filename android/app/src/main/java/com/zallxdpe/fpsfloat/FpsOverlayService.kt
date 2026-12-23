package com.zallxdpe.fpsfloat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs

/** Service foreground sing nampilake overlay FPS melayang (TYPE_APPLICATION_OVERLAY). */
class FpsOverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.zallxdpe.fpsfloat.action.STOP"
        const val ACTION_REFRESH = "com.zallxdpe.fpsfloat.action.REFRESH"

        @Volatile
        var isRunning: Boolean = false

        private const val CHANNEL_ID = "fps_float"
        private const val NOTIF_ID = 1001
    }

    private lateinit var prefs: Prefs
    private lateinit var windowManager: WindowManager
    private var root: LinearLayout? = null
    private var dot: View? = null
    private var label: TextView? = null
    private var meter: FpsMeter? = null

    private var fullStyle = false
    private var lastFps = 0.0
    private var lastMs = 0.0
    private var lastHz = 60f
    private var lastSource = "VSYNC"
    private var hasSample = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> pauseUpdates()
                Intent.ACTION_SCREEN_ON -> resumeUpdates()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        prefs = Prefs(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.setOverlayOn(false)
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        rebuildOverlay()
        resumeUpdates()
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPi = PendingIntent.getActivity(
            this, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, FpsOverlayService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fps)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("FPS melayang aktif — ketuk untuk membuka aplikasi")
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Hentikan", stopPi)
            .build()
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL_ID, "FPS Melayang", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Notifikasi overlay FPS melayang"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun rebuildOverlay() {
        removeOverlay()
        if (!Settings.canDrawOverlays(this)) return
        fullStyle = prefs.style() == 1
        val sizeIdx = prefs.size()
        val sizeSp = when (sizeIdx) { 0 -> 12f; 2 -> 20f; else -> 15f }
        val padH = dp(if (sizeIdx == 0) 9f else 12f)
        val padV = dp(if (sizeIdx == 0) 4f else 6f)
        val alpha = prefs.opacity().coerceIn(25, 100) * 255 / 100

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(if (sizeIdx == 2) 22f else 16f).toFloat()
                setColor(Color.argb(alpha, 0x0E, 0x1B, 0x16))
                setStroke(dp(1f), Color.argb((alpha * 0.55f).toInt(), 0x3D, 0xDC, 0x84))
            }
            elevation = dp(4f).toFloat()
        }

        val dotView = View(this)
        dotView.layoutParams = LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { rightMargin = dp(6f) }
        dotView.setBackgroundColor(Color.parseColor("#3DDC84"))
        val lbl = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#E8EFEA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            includeFontPadding = false
            text = "FPS --"
        }
        row.addView(dotView)
        row.addView(lbl)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = prefs.overlayX().coerceAtLeast(0)
        lp.y = prefs.overlayY().coerceAtLeast(0)

        row.setOnTouchListener(object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startX = 0
            private var startY = 0
            private var dragging = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = e.rawX
                        downRawY = e.rawY
                        startX = lp.x
                        startY = lp.y
                        dragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downRawX
                        val dy = e.rawY - downRawY
                        if (!dragging && (abs(dx) > dp(6f) || abs(dy) > dp(6f))) dragging = true
                        if (dragging) {
                            lp.x = (startX + dx).toInt().coerceAtLeast(0)
                            lp.y = (startY + dy).toInt().coerceAtLeast(0)
                            runCatching { windowManager.updateViewLayout(row, lp) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) {
                            prefs.setOverlayPos(lp.x, lp.y)
                        } else {
                            fullStyle = !fullStyle
                            prefs.setStyle(if (fullStyle) 1 else 0)
                            renderText()
                        }
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> return true
                }
                return false
            }
        })

        root = row
        dot = dotView
        label = lbl
        runCatching { windowManager.addView(row, lp) }
        hasSample = false
        renderText()
    }

    private fun removeOverlay() {
        root?.let { v -> runCatching { windowManager.removeView(v) } }
        root = null
        dot = null
        label = null
    }

    private fun renderText() {
        val l = label ?: return
        l.text = when {
            !fullStyle && hasSample -> String.format(Locale.US, "%.0f FPS", lastFps)
            !fullStyle -> "FPS --"
            hasSample -> String.format(Locale.US, "%.0f FPS · %.1f ms · %.0f Hz · %s", lastFps, lastMs, lastHz, lastSource)
            else -> "FPS -- · -- ms"
        }
        val color = when {
            !hasSample -> "#8FA198"
            lastFps >= 50.0 -> "#3DDC84"
            lastFps >= 30.0 -> "#E8B34B"
            else -> "#FF7A7A"
        }
        dot?.setBackgroundColor(Color.parseColor(color))
    }

    private fun startMeter() {
        if (meter != null) return
        val m = FpsMeter(this) { sample ->
            lastFps = sample.fps
            lastMs = sample.frameMs
            lastHz = sample.hz
            lastSource = sample.source
            hasSample = true
            renderText()
        }
        m.start()
        meter = m
    }

    private fun pauseUpdates() {
        meter?.stop()
        meter = null
        root?.visibility = View.GONE
    }

    private fun resumeUpdates() {
        root?.visibility = View.VISIBLE
        startMeter()
    }

    override fun onDestroy() {
        meter?.stop()
        meter = null
        runCatching { unregisterReceiver(screenReceiver) }
        removeOverlay()
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
