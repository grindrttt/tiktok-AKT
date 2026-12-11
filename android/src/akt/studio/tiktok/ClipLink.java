package akt.studio.tiktok;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ClipLink {
    private static final int MAX_URL = 2048;
    private static final int MAX_SHARE = 16384;
    private static final Pattern POST = Pattern.compile("/@([A-Za-z0-9._]{1,32})/(video|photo)/(\\d{10,24})/?");
    private static final Pattern SHORT = Pattern.compile("/([A-Za-z0-9]{4,48})/?");
    private static final Pattern SHORT_FROM_WEB = Pattern.compile("/t/([A-Za-z0-9]{4,48})/?");
    private static final Pattern FROM_TEXT = Pattern.compile("https://[^\\s<>\"'«»]+", Pattern.CASE_INSENSITIVE);

    final String key;
    final String url;
    final String author;
    final String type;
    final String postId;

    private ClipLink(String key, String url, String author, String type, String postId) {
        this.key = key;
        this.url = url;
        this.author = author;
        this.type = type;
        this.postId = postId;
    }

    static ClipLink parse(String raw) {
        if (raw == null || raw.length() > MAX_URL) return null;
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException error) {
            return null;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null || uri.getPort() != -1) return null;
        String host = uri.getHost();
        if (host == null || !uri.getRawAuthority().equalsIgnoreCase(host)) return null;
        host = host.toLowerCase(Locale.ROOT);
        switch (host) {
            case "vm.tiktok.com":
            case "vt.tiktok.com":
                return shortLink(host, SHORT.matcher(uri.getRawPath()));
            case "tiktok.com":
            case "www.tiktok.com":
            case "m.tiktok.com":
                Matcher post = POST.matcher(uri.getRawPath());
                if (!post.matches()) return shortLink("www.tiktok.com", SHORT_FROM_WEB.matcher(uri.getRawPath()));
                String author = "@" + post.group(1);
                String type = post.group(2);
                String id = post.group(3);
                return new ClipLink(id, "https://www.tiktok.com/" + author + "/" + type + "/" + id, author, type, id);
            default:
                return null;
        }
    }

    private static ClipLink shortLink(String host, Matcher code) {
        if (!code.matches()) return null;
        String prefix = host.equals("www.tiktok.com") ? "/t/" : "/";
        String url = "https://" + host + prefix + code.group(1) + "/";
        return new ClipLink(url, url, "", "short", "");
    }

    static ClipLink fromText(CharSequence text) {
        if (text == null) return null;
        Matcher links = FROM_TEXT.matcher(text.subSequence(0, Math.min(MAX_SHARE, text.length())));
        while (links.find()) {
            String candidate = links.group().replaceFirst("[).,!?;…\\]】]+$", "");
            ClipLink link = parse(candidate);
            if (link != null) return link;
        }
        return null;
    }

    boolean canEmbed() {
        return !postId.isEmpty();
    }

    String category() {
        if (type.equals("photo")) return "Фото";
        if (type.equals("video")) return "Видео";
        return "Короткая ссылка";
    }

    String playerUrl() {
        if (!canEmbed()) throw new IllegalStateException("Post ID required");
        return "https://www.tiktok.com/player/v1/" + postId;
    }
}
