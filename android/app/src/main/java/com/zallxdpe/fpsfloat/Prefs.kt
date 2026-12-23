package com.zallxdpe.fpsfloat

import android.content.Context

/** Panyimpenan setelan prasaja (SharedPreferences). */
class Prefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("fps_float_prefs", Context.MODE_PRIVATE)

    // --- FPS melayang ---
    fun isOverlayOn(): Boolean = sp.getBoolean("overlay_on", false)
    fun setOverlayOn(v: Boolean) = sp.edit().putBoolean("overlay_on", v).apply()

    /** 0 = ringkas (FPS wae), 1 = lengkap (FPS, ms, Hz, sumber) */
    fun style(): Int = sp.getInt("overlay_style", 0)
    fun setStyle(v: Int) = sp.edit().putInt("overlay_style", v).apply()

    /** 0 = cilik, 1 = sedang, 2 = gedhe */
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

    // --- Backup setelan global sadurunge diowahi ---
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
}
