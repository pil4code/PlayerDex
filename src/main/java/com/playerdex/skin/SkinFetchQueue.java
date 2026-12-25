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
import java.util.function.LongSupplier;

public final class SkinFetchQueue {
    static final int INITIAL_CONCURRENCY = 2;
    private static final long MAX_BACKOFF = Duration.ofMinutes(5).toNanos();
    private static final long UNAVAILABLE_RETRY = Duration.ofDays(7).toMillis();
    // One broken profile must not hold up the queue. Allow more attempts while the service itself may be down.
    private static final int ATTEMPTS_WHEN_ONLINE = 4;
    private static final int ATTEMPTS_WHEN_UNKNOWN = 8;
    private final java.util.Set<UUID> givenUp = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final DexStore dex;
    private final SkinDisk disk;
    private final Service service;
    private final long baseDelay, sendInterval, scanInterval;
    private final LongSupplier clock;
    private final java.util.concurrent.ScheduledExecutorService control = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("PlayerDex skin queue").factory());
    private final java.util.concurrent.ExecutorService workers = Executors.newFixedThreadPool(INITIAL_CONCURRENCY,
            Thread.ofPlatform().daemon().name("PlayerDex skin lookup ", 0).factory());
    private volatile Session active;
    private volatile Progress progress = new Progress(0, 0, 0, State.IDLE, 0);
    private long resumeAt = System.nanoTime();
    private long nextScan = resumeAt;
    private boolean stopped, automaticPaused;

    public SkinFetchQueue(DexStore dex, SkinDisk disk) {
        this(dex, disk, new MojangSkinService(), Duration.ofSeconds(5), Duration.ofMillis(800),
                Duration.ofSeconds(20), System::currentTimeMillis);
    }

    SkinFetchQueue(DexStore dex, SkinDisk disk, Service service, Duration baseDelay,
                   Duration sendInterval, Duration scanInterval, LongSupplier clock) {
        this.dex = dex;
        this.disk = disk;
        this.service = service;
        this.baseDelay = baseDelay.toNanos();
        this.sendInterval = sendInterval.toNanos();
        this.scanInterval = scanInterval.toNanos();
        this.clock = clock;
    }

    public Progress progress() { return progress; }

    public synchronized void start() {
        if (stopped || active != null && !active.automatic) return;
        if (active != null) stop(State.CANCELLED);
        givenUp.clear();
        start(false);
    }

    /** Called by the client only after a world has settled. No tasks are queued while disabled. */
    public synchronized void pollAutomatic() {
        if (!stopped && active == null && !automaticPaused && dex.skinFetchPreferences().automatic()
                && System.nanoTime() - nextScan >= 0) start(true);
    }

    public synchronized void automaticChanged(boolean enabled) {
        automaticPaused = false;
        nextScan = System.nanoTime();
        if (!enabled && active != null && active.automatic) stop(State.CANCELLED);
    }

    public synchronized void cancel() {
        automaticPaused = true;
        stop(State.CANCELLED);
    }

    private void start(boolean automatic) {
        var session = new Session(automatic);
        active = session;
        if (!automatic) publish(session, State.SCANNING);
        session.wake = control.schedule(() -> scan(session), 0, TimeUnit.NANOSECONDS);
    }

    private void stop(State state) {
        var session = active;
        if (session == null) return;
        active = null;
        if (session.wake != null) session.wake.cancel(false);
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
        long now = clock.getAsLong();
        for (var entry : dex.entries()) {
            if (active != session) return;
            if (session.automatic && givenUp.contains(entry.uuid())) continue;
            var unavailable = dex.skinUnavailableAt(entry.uuid());
            if (session.automatic && unavailable != null && now - unavailable < UNAVAILABLE_RETRY) continue;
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
            nextScan = System.nanoTime() + scanInterval;
            if (session.done > 0) LocalFiles.submit(dex::save);
            if (!session.automatic || session.total > 0) publish(session, State.DONE);
            return;
        }
        long now = System.nanoTime();
        long backoff = resumeAt - now;
        if (backoff > 0) {
            publish(session, State.BACKOFF);
            schedule(session, backoff);
            return;
        }
        publish(session, State.RUNNING);
        if (session.pending.isEmpty() || session.inFlight.size() >= session.parallelism) return;
        long pacing = session.nextSend - now;
        if (pacing > 0) {
            schedule(session, pacing);
            return;
        }
        var work = session.pending.removeFirst();
        session.inFlight.put(work.id(), workers.submit(() -> lookup(session, work)));
        session.nextSend = now + sendInterval;
        if (!session.pending.isEmpty() && session.inFlight.size() < session.parallelism) schedule(session, sendInterval);
    }

    private void schedule(Session session, long delay) {
        if (session.wake != null) session.wake.cancel(false);
        session.wake = control.schedule(() -> dispatch(session), Math.max(0, delay), TimeUnit.NANOSECONDS);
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
                    if (disk.save(id, work.epoch(), fetched.hash(), clock.getAsLong(), fetched.pixels(),
                            true, () -> active == session)) {
                        // The regular autosave stores this. Writing the whole Book per skin is wasteful.
                        dex.updateSkinAvailability(id, work.epoch(), null);
                    }
                    return null;
                }).get();
            }
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            if (active != session) return;
            problem = cancelled;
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
            session.answered = true;
            session.parallelism = Math.min(INITIAL_CONCURRENCY, session.parallelism + 1);
            if (unavailable) {
                session.unavailable++;
                dex.updateSkinAvailability(work.id(), work.epoch(), clock.getAsLong());
            }
        } else if (failure instanceof PermanentFailure && !session.automatic) {
            stop(State.FAILED);
            return;
        } else if (!(failure instanceof RateLimited)
                && work.attempts() + 1 >= (session.answered ? ATTEMPTS_WHEN_ONLINE : ATTEMPTS_WHEN_UNKNOWN)) {
            givenUp.add(work.id());
            session.done++;
            session.unavailable++;
        } else {
            int retries = Math.min(64, work.attempts() + 1);
            session.parallelism = Math.max(1, session.parallelism / 2);
            long wait = Math.min(MAX_BACKOFF, baseDelay * (1L << Math.min(retries - 1, 8)));
            if (failure instanceof PermanentFailure) wait = MAX_BACKOFF;
            if (failure instanceof RateLimited limited && !limited.retryAfter.isZero()) wait = limited.retryAfter.toNanos();
            resumeAt = Math.max(resumeAt, System.nanoTime() + wait);
            // Keep the failed UUID in the queue without blocking other queued profiles indefinitely.
            session.pending.addLast(new Work(work.id(), work.epoch(), retries));
        }
        dispatch(session);
    }

    private void publish(Session session, State state) {
        double seconds = Math.max(1, (System.nanoTime() - session.started) / 1e9);
        progress = new Progress(session.done, session.total, session.unavailable, state,
                state == State.BACKOFF ? resumeAt : 0L);
    }

    private record Work(UUID id, long epoch, int attempts) {}
    private static final class Session {
        final ArrayDeque<Work> pending = new ArrayDeque<>();
        final HashMap<UUID, Future<?>> inFlight = new HashMap<>();
        final long started = System.nanoTime();
        final boolean automatic;
        ScheduledFuture<?> wake;
        long nextSend = started;
        int parallelism = INITIAL_CONCURRENCY;
        int total, done, unavailable;
        boolean answered;

        Session(boolean automatic) { this.automatic = automatic; }
    }

    public enum State { IDLE, SCANNING, RUNNING, BACKOFF, DONE, CANCELLED, FAILED }
    public record Progress(int done, int total, int unavailable, State state, long retryAt) {
        public boolean running() { return state == State.RUNNING || state == State.SCANNING || state == State.BACKOFF; }
        public long retrySeconds() { return Math.ceilDiv(Math.max(0, retryAt - System.nanoTime()), 1_000_000_000L); }
    }
    public record Fetched(String hash, SkinDisk.Pixels pixels) {}
    @FunctionalInterface public interface Service { Fetched lookup(UUID id) throws Exception; }

    public static final class RateLimited extends IOException {
        final Duration retryAfter;
        public RateLimited(Duration retryAfter) { this.retryAfter = retryAfter; }
        public Duration retryAfter() { return retryAfter; }
    }

    static final class PermanentFailure extends IOException {
        PermanentFailure(int status) { super("Mojang refused the skin lookup (HTTP " + status + ")"); }
    }
}
