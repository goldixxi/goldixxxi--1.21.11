package com.pvpvisuals;

import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.world.World;

import java.util.Random;

public final class WorldVisuals {
    private static final Random RND = new Random();

    private WorldVisuals() {}

    public static void init() {
        // Custom 3D world rendering (WorldRenderEvents / RenderLayer) was removed in 1.21.11.
        // Vanilla hit particles remain active via onHit().
    }

    public static void onHit(World world, Entity target) {
        if (!Config.HIT_EFFECT.enabled) return;
        double x = target.getX(), y = target.getBodyY(0.5), z = target.getZ();
        int style = Config.HIT_STYLE.index;
        int v = style >= Shapes.NAMES.length ? (style - Shapes.NAMES.length) : 0;
        int count = Config.OPTIMIZATION.enabled ? 6 : 12;
        for (int i = 0; i < count; i++) {
            double dx = (world.random.nextDouble() - 0.5) * 0.7;
            double dy = (world.random.nextDouble() - 0.5) * 0.7;
            double dz = (world.random.nextDouble() - 0.5) * 0.7;
            switch (v) {
                case 0 -> world.addParticleClient(ParticleTypes.CRIT, x + dx, y + dy, z + dz, dx * 0.5, 0.25, dz * 0.5);
                case 1 -> world.addParticleClient(ParticleTypes.FLAME, x + dx, y + dy, z + dz, dx * 0.08, 0.08, dz * 0.08);
                case 2 -> world.addParticleClient(ParticleTypes.NOTE, x + dx, y + dy, z + dz, RND.nextDouble(), 0, 0);
                default -> world.addParticleClient(ParticleTypes.HEART, x + dx, y + dy, z + dz, 0, 0.08, 0);
            }
        }
    }
}
