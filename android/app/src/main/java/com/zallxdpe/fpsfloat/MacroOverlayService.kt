package com.zallxdpe.fpsfloat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

/** Service foreground nampilake tombol-tombol makro melayang di atas game. */
class MacroOverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.zallxdpe.fpsfloat.action.MACRO_STOP"
        const val ACTION_REFRESH = "com.zallxdpe.fpsfloat.action.MACRO_REFRESH"

        @Volatile
        var isRunning: Boolean = false

        private const val CHANNEL_ID = "macro_buttons"
        private const val NOTIF_ID = 1002
    }

    private lateinit var prefs: Prefs
    private lateinit var wm: WindowManager
    private val views = ArrayList<Pair<View, WindowManager.LayoutParams>>()

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        prefs = Prefs(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.setMacroButtonsOn(false)
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        rebuild()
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
            this, 3, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, MacroOverlayService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this, 4, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fps)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Tombol makro aktif — ketuk untuk membuka aplikasi")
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
        val ch = NotificationChannel(CHANNEL_ID, "Tombol Makro", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Notifikasi tombol makro melayang"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun rebuild() {
        removeOverlay()
        if (!Settings.canDrawOverlays(this)) return
        val macros = prefs.macros()
        if (macros.isEmpty()) return
        var index = 0
        for (m in macros) {
            val btn = makeButton(m, index)
            val pos = prefs.macroPos(m.id)
                ?: Pair(dp(8f), dp(150f) + index * dp(84f))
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
            lp.x = pos.first.coerceAtLeast(0)
            lp.y = pos.second.coerceAtLeast(0)
            views.add(Pair(btn, lp))
            runCatching { wm.addView(btn, lp) }
            index++
        }
    }

    private fun makeButton(m: Macro, index: Int): TextView {
        val btn = TextView(this).apply {
            text = m.label
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#04240F"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            includeFontPadding = false
            setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(Color.argb(225, 0x3D, 0xDC, 0x84))
                setStroke(dp(1f), Color.argb(140, 0x1A, 0x40, 0x32))
            }
            elevation = dp(4f).toFloat()
        }
        val wmRef = wm
        btn.setOnTouchListener(object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startX = 0
            private var startY = 0
            private var dragging = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val lp = views.getOrNull(index)?.second ?: return false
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
                            runCatching { wmRef.updateViewLayout(v, lp) }
                        }
                        return dragging
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) {
                            prefs.setMacroPos(m.id, lp.x, lp.y)
                        } else {
                            runMacro(m)
                        }
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> return true
                }
                return false
            }
        })
        return btn
    }

    private fun runMacro(m: Macro) {
        if (!MacroAccessibilityService.isAvailable(this)) {
            Toast.makeText(
                this,
                "Aktifkan aksesibilitas Super Low Graphics dulu di Setelan",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        if (!MacroAccessibilityService.dispatch(m)) {
            Toast.makeText(this, "Layanan makro belum aktif", Toast.LENGTH_SHORT).show()
        }
    }

    private fun removeOverlay() {
        for ((v, _) in views) {
            runCatching { wm.removeView(v) }
        }
        views.clear()
    }

    override fun onDestroy() {
        removeOverlay()
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
