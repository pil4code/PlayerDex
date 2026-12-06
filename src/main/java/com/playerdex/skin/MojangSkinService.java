package com.playerdex.skin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class MojangSkinService implements SkinFetchQueue.Service {
    private static final String SESSION = "sessionserver.mojang.com";
    private static final String TEXTURES = "textures.minecraft.net";
    public static final Set<String> ALLOWED_HOSTS = Set.of(SESSION, TEXTURES);
    private static final String PROFILE = "/session/minecraft/profile/";
    private static final String TEXTURE = "/texture/";
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private HttpClient http;
    private boolean closed;

    private synchronized HttpClient client() throws IOException {
        if (closed) throw new IOException("Skin lookup has shut down");
        if (http == null) {
            http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(TIMEOUT).build();
        }
        return http;
    }

    public synchronized void shutdown() {
        closed = true;
        if (http != null) http.shutdownNow();
    }

    public static boolean allowed(URI uri) {
        String host = uri.getHost();
        if (!"https".equals(uri.getScheme()) || host == null || !ALLOWED_HOSTS.contains(host)
                || uri.getPort() != -1 || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) return false;
        String path = uri.getRawPath();
        return SESSION.equals(host) ? path.matches(PROFILE + "[0-9a-f]{32}") : path.matches(TEXTURE + "[0-9a-f]{32,64}");
    }

    private JsonObject profile(UUID id) throws IOException, InterruptedException {
        String compact = id.toString().replace("-", "");
        byte[] data = get(URI.create("https://" + SESSION + PROFILE + compact));
        if (data == null) return null;
        var profile = json(data);
        if (!compact.equalsIgnoreCase(profile.get("id").getAsString())) throw new IOException("Profile UUID mismatch");
        return profile;
    }

    public String lookupName(UUID id) throws IOException, InterruptedException {
        var profile = profile(id);
        return profile == null || !profile.has("name") ? null : profile.get("name").getAsString();
    }

    @Override public SkinFetchQueue.Fetched lookup(UUID id) throws Exception {
        var profile = profile(id);
        if (profile == null) return null;
        var properties = profile.getAsJsonArray("properties");
        if (properties == null) return null;
        for (var value : properties) {
            var entry = value.getAsJsonObject();
            if (!"textures".equals(entry.get("name").getAsString())) continue;
            var textures = json(Base64.getDecoder().decode(entry.get("value").getAsString())).getAsJsonObject("textures");
            if (textures == null) return null;
            if (!textures.has("SKIN")) return null;
            var skin = textures.getAsJsonObject("SKIN");
            String hash = officialTextureHash(skin.get("url").getAsString());
            if (hash == null) throw new IOException("Profile supplied an invalid skin URL");
            var metadata = skin.getAsJsonObject("metadata");
            boolean slim = metadata != null && metadata.has("model") && "slim".equals(metadata.get("model").getAsString());
            byte[] image = get(URI.create("https://" + TEXTURES + TEXTURE + hash));
            return image == null ? null : new SkinFetchQueue.Fetched(hash, SkinDisk.decode(image, slim));
        }
        return null;
    }

    static String officialTextureHash(String url) {
        URI uri = URI.create(url);
        // Older signed vanilla texture properties contain HTTP URLs. Rebuild
        // the request with the validated hash and HTTPS, never follow the URL.
        if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme()) || !TEXTURES.equals(uri.getHost())
                || uri.getPort() != -1 || uri.getRawUserInfo() != null || uri.getRawFragment() != null || uri.getRawQuery() != null
                || !uri.getRawPath().matches(TEXTURE + "[0-9a-f]{32,64}")) return null;
        return SkinDisk.textureHash(uri.getRawPath());
    }

    private static JsonObject json(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    public static Duration retryAfter(String value, java.time.Instant now) {
        try { return Duration.ofSeconds(Math.clamp(Long.parseLong(value.strip()), 0, 86400)); }
        catch (NumberFormatException ignored) {
            try {
                var until = java.time.ZonedDateTime.parse(value, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
                return Duration.ofSeconds(Math.clamp(Duration.between(now, until).toSeconds(), 0, 86400));
            } catch (java.time.DateTimeException invalid) { return Duration.ZERO; }
        }
    }

    private byte[] get(URI uri) throws IOException, InterruptedException {
        if (!allowed(uri)) throw new IOException("Blocked a skin request outside the Mojang allowlist");
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
        var pending = client().sendAsync(HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET().build(),
                info -> HttpResponse.BodySubscribers.limiting(HttpResponse.BodySubscribers.ofByteArray(), MAX_RESPONSE_BYTES));
        try {
            var result = pending.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            return switch (result.statusCode()) {
                case 200 -> result.body();
                case 204, 404 -> null;
                case 429, 503 -> throw new SkinFetchQueue.RateLimited(
                        retryAfter(result.headers().firstValue("Retry-After").orElse(""), java.time.Instant.now()));
                default -> {
                    var retry = result.headers().firstValue("Retry-After");
                    if (retry.isPresent()) throw new SkinFetchQueue.RateLimited(retryAfter(retry.get(), java.time.Instant.now()));
                    int status = result.statusCode();
                    if (status >= 400 && status < 500 && status != 408 && status != 425) {
                        throw new SkinFetchQueue.PermanentFailure(status);
                    }
                    throw new IOException("Mojang returned HTTP " + status);
                }
            };
        } catch (InterruptedException interrupted) {
            pending.cancel(true);
            throw interrupted;
        } catch (ExecutionException | TimeoutException failure) {
            pending.cancel(true);
            throw new IOException("Mojang skin request failed", failure);
        }
    }
}
