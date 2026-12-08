package com.example.threadedchunks;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Look-ahead chunk preloading.
 * Once per second we measure how far each player moved. If they are moving
 * fast (running, boat, elytra, minecart...) we ask the server to load the
 * chunks in front of them, beyond their view distance. Vanilla then
 * generates/loads those chunks on the background worker pool (all cores),
 * so they are ready before the player arrives.
 *
 * The world is only touched from the main server thread (tick event).
 */
public final class ChunkPreloader {
    private static final int INTERVAL_TICKS = 20;   // sample once per second
    private static final double MIN_MOVE = 4.0;     // blocks per sample to count as "moving"
    private static final double TELEPORT_DIST = 100.0; // bigger jump = teleport, ignore
    private static final int RINGS = 3;             // chunk rows loaded beyond view distance
    private static final int MAX_PER_RUN = 12;      // tickets added per player per sample

    private record Sample(RegistryKey<World> dimension, Vec3d pos) {}

    private static final Map<UUID, Sample> LAST = new HashMap<>();
    private static int counter = 0;

    private ChunkPreloader() {}

    public static void forget(UUID id) {
        LAST.remove(id);
    }

    public static void tick(MinecraftServer server) {
        if (++counter < INTERVAL_TICKS) return;
        counter = 0;

        int viewDistance = server.getPlayerManager().getViewDistance();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ServerWorld world = player.getServerWorld();
            Vec3d now = player.getPos();
            Sample prev = LAST.put(player.getUuid(), new Sample(world.getRegistryKey(), now));

            if (prev == null || !prev.dimension().equals(world.getRegistryKey())) continue;

            double dx = now.x - prev.pos().x;
            double dz = now.z - prev.pos().z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < MIN_MOVE || dist > TELEPORT_DIST) continue;

            double ndx = dx / dist;
            double ndz = dz / dist;
            preload(world, now, ndx, ndz, viewDistance);
        }
    }

    private static void preload(ServerWorld world, Vec3d from, double ndx, double ndz, int viewDistance) {
        ServerChunkManager manager = world.getChunkManager();
        int added = 0;

        for (int ring = 1; ring <= RINGS; ring++) {
            double ahead = (viewDistance + ring) * 16.0;
            for (int k = -1; k <= 1; k++) {
                double bx = from.x + ndx * ahead + (-ndz) * k * 16.0;
                double bz = from.z + ndz * ahead + ndx * k * 16.0;
                int cx = MathHelper.floor(bx) >> 4;
                int cz = MathHelper.floor(bz) >> 4;

                // Radius 1 ticket = chunk fully loaded. PORTAL type expires by itself
                // after 15 seconds, so nothing is saved into the world and nothing leaks.
                manager.addTicket(ChunkTicketType.PORTAL, new ChunkPos(cx, cz), 1,
                        new BlockPos(cx << 4, 0, cz << 4));

                if (++added >= MAX_PER_RUN) return;
            }
        }
    }
}
