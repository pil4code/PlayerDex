package com.playerdex.editor;

import com.playerdex.data.RarityList;
import com.playerdex.skin.SkinDisk;
import com.playerdex.skin.SkinFetchQueue;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class EditorLookup implements AutoCloseable {
    private static final long CACHE_AGE = Duration.ofDays(7).toMillis();
    private final RarityList list;
    private final Service service;
    private final long spacingMillis;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("PlayerDex profile editor").factory());
    private Future<?> task;
    private CompletableFuture<Result> response;
    private long requestedAt = System.currentTimeMillis() - 1000;
    private long retryAfter;
    private volatile boolean closed;

    public EditorLookup(RarityList list) { this(list, new EditorNameService(list), 1200); }

    EditorLookup(RarityList list, Service service, long spacingMillis) {
        this.list = list;
        this.service = service;
        this.spacingMillis = spacingMillis;
    }

    public synchronized CompletableFuture<Result> lookup(String name, boolean needsSkin) {
        if (!list.editable() || closed) return done(State.DISABLED);
        if (!RarityList.validName(name)) return done(State.INVALID_NAME);
        var cached = list.cached(name);
        long now = System.currentTimeMillis();
        if (busy()) return done(State.BUSY);
        if (cached != null && now - cached.lastChecked() < CACHE_AGE && !needsSkin) {
            return CompletableFuture.completedFuture(new Result(State.FOUND, cached, null, 0, 0));
        }
        if (now < retryAfter) return CompletableFuture.completedFuture(rateLimit(now));
        if (now - requestedAt < 500) return done(State.BUSY);
        requestedAt = now;
        return submit(() -> {
            var result = cached != null && now - cached.lastChecked() < CACHE_AGE ? cached : service.name(name);
            if (result == null) return Result.of(State.NOT_FOUND);
            if (Thread.currentThread().isInterrupted()) return Result.of(State.CANCELLED);
            if (result != cached) list.cache(result);
            SkinDisk.Pixels pixels = null;
            if (needsSkin && list.editable() && !closed) {
                try {
                    var image = service.skin(result.uuid());
                    if (image != null) pixels = image.pixels();
                } catch (SkinFetchQueue.RateLimited retry) {
                    defer(retry);
                } catch (InterruptedException interrupted) {
                    throw interrupted;
                } catch (Exception fallback) {
                    // A profile is still editable when its portrait is unavailable.
                }
            }
            return new Result(State.FOUND, result, pixels, 0, 0);
        });
    }

    public synchronized CompletableFuture<Result> resolve(List<UUID> ids) {
        if (!list.editable() || closed) return done(State.DISABLED);
        if (busy()) return done(State.BUSY);
        long now = System.currentTimeMillis();
        if (now < retryAfter) return CompletableFuture.completedFuture(rateLimit(now));
        return submit(() -> {
            int names = 0;
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0 && spacingMillis != 0) Thread.sleep(spacingMillis);
                if (!list.editable() || closed || Thread.currentThread().isInterrupted()) return Result.of(State.CANCELLED);
                var id = ids.get(i);
                var local = list.cached(id);
                String name = local == null ? service.uuid(id) : local.name();
                if (RarityList.validName(name)) { list.lockName(id, name); names++; }
            }
            return new Result(State.RESOLVED, null, null, 0, names);
        });
    }

    private CompletableFuture<Result> submit(java.util.concurrent.Callable<Result> work) {
        var future = new CompletableFuture<Result>();
        response = future;
        task = worker.submit(() -> {
            try {
                future.complete(!closed && list.editable() ? work.call() : Result.of(State.DISABLED));
            } catch (SkinFetchQueue.RateLimited limited) {
                defer(limited);
                future.complete(rateLimit(System.currentTimeMillis()));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                future.complete(Result.of(State.CANCELLED));
            } catch (Exception failure) {
                future.complete(Result.of(State.OFFLINE));
            }
        });
        return future;
    }

    private synchronized void defer(SkinFetchQueue.RateLimited limited) {
        long delay = limited.retryAfter().isZero() ? 30_000 : limited.retryAfter().toMillis();
        retryAfter = System.currentTimeMillis() + Math.clamp(delay, 1000, Duration.ofDays(1).toMillis());
    }

    private synchronized Result rateLimit(long now) {
        return new Result(State.RATE_LIMIT, null, null, Math.ceilDiv(Math.max(0, retryAfter - now), 1000), 0);
    }

    public synchronized boolean busy() { return response != null && !response.isDone(); }

    public synchronized void cancel() {
        if (task != null) task.cancel(true);
        if (response != null) response.complete(Result.of(State.CANCELLED));
    }

    @Override public synchronized void close() {
        closed = true;
        cancel();
        worker.shutdownNow();
        service.close();
    }

    private static CompletableFuture<Result> done(State state) { return CompletableFuture.completedFuture(Result.of(state)); }

    public enum State { FOUND, NOT_FOUND, INVALID_NAME, RATE_LIMIT, OFFLINE, BUSY, DISABLED, CANCELLED, RESOLVED }
    public record Result(State state, RarityList.Profile profile, SkinDisk.Pixels portrait, long waitSeconds, int count) {
        static Result of(State state) { return new Result(state, null, null, 0, 0); }
    }

    interface Service extends AutoCloseable {
        RarityList.Profile name(String name) throws Exception;
        String uuid(UUID id) throws Exception;
        SkinFetchQueue.Fetched skin(UUID id) throws Exception;
        default void close() {}
    }
}
