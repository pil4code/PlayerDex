package com.playerdex.data;

import java.util.concurrent.*;

public final class LocalFiles {
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "PlayerDex local files");
        thread.setDaemon(true);
        return thread;
    });
    private LocalFiles() {}
    public static <T> CompletableFuture<T> submit(Callable<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            try { return work.call(); }
            catch (Exception failure) { throw new CompletionException(failure); }
        }, WRITER);
    }
}
