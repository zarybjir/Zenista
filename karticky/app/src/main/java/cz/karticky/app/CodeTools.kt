package cz.karticky.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlin.math.roundToInt

object CodeTools {

    private val TWO_D = setOf(BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC)

    private val WRITABLE = TWO_D + setOf(
        BarcodeFormat.PDF_417, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93,
        BarcodeFormat.EAN_8, BarcodeFormat.EAN_13, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
        BarcodeFormat.ITF, BarcodeFormat.CODABAR,
    )

    fun label(format: String?): String = when (format) {
        "QR_CODE" -> "QR"
        "EAN_13" -> "EAN-13"
        "EAN_8" -> "EAN-8"
        "CODE_128" -> "Code 128"
        "CODE_39" -> "Code 39"
        "CODE_93" -> "Code 93"
        "DATA_MATRIX" -> "Data Matrix"
        "PDF_417" -> "PDF417"
        "AZTEC" -> "Aztec"
        "UPC_A" -> "UPC-A"
        "UPC_E" -> "UPC-E"
        null -> ""
        else -> format.replace('_', ' ')
    }

    /** Scales [bmp] down so the longer side is at most [maxSide]. */
    fun fit(bmp: Bitmap, maxSide: Int, filter: Boolean = true): Bitmap {
        val longest = maxOf(bmp.width, bmp.height)
        if (longest <= maxSide) return bmp
        val f = maxSide.toFloat() / longest
        val out = Bitmap.createScaledBitmap(
            bmp, maxOf(1, (bmp.width * f).roundToInt()), maxOf(1, (bmp.height * f).roundToInt()), filter
        )
        if (out !== bmp) bmp.recycle()
        return out
    }

    /** Loads an image from a content URI with memory-friendly sampling and EXIF rotation applied. */
    fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Bitmap? {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // With inJustDecodeBounds the call always returns null; only the filled-in sizes matter.
        val boundsStream = cr.openInputStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = config
        }
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        bmp = fit(bmp, maxSide)

        val orientation = try {
            cr.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (e: Exception) {
            null
        } ?: ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees != 0f) {
            val m = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (rotated !== bmp) bmp.recycle()
            bmp = rotated
        }
        return bmp
    }

    /** Grey-scale copy of the bitmap, built row by row to avoid a large int[] on low-memory phones. */
    private fun luminance(bmp: Bitmap): PlanarYUVLuminanceSource {
        val w = bmp.width
        val h = bmp.height
        val lum = ByteArray(w * h)
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            val off = y * w
            for (x in 0 until w) {
                val p = row[x]
                lum[off + x] = ((((p shr 16) and 0xFF) * 306 + ((p shr 8) and 0xFF) * 601 + (p and 0xFF) * 117) shr 10).toByte()
            }
        }
        return PlanarYUVLuminanceSource(lum, w, h, 0, 0, w, h, false)
    }

    /**
     * Tries to find a QR / barcode in the image, at several scales and with two binarizers.
     * Thin 1D barcodes need a high resolution, QR codes in big photos often read better scaled down.
     */
    fun decode(bmp: Bitmap): Result? {
        val reader = MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.ALSO_INVERTED to true))
        }
        val longest = maxOf(bmp.width, bmp.height)
        val sizes = (listOf(longest) + listOf(2000, 1400, 1000, 700, 450).filter { it < longest }).distinct()
        for (size in sizes) {
            val scaled = if (size == longest) bmp else {
                val f = size.toFloat() / longest
                Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * f).roundToInt()), maxOf(1, (bmp.height * f).roundToInt()), true)
            }
            val source = luminance(scaled)
            if (scaled !== bmp) scaled.recycle()
            for (binary in listOf(BinaryBitmap(HybridBinarizer(source)), BinaryBitmap(GlobalHistogramBinarizer(source)))) {
                try {
                    return reader.decodeWithState(binary)
                } catch (e: ReaderException) {
                    // try next
                } finally {
                    reader.reset()
                }
            }
        }
        return decodeTiles(reader, bmp)
    }

    /**
     * Aztec and Data Matrix detectors look around the image centre, so a code in a corner of a
     * ticket page is missed. Search overlapping sections (2x2, then 3x3) of the image.
     */
    private fun decodeTiles(reader: MultiFormatReader, bmp: Bitmap): Result? {
        val longest = maxOf(bmp.width, bmp.height)
        val base = if (longest <= 1600) bmp else {
            val f = 1600f / longest
            Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * f).roundToInt()), maxOf(1, (bmp.height * f).roundToInt()), true)
        }
        val source = luminance(base)
        val w = base.width
        val h = base.height
        if (base !== bmp) base.recycle()
        for ((win, step) in listOf(0.6f to 0.4f, 0.45f to 0.275f)) {
            var ty = 0f
            while (ty + win <= 1.0001f) {
                var tx = 0f
                while (tx + win <= 1.0001f) {
                    val left = (tx * w).toInt()
                    val top = (ty * h).toInt()
                    val tile = source.crop(left, top, minOf(w - left, (win * w).toInt()), minOf(h - top, (win * h).toInt()))
                    try {
                        return reader.decodeWithState(BinaryBitmap(HybridBinarizer(tile)))
                    } catch (e: ReaderException) {
                        // next tile
                    } finally {
                        reader.reset()
                    }
                    tx += step
                }
                ty += step
            }
        }
        return null
    }

    /**
     * Draws a clean image of the code. Returns null when the format cannot be written
     * or when the result does not read back as the same content.
     */
    fun render(text: String, format: BarcodeFormat): Bitmap? {
        if (format !in WRITABLE) return null
        val twoD = format in TWO_D
        val w = if (twoD) 640 else 960
        val h = if (twoD) 640 else 380
        val hints = mutableMapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to if (twoD) 2 else 12)
        if (text.any { it.code > 127 }) hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        val matrix = try {
            MultiFormatWriter().encode(text, format, w, h, hints)
        } catch (e: Exception) {
            return null
        }
        val mw = matrix.width
        val mh = matrix.height
        val pixels = IntArray(mw * mh)
        for (y in 0 until mh) {
            val row = y * mw
            for (x in 0 until mw) pixels[row + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
        }
        val bmp = Bitmap.createBitmap(pixels, mw, mh, Bitmap.Config.ARGB_8888)
        val back = decode(bmp)
        if (back == null || back.text != text) {
            bmp.recycle()
            return null
        }
        return bmp
    }
}
