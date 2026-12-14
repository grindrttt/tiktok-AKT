package akt.studio.tiktok;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class AktAssets {
    private static final String STOCK_AKT_ID = "akt.studio.tiktok";

    static boolean hosted(Context context) { return !STOCK_AKT_ID.equals(context.getPackageName()); }

    static String title(Context context) {
        return context.getApplicationInfo().loadLabel(context.getPackageManager()).toString();
    }

    static String settingsTitle(Context context) { return "Настройки " + title(context); }

    static String version(Context context) {
        if (hosted(context)) return "1.0.0 · предварительная сборка";
        int id = context.getResources().getIdentifier("akt_version", "string", STOCK_AKT_ID);
        return context.getString(id);
    }

    static void icon(ImageView view) {
        Context context = view.getContext();
        if (!hosted(context)) {
            view.setImageResource(context.getResources().getIdentifier("akt", "drawable", STOCK_AKT_ID));
            return;
        }
        try (InputStream input = context.getAssets().open("akt/icon.png")) {
            view.setImageDrawable(Drawable.createFromResourceStream(context.getResources(), null, input, null));
        } catch (IOException ignored) {
            view.setImageDrawable(context.getApplicationInfo().loadIcon(context.getPackageManager()));
        }
    }

    static Uri demo(Context context) throws IOException {
        if (!hosted(context)) {
            int id = context.getResources().getIdentifier("akt_demo", "raw", STOCK_AKT_ID);
            return Uri.parse("android.resource://" + STOCK_AKT_ID + "/" + id);
        }
        File file = File.createTempFile("akt-demo-", ".mp4", context.getCacheDir());
        try (InputStream input = context.getAssets().open("akt/demo.mp4");
             FileOutputStream output = new FileOutputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return Uri.fromFile(file);
        } catch (IOException error) {
            file.delete();
            throw error;
        }
    }
}
