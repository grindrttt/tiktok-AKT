package akt.studio.tiktok;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class ModChecks {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        registry();
        segments();
        rules();
        settings();
        probe();
        System.out.println("ModChecks: " + assertions + " assertions passed");
    }

    private static void registry() {
        check(ModRegistry.all().size() == 120);
        Set<String> keys = new HashSet<>();
        for (int id = 1; id <= 120; id++) {
            ModRegistry.Item item = ModRegistry.id(id);
            check(item.id == id && keys.add(item.key) && item.tab >= 0 && item.tab < 11);
        }
        check(ModRegistry.key("accent.dark").accepts("#AABBCC"));
        check(!ModRegistry.key("accent").accepts("#XYZXYZ"));
        check(!ModRegistry.key("layout.lines").accepts("999"));
        check(Engine.validGesture("13", "Ускорить"));
        check(!Engine.validGesture("12", "Ускорить"));
    }

    private static void segments() {
        JSONArray records = new JSONArray()
            .put(new Engine.Segment("fixture", "video-a", "sponsor", 1000, 4000).json())
            .put(new Engine.Segment("fixture", "video-a", "intro", 3500, 7000).json())
            .put(new Engine.Segment("fixture", "video-b", "sponsor", 4000, 9000).json());
        Engine.validateSegments(records);
        check(Engine.segments(records, "unknown", "video-a", 9000).isEmpty());
        check(Engine.segments(records, "fixture", "video-b", 8000).isEmpty());
        java.util.List<Engine.Segment> actual = Engine.segments(records, "fixture", "video-a", 9000);
        check(actual.size() == 2);
        JSONObject modes = ModState.parse("{\"sponsor\":\"auto\",\"intro\":\"auto\"}");
        Engine.Skipper skip = new Engine.Skipper();
        check(skip.target(actual, 2000, true, modes, false) == null);
        check(skip.target(actual, 2000, false, modes, true) == null);
        check(skip.target(actual, 3800, false, modes, false).end == 7000);
        check(skip.undo().start == 1000);
        check(skip.target(actual, 6000, false, modes, false) == null);
        check(skip.target(actual, 7000, false, modes, false) == null);
        check(skip.target(actual, 1200, false, modes, false).end == 7000);
        check(!Engine.range(8200, 8000, 9000));
        check(!Engine.range(2000, 9100, 9000));
        check(Engine.time("0,123") == 123);
        rejects(() -> Engine.time("0.0001"));
        rejects(() -> Engine.time("NaN"));
        rejects(() -> Engine.validateSegments(new JSONArray().put(new Engine.Segment("fixture", "bad", "intro", -1, 2000).json())));
    }

    private static void rules() {
        JSONObject exception = condition("language", "exact", "en");
        ModState.putObj(exception, "except", true);
        JSONArray rules = new JSONArray().put(rule("all", "skip", condition("word", "exact", "тест"), exception))
            .put(rule("any", "mute", condition("word", "contains", "тест"), condition("tag", "exact", "музыка")));
        Engine.validateRules(rules);
        check(Engine.decide(rules, sample("тест пройден", "ru"), Collections.emptySet()).action.equals("skip"));
        check(Engine.decide(rules, sample("тест пройден", "en"), Collections.emptySet()).action.equals("mute"));
        check(Engine.decide(rules, sample("тест пройден", null), Collections.emptySet()).action.equals("mute"));
        check(Engine.decide(rules, sample("протест", "ru"), Collections.emptySet()).action.equals("mute"));
        check(Engine.decide(rules, sample("спорт", "ru"), Collections.emptySet()) == null);
        check(Engine.decide(rules, sample("другой", null), Collections.emptySet()) == null);
        JSONArray repeat = new JSONArray().put(rule("all", "mark", condition("seen", "exact", "true")));
        check(Engine.decide(repeat, sample("a", "ru"), null) == null);
        check(Engine.decide(repeat, sample("a", "ru"), Collections.singleton("fixture")).action.equals("mark"));
        JSONArray rejectAll = new JSONArray().put(rule("all", "skip", condition("duration", "max", "20")));
        for (String description : Arrays.asList("тест", "музыка", "спорт"))
            check(Engine.decide(rejectAll, sample(description, null), Collections.emptySet()).action.equals("skip"));
    }

    private static void settings() {
        String base = "{\"version\":1,\"values\":{},\"profiles\":{},\"pins\":[],\"segments\":[],\"rules\":[],"
            + "\"excluded\":[],\"quick\":\"profile,clean,speed,segments,network\"}";
        JSONObject root = ModState.decode(base);
        rejects(() -> ModState.parse(base + " invalid"));
        rejects(() -> ModState.decode(base.replace("\"version\":1", "\"version\":2")));
        rejects(() -> ModState.decode(base.replace("\"values\":{}", "\"values\":{\"layout.lines\":\"1000\"}")));
        rejects(() -> ModState.decode(base.replace("profile,clean,speed,segments,network", "profile,profile")));
        rejects(() -> ModState.decode(base.replace("\"pins\":[]", "\"pins\":[\"121\"]")));
        rejects(() -> ModState.decode(base.replace("\"rules\":[]", "\"rules\":[true]")));
        JSONObject values = root.optJSONObject("values");
        ModState.putObj(values, "privacy.private", "true");
        ModState.putObj(values, "player.speed", "0,75×");
        ModState.putObj(root, "active", "Чистый экран");
        ModState.putObj(root, "scheduled", "Ночь");
        ModState.putObj(root, "from", 60);
        ModState.putObj(root, "to", 0);
        ModState.putObj(root, "temporary", "Музыка");
        ModState.putObj(root, "until", Long.MAX_VALUE);
        ModState.putObj(root, "author", "fixture");
        ModState.putObj(root, "authorProfile", "Чистый экран");
        ModState state = new ModState(root);
        check(state.enabled("privacy.pause"));
        check(state.enabled("layout.clean"));
        check(state.enabled("player.loop"));
        check(!state.enabled("player.resume"));
        check(state.value("player.speed").equals("0,75×"));
        check(state.effective("layout.clean", "Fixture", null).source.equals("Автор"));
        check(state.effective("layout.clean", "Fixture", ModState.parse("{\"layout.clean\":\"false\"}")).value.equals("false"));
        check(state.effective("privacy.pause", "Fixture", ModState.parse("{\"privacy.pause\":\"false\"}")).value.equals("true"));
        java.util.Calendar sampleTime = java.util.Calendar.getInstance();
        sampleTime.set(java.util.Calendar.HOUR_OF_DAY, 23);
        sampleTime.set(java.util.Calendar.MINUTE, 30);
        check(state.effective("accent.dark", null, null, sampleTime).source.contains("расписание"));
        sampleTime.set(java.util.Calendar.HOUR_OF_DAY, 0);
        check(!state.effective("accent.dark", null, null, sampleTime).source.contains("расписание"));
        state.safe = true;
        check(!state.enabled("layout.clean"));
        check(state.value("player.speed").equals("1×"));
        rejects(() -> ModState.validateValues(ModState.parse("{\"privacy.pause\":\"false\"}"), true));
    }

    private static void probe() throws Exception {
        java.net.InetAddress loopback = java.net.InetAddress.getByName("127.0.0.1");
        try (java.net.ServerSocket server = new java.net.ServerSocket(0, 1, loopback)) {
            server.setSoTimeout(2000);
            java.net.URL url = new java.net.URL("http://127.0.0.1:" + server.getLocalPort() + "/test");
            try {
                EmbedProbe.request(url, true);
                throw new AssertionError("Pause allowed a request");
            } catch (IllegalStateException expected) { assertions++; }
            java.util.concurrent.FutureTask<String> captured = new java.util.concurrent.FutureTask<>(() -> {
                try (java.net.Socket client = server.accept()) {
                    client.setSoTimeout(2000);
                    java.io.BufferedReader request = new java.io.BufferedReader(new java.io.InputStreamReader(
                        client.getInputStream(), java.nio.charset.StandardCharsets.US_ASCII));
                    StringBuilder headers = new StringBuilder();
                    String line;
                    while ((line = request.readLine()) != null && !line.isEmpty()) headers.append(line).append('\n');
                    client.getOutputStream().write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n"
                        .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    return headers.toString();
                }
            });
            new Thread(captured, "local-http-test").start();
            EmbedProbe.Result result = EmbedProbe.request(url, false);
            String wire = captured.get();
            check(result.status == 204 && result.headersMillis >= 0);
            check(wire.startsWith("HEAD /test HTTP/"));
            check(!wire.toLowerCase(java.util.Locale.ROOT).contains("android_id"));
            check(!wire.toLowerCase(java.util.Locale.ROOT).contains("cookie:"));
        }
    }

    private static Engine.Sample sample(String description, String language) {
        return new Engine.Sample("fixture", "author", description, language, Collections.emptyList(), 18_000L);
    }

    private static JSONObject condition(String field, String op, String value) {
        JSONObject condition = new JSONObject();
        ModState.putObj(condition, "field", field);
        ModState.putObj(condition, "op", op);
        ModState.putObj(condition, "value", value);
        return condition;
    }

    private static JSONObject rule(String mode, String action, JSONObject... conditions) {
        JSONObject rule = new JSONObject();
        ModState.putObj(rule, "name", action);
        ModState.putObj(rule, "mode", mode);
        ModState.putObj(rule, "action", action);
        ModState.putObj(rule, "conditions", new JSONArray(Arrays.asList(conditions)));
        return rule;
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Assertion " + (assertions + 1));
        assertions++;
    }

    private static void rejects(Runnable attempt) {
        try {
            attempt.run();
        } catch (IllegalArgumentException ex) {
            assertions++;
            return;
        }
        throw new AssertionError("Invalid input accepted");
    }
}
