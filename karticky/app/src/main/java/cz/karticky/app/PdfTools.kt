package cz.karticky.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import kotlin.math.roundToInt

/** Renders pages of a PDF (ticket, boarding pass) into bitmaps. */
object PdfTools {

    class Doc(val file: File, val pageCount: Int, val name: String)

    /** Copies the PDF to the cache (PdfRenderer needs a seekable file) and counts its pages. */
    fun open(ctx: Context, uri: Uri): Doc? {
        val file = File(File(ctx.cacheDir, "pdf").apply { mkdirs() }, "doc.pdf")
        val input = ctx.contentResolver.openInputStream(uri) ?: return null
        input.use { inp -> file.outputStream().use { inp.copyTo(it) } }
        val count = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { it.pageCount }
        }
        if (count < 1) return null
        return Doc(file, count, displayName(ctx, uri))
    }

    /** Draws one page on white, longer side [maxSide] px. */
    fun render(doc: Doc, index: Int, maxSide: Int): Bitmap? {
        ParcelFileDescriptor.open(doc.file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                renderer.openPage(index).use { page ->
                    val f = maxSide.toFloat() / maxOf(page.width, page.height)
                    val bmp = Bitmap.createBitmap(
                        maxOf(1, (page.width * f).roundToInt()), maxOf(1, (page.height * f).roundToInt()),
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(Color.WHITE) // pages are transparent by default
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                }
            }
        }
    }

    private fun displayName(ctx: Context, uri: Uri): String {
        val raw = try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (e: Exception) {
            null
        } ?: uri.lastPathSegment ?: ""
        return raw.substringAfterLast('/').removeSuffix(".pdf").removeSuffix(".PDF")
    }
}
