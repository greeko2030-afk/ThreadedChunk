package com.example.threadedchunks;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ThreadedChunksMod implements ModInitializer {
    public static final String MOD_ID = "threadedchunks";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(ChunkPreloader::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                ChunkPreloader.forget(handler.getPlayer().getUuid()));
        LOGGER.info("Threaded Chunks loaded (bg worker threads: {}).",
                System.getProperty("max.bg.threads", "vanilla default"));
    }
}
