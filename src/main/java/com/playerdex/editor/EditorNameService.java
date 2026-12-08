package com.playerdex.editor;

import com.google.gson.JsonParser;
import com.playerdex.data.RarityList;
import com.playerdex.skin.MojangSkinService;
import com.playerdex.skin.SkinFetchQueue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** The singular profile endpoint also used by Mojang Authlib in Minecraft 26.2. */
final class EditorNameService implements EditorLookup.Service {
    static final Set<String> EDITOR_ALLOWED_HOSTS = Set.of("api.minecraftservices.com");
    private static final String PATH = "/minecraft/profile/lookup/name/";
    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private final RarityList list;
    private final MojangSkinService skins = new MojangSkinService();
    private HttpClient http;
    private boolean closed;

    EditorNameService(RarityList list) { this.list = list; }

    static boolean allowed(URI uri) {
        return "https".equals(uri.getScheme()) && uri.getHost() != null && EDITOR_ALLOWED_HOSTS.contains(uri.getHost())
                && uri.getPort() == -1 && uri.getRawUserInfo() == null && uri.getRawFragment() == null
                && uri.getRawQuery() == null && uri.getRawPath().matches(PATH + "[A-Za-z0-9_]{1,16}");
    }

    private synchronized HttpClient client() throws IOException {
        authorize();
        if (http == null) http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
        return http;
    }

    private synchronized void authorize() throws IOException {
        if (closed || !list.editable()) throw new IOException("Profile lookup is disabled.");
    }

    @Override public RarityList.Profile name(String name) throws IOException, InterruptedException {
        authorize();
        if (!RarityList.validName(name)) throw new IllegalArgumentException("Enter a valid Minecraft username.");
        URI url = URI.create("https://" + EDITOR_ALLOWED_HOSTS.iterator().next() + PATH + name);
        if (!allowed(url)) throw new IOException("Blocked an unexpected lookup destination.");
        var response = client().send(HttpRequest.newBuilder(url).timeout(TIMEOUT).GET().build(),
                info -> HttpResponse.BodySubscribers.limiting(HttpResponse.BodySubscribers.ofString(java.nio.charset.StandardCharsets.UTF_8), 8192));
        return switch (response.statusCode()) {
            case 200 -> parse(response.body(), name, System.currentTimeMillis());
            case 204, 404 -> null;
            case 429 -> throw new SkinFetchQueue.RateLimited(MojangSkinService.retryAfter(
                    response.headers().firstValue("Retry-After").orElse(""), Instant.now()));
            default -> throw new IOException("Profile lookup returned HTTP " + response.statusCode());
        };
    }

    static RarityList.Profile parse(String json, String requested, long at) throws IOException {
        try {
            var result = JsonParser.parseString(json).getAsJsonObject();
            String id = result.get("id").getAsString();
            String exact = result.get("name").getAsString();
            if (!id.matches("[0-9a-fA-F]{32}") || !RarityList.validName(exact) || !exact.equalsIgnoreCase(requested)) {
                throw new IllegalArgumentException("Unexpected profile.");
            }
            String formatted = id.substring(0, 8) + "-" + id.substring(8, 12) + "-" + id.substring(12, 16)
                    + "-" + id.substring(16, 20) + "-" + id.substring(20);
            return new RarityList.Profile(UUID.fromString(formatted), exact, at);
        } catch (RuntimeException invalid) {
            throw new IOException("Mojang returned an invalid profile.", invalid);
        }
    }

    @Override public String uuid(UUID id) throws IOException, InterruptedException {
        authorize();
        return skins.lookupName(id);
    }

    @Override public SkinFetchQueue.Fetched skin(UUID id) throws Exception {
        authorize();
        return skins.lookup(id);
    }

    @Override public synchronized void close() {
        closed = true;
        skins.shutdown();
        if (http != null) http.shutdownNow();
    }
}
