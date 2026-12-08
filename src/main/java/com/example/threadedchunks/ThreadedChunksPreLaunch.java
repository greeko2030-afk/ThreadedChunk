package com.example.threadedchunks;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Minecraft already generates/loads chunks on a background worker pool
 * (Util.getMainWorkerExecutor). Its size is read ONCE from the
 * "max.bg.threads" system property, defaulting to (cores - 1).
 * We set it here, before Minecraft's classes load, to use ALL cores.
 *
 * Override with the JVM arg: -Dmax.bg.threads=N
 */
public class ThreadedChunksPreLaunch implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        if (System.getProperty("max.bg.threads") != null) return; // user choice wins
        int cores = Runtime.getRuntime().availableProcessors();
        int threads = Math.max(1, Math.min(255, cores));
        System.setProperty("max.bg.threads", Integer.toString(threads));
    }
}
