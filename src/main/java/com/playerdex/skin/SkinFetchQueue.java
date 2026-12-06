package com.playerdex.skin;

import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class SkinFetchQueue {
    static final int INITIAL_CONCURRENCY = 4;
    static final int MAX_CONCURRENCY = 6;
    private static final int FAILURE_LIMIT = 4;
    private final DexStore dex;
    private final SkinDisk disk;
    private final Service service;
    private final long baseDelay;
    private final java.util.concurrent.ScheduledExecutorService control = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("PlayerDex skin queue").factory());
    private final java.util.concurrent.ExecutorService workers = Executors.newFixedThreadPool(MAX_CONCURRENCY,
            Thread.ofPlatform().daemon().name("PlayerDex skin lookup ", 0).factory());
    private volatile Session active;
    private volatile Progress progress = new Progress(0, 0, 0, 0, State.IDLE);
    private long retryAfter = System.nanoTime();
    private boolean stopped;

    public SkinFetchQueue(DexStore dex, SkinDisk disk) {
        this(dex, disk, new MojangSkinService(), Duration.ofSeconds(1));
    }

    SkinFetchQueue(DexStore dex, SkinDisk disk, Service service, Duration baseDelay) {
        this.dex = dex;
        this.disk = disk;
        this.service = service;
        this.baseDelay = baseDelay.toNanos();
    }

    public Progress progress() { return progress; }

    // Called only by the fetch button. Reopening it observes the same session.
    public synchronized void start() {
        if (active != null || stopped || System.nanoTime() - retryAfter < 0) return;
        var session = new Session();
        active = session;
        publish(session, State.SCANNING);
        session.wake = control.schedule(() -> scan(session), 0, TimeUnit.NANOSECONDS);
    }

    public synchronized void cancel() { stop(State.CANCELLED); }

    private void stop(State state) {
        var session = active;
        if (session == null) return;
        active = null;
        if (session.wake != null) session.wake.cancel(true);
        session.inFlight.values().forEach(task -> task.cancel(true));
        publish(session, state);
    }

    public synchronized void shutdown() {
        stopped = true;
        stop(State.CANCELLED);
        control.shutdownNow();
        workers.shutdownNow();
        if (service instanceof MojangSkinService mojang) mojang.shutdown();
    }

    private void scan(Session session) {
        var missing = new ArrayDeque<Work>();
        long epoch = dex.skinDeletionRevision();
        for (var entry : dex.entries()) {
            if (active != session) return;
            if (!disk.available(entry.uuid())) missing.add(new Work(entry.uuid(), epoch, 0));
        }
        synchronized (this) {
            if (active != session) return;
            session.pending.addAll(missing);
            session.total = missing.size();
            dispatch(session);
        }
    }

    private synchronized void dispatch(Session session) {
        if (active != session) return;
        if (session.pending.isEmpty() && session.inFlight.isEmpty()) {
            active = null;
            publish(session, State.DONE);
            return;
        }
        long delay = session.resumeAt - System.nanoTime();
        if (delay > 0) {
            publish(session, State.BACKOFF);
            if (session.wake != null) session.wake.cancel(false);
            session.wake = control.schedule(() -> dispatch(session), delay, TimeUnit.NANOSECONDS);
            return;
        }
        while (!session.pending.isEmpty() && session.inFlight.size() < session.parallelism) {
            var work = session.pending.removeFirst();
            session.inFlight.put(work.id(), workers.submit(() -> lookup(session, work)));
        }
        publish(session, State.RUNNING);
    }

    private void lookup(Session session, Work work) {
        Exception problem = null;
        boolean unavailable = false;
        try {
            UUID id = work.id();
            if (active != session) return;
            if (dex.get(id) != null && dex.skinDeletionRevision() == work.epoch() && !disk.available(id)) {
                var fetched = service.lookup(id);
                unavailable = fetched == null;
                if (active != session) return;
                if (fetched != null) LocalFiles.submit(() -> {
                    if (disk.save(id, work.epoch(), fetched.hash(), System.currentTimeMillis(), fetched.pixels(),
                            true, () -> active == session)) dex.save();
                    return null;
                }).get();
            }
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception failure) {
            problem = failure;
        }
        complete(session, work, problem, unavailable);
    }

    private synchronized void complete(Session session, Work work, Exception failure, boolean unavailable) {
        if (active != session) return;
        session.inFlight.remove(work.id());
        if (failure == null) {
            session.done++;
            if (unavailable) session.unavailable++;
        } else {
            int retries = work.attempts() + 1;
            session.parallelism = Math.max(1, session.parallelism / 2);
            long wait = baseDelay * (1L << Math.min(retries - 1, 5));
            if (failure instanceof RateLimited limited) wait = Math.max(wait, limited.retryAfter.toNanos());
            session.resumeAt = Math.max(session.resumeAt, System.nanoTime() + wait);
            if (retries >= FAILURE_LIMIT) {
                retryAfter = session.resumeAt;
                stop(State.PAUSED);
                return;
            }
            session.pending.addFirst(new Work(work.id(), work.epoch(), retries));
        }
        dispatch(session);
    }

    private void publish(Session session, State state) {
        double seconds = Math.max(1, (System.nanoTime() - session.started) / 1e9);
        progress = new Progress(session.done, session.total, session.done / seconds, session.unavailable, state);
    }

    private record Work(UUID id, long epoch, int attempts) {}
    private static final class Session {
        final ArrayDeque<Work> pending = new ArrayDeque<>();
        final HashMap<UUID, Future<?>> inFlight = new HashMap<>();
        final long started = System.nanoTime();
        ScheduledFuture<?> wake;
        long resumeAt = started;
        int parallelism = INITIAL_CONCURRENCY;
        int total;
        int done;
        int unavailable;
    }

    public enum State { IDLE, SCANNING, RUNNING, BACKOFF, DONE, CANCELLED, PAUSED }
    public record Progress(int done, int total, double speed, int unavailable, State state) {
        public boolean running() { return state == State.RUNNING || state == State.SCANNING || state == State.BACKOFF; }
    }
    public record Fetched(String hash, SkinDisk.Pixels pixels) {}
    @FunctionalInterface public interface Service { Fetched lookup(UUID id) throws Exception; }
    public static final class RateLimited extends IOException {
        final Duration retryAfter;
        public RateLimited(Duration retryAfter) { this.retryAfter = retryAfter; }
    }
}
