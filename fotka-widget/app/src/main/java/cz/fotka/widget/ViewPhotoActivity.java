package cz.fotka.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import java.io.File;

/** Zobrazí fotku widgetu přes celou obrazovku. Fotka se mění jen tlačítkem „Vyměnit fotku“. */
public class ViewPhotoActivity extends Activity {

    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private Bitmap bitmap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view);

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            widgetId = extras.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        File f = PhotoStore.file(this, widgetId);
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || !f.exists()) {
            openPicker();
            return;
        }

        ImageView photo = (ImageView) findViewById(R.id.photo);
        try {
            bitmap = BitmapFactory.decodeFile(f.getPath());
        } catch (OutOfMemoryError e) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            bitmap = BitmapFactory.decodeFile(f.getPath(), o);
        }
        photo.setImageBitmap(bitmap);
        // Klepnutí na fotku prohlížení zavře.
        photo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        findViewById(R.id.change).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker();
            }
        });
    }

    private void openPicker() {
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            startActivity(new Intent(this, PickPhotoActivity.class)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        if (bitmap != null) bitmap.recycle();
        super.onDestroy();
    }
}
