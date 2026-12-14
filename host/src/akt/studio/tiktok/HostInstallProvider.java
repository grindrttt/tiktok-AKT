package akt.studio.tiktok;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;

public final class HostInstallProvider extends ContentProvider {
    @Override public boolean onCreate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && getContext() != null
            && getContext().getApplicationContext() instanceof Application) {
            Application app = (Application) getContext().getApplicationContext();
            app.registerActivityLifecycleCallbacks(new HostNavigation());
        }
        return true;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        throw new UnsupportedOperationException();
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
