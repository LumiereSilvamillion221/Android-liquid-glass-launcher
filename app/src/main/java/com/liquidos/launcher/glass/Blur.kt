package com.liquidos.launcher.glass

/** Separable box blur (3 passes ~ gaussian) on a small ARGB int array. Runs on a ~1/14 scale bitmap, so it is cheap. */
object Blur {
    fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3) {
        if (radius < 1) return
        val tmp = IntArray(px.size)
        repeat(passes) {
            pass(px, tmp, w, h, radius, true)
            pass(tmp, px, w, h, radius, false)
        }
    }

    private fun pass(inp: IntArray, out: IntArray, w: Int, h: Int, r: Int, horiz: Boolean) {
        val len = if (horiz) w else h
        val lines = if (horiz) h else w
        val div = 2 * r + 1
        for (l in 0 until lines) {
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val ci = if (i < 0) 0 else if (i >= len) len - 1 else i
                val p = inp[if (horiz) l * w + ci else ci * w + l]
                sr += (p shr 16) and 255; sg += (p shr 8) and 255; sb += p and 255
            }
            for (i in 0 until len) {
                out[if (horiz) l * w + i else i * w + l] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val ai = if (i + r + 1 >= len) len - 1 else i + r + 1
                val bi = if (i - r < 0) 0 else i - r
                val pa = inp[if (horiz) l * w + ai else ai * w + l]
                val pb = inp[if (horiz) l * w + bi else bi * w + l]
                sr += ((pa shr 16) and 255) - ((pb shr 16) and 255)
                sg += ((pa shr 8) and 255) - ((pb shr 8) and 255)
                sb += (pa and 255) - (pb and 255)
            }
        }
    }
}
