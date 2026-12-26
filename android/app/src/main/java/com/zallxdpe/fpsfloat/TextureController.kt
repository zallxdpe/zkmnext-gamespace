package com.zallxdpe.fpsfloat

import android.content.Context
import android.os.Build
import android.provider.Settings

/**
 * "Kualitas Tekstur" per-game lewat override ANGLE resmi Android:
 *
 *  - Settings.Global `angle_gl_driver_selection_pkgs` + `angle_gl_driver_selection_values`
 *    memilih game tertentu supaya memakai driver ANGLE.
 *  - Settings.Global `angle_egl_features`
 *    daftar fitur ANGLE yang dipaksakan, dipisah ':' untuk tiap game (urutannya sama
 *    dengan daftar pkgs).
 *
 * Menulis Settings.Global dari aplikasi butuh akses root (su) atau Shizuku. Kalau tidak ada,
 * aplikasi menyediakan perintah `adb shell` untuk dijalankan dari PC.
 *
 * Fitur ANGLE yang dipakai (nama asli dari google/angle include/platform/autogen/FeaturesVk_autogen.h):
 *   forceNearestFiltering       - semua sampling tekstur jadi nearest (kotak-kotak)
 *   forceNearestMipFiltering    - mipmap pakai nearest (agak kasar di kejauhan)
 *   forceNearest*               - wildcard untuk dua di atas
 *   forceTextureLodOffset1      - LOD digeser 1 tingkat (detail lebih cepat hilang)
 */
object TextureController {
    const val K_PKGS = "angle_gl_driver_selection_pkgs"
    const val K_VALS = "angle_gl_driver_selection_values"
    const val K_FEATS = "angle_egl_features"

    const val LEVEL_ORIGINAL = 0
    const val LEVEL_LIGHT = 1
    const val LEVEL_RETRO = 2
    const val LEVEL_BLOCKY = 3
    const val LEVEL_EXTREME = 4

    val LEVEL_LABELS = arrayOf("Asli", "Ringan", "Retro", "Blocky", "Ekstrem")

    data class Current(val pkgs: List<String>, val values: List<String>, val feats: List<String>)

    private fun splitCsv(raw: String?): List<String> {
        if (raw.isNullOrBlank() || raw == "null") return emptyList()
        return raw.split(",").map { it.trim() }
    }

    fun readCurrent(ctx: Context): Current {
        val cr = ctx.contentResolver
        val pkgs = splitCsv(runCatching { Settings.Global.getString(cr, K_PKGS) }.getOrNull())
            .filter { it.isNotEmpty() }
        val vals = splitCsv(runCatching { Settings.Global.getString(cr, K_VALS) }.getOrNull()).toMutableList()
        val feats = splitCsv(runCatching { Settings.Global.getString(cr, K_FEATS) }.getOrNull()).toMutableList()
        while (vals.size < pkgs.size) vals.add("default")
        while (feats.size < pkgs.size) feats.add("")
        return Current(pkgs, vals, feats)
    }

    /** Feature string ANGLE untuk level + opsi tambahan; null berarti asli (tanpa override). */
    fun buildFeatures(level: Int, sharp: Boolean, distance: Boolean): String? {
        if (level == LEVEL_ORIGINAL) return null
        val set = LinkedHashSet<String>()
        when (level) {
            LEVEL_LIGHT -> set.add("forceNearestMipFiltering")
            LEVEL_RETRO -> set.add("forceNearestFiltering")
            LEVEL_BLOCKY -> {
                set.add("forceNearestFiltering")
                set.add("forceNearestMipFiltering")
            }
            LEVEL_EXTREME -> {
                set.add("forceNearestFiltering")
                set.add("forceNearestMipFiltering")
                set.add("forceTextureLodOffset1")
            }
        }
        if (sharp) set.add("forceNearestFiltering")
        if (distance) set.add("forceTextureLodOffset1")
        // Keduanya filter nearest -> ringkas jadi wildcard ANGLE (lebih pendek, hasil sama).
        if (set.contains("forceNearestFiltering") && set.contains("forceNearestMipFiltering")) {
            set.remove("forceNearestFiltering")
            set.remove("forceNearestMipFiltering")
            set.add("forceNearest*")
        }
        return set.joinToString(":")
    }

