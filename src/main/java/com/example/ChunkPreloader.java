package com.example.threadedchunks;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pre-generates chunks just beyond the render distance.
 * Standing/walking: 2 chunks around. Sprinting on ground: 1 chunk ahead.
 * Flying/spectator: 2 chunks ahead. Fast spectator flight: 3 chunks ahead.
 */
public final class ChunkPreloader {
    private static final int SAMPLE_TICKS = 10;
    private static final int CHUNKS_PER_TICK = 8;
    private static final double FAST_SPECTATOR = 12.0; // blocks per sample (24 blocks/s)

    private static final Map<UUID, State> STATES = new HashMap<>();

    private static final class State {
        RegistryKey<World> dimension;
        Vec3d lastPos;
        int age;
        final ArrayDeque<ChunkPos> queue = new ArrayDeque<>();
    }

    private ChunkPreloader() {}

    public static void forget(UUID id) {
        STATES.remove(id);
    }

    public static void tick(MinecraftServer server) {
        int viewDistance = server.getPlayerManager().getViewDistance();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ServerWorld world = player.getServerWorld();
            State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());

            if (!world.getRegistryKey().equals(state.dimension)) {
                state.dimension = world.getRegistryKey();
                state.lastPos = player.getPos();
                state.queue.clear();
            }

            if (++state.age >= SAMPLE_TICKS) {
                state.age = 0;
                Vec3d now = player.getPos();
                double dx = now.x - state.lastPos.x;
                double dz = now.z - state.lastPos.z;
                state.lastPos = now;
                if (state.queue.isEmpty()) {
                    plan(state, player, viewDistance, dx, dz);
                }
            }

            for (int i = 0; i < CHUNKS_PER_TICK && !state.queue.isEmpty(); i++) {
                ChunkPos pos = state.queue.poll();
                world.getChunkManager().addTicket(ChunkTicketType.PORTAL, pos, 1,
                        new BlockPos(pos.getStartX(), 0, pos.getStartZ()));
            }
        }
    }

    private static void plan(State state, ServerPlayerEntity player, int vd,
                             double dx, double dz) {
        double moved = Math.sqrt(dx * dx + dz * dz);
        boolean flying = player.getAbilities().flying || player.isFallFlying();

        int rings = 2;
        boolean directional = moved > 1.0;

        if (player.isSpectator()) {
            if (moved >= FAST_SPECTATOR) rings = 3;
        } else if (!flying) {
            if (player.isSprinting() && directional) rings = 1;
            else directional = false;
        }

        ChunkPos center = player.getChunkPos();

        if (!directional) {
            int outer = vd + rings;
            for (int x = -outer; x <= outer; x++) {
                for (int z = -outer; z <= outer; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) > vd) {
                        state.queue.add(new ChunkPos(center.x + x, center.z + z));
                    }
                }
            }
            return;
        }

        double nx = dx / moved;
        double nz = dz / moved;
        int halfWidth = Math.min(vd, 8);

        for (int ring = 1; ring <= rings; ring++) {
            double ahead = (vd + ring) * 16.0;
            for (int k = -halfWidth; k <= halfWidth; k++) {
                double x = player.getX() + nx * ahead - nz * k * 16.0;
                double z = player.getZ() + nz * ahead + nx * k * 16.0;
                state.queue.add(new ChunkPos(MathHelper.floor(x) >> 4, MathHelper.floor(z) >> 4));
            }
        }
    }
}
