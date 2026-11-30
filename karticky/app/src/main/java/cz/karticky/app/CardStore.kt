package cz.karticky.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** One saved card: either a re-rendered code (PNG) or the original photo (JPEG). */
data class Card(
    val id: String,
    var name: String,
    val text: String?,
    val format: String?,
    val file: String,
)

object CardStore {
    private const val PREFS = "cards"
    private const val KEY_LIST = "list"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.filesDir, "cards").apply { mkdirs() }

    fun all(ctx: Context): MutableList<Card> {
        val raw = prefs(ctx).getString(KEY_LIST, null) ?: return mutableListOf()
        val arr = try { JSONArray(raw) } catch (e: Exception) { return mutableListOf() }
        val out = mutableListOf<Card>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += Card(
                id = o.getString("id"),
                name = o.optString("name"),
                text = if (o.isNull("text")) null else o.optString("text"),
                format = if (o.isNull("format")) null else o.optString("format"),
                file = o.getString("file"),
            )
        }
        return out
    }

    private fun saveAll(ctx: Context, list: List<Card>) {
        val arr = JSONArray()
        for (c in list) {
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("text", c.text ?: JSONObject.NULL)
                put("format", c.format ?: JSONObject.NULL)
                put("file", c.file)
            })
        }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun get(ctx: Context, id: String): Card? = all(ctx).firstOrNull { it.id == id }

    fun add(ctx: Context, name: String, text: String?, format: String?, image: Bitmap, asPng: Boolean): Card {
        val id = UUID.randomUUID().toString()
        val file = id + if (asPng) ".png" else ".jpg"
        FileOutputStream(File(dir(ctx), file)).use { out ->
            if (asPng) image.compress(Bitmap.CompressFormat.PNG, 100, out)
            else image.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        val card = Card(id, name, text, format, file)
        saveAll(ctx, all(ctx).apply { add(card) })
        return card
    }

    fun rename(ctx: Context, id: String, name: String) {
        val list = all(ctx)
        list.firstOrNull { it.id == id }?.name = name
        saveAll(ctx, list)
    }

    fun delete(ctx: Context, id: String) {
        val list = all(ctx)
        val card = list.firstOrNull { it.id == id } ?: return
        File(dir(ctx), card.file).delete()
        list.remove(card)
        saveAll(ctx, list)
    }

    /** Loads the card image, downsampled so its longer side is at most [maxSide]. */
    fun loadImage(ctx: Context, card: Card, maxSide: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Bitmap? {
        val f = File(dir(ctx), card.file)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = config
        }
        val bmp = BitmapFactory.decodeFile(f.path, opts) ?: return null
        return CodeTools.fit(bmp, maxSide, filter = card.text == null)
    }

    // --- widget id -> card id ---

    fun widgetCard(ctx: Context, widgetId: Int): String? = prefs(ctx).getString("widget_$widgetId", null)

    fun setWidgetCard(ctx: Context, widgetId: Int, cardId: String?) {
        prefs(ctx).edit().apply {
            if (cardId == null) remove("widget_$widgetId") else putString("widget_$widgetId", cardId)
        }.apply()
    }
}