    fun updated(cur: Current, pkg: String, features: String?): Current {
        val pkgs = cur.pkgs.toMutableList()
        val vals = cur.values.toMutableList()
        val feats = cur.feats.toMutableList()
        while (vals.size < pkgs.size) vals.add("default")
        while (feats.size < pkgs.size) feats.add("")
        val idx = pkgs.indexOf(pkg)
        if (features == null) {
            if (idx >= 0) {
                pkgs.removeAt(idx)
                vals.removeAt(idx)
                feats.removeAt(idx)
            }
        } else if (idx >= 0) {
            vals[idx] = "angle"
            feats[idx] = features
        } else {
            pkgs.add(pkg)
            vals.add("angle")
            feats.add(features)
        }
        return Current(pkgs, vals, feats)
    }

    private fun shQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    private fun settingCmd(key: String, value: String): String =
        if (value.isEmpty()) "settings delete global $key"
        else "settings put global $key ${shQuote(value)}"

    private fun writeCommands(next: Current, forceStopPkg: String?): String {
        val parts = ArrayList<String>()
        parts.add(settingCmd(K_PKGS, next.pkgs.joinToString(",")))
        parts.add(settingCmd(K_VALS, next.values.joinToString(",")))
        parts.add(settingCmd(K_FEATS, next.feats.joinToString(",")))
        if (!forceStopPkg.isNullOrEmpty()) parts.add("am force-stop ${shQuote(forceStopPkg)}")
        return parts.joinToString(" ; ")
    }

    data class ApplyResult(val ok: Boolean, val log: String, val features: String?)

    private val NO_ACCESS_NOTE =
        "[!] Belum ada akses root atau Shizuku. Izinkan Shizuku (atau aktifkan root), lalu coba lagi — " +
            "atau salin perintah ADB untuk dijalankan dari PC.\n"

    /**
     * Status dukungan ANGLE di perangkat ini.
     * Android 12+ memilih driver ANGLE per-aplikasi lewat Settings.Global, dan driver
     * ANGLE biasanya berupa APK terpisah (com.google.android.angle). Android 10-11
     * tidak punya pemilihan per-aplikasi, jadi override bisa tidak berpengaruh.
     */
    fun angleStatus(ctx: Context): String {
        val sdk = Build.VERSION.SDK_INT
        val angleApk = runCatching {
            ctx.packageManager.getPackageInfo("com.google.android.angle", 0)
        }.isSuccess
        val keys = runCatching {
            Settings.Global.getString(ctx.contentResolver, "angle_gl_driver_all_angle") != null ||
                Settings.Global.getString(ctx.contentResolver, K_PKGS) != null
        }.getOrDefault(false)
        return when {
            sdk >= 31 && angleApk ->
                "didukung — driver ANGLE terpasang (com.google.android.angle), Android $sdk."
            sdk >= 31 ->
                "Android $sdk mendukung override ANGLE; kalau driver ANGLE tidak terpasang, game tetap memakai driver bawaan (tanpa efek)."
            keys ->
                "kunci ANGLE ada di Android $sdk — override dicoba, hasil tergantung dukungan vendor."
            else ->
                "Android $sdk tanpa mekanisme ANGLE — override kemungkinan tidak berpengaruh di perangkat ini."
        }
    }

