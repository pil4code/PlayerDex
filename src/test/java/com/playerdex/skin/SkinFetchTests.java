package com.playerdex.skin;

import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

public final class SkinFetchTests {
    public static void run(Path root) throws IOException {
        check(MojangSkinService.ALLOWED_HOSTS.equals(Set.of("sessionserver.mojang.com", "textures.minecraft.net")), "Exactly two allowed hosts");
        String hash = "a".repeat(64);
        check(MojangSkinService.allowed(URI.create("https://textures.minecraft.net/texture/" + hash)), "Texture URL allowed");
        check(MojangSkinService.allowed(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + "b".repeat(32))), "Profile URL allowed");
        for (String url : List.of("https://textures.minecraft.net.example.org/texture/", "https://textures.minecraft.net@example.org/texture/",
                "http://textures.minecraft.net/texture/", "https://textures.minecraft.net:444/texture/", "https://example.org/texture/"))
            check(!MojangSkinService.allowed(URI.create(url + hash)), "Block unexpected destination");
        var transport = Path.of("src/main/java/com/playerdex/skin/MojangSkinService.java");
        var audit = java.util.regex.Pattern.compile("\"([a-z0-9.-]+\\.(?:com|net|org|dev|io))\"").matcher(Files.readString(transport));
        while (audit.find()) check(MojangSkinService.ALLOWED_HOSTS.contains(audit.group(1)), "Allowlisted transport literals");
        check(MojangSkinService.retryAfter("12", Instant.EPOCH).equals(Duration.ofSeconds(12))
                && MojangSkinService.retryAfter("Thu, 1 Jan 1970 00:00:12 GMT", Instant.EPOCH).equals(Duration.ofSeconds(12)),
                "Retry-After supports seconds and HTTP dates");

        var dex = DexStore.load(root.resolve("dex.json"));
        for (int i = 0; i < 8; i++) dex.put(new DexEntry(UUID.randomUUID(), "Player" + i, 1, 1, 1, "unknown", List.of()));
        var disk = new SkinDisk(dex);
        var calls = new AtomicInteger();
        var firstBatch = new CountDownLatch(SkinFetchQueue.INITIAL_CONCURRENCY);
        var proceed = new CountDownLatch(1);
        var queue = new SkinFetchQueue(dex, disk, uuid -> {
            calls.incrementAndGet();
            firstBatch.countDown();
            proceed.await();
            return null;
        }, Duration.ofMillis(2), Duration.ofMillis(2), Duration.ZERO, System::currentTimeMillis);
        try {
            check(queue.progress().state() == SkinFetchQueue.State.IDLE && calls.get() == 0, "Constructor starts no requests");
            queue.start();
            queue.start();
            check(firstBatch.await(3, TimeUnit.SECONDS) && calls.get() == SkinFetchQueue.INITIAL_CONCURRENCY, "Paced workers respect the initial concurrency limit");
            proceed.countDown();
            waitFor(() -> queue.progress().state() == SkinFetchQueue.State.DONE);
            check(calls.get() == 8, "One attempt per unavailable UUID in a button run");
            queue.start();
            waitFor(() -> queue.progress().state() == SkinFetchQueue.State.DONE);
            check(calls.get() == 16, "Only another button run retries missing profiles");
        } catch (InterruptedException ex) { throw new AssertionError(ex); }
        finally { queue.shutdown(); }

        var attempts = new AtomicInteger();
        var first = new AtomicLong();
        var second = new AtomicLong();
        var only = dex.entries().iterator().next().uuid();
        var other = DexStore.load(root.resolve("one.json"));
        other.put(dex.get(only));
        var limited = new SkinFetchQueue(other, disk, uuid -> {
            int count = attempts.incrementAndGet();
            if (count == 1) first.set(System.nanoTime());
            if (count == 2) second.set(System.nanoTime());
            if (count <= 5) throw new SkinFetchQueue.RateLimited(Duration.ofMillis(40));
            return null;
        }, Duration.ofMillis(5), Duration.ZERO, Duration.ZERO, System::currentTimeMillis);
        try {
            limited.start();
            waitFor(() -> limited.progress().state() == SkinFetchQueue.State.BACKOFF);
            check(limited.progress().retrySeconds() > 0, "Backoff reports a countdown");
            waitFor(() -> limited.progress().state() == SkinFetchQueue.State.DONE);
            check(attempts.get() == 6 && second.get() - first.get() >= TimeUnit.MILLISECONDS.toNanos(38),
                    "Retry-After is honored and repeated 429s do not end the job");
        } finally { limited.shutdown(); }

