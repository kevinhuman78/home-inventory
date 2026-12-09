package homeinv.core.photos

/**
 * A quick check of a photo right after the shutter (ROADMAP §4.2 step 1 and
 * Phase 2): is it too dark, or too blurry to be worth keeping?
 *
 * Measured on a small greyscale copy (the ~320 px thumbnail), so it costs a few
 * milliseconds. It only ever *suggests* a retake; the user can always keep the
 * photo. The thresholds are first guesses and are calibrated on real photos.
 *
 * @property brightness mean luminance, 0 (black) to 255 (white).
 * @property sharpness variance of the 4-neighbour Laplacian. Flat or smeared
 *   images score near 0; crisp edges score in the hundreds.
 */
data class PhotoQuality(val brightness: Int, val sharpness: Int) {

    val tooDark: Boolean get() = brightness < DARK_BELOW

    /** Only judged when there is enough light: a dark photo also looks smooth. */
    val blurry: Boolean get() = !tooDark && sharpness < BLURRY_BELOW

    val ok: Boolean get() = !tooDark && !blurry

    companion object {
        const val DARK_BELOW = 35
        const val BLURRY_BELOW = 30

        /**
         * @param luma one value per pixel, 0..255, row by row.
         */
        fun measure(luma: IntArray, width: Int, height: Int): PhotoQuality {
            require(width > 0 && height > 0 && luma.size >= width * height) { "luma does not match ${width}x$height" }
            var sum = 0L
            for (i in 0 until width * height) sum += luma[i]
            val brightness = (sum / (width.toLong() * height)).toInt()

            if (width < 3 || height < 3) return PhotoQuality(brightness, 0)
            var n = 0L
            var mean = 0.0
            var m2 = 0.0
            for (y in 1 until height - 1) {
                val row = y * width
                for (x in 1 until width - 1) {
                    val c = row + x
                    val lap = 4 * luma[c] - luma[c - 1] - luma[c + 1] - luma[c - width] - luma[c + width]
                    // Welford's running variance: one pass, no overflow.
                    n++
                    val delta = lap - mean
                    mean += delta / n
                    m2 += delta * (lap - mean)
                }
            }
            val sharpness = if (n > 1) (m2 / n).toInt() else 0
            return PhotoQuality(brightness, sharpness)
        }

        /** ARGB pixels (as from Android's Bitmap.getPixels) to luminance. */
        fun lumaFromArgb(pixels: IntArray): IntArray = IntArray(pixels.size) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            (r * 299 + g * 587 + b * 114) / 1000
        }
    }
}
