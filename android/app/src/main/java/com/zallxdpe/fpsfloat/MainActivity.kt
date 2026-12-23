package com.zallxdpe.fpsfloat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.SimpleAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.zallxdpe.fpsfloat.databinding.ActivityMainBinding
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private val io = Executors.newSingleThreadExecutor()
    private var restoringUi = false
    private var pendingEnable = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)
        setupFpsCard()
        setupTextureCard()
        loadTextureState()
    }

    // ======================= FPS MELAYANG =======================

    private fun setupFpsCard() {
        b.swFps.setOnCheckedChangeListener { _, checked ->
            if (restoringUi) return@setOnCheckedChangeListener
            if (checked) {
                if (!Settings.canDrawOverlays(this)) {
                    restoringUi = true
                    b.swFps.isChecked = false
                    restoringUi = false
                    pendingEnable = true
                    Toast.makeText(this, "Wenehi izin overlay dhisik", Toast.LENGTH_SHORT).show()
                    requestOverlayPermission()
                } else {
                    ensureNotificationPermission()
                    prefs.setOverlayOn(true)
                    startOverlayService()
                }
            } else {
                pendingEnable = false
                prefs.setOverlayOn(false)
                stopService(Intent(this, FpsOverlayService::class.java))
            }
            refreshOverlayStatus()
        }

        b.btnOverlayPerm.setOnClickListener { requestOverlayPermission() }

        b.rgStyle.setOnCheckedChangeListener { _, id ->
            if (restoringUi) return@setOnCheckedChangeListener
            prefs.setStyle(if (id == R.id.rbStyleFull) 1 else 0)
            refreshOverlayService()
        }

        b.rgSize.setOnCheckedChangeListener { _, id ->
            if (restoringUi) return@setOnCheckedChangeListener
            prefs.setSize(
                when (id) {
                    R.id.rbSizeSmall -> 0
                    R.id.rbSizeLarge -> 2
                    else -> 1
                }
            )
            refreshOverlayService()
        }

        b.sliderOpacity.addOnChangeListener { _, value, fromUser ->
            if (restoringUi || !fromUser) return@addOnChangeListener
            val v = value.toInt()
            prefs.setOpacity(v)
            b.tvOpacity.text = "Opasitas overlay: $v%"
            refreshOverlayService()
        }
    }

    private fun requestOverlayPermission() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (t: Throwable) {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                .onFailure {
                    Toast.makeText(this, "Ora bisa mbukak setelan overlay", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                11
            )
        }
    }

    private fun startOverlayService() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, FpsOverlayService::class.java).setAction(FpsOverlayService.ACTION_REFRESH)
        )
    }

    private fun refreshOverlayService() {
        if (prefs.isOverlayOn() && Settings.canDrawOverlays(this)) startOverlayService()
    }

    private fun refreshOverlayStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        b.tvStatusOverlay.text = when {
            overlayOk && prefs.isOverlayOn() -> "Izin overlay: ✓ aktif — gelembung FPS katon ing layar"
            overlayOk -> "Izin overlay: ✓ diwenehake"
            else -> "Izin overlay: ✗ durung diwenehake"
        }
        b.btnOverlayPerm.text =
            if (overlayOk) "Setelan izin overlay" else "Wenehi izin overlay"
    }

    // ======================= KUALITAS TEKSTUR =======================

    private fun setupTextureCard() {
        b.btnPickApp.setOnClickListener { showAppPicker() }

        b.rgTexLevel.setOnCheckedChangeListener { _, id ->
            if (restoringUi) return@setOnCheckedChangeListener
            prefs.setTexLevel(levelFromId(id))
        }

        b.swSharp.setOnCheckedChangeListener { _, v ->
            if (!restoringUi) prefs.setTexSharp(v)
        }
        b.swDistance.setOnCheckedChangeListener { _, v ->
            if (!restoringUi) prefs.setTexDistance(v)
        }

        b.btnApplyTex.setOnClickListener { applyTexture() }
        b.btnRestoreTex.setOnClickListener { restoreTexture() }
        b.btnCopyAdb.setOnClickListener { copyAdbCommands() }
    }

    private fun levelFromId(id: Int): Int = when (id) {
        R.id.rbLevelLight -> TextureController.LEVEL_LIGHT
        R.id.rbLevelRetro -> TextureController.LEVEL_RETRO
        R.id.rbLevelBlocky -> TextureController.LEVEL_BLOCKY
        R.id.rbLevelExtreme -> TextureController.LEVEL_EXTREME
        else -> TextureController.LEVEL_ORIGINAL
    }

    private fun idFromLevel(level: Int): Int = when (level) {
        TextureController.LEVEL_LIGHT -> R.id.rbLevelLight
        TextureController.LEVEL_RETRO -> R.id.rbLevelRetro
        TextureController.LEVEL_BLOCKY -> R.id.rbLevelBlocky
        TextureController.LEVEL_EXTREME -> R.id.rbLevelExtreme
        else -> R.id.rbLevelOriginal
    }

    private fun appLabel(pkg: String): String = runCatching {
        val info = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(pkg)

    private fun loadTextureState() {
        restoringUi = true
        val pkg = prefs.texPkg()
        b.tvPickedApp.text = if (pkg.isNullOrEmpty()) "Durung dipilih" else "${appLabel(pkg)}\n$pkg"
        b.rgTexLevel.check(idFromLevel(prefs.texLevel()))
        b.swSharp.isChecked = prefs.texSharp()
        b.swDistance.isChecked = prefs.texDistance()
        restoringUi = false
        b.tvTexOutput.text = "Pilih game, level tekstur, banjur Terapkan.\nLevel Asli = mbusak override ANGLE kanggo game kasebut."
    }

    private fun showAppPicker() {
        io.execute {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
            val seen = HashSet<String>()
            val items = ArrayList<Pair<String, String>>()
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == packageName) continue
                if (!seen.add(pkg)) continue
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                items.add(label to pkg)
            }
            items.sortBy { it.first.lowercase() }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val rows: List<Map<String, Any>> = items.map {
                    mapOf<String, Any>("label" to it.first, "pkg" to it.second)
                }
                val adapter = SimpleAdapter(
                    this,
                    rows,
                    android.R.layout.simple_list_item_2,
                    arrayOf("label", "pkg"),
                    intArrayOf(android.R.id.text1, android.R.id.text2)
                )
                AlertDialog.Builder(this)
                    .setTitle("Pilih game / aplikasi")
                    .setAdapter(adapter) { _, which ->
                        val (label, pkg) = items[which]
                        prefs.setTexPkg(pkg)
                        b.tvPickedApp.text = "$label\n$pkg"
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        }
    }

    private fun applyTexture() {
        val pkg = prefs.texPkg()
        if (pkg.isNullOrEmpty()) {
            Toast.makeText(this, "Pilih game dhisik", Toast.LENGTH_SHORT).show()
            return
        }
        val level = prefs.texLevel()
        val sharp = prefs.texSharp()
        val distance = prefs.texDistance()
        b.tvTexOutput.text = "Ngolah... (yen ana dialog root, enteni / wenehi izin)"
        io.execute {
            val res = TextureController.apply(this, pkg, level, sharp, distance)
            runOnUiThread {
                if (!isFinishing) b.tvTexOutput.text = res.log
            }
        }
    }

    private fun restoreTexture() {
        b.tvTexOutput.text = "Mbalekake setelan asli..."
        io.execute {
            val res = TextureController.restore(this)
            runOnUiThread {
                if (!isFinishing) b.tvTexOutput.text = res.log
            }
        }
    }

    private fun copyAdbCommands() {
        val restoreCmds = TextureController.adbRestoreCommands(this)
        val pkg = prefs.texPkg()
        val applyCmds = if (!pkg.isNullOrEmpty()) {
            TextureController.adbCommands(this, pkg, prefs.texLevel(), prefs.texSharp(), prefs.texDistance())
        } else null

        val text = buildString {
            if (applyCmds != null) {
                append("# Terapake kanggo ").append(pkg).append('\n')
                append(applyCmds).append('\n')
            }
            if (restoreCmds != null) {
                append("\n# Mbalekake setelan asli\n").append(restoreCmds).append('\n')
            }
        }.trim()

        if (text.isEmpty()) {
            Toast.makeText(this, "Pilih game dhisik (utawa ora ana perintah)", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("adb angle", text))
        Toast.makeText(this, "Perintah ADB disalin — tempel ing terminal PC", Toast.LENGTH_SHORT).show()
        b.tvTexOutput.text = "Perintah ADB (jalanke saka PC nganggo USB debugging / wireless debugging):\n\n$text"
    }

    // ======================= STATUS LINGKUNGAN =======================

    private fun refreshEnvironment() {
        val angleInstalled = runCatching {
            packageManager.getPackageInfo("com.android.angle", 0)
        }.isSuccess
        b.tvAngleStatus.text = if (angleInstalled) {
            "ANGLE: ✓ paket sistem com.android.angle ketemu"
        } else {
            "ANGLE: ? paket com.android.angle ora ketemu — tekstur mung mlaku yen ROM ndhukung ANGLE (umume Android 12+)"
        }

        io.execute {
            val root = Shell.hasRoot()
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                b.tvRootStatus.text = if (root) {
                    "Akses root: ✓ kasedhiya (su) — Terapkan bisa langsung"
                } else {
                    "Akses root: ✗ ora ana — gunakake tombol ADB (utawa level Asli aman tanpa root)"
                }
            }
        }
    }

    // ======================= LIFECYCLE =======================

    override fun onResume() {
        super.onResume()
        val canOverlay = Settings.canDrawOverlays(this)

        if (pendingEnable && canOverlay) {
            pendingEnable = false
            ensureNotificationPermission()
            prefs.setOverlayOn(true)
            startOverlayService()
        }
        if (!canOverlay && prefs.isOverlayOn()) prefs.setOverlayOn(false)

        restoringUi = true
        b.swFps.isChecked = prefs.isOverlayOn()
        b.rgStyle.check(if (prefs.style() == 1) R.id.rbStyleFull else R.id.rbStyleCompact)
        b.rgSize.check(
            when (prefs.size()) {
                0 -> R.id.rbSizeSmall
                2 -> R.id.rbSizeLarge
                else -> R.id.rbSizeMedium
            }
        )
        val op = prefs.opacity().coerceIn(25, 100)
        b.sliderOpacity.value = op.toFloat()
        b.tvOpacity.text = "Opasitas overlay: $op%"
        restoringUi = false

        if (prefs.isOverlayOn() && canOverlay && !FpsOverlayService.isRunning) {
            startOverlayService()
        }
        refreshOverlayStatus()
        refreshEnvironment()
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }
}
