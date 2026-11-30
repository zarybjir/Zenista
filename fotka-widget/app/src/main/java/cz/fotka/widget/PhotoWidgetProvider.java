package cz.fotka.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;

public class PhotoWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) update(ctx, mgr, id);
    }

    @Override
    public void onDeleted(Context ctx, int[] ids) {
        for (int id : ids) PhotoStore.delete(ctx, id);
    }

    static void update(Context ctx, AppWidgetManager mgr, int id) {
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget);

        File f = PhotoStore.file(ctx, id);
        if (f.exists()) {
            views.setViewVisibility(R.id.photo, View.VISIBLE);
            views.setViewVisibility(R.id.hint, View.GONE);
            // Verze v adrese přiměje plochu načíst novou fotku i u stejného widgetu.
            views.setImageViewUri(R.id.photo, PhotoProvider.uri(ctx, id, f.lastModified()));
        } else {
            views.setViewVisibility(R.id.photo, View.GONE);
            views.setViewVisibility(R.id.hint, View.VISIBLE);
        }

        // Klepnutí na widget: s fotkou ji zobrazí přes celou obrazovku, bez fotky otevře galerii.
        Class<?> target = f.exists() ? ViewPhotoActivity.class : PickPhotoActivity.class;
        Intent pick = new Intent(ctx, target)
                .setData(Uri.parse("fotka://widget/" + id))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, id, pick, flags));

        mgr.updateAppWidget(id, views);
    }
}
