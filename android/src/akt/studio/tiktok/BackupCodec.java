package akt.studio.tiktok;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class BackupCodec {
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final String FORMAT = "tiktok-akt-collection";
    private static final int VERSION = 1;

    private BackupCodec() {}

    static void exportTo(OutputStream output, List<Clip> clips) throws IOException, JSONException {
        JSONArray content = new JSONArray();
        for (Clip clip : clips) {
            JSONObject row = new JSONObject();
            row.put("url", clip.link.url);
            row.put("title", clip.title);
            row.put("note", clip.note);
            row.put("tag", clip.tag);
            row.put("pinned", clip.pinned);
            row.put("watched", clip.watched);
            row.put("addedAt", clip.addedAt);
            row.put("editedAt", clip.editedAt);
            content.put(row);
        }
        JSONObject backup = new JSONObject();
        backup.put("format", FORMAT);
        backup.put("version", VERSION);
        backup.put("clips", content);
        output.write(backup.toString().getBytes(StandardCharsets.UTF_8));
        output.flush();
    }

    static List<Clip> importFrom(InputStream input) throws IOException, JSONException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (bytes.size() + count > MAX_BYTES) throw new IOException("Размер копии больше 16 МБ.");
            bytes.write(buffer, 0, count);
        }
        String text = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
        JSONObject backup = new JSONObject(text);
        if (!FORMAT.equals(backup.optString("format")) || backup.optInt("version") != VERSION) {
            throw new JSONException("Неизвестный формат копии AKT.");
        }
        JSONArray rows = backup.getJSONArray("clips");
        if (rows.length() > ClipStore.CAPACITY) throw new JSONException("Слишком много записей в копии.");
        List<Clip> result = new ArrayList<>(rows.length());
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            ClipLink link = ClipLink.parse(row.getString("url"));
            if (link == null) throw new JSONException("Некорректная ссылка в записи № " + (i + 1));
            result.add(new Clip(link, textField(row, "title", Clip.MAX_TITLE), textField(row, "note", Clip.MAX_NOTE),
                textField(row, "tag", Clip.MAX_TAG), row.getBoolean("pinned"), row.getBoolean("watched"),
                row.getLong("addedAt"), row.getLong("editedAt")));
        }
        return result;
    }

    private static String textField(JSONObject row, String name, int maximum) throws JSONException {
        String value = row.getString(name);
        if (value.length() > maximum) throw new JSONException("Некорректная длина поля " + name);
        return value;
    }
}
