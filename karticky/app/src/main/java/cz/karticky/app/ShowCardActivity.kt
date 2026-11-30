package cz.karticky.app

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/** Full-screen code on white background with maximum brightness, for scanning at the checkout. */
class ShowCardActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_show)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        }

        val card = intent.getStringExtra(EXTRA_CARD)?.let { CardStore.get(this, it) }
        if (card == null) {
            finish()
            return
        }
        findViewById<TextView>(R.id.name).text = card.name
        val code = findViewById<TextView>(R.id.code)
        code.text = card.text ?: ""
        code.visibility = if (card.text.isNullOrEmpty() || card.text.length > 60) View.GONE else View.VISIBLE

        // Codes are crisp at screen size; whole pages keep extra detail for zooming.
        val dm = resources.displayMetrics
        val screen = maxOf(dm.widthPixels, dm.heightPixels)
        findViewById<ZoomImageView>(R.id.image)
            .setImageBitmap(CardStore.loadImage(this, card, if (card.text == null) maxOf(screen, 2000) else screen))

        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            findViewById<View>(R.id.change).apply {
                visibility = View.VISIBLE
                setOnClickListener {
                    startActivity(
                        Intent(this@ShowCardActivity, WidgetConfigActivity::class.java)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    )
                    finish()
                }
            }
        }
    }

    companion object {
        const val EXTRA_CARD = "card_id"
    }
}
