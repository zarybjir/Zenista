package cz.karticky.app

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle

/**
 * Shown when a widget is placed on the home screen (or tapped while empty):
 * the chosen card is assigned to the widget.
 */
class WidgetConfigActivity : MainActivity() {

    override val pickMode = true

    override fun onCreate(savedInstanceState: Bundle?) {
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Backing out of the configuration must not leave a half-made widget behind.
        setResult(RESULT_CANCELED, resultIntent())
        super.onCreate(savedInstanceState)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) finish()
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    override fun onCardClick(card: Card) = assign(card)

    override fun onCardAdded(card: Card) = assign(card)

    private fun assign(card: Card) {
        CardStore.setWidgetCard(this, widgetId, card.id)
        CardWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, resultIntent())
        finish()
    }
}
