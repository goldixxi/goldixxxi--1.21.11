package com.pvpvisuals;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Locator {
    public record Entry(String category, int color, BlockPos pos, int dist) {}

    public static final List<Entry> FOUND = new ArrayList<>();
    private static long lastScanMs = 0;

    private Locator() {}

    public static void tick(MinecraftClient mc) {
        if (!Config.LOCATOR.enabled) {
            if (!FOUND.isEmpty()) FOUND.clear();
            return;
        }
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null) {
            FOUND.clear();
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastScanMs < 1200) return;
        lastScanMs = now;

        List<Entry> results = new ArrayList<>();
        ChunkPos center = p.getChunkPos();
        int radius = Math.min(10, mc.options.getClampedViewDistance());
        int filter = Config.LOCATOR_FILTER.index; // 0=All, 1=Spawners, 2=Villages, 3=Portals, 4=Loot

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                WorldChunk chunk = w.getChunkManager().getWorldChunk(center.x + dx, center.z + dz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockEntityType<?> type = be.getType();
                    String cat = null;
                    int col = 0xFFFFFFFF;

                    if (type == BlockEntityType.MOB_SPAWNER) {
                        if (filter == 0 || filter == 1) { cat = "Spawner"; col = 0xFFFF5555; }
                    } else if (type == BlockEntityType.TRIAL_SPAWNER) {
                        if (filter == 0 || filter == 1) { cat = "Trial"; col = 0xFFFF8833; }
                    } else if (type == BlockEntityType.BELL) {
                        if (filter == 0 || filter == 2) { cat = "Village"; col = 0xFF55FF55; }
                    } else if (type == BlockEntityType.END_PORTAL || type == BlockEntityType.END_GATEWAY) {
                        if (filter == 0 || filter == 3) { cat = "Portal"; col = 0xFFAA55FF; }
                    } else if (type == BlockEntityType.BEACON || type == BlockEntityType.CONDUIT) {
                        if (filter == 0 || filter == 4) { cat = "Beacon"; col = 0xFF55FFFF; }
                    } else if (type == BlockEntityType.SHULKER_BOX || type == BlockEntityType.ENDER_CHEST) {
                        if (filter == 4) { cat = "Loot"; col = 0xFFFFCC33; }
                    }

                    if (cat != null) {
                        BlockPos bp = be.getPos();
                        int dist = (int) Math.round(Math.sqrt(p.squaredDistanceTo(bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5)));
                        results.add(new Entry(cat, col, bp, dist));
                    }
                }
            }
        }

        results.sort(Comparator.comparingInt(Entry::dist));
        FOUND.clear();
        int limit = Math.min(results.size(), 6);
        for (int i = 0; i < limit; i++) {
            FOUND.add(results.get(i));
        }
    }
}
