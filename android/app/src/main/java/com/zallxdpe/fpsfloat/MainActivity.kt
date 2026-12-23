package com.zallxdpe.fpsfloat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.zallxdpe.fpsfloat.databinding.ActivityMainBinding
import com.zallxdpe.fpsfloat.databinding.DialogAddGameBinding
import com.zallxdpe.fpsfloat.databinding.DialogAppPickerBinding
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var gamesAdapter: GamesAdapter

    private val bg = Executors.newSingleThreadExecutor()
    private var suppressSwitch = false

    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        syncOverlayUi()
        if (prefs.isOverlayOn() && Settings.canDrawOverlays(this)) startOverlayService()
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val shizukuPermListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQ_SHIZUKU) {
            val msg = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                "Izin Shizuku diberikan"
            } else {
                "Izin Shizuku ditolak"
            }
            toast(msg)
            updateEnvStatus()
        }
    }
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { updateEnvStatus() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { updateEnvStatus() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)

        ViewCompat.setOnApplyWindowInsetsListener(b.scrollRoot) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        b.tvVersion.text = "Versi ${versionName()}"

        setupFpsCard()
        setupTextureCard()
        setupGamesCard()
        setupAboutCard()
        b.stripEnv.setOnClickListener { onEnvClick() }
    }

    override fun onResume() {
        super.onResume()
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuPermListener) }
        runCatching { Shizuku.addBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        syncOverlayUi()
        syncTextureUi()
        refreshGames()
        updateEnvStatus()
    }

    override fun onPause() {
        runCatching { Shizuku.removeRequestPermissionResultListener(shizukuPermListener) }
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        super.onPause()
    }

    override fun onDestroy() {
        bg.shutdownNow()
        super.onDestroy()
    }

    // ====================== FPS MELAYANG ======================

    private fun setupFpsCard() {
        b.swFps.isChecked = prefs.isOverlayOn() && Settings.canDrawOverlays(this)
        b.swFps.setOnCheckedChangeListener { _, checked ->
            if (suppressSwitch) return@setOnCheckedChangeListener
            if (checked) {
                if (!Settings.canDrawOverlays(this)) {
                    syncOverlayUi()
                    toast("Izinkan overlay dulu untuk menampilkan FPS")
                    openOverlaySettings()
                } else {
                    prefs.setOverlayOn(true)
                    requestNotifIfNeeded()
                    startOverlayService()
                    syncOverlayUi()
                }
            } else {
                prefs.setOverlayOn(false)
                stopService(Intent(this, FpsOverlayService::class.java))
                syncOverlayUi()
            }
        }

        b.btnOverlayPerm.setOnClickListener { openOverlaySettings() }

        val style = prefs.style()
        b.tgStyle.check(if (style == 1) R.id.btnStyleFull else R.id.btnStyleCompact)
        b.tgStyle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.setStyle(if (checkedId == R.id.btnStyleFull) 1 else 0)
            refreshOverlay()
        }

        b.tgSize.check(
            when (prefs.size()) {
                0 -> R.id.btnSizeSmall
                2 -> R.id.btnSizeLarge
                else -> R.id.btnSizeMedium
            }
        )
        b.tgSize.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.setSize(
                when (checkedId) {
                    R.id.btnSizeSmall -> 0
                    R.id.btnSizeLarge -> 2
                    else -> 1
                }
            )
            refreshOverlay()
        }

        val initialOpacity = ((prefs.opacity().coerceIn(25, 100)) / 5) * 5
        b.sliderOpacity.value = initialOpacity.toFloat()
        b.tvOpacity.text = "$initialOpacity%"
        b.sliderOpacity.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            val v = value.toInt()
            b.tvOpacity.text = "$v%"
            prefs.setOpacity(v)
        }
        b.sliderOpacity.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) = Unit
            override fun onStopTrackingTouch(slider: Slider) = refreshOverlay()
        })
    }

    private fun syncOverlayUi() {
        val canOverlay = Settings.canDrawOverlays(this)
        suppressSwitch = true
        b.swFps.isChecked = prefs.isOverlayOn() && canOverlay
        suppressSwitch = false
        b.btnOverlayPerm.isVisible = !canOverlay
        when {
            !canOverlay -> {
                b.tvOverlayStatus.text = "Izin overlay belum diberikan"
                b.tvOverlayStatus.setTextColor(ContextCompat.getColor(this, R.color.warn))
            }
            prefs.isOverlayOn() -> {
                b.tvOverlayStatus.text = "Overlay aktif — ketuk gelembung untuk berganti gaya"
                b.tvOverlayStatus.setTextColor(ContextCompat.getColor(this, R.color.accent))
            }
            else -> {
                b.tvOverlayStatus.text = "Siap — aktifkan sakelar untuk menampilkan overlay"
                b.tvOverlayStatus.setTextColor(ContextCompat.getColor(this, R.color.muted))
            }
        }
    }

    private fun openOverlaySettings() {
        runCatching {
            overlayPermLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
            )
        }.onFailure { toast("Tidak bisa membuka pengaturan overlay") }
    }

    private fun requestNotifIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun startOverlayService() {
        runCatching {
            ContextCompat.startForegroundService(this, Intent(this, FpsOverlayService::class.java))
        }.onFailure { toast("Gagal memulai overlay: ${it.message ?: "tidak diketahui"}") }
    }

    /** Terapkan ulang setelan gaya/ukuran/opasitas ke service yang sedang jalan. */
    private fun refreshOverlay() {
        if (!prefs.isOverlayOn() || !Settings.canDrawOverlays(this)) return
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, FpsOverlayService::class.java).setAction(FpsOverlayService.ACTION_REFRESH),
            )
        }
    }

    // ====================== KUALITAS TEKSTUR ======================

    private fun setupTextureCard() {
        b.rowPickGame.setOnClickListener { pickTexTarget() }

        b.rgTexLevel.setOnCheckedChangeListener { _, checkedId ->
            val level = when (checkedId) {
                R.id.rbLevelLight -> TextureController.LEVEL_LIGHT
                R.id.rbLevelRetro -> TextureController.LEVEL_RETRO
                R.id.rbLevelBlocky -> TextureController.LEVEL_BLOCKY
                R.id.rbLevelExtreme -> TextureController.LEVEL_EXTREME
                else -> TextureController.LEVEL_ORIGINAL
            }
            prefs.setTexLevel(level)
            b.tvLevelDesc.text = LEVEL_DESCS[level]
        }
        b.swSharp.setOnCheckedChangeListener { _, v -> prefs.setTexSharp(v) }
        b.swDistance.setOnCheckedChangeListener { _, v -> prefs.setTexDistance(v) }

        b.btnApplyTex.setOnClickListener { applyTexture() }
        b.btnRestoreTex.setOnClickListener { restoreTexture() }
        b.btnCopyAdb.setOnClickListener { copyAdb() }
    }

    private fun syncTextureUi() {
        val pkg = prefs.texPkg()
        val entry = pkg?.let { resolveApp(it) }
        when {
            entry != null -> {
                b.tvTexTargetName.text = entry.label
                b.tvTexTargetPkg.text = entry.pkg
                AppIcons.bind(b.ivTexTarget, entry.icon)
            }
            pkg != null -> {
                b.tvTexTargetName.text = pkg
                b.tvTexTargetPkg.text = "Tidak terpasang — ketuk untuk ganti"
                AppIcons.bind(b.ivTexTarget, null)
            }
            else -> {
                b.tvTexTargetName.text = "Pilih game"
                b.tvTexTargetPkg.text = "Ketuk untuk memilih aplikasi"
                AppIcons.bind(b.ivTexTarget, null)
            }
        }

        val level = prefs.texLevel().coerceIn(0, 4)
        val rb = when (level) {
            1 -> b.rbLevelLight
            2 -> b.rbLevelRetro
            3 -> b.rbLevelBlocky
            4 -> b.rbLevelExtreme
            else -> b.rbLevelOriginal
        }
        if (b.rgTexLevel.checkedRadioButtonId != rb.id) b.rgTexLevel.check(rb.id)
        b.tvLevelDesc.text = LEVEL_DESCS[level]

        b.swSharp.isChecked = prefs.texSharp()
        b.swDistance.isChecked = prefs.texDistance()
    }

    private fun pickTexTarget() {
        showAppPicker("Pilih game") { e ->
            prefs.setTexPkg(e.pkg)
            syncTextureUi()
        }
    }

    private fun applyTexture() {
        val pkg = prefs.texPkg()
        if (pkg.isNullOrBlank()) {
            toast("Pilih game dulu")
            pickTexTarget()
            return
        }
        val level = prefs.texLevel()
        val sharp = prefs.texSharp()
        val distance = prefs.texDistance()
        setTexBusy(true)
        runBg {
            val res = TextureController.apply(this, pkg, level, sharp, distance)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                setTexBusy(false)
                showTexOutput(res.log)
                updateEnvStatus()
            }
        }
    }

    private fun restoreTexture() {
        setTexBusy(true)
        runBg {
            val res = TextureController.restore(this)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                setTexBusy(false)
                showTexOutput(res.log)
                updateEnvStatus()
            }
        }
    }

    private fun setTexBusy(busy: Boolean) {
        b.btnApplyTex.isEnabled = !busy
        b.btnRestoreTex.isEnabled = !busy
        b.btnCopyAdb.isEnabled = !busy
    }

    private fun showTexOutput(text: String) {
        b.tvTexOutput.text = text
        b.boxTexOutput.isVisible = true
        b.boxTexOutput.post {
            b.scrollRoot.smoothScrollTo(0, relTop(b.boxTexOutput))
        }
    }

    /** Posisi view relatif terhadap isi NestedScrollView. */
    private fun relTop(v: View): Int {
        var top = 0
        var cur: View? = v
        while (cur != null && cur !== b.scrollRoot) {
            top += cur.top
            cur = cur.parent as? View
        }
        return top
    }

    private fun copyAdb() {
        val pkg = prefs.texPkg()
        if (pkg.isNullOrBlank()) {
            toast("Pilih game dulu")
            pickTexTarget()
            return
        }
        val cmd = TextureController.adbCommands(
            this, pkg, prefs.texLevel(), prefs.texSharp(), prefs.texDistance()
        )
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("adb", cmd))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            toast("Perintah ADB disalin")
        }
    }

    // ====================== LAUNCH GAME ======================

    private fun setupGamesCard() {
        gamesAdapter = GamesAdapter(
            onClick = { e -> launchGame(e) },
            onDelete = { e -> confirmDeleteGame(e) },
        )
        b.rvGames.layoutManager = LinearLayoutManager(this)
        b.rvGames.adapter = gamesAdapter
        b.btnAddGame.setOnClickListener { showAddGameDialog() }
        refreshGames()
    }

    private fun refreshGames() {
        val items = prefs.games().map { pkg ->
            resolveApp(pkg) ?: AppEntry(pkg, pkg, null, false)
        }
        gamesAdapter.submit(items)
        b.tvGamesEmpty.isVisible = items.isEmpty()
        b.rvGames.isVisible = items.isNotEmpty()
    }

    private fun launchGame(e: AppEntry) {
        val intent = packageManager.getLaunchIntentForPackage(e.pkg)
        if (intent == null) {
            toast("${e.label} tidak terpasang di perangkat")
            return
        }
        runCatching { startActivity(intent) }
            .onFailure { toast("Gagal membuka ${e.label}") }
    }

    private fun confirmDeleteGame(e: AppEntry) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Hapus game?")
            .setMessage("${e.label} akan dihapus dari daftar Launch Game.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                prefs.removeGame(e.pkg)
                refreshGames()
            }
            .show()
    }

    private fun showAddGameDialog() {
        val vb = DialogAddGameBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(this)
            .setView(vb.root)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", null)
            .create()

        vb.btnPickInstalled.setOnClickListener {
            showAppPicker("Pilih aplikasi") { e ->
                vb.etPkg.setText(e.pkg)
                vb.etPkg.setSelection(e.pkg.length)
                vb.tvAddError.isVisible = false
            }
        }

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pkg = vb.etPkg.text?.toString()?.trim().orEmpty()
                if (pkg.isEmpty()) {
                    showAddError(vb, "Masukkan package name dulu.")
                    return@setOnClickListener
                }
                val entry = resolveApp(pkg)
                if (entry == null) {
                    showAddError(vb, "Package \"$pkg\" tidak ditemukan atau tidak punya launcher.")
                    return@setOnClickListener
                }
                if (!prefs.addGame(pkg)) {
                    showAddError(vb, "${entry.label} sudah ada di daftar.")
                    return@setOnClickListener
                }
                refreshGames()
                dialog.dismiss()
                toast("${entry.label} ditambahkan")
            }
        }
        dialog.show()
    }

    private fun showAddError(vb: DialogAddGameBinding, msg: String) {
        vb.tvAddError.text = msg
        vb.tvAddError.isVisible = true
    }

    // ====================== KARTU TENTANG ======================

    private fun setupAboutCard() {
        b.rowTiktok.setOnClickListener { openUrl("https://www.tiktok.com/@lazpa_vibecoder") }
        b.rowTelegram.setOnClickListener { openUrl("https://t.me/ZUANVFXPROJECT3") }
        b.rowTelegramChat.setOnClickListener { openUrl("https://t.me/zuanvfx01project3chat") }
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { toast("Tidak ada aplikasi untuk membuka tautan") }
    }

    // ====================== STATUS AKSES (ROOT / SHIZUKU) ======================

    private fun updateEnvStatus() {
        runBg {
            val root = Shell.rootAvailable()
            val installed = ShizukuBridge.installed(this)
            val alive = ShizukuBridge.alive()
            val permitted = ShizukuBridge.permitted()

            val (text, colorRes) = when {
                root -> "Akses root aktif — kualitas tekstur siap" to R.color.accent
                permitted -> "Shizuku aktif — kualitas tekstur siap" to R.color.accent
                installed && alive -> "Shizuku aktif, izin belum diberikan — ketuk untuk izin" to R.color.warn
                installed -> "Shizuku terpasang, service belum berjalan — ketuk untuk buka" to R.color.warn
                else -> "Tanpa root / Shizuku — kualitas tekstur lewat ADB" to R.color.muted
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                b.tvEnvStatus.text = text
                b.tvEnvStatus.setTextColor(ContextCompat.getColor(this, colorRes))
                ViewCompat.setBackgroundTintList(b.dotEnv, ColorStateList.valueOf(ContextCompat.getColor(this, colorRes)))
            }
        }
    }

    private fun onEnvClick() {
        if (Shell.rootAvailable()) {
            toast("Akses root sudah aktif")
            return
        }
        if (!ShizukuBridge.installed(this)) {
            showShizukuHelp()
            return
        }
        if (!ShizukuBridge.alive()) {
            openShizukuApp()
            return
        }
        if (!ShizukuBridge.permitted()) {
            val sent = ShizukuBridge.requestPermission(REQ_SHIZUKU)
            if (!sent) toast("Shizuku belum siap — buka aplikasi Shizuku dulu")
            return
        }
        toast("Shizuku sudah aktif untuk aplikasi ini")
    }

    private fun showShizukuHelp() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Shizuku belum terpasang")
            .setMessage(
                "Shizuku memberi akses shell tanpa root supaya kualitas tekstur bisa diterapkan langsung dari HP.\n\n" +
                    "Pasang aplikasi Shizuku dari rilis resmi GitHub, aktifkan lewat menu Shizuku " +
                    "(Wireless debugging), lalu buka lagi aplikasi ini."
            )
            .setNegativeButton("Tutup", null)
            .setPositiveButton("Buka halaman rilis") { _, _ ->
                openUrl("https://github.com/RikkaApps/Shizuku/releases")
            }
            .show()
    }

    private fun openShizukuApp() {
        val intent = packageManager.getLaunchIntentForPackage(ShizukuBridge.PACKAGE)
        if (intent == null) {
            toast("Aplikasi Shizuku tidak ditemukan")
            return
        }
        runCatching { startActivity(intent) }.onFailure { toast("Gagal membuka Shizuku") }
    }

    // ====================== PENDUKUNG ======================

    /** Dialog pemilih aplikasi: cari lewat kolom pencarian, pilih satu untuk langsung ditutup. */
    private fun showAppPicker(title: String, onPicked: (AppEntry) -> Unit) {
        val vb = DialogAppPickerBinding.inflate(layoutInflater)
        vb.tvPickerTitle.text = title
        val adapter = AppPickerAdapter { e ->
            activePicker?.dismiss()
            onPicked(e)
        }
        vb.rvApps.layoutManager = LinearLayoutManager(this)
        vb.rvApps.adapter = adapter
        adapter.submit(loadLaunchableApps())
        val empty = adapter.isEmpty()
        vb.rvApps.isVisible = !empty
        vb.tvNoApps.isVisible = empty

        vb.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                adapter.filter(s?.toString().orEmpty())
                val none = adapter.isEmpty()
                vb.rvApps.isVisible = !none
                vb.tvNoApps.isVisible = none
            }
        })

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(vb.root)
            .setNegativeButton("Batal", null)
            .create()
        dialog.setOnDismissListener { if (activePicker === dialog) activePicker = null }
        activePicker = dialog
        dialog.show()
    }

    private var activePicker: AlertDialog? = null

    private fun loadLaunchableApps(): List<AppEntry> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val seen = HashSet<String>()
        val list = ArrayList<AppEntry>()
        for (ri in resolved) {
            val ai = ri.activityInfo?.applicationInfo ?: continue
            if (!seen.add(ai.packageName)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(ai.packageName)
            val icon: Drawable? = runCatching { ri.loadIcon(pm) }.getOrNull()
            val isGame = (ai.flags and ApplicationInfo.FLAG_GAME) != 0
            list.add(AppEntry(ai.packageName, label, icon, isGame))
        }
        return list.sortedWith(
            compareByDescending<AppEntry> { it.isGame }.thenBy { it.label.lowercase() }
        )
    }

    /** Cari aplikasi terpasang + pastikan punya launcher; null kalau tidak ada. */
    private fun resolveApp(pkg: String): AppEntry? {
        if (pkg.isBlank() || pkg.contains(' ') || !pkg.contains('.')) return null
        val pm = packageManager
        if (pm.getLaunchIntentForPackage(pkg) == null) return null
        val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return null
        val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg)
        val icon: Drawable? = runCatching { pm.getApplicationIcon(ai) }.getOrNull()
        return AppEntry(pkg, label, icon, (ai.flags and ApplicationInfo.FLAG_GAME) != 0)
    }

    private fun versionName(): String = runCatching {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0.0"
    }.getOrDefault("2.0.0")

    private fun runBg(block: () -> Unit) {
        if (bg.isShutdown) return
        runCatching { bg.execute(block) }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val REQ_SHIZUKU = 4201

        private val LEVEL_DESCS = arrayOf(
            "Tanpa override — tekstur memakai kualitas bawaan game.",
            "Mipmap tekstur jadi lebih kasar (forceNearestMipFiltering).",
            "Semua tekstur di-sampling nearest, tanpa penghalusan (forceNearestFiltering).",
            "Tekstur dan mipmap jadi kotak-kotak (forceNearest*).",
            "Kotak-kotak plus detail cepat memudar di kejauhan (forceNearest* + forceTextureLodOffset1).",
        )
    }
}
