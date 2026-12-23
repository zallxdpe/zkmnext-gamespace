package com.zallxdpe.fpsfloat

import java.util.concurrent.TimeUnit

/** Eksekusi perintah shell liwat root (su). Ora tau nyimpen kredensial. */
object Shell {
    data class Result(val code: Int, val output: String)

    fun runRoot(command: String, timeoutSec: Long = 20): Result {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroy()
                return Result(-2, "wektu entek (timeout ${timeoutSec}s)")
            }
            val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
            Result(process.exitValue(), out)
        } catch (t: Throwable) {
            Result(-1, t.message ?: t.javaClass.simpleName)
        }
    }

    fun hasRoot(): Boolean {
        val r = runRoot("id", 10)
        return r.code == 0 && r.output.contains("uid=0")
    }
}
