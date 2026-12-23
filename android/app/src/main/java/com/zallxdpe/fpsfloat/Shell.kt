package com.zallxdpe.fpsfloat

import android.content.Context
import java.util.concurrent.TimeUnit

/** Eksekusi perintah shell lewat root (su) atau Shizuku. Tidak pernah menyimpan kredensial. */
object Shell {
    data class Result(val code: Int, val output: String)

    enum class Mode { ROOT, SHIZUKU, NONE }

    @Volatile
    private var cachedRoot: Boolean? = null

    fun runRoot(command: String, timeoutSec: Long = 20): Result {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroy()
                return Result(-2, "waktu habis (timeout ${timeoutSec}s)")
            }
            val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
            Result(process.exitValue(), out)
        } catch (t: Throwable) {
            Result(-1, t.message ?: t.javaClass.simpleName)
        }
    }

    /** Cek root; hasilnya di-cache sampai [refresh] = true. */
    fun rootAvailable(refresh: Boolean = false): Boolean {
        val c = cachedRoot
        if (c != null && !refresh) return c
        val r = runRoot("id", 8)
        val ok = r.code == 0 && r.output.contains("uid=0")
        cachedRoot = ok
        return ok
    }

    /** Akses istimewa yang tersedia saat ini. */
    fun mode(context: Context): Mode = when {
        rootAvailable() -> Mode.ROOT
        ShizukuBridge.permitted() -> Mode.SHIZUKU
        else -> Mode.NONE
    }

    data class Run(val result: Result, val mode: Mode)

    fun run(context: Context, command: String, timeoutSec: Long = 20): Run {
        return when (mode(context)) {
            Mode.ROOT -> Run(runRoot(command, timeoutSec), Mode.ROOT)
            Mode.SHIZUKU -> Run(ShizukuBridge.run(command, timeoutSec), Mode.SHIZUKU)
            Mode.NONE -> Run(Result(-1, "Tidak ada akses root atau Shizuku"), Mode.NONE)
        }
    }
}
