package com.zallxdpe.fpsfloat

import org.json.JSONArray
import org.json.JSONObject

/** Satu langkah makro: ketuk / geser / tunggu. */
data class MacroStep(
    val type: String, // "tap" | "swipe" | "wait"
    val x1: Int = 0,
    val y1: Int = 0,
    val x2: Int = 0,
    val y2: Int = 0,
    val ms: Long = 0L, // durasi geser utk "swipe", jeda utk "wait"
)

/** Makro: urutan langkah yang dijalankan lewat layanan aksesibilitas. */
data class Macro(
    val id: Long,
    val label: String,
    val steps: List<MacroStep>,
    val repeat: Boolean = false,
    val repeatMs: Long = 120L,
) {
    fun summary(): String {
        val parts = steps.map { s ->
            when (s.type) {
                "tap" -> "ketuk ${s.x1},${s.y1}"
                "swipe" -> "geser ${s.x1},${s.y1}→${s.x2},${s.y2} ${s.ms}ms"
                else -> "tunggu ${s.ms}ms"
            }
        }
        val joined = if (parts.size > 3) parts.take(3).joinToString(" → ") + " → …" else parts.joinToString(" → ")
        return if (repeat) joined + " · ulang tiap ${repeatMs}ms" else joined
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("label", label)
        o.put("repeat", repeat)
        o.put("repeatMs", repeatMs)
        val arr = JSONArray()
        for (s in steps) {
            val so = JSONObject()
            so.put("type", s.type)
            so.put("x1", s.x1)
            so.put("y1", s.y1)
            so.put("x2", s.x2)
            so.put("y2", s.y2)
            so.put("ms", s.ms)
            arr.put(so)
        }
        o.put("steps", arr)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): Macro {
            val steps = ArrayList<MacroStep>()
            val arr = o.optJSONArray("steps") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val so = arr.getJSONObject(i)
                steps.add(
                    MacroStep(
                        so.optString("type", "tap"),
                        so.optInt("x1"), so.optInt("y1"),
                        so.optInt("x2"), so.optInt("y2"),
                        so.optLong("ms"),
                    )
                )
            }
            return Macro(
                o.optLong("id"),
                o.optString("label", "Makro"),
                steps,
                o.optBoolean("repeat"),
                o.optLong("repeatMs", 120L).coerceAtLeast(50L),
            )
        }

        /** Format teks: "tap 540,800; wait 100; swipe 100,400 100,900 200". */
        fun parseScript(text: String): List<MacroStep> {
            val out = ArrayList<MacroStep>()
            text.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
                val parts = token.lowercase().split(Regex("\\s+"))
                when (parts.getOrNull(0)) {
                    "tap" -> parsePoint(parts.getOrNull(1))?.let { (x, y) ->
                        out.add(MacroStep("tap", x, y))
                    }
                    "swipe" -> {
                        val a = parsePoint(parts.getOrNull(1))
                        val b = parsePoint(parts.getOrNull(2))
                        if (a != null && b != null) {
                            val dur = parts.getOrNull(3)?.toLongOrNull() ?: 200L
                            out.add(MacroStep("swipe", a.first, a.second, b.first, b.second, dur.coerceIn(80L, 60000L)))
                        }
                    }
                    "wait" -> parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 }?.let {
                        out.add(MacroStep("wait", ms = it.coerceAtMost(10000L)))
                    }
                }
            }
            return out
        }

        fun toScript(steps: List<MacroStep>): String = steps.joinToString("; ") { s ->
            when (s.type) {
                "tap" -> "tap ${s.x1},${s.y1}"
                "swipe" -> "swipe ${s.x1},${s.y1} ${s.x2},${s.y2} ${s.ms}"
                else -> "wait ${s.ms}"
            }
        }

        private fun parsePoint(raw: String?): Pair<Int, Int>? {
            val p = raw?.split(",")?.map { it.trim().toIntOrNull() } ?: return null
            if (p.size < 2 || p[0] == null || p[1] == null) return null
            val x = p[0]!!
            val y = p[1]!!
            if (x < 0 || y < 0) return null
            return Pair(x, y)
        }
    }
}