    fun apply(ctx: Context, pkg: String, level: Int, sharp: Boolean, distance: Boolean): ApplyResult {
        val prefs = Prefs(ctx)
        val features = buildFeatures(level, sharp, distance)
        val cur = readCurrent(ctx)
        val next = updated(cur, pkg, features)
        val log = StringBuilder()
        log.append("Paket   : ").append(pkg).append('\n')
        log.append("Level   : ").append(LEVEL_LABELS.getOrElse(level) { "?" })
            .append(if (sharp) " + piksel tajam" else "")
            .append(if (distance) " + batas jarak" else "").append('\n')
        log.append("Fitur   : ").append(features ?: "(asli, tanpa override)").append('\n')
        log.append("pkgs    : ").append(next.pkgs.joinToString(",")).append('\n')
        log.append("values  : ").append(next.values.joinToString(",")).append('\n')
        log.append("features: ").append(next.feats.joinToString(",")).append('\n')
        log.append("ANGLE   : ").append(angleStatus(ctx)).append('\n')

        val mode = Shell.mode(ctx)
        if (mode == Shell.Mode.NONE) {
            log.append('\n').append(NO_ACCESS_NOTE)
            return ApplyResult(false, log.toString(), features)
        }
        log.append("Akses   : ").append(if (mode == Shell.Mode.ROOT) "root (su)" else "Shizuku").append("\n\n")

        runCatching {
            if (!prefs.backupValid()) {
                prefs.saveBackup(
                    cur.pkgs.joinToString(","),
                    cur.values.joinToString(","),
                    cur.feats.joinToString(","),
                )
            }
        }
        val res = Shell.run(ctx, writeCommands(next, pkg), 25).result
        if (res.code != 0) {
            log.append("[!] Gagal (kode ").append(res.code).append("): ")
                .append(res.output.take(600)).append('\n')
            return ApplyResult(false, log.toString(), features)
        }
        prefs.setLastTexPkg(pkg)
        if (features == null && next.pkgs.isEmpty()) prefs.setBackupValid(false)
        log.append("[OK] Selesai. Game dihentikan paksa — buka lagi game-nya untuk melihat hasilnya.\n")
        if (res.output.isNotBlank()) log.append("Output: ").append(res.output).append('\n')
        return ApplyResult(true, log.toString(), features)
    }

    fun restore(ctx: Context): ApplyResult {
        val prefs = Prefs(ctx)
        if (!prefs.backupValid()) {
            return ApplyResult(false, "Tidak ada backup setelan yang perlu dipulihkan.", null)
        }
        val restored = Current(
            splitCsv(prefs.backup("pkgs")).filter { it.isNotEmpty() },
            splitCsv(prefs.backup("values")),
            splitCsv(prefs.backup("feats")),
        ).let { c ->
            val v = c.values.toMutableList()
            while (v.size < c.pkgs.size) v.add("default")
            val f = c.feats.toMutableList()
            while (f.size < c.pkgs.size) f.add("")
            Current(c.pkgs, v, f)
        }
        val log = StringBuilder()
        log.append("Memulihkan setelan ANGLE asli:\n")
        log.append("pkgs    : ").append(restored.pkgs.joinToString(",")).append('\n')
        log.append("values  : ").append(restored.values.joinToString(",")).append('\n')
        log.append("features: ").append(restored.feats.joinToString(",")).append('\n')

        val mode = Shell.mode(ctx)
        if (mode == Shell.Mode.NONE) {
            log.append('\n').append(NO_ACCESS_NOTE)
            return ApplyResult(false, log.toString(), null)
        }
        val res = Shell.run(ctx, writeCommands(restored, prefs.lastTexPkg()), 25).result
        if (res.code != 0) {
            log.append("\n[!] Gagal (kode ").append(res.code).append("): ")
                .append(res.output.take(600)).append('\n')
            return ApplyResult(false, log.toString(), null)
        }
        prefs.setBackupValid(false)
        prefs.setLastTexPkg(null)
        log.append("\n[OK] Setelan ANGLE sudah kembali seperti semula.\n")
        return ApplyResult(true, log.toString(), null)
    }

    /** Perintah adb (dijalankan dari PC) untuk pengguna tanpa root/Shizuku. */
    fun adbCommands(ctx: Context, pkg: String, level: Int, sharp: Boolean, distance: Boolean): String {
        val next = updated(readCurrent(ctx), pkg, buildFeatures(level, sharp, distance))
        return writeCommands(next, pkg).split(" ; ").joinToString("\n") { "adb shell $it" }
    }

    fun adbRestoreCommands(ctx: Context): String? {
        val prefs = Prefs(ctx)
        if (!prefs.backupValid()) return null
        val c = splitCsv(prefs.backup("pkgs")).filter { it.isNotEmpty() }
        val v = splitCsv(prefs.backup("values")).toMutableList()
        while (v.size < c.size) v.add("default")
        val f = splitCsv(prefs.backup("feats")).toMutableList()
        while (f.size < c.size) f.add("")
        val next = Current(c, v, f)
        return writeCommands(next, prefs.lastTexPkg()).split(" ; ").joinToString("\n") { "adb shell $it" }
    }
}
