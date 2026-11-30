package cz.fotka.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Toast;

/** Otevře galerii, uloží vybranou fotku a obnoví widget. Vlastní obrazovku nemá. */
public class PickPhotoActivity extends Activity {

    private static final int REQ_PICK = 1;

    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            widgetId = extras.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }
        // Výchozí výsledek: zrušeno (při prvním umístění plocha widget zase odebere).
        setResult(RESULT_CANCELED, resultIntent());

        if (savedInstanceState == null) openGallery();
    }

    private void openGallery() {
        Intent get = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(get, getString(R.string.pick_title)), REQ_PICK);
            return;
        } catch (ActivityNotFoundException ignored) {
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI), REQ_PICK);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_gallery, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_PICK) return;
        final Uri uri = data != null ? data.getData() : null;
        if (resultCode != RESULT_OK || uri == null) {
            finish();
            return;
        }
        // Načítání a zmenšování fotky trvá, proto mimo hlavní vlákno.
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok;
                try {
                    PhotoStore.save(getApplicationContext(), uri, widgetId);
                    ok = true;
                } catch (Exception e) {
                    ok = false;
                }
                final boolean saved = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        done(saved);
                    }
                });
            }
        }).start();
    }

    private void done(boolean saved) {
        if (saved) {
            PhotoWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId);
            setResult(RESULT_OK, resultIntent());
        } else {
            Toast.makeText(this, R.string.load_failed, Toast.LENGTH_LONG).show();
        }
        finish();
    }

    private Intent resultIntent() {
        return new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
    }
}
