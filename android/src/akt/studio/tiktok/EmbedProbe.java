package akt.studio.tiktok;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

final class EmbedProbe {
    static final String DOCUMENT = "https://www.tiktok.com/player/v1/6718335390845095173";

    static final class Result {
        final int status;
        final long headersMillis;
        Result(int status, long headersMillis) {
            this.status = status;
            this.headersMillis = headersMillis;
        }
    }

    static Result documentedExample(boolean paused) throws IOException {
        return request(new URL(DOCUMENT), paused);
    }

    static Result request(URL url, boolean paused) throws IOException {
        if (paused) throw new IllegalStateException("Новые запросы остановлены настройкой паузы.");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("HEAD");
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(4000);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        try {
            long beginning = System.nanoTime();
            int status = connection.getResponseCode();
            return new Result(status, (System.nanoTime() - beginning) / 1_000_000L);
        } finally {
            connection.disconnect();
        }
    }
}
