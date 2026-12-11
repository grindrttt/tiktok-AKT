package akt.studio.tiktok;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import org.json.JSONException;

final class BackupTransfer {
    static final int EXPORT = 40;
    static final int IMPORT = 41;
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;

    BackupTransfer(Context context) {
        this.context = context.getApplicationContext();
    }

    static Intent exportIntent() {
        return new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE, "tiktok-AKT-collection.json");
    }

    static Intent importIntent() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
    }

    void run(int request, Uri location, BiConsumer<Integer, String> completed) {
        QUEUE.execute(() -> {
            ContentResolver resolver = context.getContentResolver();
            try (ClipStore store = new ClipStore(context)) {
                if (request == EXPORT) {
                    List<Clip> clips = store.all();
                    try (OutputStream stream = resolver.openOutputStream(location, "wt")) {
                        if (stream == null) throw new IOException("Не удалось открыть выбранный файл.");
                        BackupCodec.exportTo(stream, clips);
                    }
                    deliver(completed, clips.size(), "Копия сохранена. Записей: " + clips.size());
                } else {
                    List<Clip> clips;
                    try (InputStream stream = resolver.openInputStream(location)) {
                        if (stream == null) throw new IOException("Не удалось открыть выбранный файл.");
                        clips = BackupCodec.importFrom(stream);
                    }
                    int count = store.importUnique(clips);
                    String message = count == 0 ? "Новых записей в копии нет."
                        : "Добавлено: " + count + " · Пропущено дублей: " + (clips.size() - count);
                    deliver(completed, count, message);
                }
            } catch (JSONException error) {
                deliver(completed, 0, "Не удалось прочитать формат копии AKT.");
            } catch (IOException | SecurityException error) {
                deliver(completed, 0, "Не удалось обработать выбранный файл.");
            } catch (android.database.sqlite.SQLiteException error) {
                deliver(completed, 0, "Операция с коллекцией не завершилась. Проверьте свободное место и размер коллекции.");
            }
        });
    }

    private void deliver(BiConsumer<Integer, String> callback, int count, String message) {
        main.post(() -> callback.accept(count, message));
    }
}
