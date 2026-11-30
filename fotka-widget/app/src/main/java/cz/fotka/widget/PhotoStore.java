package cz.fotka.widget;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Uložení zmenšené kopie vybrané fotky pro konkrétní widget. */
final class PhotoStore {

    /** Delší strana uložené fotky v pixelech. Stačí na widget přes celou plochu a nezahltí paměť starých telefonů. */
    private static final int MAX_SIDE = 1024;

    private PhotoStore() {}

    static File file(Context ctx, int widgetId) {
        return new File(ctx.getFilesDir(), "photo_" + widgetId + ".jpg");
    }

    static void delete(Context ctx, int widgetId) {
        //noinspection ResultOfMethodCallIgnored
        file(ctx, widgetId).delete();
    }

    /** Načte fotku z galerie, zmenší ji, otočí podle EXIF a uloží jako JPEG. */
    static void save(Context ctx, Uri source, int widgetId) throws IOException {
        ContentResolver cr = ctx.getContentResolver();

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = cr.openInputStream(source);
        if (in == null) throw new IOException("Fotku nelze otevřít");
        try {
            BitmapFactory.decodeStream(in, null, bounds);
        } finally {
            close(in);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("Soubor není obrázek");

        int sample = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2;

        Bitmap bmp = null;
        // Při nedostatku paměti (starší telefony) zkusit menší rozlišení.
        for (int attempt = 0; attempt < 4 && bmp == null; attempt++) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            in = cr.openInputStream(source);
            if (in == null) throw new IOException("Fotku nelze otevřít");
            try {
                bmp = BitmapFactory.decodeStream(in, null, opts);
            } catch (OutOfMemoryError e) {
                bmp = null;
            } finally {
                close(in);
            }
            if (bmp == null) sample *= 2;
        }
        if (bmp == null) throw new IOException("Fotku nelze načíst");

        int rotation = orientation(ctx, source);
        float scale = Math.min(1f, (float) MAX_SIDE / Math.max(bmp.getWidth(), bmp.getHeight()));
        if (rotation != 0 || scale < 1f) {
            Matrix m = new Matrix();
            if (scale < 1f) m.postScale(scale, scale);
            if (rotation != 0) m.postRotate(rotation);
            try {
                Bitmap t = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (t != bmp) {
                    bmp.recycle();
                    bmp = t;
                }
            } catch (OutOfMemoryError e) {
                // Uloží se bez úpravy.
            }
        }

        File target = file(ctx, widgetId);
        File tmp = new File(target.getPath() + ".tmp");
        OutputStream out = new FileOutputStream(tmp);
        boolean ok;
        try {
            ok = bmp.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } finally {
            close(out);
            bmp.recycle();
        }
        if (!ok || !tmp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("Fotku nelze uložit");
        }
    }

    /** Otočení ve stupních. Galerie na starých Androidech ho hlásí ve sloupci ORIENTATION, novější čtou EXIF. */
    private static int orientation(Context ctx, Uri uri) {
        if (Build.VERSION.SDK_INT >= 24) {
            InputStream in = null;
            try {
                in = ctx.getContentResolver().openInputStream(uri);
                if (in != null) return exifDegrees(new ExifInterface(in));
            } catch (Exception ignored) {
            } finally {
                close(in);
            }
        }
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            try {
                return exifDegrees(new ExifInterface(uri.getPath()));
            } catch (Exception ignored) {
            }
        }
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri,
                    new String[]{MediaStore.Images.ImageColumns.ORIENTATION}, null, null, null);
            if (c != null && c.moveToFirst()) return c.getInt(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return 0;
    }

    private static int exifDegrees(ExifInterface exif) {
        switch (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            case ExifInterface.ORIENTATION_ROTATE_90: return 90;
            case ExifInterface.ORIENTATION_ROTATE_180: return 180;
            case ExifInterface.ORIENTATION_ROTATE_270: return 270;
            default: return 0;
        }
    }

    private static void close(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (IOException ignored) {
        }
    }
}
