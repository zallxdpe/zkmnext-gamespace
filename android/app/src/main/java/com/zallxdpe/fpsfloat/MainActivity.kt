package com.zallxdpe.fpsfloat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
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
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.zallxdpe.fpsfloat.databinding.ActivityMainBinding
import com.zallxdpe.fpsfloat.databinding.DialogAddGameBinding
import com.zallxdpe.fpsfloat.databinding.DialogAppPickerBinding
import com.zallxdpe.fpsfloat.databinding.DialogMacroBinding
import com.zallxdpe.fpsfloat.databinding.DialogUiSettingsBinding
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var gamesAdapter: GamesAdapter

    private val bg = Executors.newSingleThreadExecutor()
    private var suppressSwitch = false

    private var suppressMacroSwitch = false
    private lateinit var macrosAdapter: MacrosAdapter
    private var macroVb: DialogMacroBinding? = null
    private var pickMode = 0 // 0 = tidak ada, 1 = ketuk, 2 = geser awal, 3 = geser akhir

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
        prefs = Prefs(this)
        if (prefs.uiGlass()) theme.applyStyle(R.style.ThemeOverlay_FpsFloat_Glass, false)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        ViewCompat.setOnApplyWindowInsetsListener(b.scrollRoot) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        b.tvVersion.text = "Versi ${versionName()}"

        applyGlassVisual()
        setupFpsCard()
        setupTextureCard()
        setupGamesCard()
        setupMacroCard()
        setupStatusCard()
        setupPerfCard()
        setupAboutCard()
        b.stripEnv.setOnClickListener { onEnvClick() }
        b.btnUiSettings.setOnClickListener { showUiSettingsDialog() }
    }

    override fun onResume() {
        super.onResume()
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuPermListener) }
        runCatching { Shizuku.addBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        syncOverlayUi()
        syncTextureUi()
        refreshGames()
        refreshMacros()
        syncMacroUi()
        refreshStatusRows()
        syncPerfUi()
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
            val isGame = ai.category == ApplicationInfo.CATEGORY_GAME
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
        return AppEntry(pkg, label, icon, ai.category == ApplicationInfo.CATEGORY_GAME)
    }


    // ====================== TAMPILAN (UI) ======================

    /** Terapkan efek kaca: kaburkan wallpaper dan tipiskan tirai gelap. */
    private fun applyGlassVisual() {
        if (!prefs.uiGlass()) return
        val blur = prefs.uiBlur()
        if (blur > 0) {
            runBg {
                var eff: RenderEffect? = null
                var fallback: Bitmap? = null
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val r = blur.coerceAtLeast(1).toFloat()
                        var e = RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
                        runCatching {
                            val cm = ColorMatrix().apply { setSaturation(1.25f) }
                            e = RenderEffect.createColorMatrixEffect(cm, e)
                        }
                        eff = e
                    } else {
                        // Fallback Android 8-10: cilikno bitmap banjur gedekno maneh (blur murah, enteng)
                        val d = b.bgWallpaper.drawable as? BitmapDrawable
                        val src = d?.bitmap
                        if (src != null && !src.isRecycled) {
                            val w = (src.width / 6).coerceAtLeast(16)
                            val h = (src.height / 6).coerceAtLeast(16)
                            fallback = Bitmap.createScaledBitmap(
                                Bitmap.createScaledBitmap(src, w, h, true), src.width, src.height, true,
                            )
                        }
                    }
                }
                runOnUiThread {
                    runCatching {
                        if (eff != null) b.bgWallpaper.setRenderEffect(eff)
                        else fallback?.let { b.bgWallpaper.setImageBitmap(it) }
                    }
                }
            }
        }
        b.bgScrim.background?.mutate()?.alpha = 105
        applyGlassCards(b.root as ViewGroup)
    }

    /** Kartu kaca cair: isi bening, garis cahya 1dp, sheen gradient. */
    private fun applyGlassCards(vg: ViewGroup) {
        val fill = 0x80141A16.toInt()
        val stroke = 0x2EFFFFFF.toInt()
        for (i in 0 until vg.childCount) {
            val c = vg.getChildAt(i)
            if (c is MaterialCardView) {
                runCatching {
                    c.setCardBackgroundColor(fill)
                    c.strokeColor = stroke
                    c.strokeWidth = dp(1f).toInt().coerceAtLeast(1)
                    c.radius = dp(20f)
                    c.foreground = sheenDrawable()
                }
            } else if (c is ViewGroup) applyGlassCards(c)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    private fun sheenDrawable(): GradientDrawable {
        val g = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0x14FFFFFF, 0x00FFFFFF, 0x0AFFFFFF),
        )
        g.shape = GradientDrawable.RECTANGLE
        g.cornerRadius = dp(20f)
        return g
    }

    private fun showUiSettingsDialog() {
        val vb = DialogUiSettingsBinding.inflate(layoutInflater)
        vb.swGlass.isChecked = prefs.uiGlass()
        vb.sliderBlur.value = prefs.uiBlur().toFloat()
        vb.sliderBlur.isEnabled = prefs.uiGlass()
        vb.swGlass.setOnCheckedChangeListener { _, checked ->
            prefs.setUiGlass(checked)
            vb.sliderBlur.isEnabled = checked
            recreate()
        }
        vb.sliderBlur.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                prefs.setUiBlur(value.toInt())
                applyGlassVisual()
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Pengaturan UI")
            .setView(vb.root)
            .setNegativeButton("Tutup", null)
            .show()
    }

    // ====================== MAKRO & KEYMAPPER ======================

    private fun setupMacroCard() {
        macrosAdapter = MacrosAdapter(
            onEdit = { showMacroDialog(it) },
            onDelete = { confirmDeleteMacro(it) },
        )
        b.rvMacros.layoutManager = LinearLayoutManager(this)
        b.rvMacros.adapter = macrosAdapter
        b.btnAddMacro.setOnClickListener { showMacroDialog(null) }
        b.btnMacroAcc.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { toast("Tidak bisa membuka setelan aksesibilitas") }
        }
        b.swMacroButtons.setOnCheckedChangeListener { _, checked ->
            if (suppressMacroSwitch) return@setOnCheckedChangeListener
            if (checked) {
                if (!Settings.canDrawOverlays(this)) {
                    syncMacroUi()
                    toast("Izinkan tampilan di atas aplikasi dulu")
                    openOverlaySettings()
                } else {
                    prefs.setMacroButtonsOn(true)
                    requestNotifIfNeeded()
                    runCatching {
                        ContextCompat.startForegroundService(
                            this, Intent(this, MacroOverlayService::class.java)
                        )
                    }.onFailure { toast("Gagal memulai tombol makro: ${it.message ?: "tidak diketahui"}") }
                }
            } else {
                prefs.setMacroButtonsOn(false)
                stopService(Intent(this, MacroOverlayService::class.java))
            }
            syncMacroUi()
        }
    }

    private fun syncMacroUi() {
        val acc = MacroAccessibilityService.isAvailable(this)
        val canOverlay = Settings.canDrawOverlays(this)
        suppressMacroSwitch = true
        b.swMacroButtons.isChecked = prefs.isMacroButtonsOn() && canOverlay
        suppressMacroSwitch = false
        b.btnMacroAcc.isVisible = !acc
        if (acc) {
            b.tvMacroAcc.text = "Aksesibilitas aktif - gestur makro siap dijalankan"
            b.tvMacroAcc.setTextColor(ContextCompat.getColor(this, R.color.accent))
        } else {
            b.tvMacroAcc.text = "Aksesibilitas belum aktif - wajib untuk menyuntikkan ketukan/geseran"
            b.tvMacroAcc.setTextColor(ContextCompat.getColor(this, R.color.warn))
        }
    }

    private fun refreshMacros() {
        val list = prefs.macros()
        macrosAdapter.submit(list)
        b.tvMacrosEmpty.isVisible = list.isEmpty()
    }

    private fun macroRefreshOverlay() {
        if (!prefs.isMacroButtonsOn() || !Settings.canDrawOverlays(this)) return
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, MacroOverlayService::class.java)
                    .setAction(MacroOverlayService.ACTION_REFRESH),
            )
        }
    }

    private fun confirmDeleteMacro(m: Macro) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Hapus makro")
            .setMessage("Hapus tombol \"${m.label}\"?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                prefs.setMacros(prefs.macros().filter { it.id != m.id })
                MacroAccessibilityService.cancelAll()
                refreshMacros()
                macroRefreshOverlay()
            }
            .show()
    }

    private fun showMacroDialog(existing: Macro?) {
        val vb = DialogMacroBinding.inflate(layoutInflater)
        macroVb = vb
        if (existing != null) {
            vb.etLabel.setText(existing.label)
            val s0 = existing.steps.firstOrNull()
            when {
                existing.steps.size == 1 && s0?.type == "tap" -> {
                    vb.tgMode.check(R.id.btnModeTap)
                    vb.etX.setText(s0.x1.toString())
                    vb.etY.setText(s0.y1.toString())
                }
                existing.steps.size == 1 && s0?.type == "swipe" -> {
                    vb.tgMode.check(R.id.btnModeSwipe)
                    vb.etX1.setText(s0.x1.toString())
                    vb.etY1.setText(s0.y1.toString())
                    vb.etX2.setText(s0.x2.toString())
                    vb.etY2.setText(s0.y2.toString())
                    vb.etDur.setText(s0.ms.toString())
                }
                else -> {
                    vb.tgMode.check(R.id.btnModeSeq)
                    vb.etScript.setText(Macro.toScript(existing.steps))
                }
            }
            vb.swRepeat.isChecked = existing.repeat
            vb.etRepeatMs.setText(existing.repeatMs.toString())
        } else {
            vb.tgMode.check(R.id.btnModeTap)
            vb.etDur.setText("200")
            vb.etRepeatMs.setText("120")
        }
        syncMacroModeGroups(vb)
        vb.tgMode.addOnButtonCheckedListener { _, _, _ -> syncMacroModeGroups(vb) }
        vb.btnPickTap.setOnClickListener { armPick(1) }
        vb.btnPickSwipe.setOnClickListener { armPick(2) }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) "Tambah makro" else "Ubah makro")
            .setView(vb.root)
            .setPositiveButton(if (existing == null) "Tambah" else "Simpan", null)
            .setNegativeButton("Batal") { _, _ -> macroVb = null }
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val err = saveMacro(vb, existing)
            if (err != null) {
                vb.tvMacroError.text = err
                vb.tvMacroError.isVisible = true
            } else {
                macroVb = null
                dialog.dismiss()
            }
        }
    }

    private fun syncMacroModeGroups(vb: DialogMacroBinding) {
        vb.gTap.isVisible = vb.tgMode.checkedButtonId == R.id.btnModeTap
        vb.gSwipe.isVisible = vb.tgMode.checkedButtonId == R.id.btnModeSwipe
        vb.gSeq.isVisible = vb.tgMode.checkedButtonId == R.id.btnModeSeq
    }

    private fun saveMacro(vb: DialogMacroBinding, existing: Macro?): String? {
        val label = vb.etLabel.text?.toString()?.trim().orEmpty().ifEmpty { "Tombol" }
        val mode = vb.tgMode.checkedButtonId
        val steps: List<MacroStep> = when (mode) {
            R.id.btnModeTap -> {
                val x = vb.etX.text?.toString()?.toIntOrNull()
                val y = vb.etY.text?.toString()?.toIntOrNull()
                if (x == null || y == null || x < 0 || y < 0) {
                    return "Isi koordinat X dan Y (atau pakai Pilih titik di layar)."
                }
                listOf(MacroStep("tap", x, y))
            }
            R.id.btnModeSwipe -> {
                val x1 = vb.etX1.text?.toString()?.toIntOrNull()
                val y1 = vb.etY1.text?.toString()?.toIntOrNull()
                val x2 = vb.etX2.text?.toString()?.toIntOrNull()
                val y2 = vb.etY2.text?.toString()?.toIntOrNull()
                val dur = vb.etDur.text?.toString()?.toLongOrNull() ?: 200L
                if (x1 == null || y1 == null || x2 == null || y2 == null) {
                    return "Isi titik awal dan akhir geseran."
                }
                listOf(MacroStep("swipe", x1, y1, x2, y2, dur.coerceIn(80L, 60000L)))
            }
            else -> {
                val parsed = Macro.parseScript(vb.etScript.text?.toString().orEmpty())
                if (parsed.isEmpty()) {
                    return "Urutan kosong. Format: tap 540,800; wait 100; swipe 100,400 100,900 200"
                }
                parsed
            }
        }
        val repeatMs = vb.etRepeatMs.text?.toString()?.toLongOrNull() ?: 120L
        val macro = Macro(
            existing?.id ?: System.currentTimeMillis(),
            label,
            steps,
            vb.swRepeat.isChecked,
            repeatMs.coerceAtLeast(50L),
        )
        val list = prefs.macros().toMutableList()
        val idx = list.indexOfFirst { it.id == macro.id }
        if (idx >= 0) list[idx] = macro else list.add(macro)
        prefs.setMacros(list)
        refreshMacros()
        macroRefreshOverlay()
        return null
    }

    /** Buka layar transparan untuk memilih titik koordinat. */
    private fun armPick(mode: Int) {
        pickMode = mode
        PickPointActivity.onPicked = { x, y -> onPointPicked(x, y) }
        startActivity(Intent(this, PickPointActivity::class.java))
    }

    private fun onPointPicked(x: Int, y: Int) {
        runOnUiThread {
            val vb = macroVb ?: return@runOnUiThread
            when (pickMode) {
                1 -> {
                    vb.etX.setText(x.toString())
                    vb.etY.setText(y.toString())
                }
                2 -> {
                    vb.etX1.setText(x.toString())
                    vb.etY1.setText(y.toString())
                    pickMode = 3
                    toast("Titik awal: $x,$y - sekarang ketuk titik akhir")
                    startActivity(Intent(this, PickPointActivity::class.java))
                }
                3 -> {
                    vb.etX2.setText(x.toString())
                    vb.etY2.setText(y.toString())
                }
            }
        }
    }

    // ====================== STATUS & IZIN ======================

    // ====================== MODE LANCAR (HP LOW-END) ======================

    private var suppressAnimSwitch = false
    private var suppressPerfSwitch = false

    private fun setupPerfCard() {
        b.btnCleanRam.setOnClickListener { cleanRam() }
        b.btnTrimCaches.setOnClickListener { trimCaches() }
        b.swAnimOff.setOnCheckedChangeListener { _, checked ->
            if (suppressAnimSwitch) return@setOnCheckedChangeListener
            setAnimScale(if (checked) "0.0" else "1.0")
        }
        b.swPerfBatt.setOnCheckedChangeListener { _, checked ->
            if (suppressPerfSwitch) return@setOnCheckedChangeListener
            setBattSaver(checked)
        }
        b.swStayAwake.setOnCheckedChangeListener { _, checked ->
            if (suppressPerfSwitch) return@setOnCheckedChangeListener
            setStayAwake(checked)
        }
        b.swGamePerf.setOnCheckedChangeListener { _, checked ->
            if (suppressPerfSwitch) return@setOnCheckedChangeListener
            setGamePerf(checked)
        }
    }

    private fun cleanRam() {
        b.btnCleanRam.isEnabled = false
        runBg {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val mode = Shell.mode(this)
            val res = if (mode == Shell.Mode.NONE) null else Shell.run(this, "am kill-all")
            try {
                Thread.sleep(600)
            } catch (_: InterruptedException) {
            }
            val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            runOnUiThread {
                b.btnCleanRam.isEnabled = true
                when {
                    mode == Shell.Mode.NONE -> showPerfAdbDialog(
                        "Bersihkan RAM",
                        "adb shell am kill-all",
                    )
                    res == null || res.result.code != 0 -> {
                        val msg = res?.let { it.result.output.ifEmpty { "kode ${it.result.code}" } } ?: "ora dingerteni"
                        toast("Gagal bersihkan RAM: $msg")
                    }
                    else -> {
                        val freed = (after.availMem - before.availMem) / (1024L * 1024L)
                        toast("RAM dibereske, bebas +$freed MB")
                        syncPerfUi()
                    }
                }
            }
        }
    }

    private fun trimCaches() {
        b.btnTrimCaches.isEnabled = false
        runBg {
            val dir = Environment.getDataDirectory().path
            val before = runCatching { StatFs(dir).availableBytes }.getOrDefault(0L)
            val mode = Shell.mode(this)
            val res = if (mode == Shell.Mode.NONE) null else Shell.run(this, "cmd package trim-caches 1024M")
            try {
                Thread.sleep(500)
            } catch (_: InterruptedException) {
            }
            val after = runCatching { StatFs(dir).availableBytes }.getOrDefault(0L)
            runOnUiThread {
                b.btnTrimCaches.isEnabled = true
                when {
                    mode == Shell.Mode.NONE -> showPerfAdbDialog(
                        "Rampingke cache",
                        "adb shell cmd package trim-caches 1024M",
                    )
                    res == null || res.result.code != 0 -> {
                        val msg = res?.let { it.result.output.ifEmpty { "kode ${it.result.code}" } } ?: "ora dingerteni"
                        toast("Gagal rampingke cache: $msg")
                    }
                    else -> {
                        val freed = (after - before) / (1024L * 1024L)
                        toast(if (freed > 0) "Cache dirampingke, ruang bebas +$freed MB" else "Cache dirampingke")
                        syncPerfUi()
                    }
                }
            }
        }
    }

    private fun resetSwitch(sw: com.google.android.material.materialswitch.MaterialSwitch) {
        suppressPerfSwitch = true
        sw.isChecked = false
        suppressPerfSwitch = false
    }

    private fun setAnimScale(v: String) {
        runBg {
            val mode = Shell.mode(this)
            if (mode == Shell.Mode.NONE) {
                runOnUiThread {
                    showPerfAdbDialog(
                        "Matikan animasi sistem",
                        "adb shell settings put global window_animation_scale $v\n" +
                            "adb shell settings put global transition_animation_scale $v\n" +
                            "adb shell settings put global animator_duration_scale $v",
                    )
                    suppressAnimSwitch = true
                    b.swAnimOff.isChecked = false
                    suppressAnimSwitch = false
                }
                return@runBg
            }
            val r = Shell.run(
                this,
                "settings put global window_animation_scale $v && " +
                    "settings put global transition_animation_scale $v && " +
                    "settings put global animator_duration_scale $v",
            )
            runOnUiThread {
                if (r.result.code != 0) {
                    toast("Gagal ngubah animasi: ${r.result.output.ifEmpty { "kode ${r.result.code}" }}")
                    suppressAnimSwitch = true
                    b.swAnimOff.isChecked = false
                    suppressAnimSwitch = false
                } else {
                    toast(if (v == "0.0") "Animasi sistem mati, UI luwih cepet" else "Animasi sistem urung normal")
                    syncPerfUi()
                }
            }
        }
    }

    private fun setBattSaver(on: Boolean) {
        runBg {
            val mode = Shell.mode(this)
            if (mode == Shell.Mode.NONE) {
                runOnUiThread {
                    showPerfAdbDialog(
                        "Matikan hemat baterai",
                        "adb shell settings put global low_power 0",
                    )
                    resetSwitch(b.swPerfBatt)
                }
                return@runBg
            }
            if (on) {
                val cur = Shell.run(this, "settings get global low_power").result.output.trim()
                if (cur == "1" || cur == "0") prefs.setBattBackup(cur)
            }
            val target = if (on) "0" else prefs.battBackup().ifEmpty { "0" }
            val r = Shell.run(this, "settings put global low_power $target")
            runOnUiThread {
                if (r.result.code != 0) {
                    toast("Gagal ngubah hemat baterai: ${r.result.output.ifEmpty { "kode ${r.result.code}" }}")
                    resetSwitch(b.swPerfBatt)
                } else {
                    toast(if (on) "Hemat baterai mati, CPU mbebas" else "Hemat baterai urung normal")
                    syncPerfUi()
                }
            }
        }
    }

    private fun setStayAwake(on: Boolean) {
        runBg {
            val mode = Shell.mode(this)
            if (mode == Shell.Mode.NONE) {
                runOnUiThread {
                    showPerfAdbDialog(
                        "Layar tetap urip saat ngecas",
                        "adb shell settings put global stay_on_while_plugged_in 3",
                    )
                    resetSwitch(b.swStayAwake)
                }
                return@runBg
            }
            val r = Shell.run(this, "settings put global stay_on_while_plugged_in ${if (on) "3" else "0"}")
            runOnUiThread {
                if (r.result.code != 0) {
                    toast("Gagal ngubah setelan cas: ${r.result.output.ifEmpty { "kode ${r.result.code}" }}")
                    resetSwitch(b.swStayAwake)
                } else {
                    toast(if (on) "Layar ora bakal mati nalika ngecas" else "Layar normal maneh nalika ngecas")
                    syncPerfUi()
                }
            }
        }
    }

    private fun setGamePerf(on: Boolean) {
        runBg {
            val mode = Shell.mode(this)
            val games = prefs.games()
            val blocked = mode == Shell.Mode.NONE || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || games.isEmpty()
            if (blocked) {
                runOnUiThread {
                    when {
                        mode == Shell.Mode.NONE -> showPerfAdbDialog(
                            "Mode performa game",
                            "adb shell cmd game set --mode 3 <package.game>",
                        )
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> toast("Mode performa game butuh Android 12+")
                        else -> toast("Tambahke game dhisik ing kartu Launch Game")
                    }
                    resetSwitch(b.swGamePerf)
                }
                return@runBg
            }
            val target = if (on) "3" else "1"
            var ok = 0
            for (pkg in games) {
                if (Shell.run(this, "cmd game set --mode $target $pkg").result.code == 0) ok++
            }
            runOnUiThread {
                prefs.setGamePerfOn(on)
                toast(if (on) "Performa aktif ing $ok/${games.size} game" else "Game balek normal ($ok/${games.size})")
                syncPerfUi()
            }
        }
    }

    private fun syncPerfUi() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val freeGb = mi.availMem / 1073741824.0
        val totalGb = mi.totalMem / 1073741824.0
        b.tvRam.text = String.format(java.util.Locale.US, "RAM bebas %.1f GB saka %.1f GB", freeGb, totalGb)
        runBg {
            val mode = Shell.mode(this)
            var anim: Boolean? = null
            var batt: Boolean? = null
            var stay: Boolean? = null
            if (mode != Shell.Mode.NONE) {
                val r = Shell.run(
                    this,
                    "echo A=\$(settings get global window_animation_scale); " +
                        "echo B=\$(settings get global low_power); " +
                        "echo C=\$(settings get global stay_on_while_plugged_in)",
                )
                val o = r.result.output
                fun grab(k: String): String? = o.lineSequence()
                    .firstOrNull { it.startsWith("$k=") }
                    ?.substringAfter('=')?.trim()
                anim = grab("A")?.toFloatOrNull()?.let { it <= 0.01f }
                batt = grab("B")?.let { it != "1" }
                stay = grab("C")?.let { it == "3" }
            }
            val aAnim = anim
            val aBatt = batt
            val aStay = stay
            val perfOn = prefs.gamePerfOn()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (aAnim == null) {
                    b.swAnimOff.isEnabled = false
                    b.tvAnimStatus.text = "Butuh root / Shizuku (bisa uga ADB)"
                    suppressAnimSwitch = true
                    b.swAnimOff.isChecked = false
                    suppressAnimSwitch = false
                } else {
                    b.swAnimOff.isEnabled = true
                    b.tvAnimStatus.text = if (aAnim) "Animasi mati, hemat HP low-end" else "Animasi aktif"
                    suppressAnimSwitch = true
                    b.swAnimOff.isChecked = aAnim
                    suppressAnimSwitch = false
                }
                if (aBatt == null || aStay == null) {
                    b.swPerfBatt.isEnabled = false
                    b.swStayAwake.isEnabled = false
                    resetSwitch(b.swPerfBatt)
                    resetSwitch(b.swStayAwake)
                } else {
                    b.swPerfBatt.isEnabled = true
                    b.swStayAwake.isEnabled = true
                    suppressPerfSwitch = true
                    b.swPerfBatt.isChecked = aBatt
                    b.swStayAwake.isChecked = aStay
                    suppressPerfSwitch = false
                }
                b.swGamePerf.isEnabled = mode != Shell.Mode.NONE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                suppressPerfSwitch = true
                b.swGamePerf.isChecked = perfOn
                suppressPerfSwitch = false
                b.tvPerfStatus.text = when {
                    mode == Shell.Mode.NONE -> "Tweaks butuh root utawa Shizuku — aktifke lewat strip ing ndhuwur"
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> "Mode performa game butuh Android 12+; tweak liyane siap"
                    else -> "Shizuku/root siap: tweak lancar bisa dieksekusi"
                }
            }
        }
    }

    private fun showPerfAdbDialog(title: String, cmds: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(
                "Butuh akses root / Shizuku. Tanpa iku, jalanke lewat ADB saka PC:\n\n$cmds\n\n" +
                    "Arep tanpa PC? Aktifke Shizuku (wireless debugging) ing HP, banjur bukak maneh aplikasi iki."
            )
            .setNegativeButton("Tutup", null)
            .setPositiveButton("Salin printah") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("slg_cmd", cmds))
                toast("Printah disalin")
            }
            .show()
    }

    private fun setupStatusCard() {
        b.rowIzinOverlay.setOnClickListener { openOverlaySettings() }
        b.rowIzinAcc.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { toast("Tidak bisa membuka setelan aksesibilitas") }
        }
        b.rowIzinNotif.setOnClickListener {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                )
            }.onFailure { toast("Tidak bisa membuka setelan notifikasi") }
        }
        b.rowIzinRoot.setOnClickListener {
            if (Shell.rootAvailable(true)) {
                toast("Root aktif")
            } else {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Root")
                    .setMessage(
                        "Root tidak terdeteksi. Kualitas tekstur tetap bisa dipakai " +
                            "lewat Shizuku atau perintah ADB tanpa root."
                    )
                    .setNegativeButton("Tutup", null)
                    .show()
            }
        }
        b.rowIzinShizuku.setOnClickListener { onEnvClick() }
    }

    private fun refreshStatusRows() {
        val canOverlay = Settings.canDrawOverlays(this)
        setRow(b.dotIzinOverlay, b.tvIzinOverlay, canOverlay, "Diizinkan", "Belum diizinkan - ketuk untuk izinkan")
        val acc = MacroAccessibilityService.isAvailable(this)
        setRow(b.dotIzinAcc, b.tvIzinAcc, acc, "Aktif", "Belum aktif - ketuk untuk buka setelan")
        val notif = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        setRow(b.dotIzinNotif, b.tvIzinNotif, notif, "Diizinkan", "Belum diizinkan - ketuk untuk izinkan")
        runBg {
            val root = Shell.rootAvailable()
            val shizuku = ShizukuBridge.installed(this) && ShizukuBridge.alive() && ShizukuBridge.permitted()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                setRow(b.dotIzinRoot, b.tvIzinRoot, root, "Aktif", "Tidak aktif")
                setRow(b.dotIzinShizuku, b.tvIzinShizuku, shizuku, "Aktif", "Tidak aktif - ketuk untuk atur")
            }
        }
    }

    private fun setRow(dot: View, tv: TextView, ok: Boolean, okText: String, badText: String) {
        tv.text = if (ok) okText else badText
        tv.setTextColor(
            ContextCompat.getColor(this, if (ok) R.color.accent else R.color.muted)
        )
        ViewCompat.setBackgroundTintList(
            dot,
            ColorStateList.valueOf(ContextCompat.getColor(this, if (ok) R.color.accent else R.color.warn)),
        )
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
