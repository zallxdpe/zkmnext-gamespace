package com.zallxdpe.fpsfloat

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

/**
 * Jembatan tipis ke Shizuku (akses shell/ADB tanpa root).
 * Semua panggilan dibungkus runCatching supaya aman kalau Shizuku tidak terpasang.
 */
object ShizukuBridge {
    const val PACKAGE = "moe.shizuku.privileged.api"

    fun installed(ctx: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(PACKAGE, 0)
    }.isSuccess

    /** Binder Shizuku hidup (aplikasi Shizuku terpasang dan service-nya berjalan). */
    fun alive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    /** Izin Shizuku untuk aplikasi ini sudah diberikan. */
    fun permitted(): Boolean = runCatching {
        alive() && !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission(requestCode: Int): Boolean = runCatching {
        if (!alive() || Shizuku.isPreV11()) return false
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
        Shizuku.requestPermission(requestCode)
        true
    }.getOrDefault(false)

    /**
     * Menjalankan perintah shell dengan hak akses Shizuku (UID shell/ADB).
     * Shizuku 13 tidak lagi mengekspos newProcess sebagai API publik, jadi dipanggil
     * lewat refleksi pada kelas milik aplikasi sendiri — tetap dalam proses aplikasi.
     */
    fun run(command: String, timeoutSec: Long = 20): Shell.Result {
        return runCatching {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val finished = p.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                p.destroy()
                Shell.Result(-2, "waktu habis (timeout ${timeoutSec}s)")
            } else {
                val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
                Shell.Result(p.exitValue(), out)
            }
        }.getOrElse { t ->
            Shell.Result(-1, t.message ?: t.javaClass.simpleName)
        }
    }
}
