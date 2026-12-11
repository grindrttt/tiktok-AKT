package akt.studio.tiktok;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

final class ClipStore extends SQLiteOpenHelper {
    static final int CAPACITY = 5000;
    private static final String TABLE = "clips";
    private static final String[] FIELDS = {
        "url", "title", "note", "tag", "pinned", "watched", "added_at", "edited_at"
    };

    ClipStore(Context context) {
        super(context.getApplicationContext(), "akt-collection.db", null, 1);
    }

    @Override public void onCreate(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE clips (clip_key TEXT NOT NULL PRIMARY KEY, "
            + "url TEXT NOT NULL, title TEXT NOT NULL, note TEXT NOT NULL, tag TEXT NOT NULL, "
            + "pinned INTEGER NOT NULL CHECK(pinned IN (0, 1)), watched INTEGER NOT NULL CHECK(watched IN (0, 1)), "
            + "added_at INTEGER NOT NULL, edited_at INTEGER NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        throw new SQLiteException("Unsupported upgrade: " + oldVersion + " to " + newVersion);
    }

    private static Clip find(SQLiteDatabase database, String key) {
        try (Cursor cursor = database.query(TABLE, FIELDS, "clip_key=?", new String[]{key}, null, null, null)) {
            return cursor.moveToFirst() ? read(cursor) : null;
        }
    }

    synchronized List<Clip> all() {
        List<Clip> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(TABLE, FIELDS, null, null, null, null, null)) {
            while (cursor.moveToNext()) result.add(read(cursor));
        }
        return result;
    }

    private static Clip read(Cursor cursor) {
        ClipLink link = ClipLink.parse(cursor.getString(0));
        if (link == null) throw new SQLiteException("Invalid saved TikTok URL");
        return new Clip(link, cursor.getString(1), cursor.getString(2), cursor.getString(3),
            cursor.getInt(4) == 1, cursor.getInt(5) == 1, cursor.getLong(6), cursor.getLong(7));
    }

    synchronized void save(Clip clip, boolean added) {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            ContentValues values = valuesOf(clip);
            if (added) {
                if (size(database) >= CAPACITY) throw new SQLiteException("Коллекция достигла 5000 записей.");
                database.insertOrThrow(TABLE, null, values);
            } else if (database.update(TABLE, values, "clip_key=?", new String[]{clip.link.key}) != 1) {
                throw new SQLiteException("Запись больше не найдена в коллекции.");
            }
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    synchronized boolean remove(String key) {
        return getWritableDatabase().delete(TABLE, "clip_key=?", new String[]{key}) == 1;
    }

    synchronized int importUnique(List<Clip> items) {
        SQLiteDatabase database = getWritableDatabase();
        int inserted = 0;
        database.beginTransaction();
        try {
            int available = CAPACITY - size(database);
            for (Clip clip : items) {
                if (find(database, clip.link.key) != null) continue;
                if (inserted == available) throw new SQLiteException("После импорта в коллекции будет больше 5000 записей.");
                database.insertOrThrow(TABLE, null, valuesOf(clip));
                inserted++;
            }
            database.setTransactionSuccessful();
            return inserted;
        } finally {
            database.endTransaction();
        }
    }

    private static int size(SQLiteDatabase database) {
        try (Cursor cursor = database.rawQuery("SELECT COUNT(*) FROM clips", null)) {
            cursor.moveToFirst();
            return cursor.getInt(0);
        }
    }

    private static ContentValues valuesOf(Clip clip) {
        ContentValues values = new ContentValues();
        values.put("clip_key", clip.link.key);
        values.put("url", clip.link.url);
        values.put("title", clip.title);
        values.put("note", clip.note);
        values.put("tag", clip.tag);
        values.put("pinned", clip.pinned ? 1 : 0);
        values.put("watched", clip.watched ? 1 : 0);
        values.put("added_at", clip.addedAt);
        values.put("edited_at", clip.editedAt);
        return values;
    }
}
