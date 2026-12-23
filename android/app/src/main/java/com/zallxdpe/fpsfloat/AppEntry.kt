package com.zallxdpe.fpsfloat

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.core.content.ContextCompat

/** Satu aplikasi terpasang yang punya launcher (game / aplikasi biasa). */
data class AppEntry(
    val pkg: String,
    val label: String,
    val icon: Drawable?,
    val isGame: Boolean,
)

object AppIcons {
    /** Pasang ikon asli aplikasi; kalau tidak ada, pakai ikon placeholder berwarna redup. */
    fun bind(iv: ImageView, icon: Drawable?) {
        if (icon != null) {
            iv.imageTintList = null
            iv.setImageDrawable(icon)
        } else {
            iv.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(iv.context, R.color.muted))
            iv.setImageResource(R.drawable.ic_android)
        }
    }

    fun muted(ctx: Context): Int = ContextCompat.getColor(ctx, R.color.muted)
}