        var entered = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var cancel = new SkinFetchQueue(other, disk, uuid -> {
            entered.countDown();
            try { Thread.sleep(5000); }
            catch (InterruptedException ex) { interrupted.countDown(); throw ex; }
            return null;
        }, Duration.ofMillis(2), Duration.ofMillis(2), Duration.ZERO, System::currentTimeMillis);
        try {
            cancel.start();
            check(entered.await(3, TimeUnit.SECONDS), "Fake request started");
            cancel.cancel();
            check(interrupted.await(3, TimeUnit.SECONDS) && cancel.progress().state() == SkinFetchQueue.State.CANCELLED, "Cancel interrupts in-flight work");
        } catch (InterruptedException ex) { throw new AssertionError(ex); }
        finally { cancel.shutdown(); }

        automaticTests(root, only, dex.get(only));
        brokenProfile(root);

        var epoch = dex.skinDeletionRevision();
        check(disk.save(only, epoch, hash, 10, new SkinDisk.Pixels(new int[4096], false), false), "Write local skin");
        var photos = new com.playerdex.data.PhotoStore(root.resolve("photos"), dex);
        check(photos.clear(only, true) && !disk.available(only), "Deleting an entry clears the skin");
        check(!disk.save(only, epoch, hash, 11, new SkinDisk.Pixels(new int[4096], false), true), "Late reply cannot recreate a deleted skin");
    }

    private static void brokenProfile(Path root) {
        var dex = DexStore.load(root.resolve("broken-profile.json"));
        var bad = UUID.randomUUID();
        dex.put(new DexEntry(bad, "Broken", 1, 1, 1, "unknown", List.of()));
        for (int i = 0; i < 5; i++) dex.put(new DexEntry(UUID.randomUUID(), "Player" + i, 1, 1, 1, "unknown", List.of()));
        dex.setSkinFetchPreferences(dex.skinFetchPreferences().withAutomatic(true, true));
        var badCalls = new AtomicInteger();
        var goodCalls = new AtomicInteger();
        var queue = new SkinFetchQueue(dex, new SkinDisk(dex), id -> {
            if (id.equals(bad)) {
                badCalls.incrementAndGet();
                throw new IOException("Unexpected skin dimensions");
            }
            goodCalls.incrementAndGet();
            return null;
        }, Duration.ofMillis(1), Duration.ZERO, Duration.ZERO, System::currentTimeMillis);
        try {
            queue.start();
            waitFor(() -> queue.progress().state() == SkinFetchQueue.State.DONE);
            int attempts = badCalls.get();
            check(goodCalls.get() == 5 && attempts >= 1 && attempts <= 8 && queue.progress().done() == 6,
                    "One broken profile cannot keep the queue running");
            queue.pollAutomatic();
            waitFor(() -> queue.progress().state() == SkinFetchQueue.State.DONE);
            try { Thread.sleep(50); } catch (InterruptedException ex) { throw new AssertionError(ex); }
            check(badCalls.get() == attempts, "Automatic fetching skips a profile that already failed");
        } finally { queue.shutdown(); }
    }

    private static void automaticTests(Path root, UUID id, DexEntry entry) {
        var path = root.resolve("automatic.json");
        var dex = DexStore.load(path);
        var defaults = dex.skinFetchPreferences();
        check(!defaults.automatic() && defaults.needsConsent(), "Old and new profiles start disabled without consent");
        check(!defaults.withAutomatic(true, false).automatic(), "Automatic network use requires consent");
        dex.put(entry);
        var disk = new SkinDisk(dex);
        var now = new AtomicLong(Duration.ofDays(10).toMillis());
        var calls = new AtomicInteger();
        var queue = new SkinFetchQueue(dex, disk, player -> {
            calls.incrementAndGet();
            return null;
        }, Duration.ofMillis(5), Duration.ZERO, Duration.ZERO, now::get);
        try {
            for (int i = 0; i < 20; i++) queue.pollAutomatic();
            check(calls.get() == 0 && queue.progress().state() == SkinFetchQueue.State.IDLE,
                    "World polling makes no requests while disabled");
            dex.setSkinFetchPreferences(defaults.withAutomatic(true, true));
            queue.automaticChanged(true);
            queue.pollAutomatic();
            waitFor(() -> queue.progress().state() == SkinFetchQueue.State.DONE);
            check(calls.get() == 1 && Long.valueOf(now.get()).equals(dex.skinUnavailableAt(id)), "404 records the attempt date");
            for (int i = 0; i < 15; i++) queue.pollAutomatic();
            queue.start();
            waitFor(() -> calls.get() == 2 && queue.progress().state() == SkinFetchQueue.State.DONE);
            check(calls.get() == 2, "Manual action bypasses the unavailable window");
            now.addAndGet(Duration.ofDays(7).toMillis());
            queue.pollAutomatic();
            waitFor(() -> calls.get() == 3 && queue.progress().state() == SkinFetchQueue.State.DONE);
            UUID later = UUID.randomUUID();
            dex.put(new DexEntry(later, "Later", 1, 1, 1, "unknown", List.of()));
            queue.pollAutomatic();
            waitFor(() -> calls.get() == 4 && queue.progress().state() == SkinFetchQueue.State.DONE);
            check(dex.save() && DexStore.load(path).skinFetchPreferences().automatic(), "Consent and preference round-trip");
            check(dex.skinUnavailableAt(later).equals(DexStore.load(path).skinUnavailableAt(later)), "Unavailable date persists");
        } finally { queue.shutdown(); }

        now.addAndGet(Duration.ofDays(8).toMillis());
        var entered = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var automatic = new SkinFetchQueue(dex, disk, player -> {
            entered.countDown();
            try { Thread.sleep(5000); }
            catch (InterruptedException cancel) { interrupted.countDown(); throw cancel; }
            return null;
        }, Duration.ofMillis(5), Duration.ofSeconds(1), Duration.ZERO, now::get);
        try {
            automatic.pollAutomatic();
            check(entered.await(3, TimeUnit.SECONDS), "Automatic work started");
            dex.setSkinFetchPreferences(dex.skinFetchPreferences().withAutomatic(false, false));
            automatic.automaticChanged(false);
            check(interrupted.await(3, TimeUnit.SECONDS) && automatic.progress().state() == SkinFetchQueue.State.CANCELLED,
                    "Toggle-off stops queued and in-flight automatic work");
            check(!dex.skinFetchPreferences().needsConsent(), "Turning off retains the disclosure acknowledgment");
        } catch (InterruptedException exception) { throw new AssertionError(exception); }
        finally { automatic.shutdown(); }

        var attempts = new AtomicInteger();
        var permanent = new SkinFetchQueue(dex, disk, player -> {
            attempts.incrementAndGet();
            throw new SkinFetchQueue.PermanentFailure(403);
        }, Duration.ofMillis(5), Duration.ofSeconds(1), Duration.ZERO, now::get);
        try {
            permanent.start();
            waitFor(() -> permanent.progress().state() == SkinFetchQueue.State.FAILED);
            var status = permanent.progress();
            permanent.pollAutomatic();
            check(attempts.get() == 1 && permanent.progress().equals(status), "One stable status for a terminal manual failure");
        } finally { permanent.shutdown(); }
    }

    private static void waitFor(BooleanSupplier condition) {
        long timeout = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (!condition.getAsBoolean() && System.nanoTime() < timeout) {
            try { Thread.sleep(2); } catch (InterruptedException ex) { throw new AssertionError(ex); }
        }
        check(condition.getAsBoolean(), "Queue timed out");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
