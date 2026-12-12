package com.liquidos.glass

import android.graphics.Bitmap

/** Tiny tileable grain: breaks up banding and gives the glass a frosted micro‑texture. */
object Noise {
    val tile: Bitmap by lazy {
        val s = 96; val px = IntArray(s * s); val r = java.util.Random(7)
        for (i in px.indices) { val v = 130 + r.nextInt(126); val a = r.nextInt(70); px[i] = (a shl 24) or (v shl 16) or (v shl 8) or v }
        Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888)
    }
}
