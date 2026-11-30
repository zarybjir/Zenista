package cz.fotka.widget;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Předává plochám (launcherům) uložené fotky widgetů. Jen čtení a jen soubory photo_&lt;id&gt;.jpg,
 * tedy kopie fotek, které uživatel sám vybral z galerie.
 */
public class PhotoProvider extends ContentProvider {

    static Uri uri(android.content.Context ctx, int widgetId, long version) {
        return Uri.parse("content://" + ctx.getPackageName() + ".photos/photo_" + widgetId + ".jpg?v=" + version);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !"r".equals(mode)) throw new SecurityException("Pouze pro čtení");
        String name = uri.getLastPathSegment();
        if (name == null || !name.matches("photo_\\d+\\.jpg")) throw new FileNotFoundException(String.valueOf(uri));
        //noinspection ConstantConditions
        File f = new File(getContext().getFilesDir(), name);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "image/jpeg";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
