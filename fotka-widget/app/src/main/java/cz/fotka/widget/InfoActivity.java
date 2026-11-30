package cz.fotka.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;

/** Návod, jak widget přidat na plochu. */
public class InfoActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_info);

        Button add = (Button) findViewById(R.id.add);
        if (Build.VERSION.SDK_INT >= 26) {
            final AppWidgetManager mgr = getSystemService(AppWidgetManager.class);
            if (mgr != null && mgr.isRequestPinAppWidgetSupported()) {
                add.setVisibility(View.VISIBLE);
                add.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mgr.requestPinAppWidget(new ComponentName(InfoActivity.this, PhotoWidgetProvider.class), null, null);
                    }
                });
            }
        }
    }
}
