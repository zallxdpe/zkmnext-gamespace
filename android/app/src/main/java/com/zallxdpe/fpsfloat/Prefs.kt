package com.zallxdpe.fpsfloat

import android.content.Context
import org.json.JSONArray

/** Penyimpanan setelan aplikasi (SharedPreferences). */
class Prefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("fps_float_prefs", Context.MODE_PRIVATE)

    // --- FPS melayang ---
    fun isOverlayOn(): Boolean = sp.getBoolean("overlay_on", false)
    fun setOverlayOn(v: Boolean) = sp.edit().putBoolean("overlay_on", v).apply()

    /** 0 = ringkas (FPS saja), 1 = lengkap (FPS, ms, Hz, sumber) */
    fun style(): Int = sp.getInt("overlay_style", 0)
    fun setStyle(v: Int) = sp.edit().putInt("overlay_style", v).apply()

    /** 0 = kecil, 1 = sedang, 2 = besar */
    fun size(): Int = sp.getInt("overlay_size", 1)
    fun setSize(v: Int) = sp.edit().putInt("overlay_size", v).apply()

    /** 25..100 */
    fun opacity(): Int = sp.getInt("overlay_opacity", 85)
    fun setOpacity(v: Int) = sp.edit().putInt("overlay_opacity", v.coerceIn(25, 100)).apply()

    fun overlayX(): Int = sp.getInt("overlay_x", 24)
    fun overlayY(): Int = sp.getInt("overlay_y", 220)
    fun setOverlayPos(x: Int, y: Int) = sp.edit().putInt("overlay_x", x).putInt("overlay_y", y).apply()

    // --- Kualitas tekstur ---
    fun texPkg(): String? = sp.getString("tex_pkg", null)
    fun setTexPkg(v: String?) = sp.edit().putString("tex_pkg", v).apply()
    fun texLevel(): Int = sp.getInt("tex_level", 0)
    fun setTexLevel(v: Int) = sp.edit().putInt("tex_level", v).apply()
    fun texSharp(): Boolean = sp.getBoolean("tex_sharp", false)
    fun setTexSharp(v: Boolean) = sp.edit().putBoolean("tex_sharp", v).apply()
    fun texDistance(): Boolean = sp.getBoolean("tex_distance", false)
    fun setTexDistance(v: Boolean) = sp.edit().putBoolean("tex_distance", v).apply()

    // --- Backup setelan global sebelum diubah ---
    fun backupValid(): Boolean = sp.getBoolean("angle_backup_valid", false)
    fun setBackupValid(v: Boolean) = sp.edit().putBoolean("angle_backup_valid", v).apply()
    fun backup(key: String): String = sp.getString("angle_backup_$key", "") ?: ""
    fun saveBackup(pkgs: String, values: String, feats: String) {
        sp.edit()
            .putString("angle_backup_pkgs", pkgs)
            .putString("angle_backup_values", values)
            .putString("angle_backup_feats", feats)
            .putBoolean("angle_backup_valid", true)
            .apply()
    }
    fun lastTexPkg(): String? = sp.getString("tex_last_pkg", null)
    fun setLastTexPkg(v: String?) = sp.edit().putString("tex_last_pkg", v).apply()

    // --- Daftar game untuk Launch Game (urutan dipertahankan) ---
    fun games(): List<String> {
        val raw = sp.getString("launch_games", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun setGames(list: List<String>) {
        sp.edit().putString("launch_games", JSONArray(list).toString()).apply()
    }

    fun addGame(pkg: String): Boolean {
        val list = games().toMutableList()
        if (list.contains(pkg)) return false
        list.add(pkg)
        setGames(list)
        return true
    }

    fun removeGame(pkg: String) {
        setGames(games().filter { it != pkg })
    }

    // ---------- Makro / keymapper ----------

    fun macros(): List<Macro> {
        val raw = sp.getString("macros", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { Macro.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun setMacros(list: List<Macro>) {
        val arr = org.json.JSONArray()
        for (m in list) arr.put(m.toJson())
        sp.edit().putString("macros", arr.toString()).apply()
    }

    fun macroPos(id: Long): Pair<Int, Int>? {
        val raw = sp.getString("macro_pos", null) ?: return null
        return runCatching {
            val o = org.json.JSONObject(raw)
            if (o.has(id.toString())) {
                val po = o.getJSONObject(id.toString())
                Pair(po.getInt("x"), po.getInt("y"))
            } else null
        }.getOrNull()
    }

    fun setMacroPos(id: Long, x: Int, y: Int) {
        val raw = sp.getString("macro_pos", null) ?: "{}"
        val o = runCatching { org.json.JSONObject(raw) }.getOrDefault(org.json.JSONObject())
        o.put(id.toString(), org.json.JSONObject().put("x", x).put("y", y))
        sp.edit().putString("macro_pos", o.toString()).apply()
    }

    fun isMacroButtonsOn(): Boolean = sp.getBoolean("macro_buttons_on", false)

    fun setMacroButtonsOn(v: Boolean) = sp.edit().putBoolean("macro_buttons_on", v).apply()

    // ---------- Tampilan (UI) ----------

    fun uiGlass(): Boolean = sp.getBoolean("ui_glass", true)

    fun setUiGlass(v: Boolean) = sp.edit().putBoolean("ui_glass", v).apply()

    fun uiBlur(): Int = sp.getInt("ui_blur", 24)

    fun setUiBlur(v: Int) = sp.edit().putInt("ui_blur", v.coerceIn(0, 40)).apply()

    /** Mode performa game (cmd game) aktif utawa ora — status kusen disimpen ngene. */
    fun gamePerfOn(): Boolean = sp.getBoolean("game_perf_on", false)
    fun setGamePerfOn(v: Boolean) = sp.edit().putBoolean("game_perf_on", v).apply()

    /** Nilai low_power sakdurunge dipateni, supaya iso dibalekno pisan. */
    fun battBackup(): String = sp.getString("batt_backup", "0") ?: "0"
    fun setBattBackup(v: String) = sp.edit().putString("batt_backup", v).apply()
}
