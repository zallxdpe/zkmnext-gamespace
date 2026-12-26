package com.zallxdpe.fpsfloat

import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.view.View

/**
 * Layar transparan untuk memilih titik koordinat makro:
 * buka -> ketuk satu lokasi di layar -> kembali ke dialog dengan koordinat terisi.
 */
class PickPointActivity : Activity() {

    companion object {
        /** Callback dipanggil sekali dengan koordinat layar (px mentah) lalu dikosongkan. */
        @Volatile
        var onPicked: ((Int, Int) -> Unit)? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.pick_point)
        val overlay = findViewById<View>(R.id.pickOverlay)
        overlay.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    val cb = onPicked
                    onPicked = null
                    cb?.invoke(e.rawX.toInt(), e.rawY.toInt())
                    finish()
                    true
                }
                else -> true
            }
        }
    }

    override fun onBackPressed() {
        onPicked = null
        super.onBackPressed()
    }
}
