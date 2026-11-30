package cz.karticky.app

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Card list. In pick mode (see [WidgetConfigActivity]) a tap assigns the card to a widget. */
open class MainActivity : Activity() {

    protected open val pickMode = false
    protected var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    private lateinit var listView: ListView
    private lateinit var emptyView: TextView
    private var cards: List<Card> = emptyList()
    private val thumbs = HashMap<String, Bitmap?>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        listView = findViewById(R.id.list)
        emptyView = findViewById(R.id.empty)
        listView.adapter = adapter

        findViewById<View>(R.id.btn_add).setOnClickListener { showAddMenu() }

        listView.setOnItemClickListener { _, _, pos, _ -> onCardClick(cards[pos]) }
        listView.setOnItemLongClickListener { _, _, pos, _ -> showCardMenu(cards[pos]); true }

        if (pickMode) findViewById<View>(R.id.pick_hint).visibility = View.VISIBLE

        // The camera app may push this activity out of memory on old phones.
        cameraRecognize = savedInstanceState?.getBoolean(STATE_CAMERA_RECOGNIZE, true) ?: true
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_CAMERA_RECOGNIZE, cameraRecognize)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        cards = CardStore.all(this)
        thumbs.keys.retainAll(cards.map { it.id }.toSet())
        adapter.notifyDataSetChanged()
        val empty = cards.isEmpty()
        emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        listView.visibility = if (empty) View.GONE else View.VISIBLE
    }

    protected open fun onCardClick(card: Card) {
        startActivity(Intent(this, ShowCardActivity::class.java).putExtra(ShowCardActivity.EXTRA_CARD, card.id))
    }

    /** Called after a new card is saved. */
    protected open fun onCardAdded(card: Card) = reload()

    // ---------------------------------------------------------------- adding

    private var cameraRecognize = true

    private fun showAddMenu() {
        val items = arrayOf(
            getString(R.string.add_code_gallery),
            getString(R.string.add_code_camera),
            getString(R.string.add_photo_gallery),
            getString(R.string.add_photo_camera),
            getString(R.string.add_pdf),
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.add_title)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> pick("image/*", REQ_GALLERY_CODE)
                    1 -> takePhoto(recognize = true)
                    2 -> pick("image/*", REQ_GALLERY_PHOTO)
                    3 -> takePhoto(recognize = false)
                    4 -> pick("application/pdf", REQ_PDF)
                }
            }
            .show()
    }

    private fun pick(type: String, request: Int) {
        val i = Intent(Intent.ACTION_GET_CONTENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE)
        try {
            startActivityForResult(i, request)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_picker, Toast.LENGTH_LONG).show()
        }
    }

    private fun cameraFile(): File = File(File(cacheDir, "camera").apply { mkdirs() }, "photo.jpg")

    private fun takePhoto(recognize: Boolean) {
        cameraRecognize = recognize
        val file = cameraFile().apply { delete() }
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val i = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivityForResult(i, REQ_CAMERA)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_camera, Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQ_GALLERY_CODE -> data?.data?.let { processImage(it, recognize = true) }
            REQ_GALLERY_PHOTO -> data?.data?.let { processImage(it, recognize = false) }
            REQ_PDF -> data?.data?.let { processPdf(it) }
            REQ_CAMERA -> {
                val f = cameraFile()
                if (f.exists() && f.length() > 0) processImage(Uri.fromFile(f), cameraRecognize)
            }
        }
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
        if (intent.type == "application/pdf") processPdf(uri) else processImage(uri, recognize = true)
    }

    private class Processed(
        val image: Bitmap,
        val recognize: Boolean,
        val text: String?,
        val format: String?,
        val rendered: Bitmap?,
        val name: String = "",
    )

    /** Runs [task] off the UI thread behind a progress dialog, then calls [done] with its result. */
    @Suppress("DEPRECATION")
    private fun <T> inBackground(task: () -> T?, done: (T) -> Unit) {
        val progress = ProgressDialog(this).apply {
            setMessage(getString(R.string.processing))
            setCancelable(false)
            show()
        }
        Thread {
            val result = try {
                task()
            } catch (e: Throwable) { // OutOfMemoryError included: old phones have little RAM
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                progress.dismiss()
                if (result == null) Toast.makeText(this, R.string.load_failed, Toast.LENGTH_LONG).show()
                else done(result)
            }
        }.start()
    }

    private fun analyze(image: Bitmap, recognize: Boolean, name: String = ""): Processed {
        val found = if (recognize) CodeTools.decode(image) else null
        val stored = CodeTools.fit(image, STORE_MAX_SIDE)
        val rendered = found?.let { CodeTools.render(it.text, it.barcodeFormat) }
        return Processed(stored, recognize, found?.text, found?.barcodeFormat?.name, rendered, name)
    }

    private fun processImage(uri: Uri, recognize: Boolean) {
        inBackground({
            // RGB_565 halves the memory of a 13 MP photo; plenty for code recognition.
            CodeTools.loadBitmap(this, uri, if (recognize) 3000 else STORE_MAX_SIDE, Bitmap.Config.RGB_565)
                ?.let { analyze(it, recognize) }
        }) { showAddDialog(it) }
    }

    private fun processPdf(uri: Uri) {
        inBackground({ PdfTools.open(this, uri) }) { pdf ->
            if (pdf.pageCount <= 1) {
                renderPdfPage(pdf, 0)
            } else {
                val pages = Array(pdf.pageCount) { getString(R.string.pdf_page, it + 1) }
                AlertDialog.Builder(this)
                    .setTitle(R.string.pdf_pick_page)
                    .setItems(pages) { _, which -> renderPdfPage(pdf, which) }
                    .show()
            }
        }
    }

    private fun renderPdfPage(pdf: PdfTools.Doc, page: Int) {
        inBackground({ PdfTools.render(pdf, page, 2400)?.let { analyze(it, recognize = true, name = pdf.name) } }) {
            showAddDialog(it)
        }
    }

    private fun showAddDialog(p: Processed) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add, null)
        val preview = view.findViewById<ImageView>(R.id.preview)
        val status = view.findViewById<TextView>(R.id.status)
        val useWhole = view.findViewById<CheckBox>(R.id.use_photo)
        val name = view.findViewById<EditText>(R.id.name)
        name.setText(p.name)

        val label = CodeTools.label(p.format)
        preview.setImageBitmap(p.image)
        useWhole.visibility = View.GONE
        when {
            !p.recognize -> status.text = getString(R.string.photo_only)
            p.rendered != null -> {
                status.text = getString(R.string.found_code, label, p.text)
                preview.setImageBitmap(p.rendered)
                useWhole.visibility = View.VISIBLE
                useWhole.setOnCheckedChangeListener { _, checked ->
                    preview.setImageBitmap(if (checked) p.image else p.rendered)
                }
            }
            p.text != null -> status.text = getString(R.string.found_unwritable, label, p.text)
            else -> status.text = getString(R.string.not_found)
        }

        AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                val title = name.text.toString().trim()
                    .ifEmpty { getString(R.string.default_name, CardStore.all(this).size + 1) }
                val useRendered = p.rendered != null && !useWhole.isChecked
                val card = CardStore.add(
                    this, title, p.text, p.format,
                    if (useRendered) p.rendered!! else p.image,
                    asPng = useRendered,
                )
                onCardAdded(card)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------- menu

    private fun showCardMenu(card: Card) {
        val items = arrayOf(
            getString(R.string.menu_widget),
            getString(R.string.menu_rename),
            getString(R.string.menu_delete),
        )
        AlertDialog.Builder(this)
            .setTitle(card.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> if (!CardWidgetProvider.requestPin(this, card.id)) {
                        AlertDialog.Builder(this).setMessage(R.string.pin_unsupported)
                            .setPositiveButton(android.R.string.ok, null).show()
                    }
                    1 -> rename(card)
                    2 -> confirmDelete(card)
                }
            }
            .show()
    }

    private fun rename(card: Card) {
        val input = EditText(this).apply {
            setText(card.name)
            setSelection(card.name.length)
            setSingleLine()
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val wrap = android.widget.FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle(R.string.menu_rename)
            .setView(wrap)
            .setPositiveButton(R.string.save) { _, _ ->
                val n = input.text.toString().trim()
                if (n.isNotEmpty()) {
                    CardStore.rename(this, card.id, n)
                    CardWidgetProvider.updateAll(this)
                    reload()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(card: Card) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.delete_confirm, card.name))
            .setPositiveButton(R.string.menu_delete) { _, _ ->
                CardStore.delete(this, card.id)
                CardWidgetProvider.updateAll(this)
                reload()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------- list

    private val adapter = object : BaseAdapter() {
        override fun getCount() = cards.size
        override fun getItem(position: Int) = cards[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
            val card = cards[position]
            v.findViewById<TextView>(R.id.name).text = card.name
            val code = v.findViewById<TextView>(R.id.code)
            code.text = when {
                card.text != null -> "${CodeTools.label(card.format)}: ${card.text}"
                else -> ""
            }
            code.visibility = if (card.text != null) View.VISIBLE else View.GONE
            val thumb = thumbs.getOrPut(card.id) { CardStore.loadImage(this@MainActivity, card, 200) }
            v.findViewById<ImageView>(R.id.thumb).setImageBitmap(thumb)
            return v
        }
    }

    companion object {
        private const val REQ_GALLERY_CODE = 1
        private const val REQ_CAMERA = 2
        private const val REQ_GALLERY_PHOTO = 3
        private const val REQ_PDF = 4
        private const val STATE_CAMERA_RECOGNIZE = "camera_recognize"

        /** Stored images keep enough detail to zoom into a ticket. */
        private const val STORE_MAX_SIDE = 2000
    }
}
