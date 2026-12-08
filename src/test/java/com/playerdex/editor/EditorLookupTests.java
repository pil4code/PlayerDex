package com.playerdex.editor;

import com.playerdex.data.DexStore;
import com.playerdex.data.RarityList;
import com.playerdex.skin.SkinFetchQueue;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class EditorLookupTests {
    public static void run(Path root) throws IOException {
        Files.createDirectories(root);
        var file = root.resolve("dex.json");
        var normal = DexStore.load(file).rarityList();
        var calls = new AtomicInteger();
        UUID id = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        check(EditorNameService.EDITOR_ALLOWED_HOSTS.equals(java.util.Set.of("api.minecraftservices.com")), "Single editor host");
        check(EditorNameService.allowed(URI.create("https://api.minecraftservices.com/minecraft/profile/lookup/name/Sample")), "Official route");
        for (String bad : List.of("https://api.minecraftservices.com.invalid", "http://api.minecraftservices.com",
                "https://api.minecraftservices.com:443", "https://api.minecraftservices.com@example.org")) {
            check(!EditorNameService.allowed(URI.create(bad + "/minecraft/profile/lookup/name/Sample")), "Reject alternate destinations");
        }
        String result = "{\"id\":\"" + id.toString().replace("-", "") + "\",\"name\":\"Sample\"}";
        var profile = EditorNameService.parse(result, "sample", System.currentTimeMillis());
        check(id.equals(profile.uuid()) && profile.name().equals("Sample"), "Use exact capitalization");
        try (var transport = new EditorNameService(normal)) {
            try { transport.name("Sample"); throw new AssertionError("Disabled service attempted lookup"); }
            catch (IOException expected) { check(expected.getMessage().contains("disabled"), "Service boundary denies requests"); }
            catch (InterruptedException impossible) { throw new AssertionError(impossible); }
        }
        try (var queue = new EditorLookup(normal, fake(calls, name -> profile), 0)) {
            check(get(queue.lookup("Sample", false)).state() == EditorLookup.State.DISABLED && calls.get() == 0, "No transport when disabled");
        }
        Files.writeString(file, "{\"formatVersion\":6,\"editorMode\":true,\"entries\":{}}");
        var list = DexStore.load(file).rarityList();
        Files.writeString(list.path(), "{\"players\":[{\"uuid\":\"" + id + "\",\"tier\":\"COMMON\"}]}");
        list.reload();
        try (var queue = new EditorLookup(list, fake(calls, name -> profile), 0)) {
            check(get(queue.lookup("bad/name", false)).state() == EditorLookup.State.INVALID_NAME, "Invalid input blocked");
            check(get(queue.lookup("Sample", false)).state() == EditorLookup.State.FOUND, "Cache created");
            check(get(queue.lookup("sample", false)).profile().name().equals("Sample") && calls.get() == 1, "Cache is case-insensitive");
            check(get(queue.resolve(List.of(id))).count() == 1, "Resolve fills UUID-only records");
            var resolved = list.rules().players().get(new RarityList.Ref(id, null).key());
            check(resolved.name().equals("Sample"), "Exact resolved name persisted");
        }
        for (String name : List.of("Missing", "Pausing", "Offline")) {
            try (var queue = new EditorLookup(list, fake(calls, value -> switch (value) {
                case "Missing" -> null;
                case "Pausing" -> throw new SkinFetchQueue.RateLimited(Duration.ofSeconds(21));
                default -> throw new IOException("Simulated connection failure");
            }), 0)) {
                var response = get(queue.lookup(name, false));
                check(response.state().name().equals(switch (name) {
                    case "Missing" -> "NOT_FOUND";
                    case "Pausing" -> "RATE_LIMIT";
                    default -> "OFFLINE";
                }), "Distinct failure state");
                if (name.equals("Pausing")) check(response.waitSeconds() >= 20, "Honor Retry-After");
            }
        }
        var reopened = DexStore.load(file).rarityList();
        reopened.reload();
        check(reopened.cached("SAMPLE").uuid().equals(id), "Successful lookup survives reopening");
    }

    private static EditorLookup.Result get(java.util.concurrent.CompletableFuture<EditorLookup.Result> result) {
        try { return result.get(3, TimeUnit.SECONDS); }
        catch (Exception failure) { throw new AssertionError(failure); }
    }

    @FunctionalInterface private interface ByName { RarityList.Profile read(String name) throws Exception; }
    private static EditorLookup.Service fake(AtomicInteger requests, ByName names) {
        return new EditorLookup.Service() {
            @Override public RarityList.Profile name(String name) throws Exception { requests.incrementAndGet(); return names.read(name); }
            @Override public String uuid(UUID id) { requests.incrementAndGet(); return "Resolved"; }
            @Override public SkinFetchQueue.Fetched skin(UUID id) { return null; }
        };
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
