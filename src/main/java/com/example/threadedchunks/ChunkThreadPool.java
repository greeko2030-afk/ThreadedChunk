package com.example.threadedchunks;

import net.minecraft.server.MinecraftServer;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Background worker pool.
 * Rule: heavy work (disk I/O, terrain math) runs on workers.
 * World changes ALWAYS happen on the main server thread.
 */
public final class ChunkThreadPool {
    private static ExecutorService executor;

    private ChunkThreadPool() {}

    public static synchronized void start() {
        if (executor != null) return;

        int cores = Runtime.getRuntime().availableProcessors();
        int threads = Math.max(1, cores - 1); // leave one core for the main thread
        AtomicInteger id = new AtomicInteger();

        executor = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "ThreadedChunks-Worker-" + id.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        ThreadedChunksMod.LOGGER.info("Chunk pool started: {} worker threads ({} cores)", threads, cores);
    }

    public static synchronized void stop() {
        if (executor == null) return;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        executor = null;
    }

    /**
     * Run {@code work} on a worker thread, then hand the result to
     * {@code onMainThread} on the server thread.
     * Do NOT touch the world inside {@code work}.
     */
    public static <T> void submit(MinecraftServer server, Supplier<T> work, Consumer<T> onMainThread) {
        ExecutorService ex = executor;
        if (ex == null) {
            onMainThread.accept(work.get()); // fallback: no pool, run inline
            return;
        }
        CompletableFuture
                .supplyAsync(work, ex)
                .thenAccept(result -> server.execute(() -> onMainThread.accept(result)))
                .exceptionally(err -> {
                    ThreadedChunksMod.LOGGER.error("Chunk task failed", err);
                    return null;
                });
    }
}
