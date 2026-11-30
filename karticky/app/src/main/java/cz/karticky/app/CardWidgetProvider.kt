package cz.karticky.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews

class CardWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) update(context, manager, id)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle) {
        update(context, manager, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) CardStore.setWidgetCard(context, id, null)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_PINNED) {
            val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            val cardId = intent.getStringExtra(EXTRA_CARD)
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID && cardId != null) {
                CardStore.setWidgetCard(context, widgetId, cardId)
                update(context, AppWidgetManager.getInstance(context), widgetId)
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_PINNED = "cz.karticky.app.PINNED"
        const val EXTRA_CARD = "card_id"

        // Widget bitmaps travel through a binder transaction (~1 MB limit),
        // so keep them small and in RGB_565.
        private const val WIDGET_MAX_SIDE = 480

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CardWidgetProvider::class.java))
            for (id in ids) update(context, manager, id)
        }

        fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_card)
            val cardId = CardStore.widgetCard(context, widgetId)
            val card = cardId?.let { CardStore.get(context, it) }
            val bitmap = card?.let { CardStore.loadImage(context, it, WIDGET_MAX_SIDE, Bitmap.Config.RGB_565) }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            if (card != null && bitmap != null) {
                views.setViewVisibility(R.id.widget_image, View.VISIBLE)
                // In a 1x1 widget the label would take the space of the code.
                val opts = manager.getAppWidgetOptions(widgetId)
                val heightDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                val showName = card.name.isNotBlank() && heightDp >= 100
                views.setViewVisibility(R.id.widget_name, if (showName) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_message, View.GONE)
                views.setImageViewBitmap(R.id.widget_image, bitmap)
                views.setTextViewText(R.id.widget_name, card.name)
                val open = Intent(context, ShowCardActivity::class.java)
                    .setData(Uri.parse("karticky://widget/$widgetId"))
                    .putExtra(ShowCardActivity.EXTRA_CARD, card.id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId, open, flags))
            } else {
                views.setViewVisibility(R.id.widget_image, View.GONE)
                views.setViewVisibility(R.id.widget_name, View.GONE)
                views.setViewVisibility(R.id.widget_message, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_message,
                    context.getString(if (cardId == null) R.string.widget_empty else R.string.widget_missing_short)
                )
                val pick = Intent(context, WidgetConfigActivity::class.java)
                    .setData(Uri.parse("karticky://pick/$widgetId"))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId, pick, flags))
            }
            manager.updateAppWidget(widgetId, views)
        }

        /** Asks the launcher to place a widget showing [cardId]. Returns false if unsupported. */
        fun requestPin(context: Context, cardId: String): Boolean {
            if (Build.VERSION.SDK_INT < 26) return false
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
            if (!manager.isRequestPinAppWidgetSupported) return false
            val callback = Intent(context, CardWidgetProvider::class.java)
                .setAction(ACTION_PINNED)
                .putExtra(EXTRA_CARD, cardId)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
            val pi = PendingIntent.getBroadcast(context, cardId.hashCode(), callback, flags)
            return manager.requestPinAppWidget(ComponentName(context, CardWidgetProvider::class.java), null, pi)
        }
    }
}
