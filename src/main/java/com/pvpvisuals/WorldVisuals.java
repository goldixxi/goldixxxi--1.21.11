package com.pvpvisuals;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

public final class WorldVisuals {
    private static final class Fx {
        double x, y, z, vx, vy, vz;
        long born;
        int shape, color;
        boolean rainbow, neon;
    }

    private static final class Sky {
        double x, y, z, vx, vz, bob;
        float phase, size;
    }

    private static final class JumpCircle {
        double x, y, z;
        long born;
        JumpCircle(double x, double y, double z, long born) {
            this.x = x; this.y = y; this.z = z; this.born = born;
        }
    }

    private static final List<Fx> FX = new ArrayList<>();
    private static final List<Sky> SKY = new ArrayList<>();
    private static final ArrayDeque<double[]> TRAIL = new ArrayDeque<>();
    private static final List<JumpCircle> CIRCLES = new ArrayList<>();
    private static final Random RND = new Random();
    private static final long LIFE = 900;
    private static final long CIRCLE_LIFE = 1200;
    private static long lastSkyMs;
    private static boolean wasOnGround = true;

    private WorldVisuals() {}

    public static void init() {
        WorldRenderEvents.AFTER_ENTITIES.register(WorldVisuals::render);
    }

    // ---------- Hit Effects (compact size) ----------
    public static void onHit(World world, Entity target) {
        if (!Config.HIT_EFFECT.enabled) return;
        int style = Config.HIT_STYLE.index;
        double x = target.getX(), y = target.getBodyY(0.5), z = target.getZ();
        if (style < Shapes.NAMES.length) {
            long now = System.currentTimeMillis();
            boolean rainbow = !Config.HIT_COLOR.useCustom && Config.HIT_COLOR.index >= Config.PALETTE.length - 1;
            int count = Math.max(1, Math.round(Config.OPTIMIZATION.enabled ? Config.hitCount * 0.5f : Config.hitCount));
            for (int i = 0; i < count; i++) {
                Fx f = new Fx();
                double a = RND.nextDouble() * Math.PI * 2;
                double sp = 0.55 + RND.nextDouble() * 0.85;
                f.x = x + Math.cos(a) * 0.18;
                f.y = y + (RND.nextDouble() - 0.3) * 0.45;
                f.z = z + Math.sin(a) * 0.18;
                f.vx = Math.cos(a) * sp;
                f.vz = Math.sin(a) * sp;
                f.vy = 0.5 + RND.nextDouble() * 0.85;
                f.born = now;
                f.shape = style;
                f.rainbow = rainbow;
                f.neon = Config.HIT_COLOR.neon;
                f.color = rainbow ? 0 : Config.color(Config.HIT_COLOR, now, 0f);
                FX.add(f);
            }
            while (FX.size() > 160) FX.remove(0);
        } else {
            int v = style - Shapes.NAMES.length;
            int count = Config.OPTIMIZATION.enabled ? 6 : 12;
            for (int i = 0; i < count; i++) {
                double dx = (world.random.nextDouble() - 0.5) * 0.7;
                double dy = (world.random.nextDouble() - 0.5) * 0.7;
                double dz = (world.random.nextDouble() - 0.5) * 0.7;
                switch (v) {
                    case 0 -> world.addParticle(ParticleTypes.CRIT, x + dx, y + dy, z + dz, dx * 0.5, 0.25, dz * 0.5);
                    case 1 -> world.addParticle(ParticleTypes.FLAME, x + dx, y + dy, z + dz, dx * 0.08, 0.08, dz * 0.08);
                    case 2 -> world.addParticle(ParticleTypes.NOTE, x + dx, y + dy, z + dz, RND.nextDouble(), 0, 0);
                    default -> world.addParticle(ParticleTypes.HEART, x + dx, y + dy, z + dz, 0, 0.08, 0);
                }
            }
        }
    }

    // ---------- Main World Render ----------
    private static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        VertexConsumerProvider vcp = ctx.consumers();
        MatrixStack ms = ctx.matrixStack();
        if (vcp == null || ms == null) return;

        Camera cam = ctx.camera();
        Vec3d cp = cam.getPos();
        float td = mc.getRenderTickCounter().getTickDelta(true);
        long now = System.currentTimeMillis();
        MatrixStack.Entry e = ms.peek();
        VertexConsumerProvider.Immediate imm = vcp instanceof VertexConsumerProvider.Immediate i ? i : null;

        // Track jump for JumpCircle
        if (Config.JUMP_CIRCLE.enabled) {
            boolean onGround = mc.player.isOnGround();
            if (wasOnGround && !onGround && mc.player.getVelocity().y > 0.05) {
                CIRCLES.add(new JumpCircle(mc.player.getX(), mc.player.getY() + 0.03, mc.player.getZ(), now));
                if (CIRCLES.size() > 16) CIRCLES.remove(0);
            }
            wasOnGround = onGround;
        } else {
            CIRCLES.clear();
        }

        // Update trail points once per frame
        if (Config.TRAIL.enabled) updateTrail(mc, td, now);
        else TRAIL.clear();

        // 1) Filled quads (Custom Sky, Block Overlay, China Hat fill, Trail fill, TargetESP glow, JumpCircle fill)
        boolean wantQuads = Config.CUSTOM_SKY.enabled || Config.BLOCK_OVERLAY.enabled
                || Config.CHINA_HAT.enabled || Config.TRAIL.enabled
                || Config.TARGET_ESP.enabled || !CIRCLES.isEmpty()
                || Config.SKY_FX.enabled || !FX.isEmpty();
        if (wantQuads) {
            VertexConsumer qv = vcp.getBuffer(RenderLayer.getLightning());
            if (Config.CUSTOM_SKY.enabled) dome(qv, e, mc, now);
            if (Config.BLOCK_OVERLAY.enabled) blockFill(qv, e, mc, cp, now);
            if (Config.CHINA_HAT.enabled) hatFill(qv, e, mc, cp, td, now);
            if (Config.TRAIL.enabled) trailFill(qv, e, cp, now);
            if (Config.TARGET_ESP.enabled) targetEspFill(qv, e, cam, cp, td, now);
            if (!CIRCLES.isEmpty()) jumpCirclesFill(qv, e, cp, now);
            if (Config.SKY_FX.enabled) skyOrbsFill(qv, e, cam, cp, now);
            if (!FX.isEmpty()) fxOrbsFill(qv, e, cam, cp, now);
            if (imm != null) imm.draw(RenderLayer.getLightning());
        }

        // 2) Lines
        VertexConsumer vc = vcp.getBuffer(RenderLayer.getLines());
        if (Config.CHINA_HAT.enabled) hatLines(vc, e, mc, cp, td, now);
        if (Config.BLOCK_OVERLAY.enabled) blockLines(vc, e, mc, cp, now);
        if (Config.PREDICTIONS.enabled) predictions(vc, e, mc, cp, td);
        if (Config.TRAIL.enabled) trailLines(vc, e, cp, now);
        if (Config.TARGET_ESP.enabled) targetEspLines(vc, e, cam, cp, td, now);
        if (!CIRCLES.isEmpty()) jumpCirclesLines(vc, e, cp, now);
        if (Config.SKY_FX.enabled) skyFx(vc, e, cam, mc, cp, now);
        if (!FX.isEmpty()) fx(vc, e, cam, cp, now);
        if (imm != null) imm.draw(RenderLayer.getLines());

        if (Config.SELF_NAMETAG.enabled && !mc.options.getPerspective().isFirstPerson()) {
            nametag(ms, vcp, cam, mc, cp, td);
        }
    }

    // ---------- Custom Sky (uses SKY_TINT color palette!) ----------
    private static void dome(VertexConsumer v, MatrixStack.Entry e, MinecraftClient mc, long now) {
        int rgb = Config.color(Config.SKY_TINT, now, 0f);
        int top = 0x70000000 | rgb;
        int hor = 0x40000000 | RenderUtil.lerpColor(rgb, 0xFFFFFF, 0.35f) & 0xFFFFFF;
        float R = Math.min(250f, mc.options.getClampedViewDistance() * 16f * 0.85f);
        int lat = 10, lon = 28;
        double a0 = -0.12, a1 = Math.PI / 2;
        for (int j = 0; j < lat; j++) {
            double la = a0 + (a1 - a0) * j / lat, lb = a0 + (a1 - a0) * (j + 1) / lat;
            int ca = RenderUtil.lerpColor(hor, top, (float) (la / a1));
            int cb = RenderUtil.lerpColor(hor, top, (float) (lb / a1));
            int col = RenderUtil.lerpColor(ca, cb, 0.5f);
            for (int i = 0; i < lon; i++) {
                double p = Math.PI * 2 * i / lon, q = Math.PI * 2 * (i + 1) / lon;
                float ax = (float) (R * Math.cos(la) * Math.cos(p)), ay = (float) (R * Math.sin(la)), az = (float) (R * Math.cos(la) * Math.sin(p));
                float bx = (float) (R * Math.cos(la) * Math.cos(q)), bz = (float) (R * Math.cos(la) * Math.sin(q));
                float cx = (float) (R * Math.cos(lb) * Math.cos(q)), cy = (float) (R * Math.sin(lb)), cz = (float) (R * Math.cos(lb) * Math.sin(q));
                float dx = (float) (R * Math.cos(lb) * Math.cos(p)), dz = (float) (R * Math.cos(lb) * Math.sin(p));
                RenderUtil.quad(v, e, ax, ay, az, bx, ay, bz, cx, cy, cz, dx, cy, dz, col);
            }
        }
    }

    // ---------- Sky Particles (compact glowing dots/shapes like photo) ----------
    private static void skyFx(VertexConsumer vc, MatrixStack.Entry e, Camera cam, MinecraftClient mc, Vec3d cp, long now) {
        ClientPlayerEntity p = mc.player;
        double dt = lastSkyMs == 0 ? 0.016 : Math.min(0.1, (now - lastSkyMs) / 1000.0);
        lastSkyMs = now;
        int maxStars = Math.max(5, Math.round(Config.OPTIMIZATION.enabled ? Config.skyCount * 0.5f : Config.skyCount));
        while (SKY.size() > maxStars) SKY.remove(SKY.size() - 1);
        while (SKY.size() < maxStars) {
            Sky s = new Sky();
            respawn(s, p, true);
            SKY.add(s);
        }
        Quaternionf q = cam.getRotation();
        Vector3f r = new Vector3f(1, 0, 0).rotate(q);
        Vector3f u = new Vector3f(0, 1, 0).rotate(q);
        int shape = Config.SKY_STYLE.index;
        int n = 0;
        for (Sky s : SKY) {
            s.x += s.vx * dt;
            s.z += s.vz * dt;
            s.bob += dt;
            if (Math.abs(s.x - p.getX()) > 32 || Math.abs(s.z - p.getZ()) > 32) respawn(s, p, false);
            double y = s.y + Math.sin(s.bob * 0.8 + s.phase) * 0.6;
            float tw = 0.55f + 0.45f * (float) Math.sin(now / 400.0 + s.phase);
            int rgb = Config.color(Config.SKY_COLOR, now, n++ * 0.05f);
            int col = ((int) (255 * tw) << 24) | (rgb & 0xFFFFFF);
            float sz = s.size * (Config.skySize / 0.20f);
            Shapes.draw(vc, e, (float) (s.x - cp.x), (float) (y - cp.y), (float) (s.z - cp.z), r, u, sz, shape, col);
            if (Config.SKY_COLOR.neon) {
                Shapes.draw(vc, e, (float) (s.x - cp.x), (float) (y - cp.y), (float) (s.z - cp.z), r, u, s.size * 0.55f, shape, ((int) (255 * tw) << 24) | 0xFFFFFF);
            }
        }
    }

    private static void respawn(Sky s, ClientPlayerEntity p, boolean anywhere) {
        double a = RND.nextDouble() * Math.PI * 2;
        double d = anywhere ? 4 + RND.nextDouble() * 24 : 20 + RND.nextDouble() * 10;
        s.x = p.getX() + Math.cos(a) * d;
        s.z = p.getZ() + Math.sin(a) * d;
        s.y = p.getY() + 1 + RND.nextDouble() * 16;
        s.vx = (RND.nextDouble() - 0.5) * 0.6;
        s.vz = (RND.nextDouble() - 0.5) * 0.6;
        s.phase = (float) (RND.nextDouble() * 6.28);
        s.size = 0.14f + RND.nextFloat() * 0.18f;
        s.bob = 0;
    }

    // ---------- Filled Trail ----------
    private static void updateTrail(MinecraftClient mc, float td, long now) {
        ClientPlayerEntity p = mc.player;
        double px = MathHelper.lerp(td, p.prevX, p.getX());
        double py = MathHelper.lerp(td, p.prevY, p.getY());
        double pz = MathHelper.lerp(td, p.prevZ, p.getZ());
        double[] last = TRAIL.peekLast();
        if (last == null || Math.hypot(px - last[0], pz - last[2]) > 0.09 || Math.abs(py - last[1]) > 0.09) {
            TRAIL.addLast(new double[]{px, py, pz, now});
            while (TRAIL.size() > 220) TRAIL.pollFirst();
        }
        while (!TRAIL.isEmpty() && now - (long) TRAIL.peekFirst()[3] > 2200) TRAIL.pollFirst();
    }

    private static void trailFill(VertexConsumer qv, MatrixStack.Entry e, Vec3d cp, long now) {
        double[] prev = null;
        int i = 0;
        for (double[] pt : TRAIL) {
            if (prev != null) {
                float fade = Math.max(0f, 1f - (now - (long) pt[3]) / 2200f);
                int rgb = Config.color(Config.TRAIL_COLOR, now, i * 0.02f);
                int alpha = Math.max(8, (int) ((Config.TRAIL_COLOR.neon ? 130 : 85) * fade));
                int col = (alpha << 24) | (rgb & 0xFFFFFF);
                float x1 = (float) (prev[0] - cp.x), y1 = (float) (prev[1] - cp.y), z1 = (float) (prev[2] - cp.z);
                float x2 = (float) (pt[0] - cp.x), y2 = (float) (pt[1] - cp.y), z2 = (float) (pt[2] - cp.z);
                RenderUtil.quad(qv, e, x1, y1 + 0.08f, z1, x2, y2 + 0.08f, z2, x2, y2 + 0.95f, z2, x1, y1 + 0.95f, z1, col);
            }
            prev = pt;
            i++;
        }
    }

    private static void trailLines(VertexConsumer vc, MatrixStack.Entry e, Vec3d cp, long now) {
        double[] prev = null;
        int i = 0;
        for (double[] pt : TRAIL) {
            if (prev != null) {
                float fade = Math.max(0f, 1f - (now - (long) pt[3]) / 2200f);
                int rgb = Config.color(Config.TRAIL_COLOR, now, i * 0.02f);
                int col = (Math.max(12, (int) (255 * fade)) << 24) | (rgb & 0xFFFFFF);
                int coreCol = (Math.max(12, (int) (255 * fade)) << 24) | 0xFFFFFF;
                for (float hy : new float[]{0.08f, 0.95f}) {
                    RenderUtil.line(vc, e,
                            (float) (prev[0] - cp.x), (float) (prev[1] + hy - cp.y), (float) (prev[2] - cp.z),
                            (float) (pt[0] - cp.x), (float) (pt[1] + hy - cp.y), (float) (pt[2] - cp.z),
                            Config.TRAIL_COLOR.neon ? coreCol : col);
                }
            }
            prev = pt;
            i++;
        }
    }

    // ---------- Filled China Hat ----------
    private static void hatFill(VertexConsumer qv, MatrixStack.Entry e, MinecraftClient mc, Vec3d cp, float td, long now) {
        if (mc.options.getPerspective().isFirstPerson()) return;
        ClientPlayerEntity p = mc.player;
        float cx = (float) (MathHelper.lerp(td, p.prevX, p.getX()) - cp.x);
        float cy = (float) (MathHelper.lerp(td, p.prevY, p.getY()) + p.getHeight() + 0.03 - cp.y);
        float cz = (float) (MathHelper.lerp(td, p.prevZ, p.getZ()) - cp.z);
        int seg = 40;
        float rad = 0.56f, hh = 0.28f;
        int alpha = Config.HAT_COLOR.neon ? 0x95 : 0x68;
        for (int i = 0; i < seg; i++) {
            double a1 = i * Math.PI * 2 / seg, a2 = (i + 1) * Math.PI * 2 / seg;
            int col = (alpha << 24) | (Config.color(Config.HAT_COLOR, now, i / (float) seg) & 0xFFFFFF);
            float x1 = cx + (float) Math.cos(a1) * rad, z1 = cz + (float) Math.sin(a1) * rad;
            float x2 = cx + (float) Math.cos(a2) * rad, z2 = cz + (float) Math.sin(a2) * rad;
            RenderUtil.quad(qv, e, x1, cy, z1, x2, cy, z2, cx, cy + hh, cz, cx, cy + hh, cz, col);
        }
    }

    private static void hatLines(VertexConsumer vc, MatrixStack.Entry e, MinecraftClient mc, Vec3d cp, float td, long now) {
        if (mc.options.getPerspective().isFirstPerson()) return;
        ClientPlayerEntity p = mc.player;
        float cx = (float) (MathHelper.lerp(td, p.prevX, p.getX()) - cp.x);
        float cy = (float) (MathHelper.lerp(td, p.prevY, p.getY()) + p.getHeight() + 0.03 - cp.y);
        float cz = (float) (MathHelper.lerp(td, p.prevZ, p.getZ()) - cp.z);
        int seg = 40;
        float rad = 0.56f;
        for (int i = 0; i < seg; i++) {
            double a1 = i * Math.PI * 2 / seg, a2 = (i + 1) * Math.PI * 2 / seg;
            int col = 0xFF000000 | (Config.HAT_COLOR.neon ? 0xFFFFFF : Config.color(Config.HAT_COLOR, now, i / (float) seg));
            float x1 = cx + (float) Math.cos(a1) * rad, z1 = cz + (float) Math.sin(a1) * rad;
            float x2 = cx + (float) Math.cos(a2) * rad, z2 = cz + (float) Math.sin(a2) * rad;
            RenderUtil.line(vc, e, x1, cy, z1, x2, cy, z2, col);
        }
    }

    // ---------- Animated TargetESP (rotating glowing neon quad on target) ----------
    private static void targetEspFill(VertexConsumer qv, MatrixStack.Entry e, Camera cam, Vec3d cp, float td, long now) {
        LivingEntity t = Hud.getTarget();
        if (t == null || !t.isAlive()) return;
        float cx = (float) (MathHelper.lerp(td, t.prevX, t.getX()) - cp.x);
        float cy = (float) (MathHelper.lerp(td, t.prevY, t.getY()) + t.getHeight() * 0.55 - cp.y);
        float cz = (float) (MathHelper.lerp(td, t.prevZ, t.getZ()) - cp.z);

        Quaternionf q = cam.getRotation();
        float ang = (now % 2400L) / 2400f * (float) (Math.PI * 2);
        float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
        Vector3f r0 = new Vector3f(1, 0, 0).rotate(q);
        Vector3f u0 = new Vector3f(0, 1, 0).rotate(q);
        Vector3f r = new Vector3f(r0.x * cos - u0.x * sin, r0.y * cos - u0.y * sin, r0.z * cos - u0.z * sin);
        Vector3f u = new Vector3f(r0.x * sin + u0.x * cos, r0.y * sin + u0.y * cos, r0.z * sin + u0.z * cos);

        float pulse = 0.44f + 0.06f * (float) Math.sin(now / 260.0);
        int rgb = Config.color(Config.TARGET_ESP_COLOR, now, 0f) & 0xFFFFFF;
        boolean neon = Config.TARGET_ESP_COLOR.neon;

        // Outer soft glow quad
        drawBillboardQuad(qv, e, cx, cy, cz, r, u, pulse * (neon ? 1.35f : 1.15f), (neon ? 0x45 : 0x30) << 24 | rgb);
        // Inner bright quad
        drawBillboardQuad(qv, e, cx, cy, cz, r, u, pulse * 0.82f, (neon ? 0x85 : 0x55) << 24 | rgb);
        if (neon) {
            drawBillboardQuad(qv, e, cx, cy, cz, r, u, pulse * 0.42f, 0xA0FFFFFF);
        }
    }

    private static void targetEspLines(VertexConsumer vc, MatrixStack.Entry e, Camera cam, Vec3d cp, float td, long now) {
        LivingEntity t = Hud.getTarget();
        if (t == null || !t.isAlive()) return;
        float cx = (float) (MathHelper.lerp(td, t.prevX, t.getX()) - cp.x);
        float cy = (float) (MathHelper.lerp(td, t.prevY, t.getY()) + t.getHeight() * 0.55 - cp.y);
        float cz = (float) (MathHelper.lerp(td, t.prevZ, t.getZ()) - cp.z);

        Quaternionf q = cam.getRotation();
        float ang = (now % 2400L) / 2400f * (float) (Math.PI * 2);
        float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
        Vector3f r0 = new Vector3f(1, 0, 0).rotate(q);
        Vector3f u0 = new Vector3f(0, 1, 0).rotate(q);
        Vector3f r = new Vector3f(r0.x * cos - u0.x * sin, r0.y * cos - u0.y * sin, r0.z * cos - u0.z * sin);
        Vector3f u = new Vector3f(r0.x * sin + u0.x * cos, r0.y * sin + u0.y * cos, r0.z * sin + u0.z * cos);

        float s = 0.44f + 0.06f * (float) Math.sin(now / 260.0);
        int rgb = Config.color(Config.TARGET_ESP_COLOR, now, 0f) & 0xFFFFFF;
        int col = 0xFF000000 | rgb;
        int core = Config.TARGET_ESP_COLOR.neon ? 0xFFFFFFFF : col;

        // Crisp rotating square + inner white neon frame
        drawBillboardSquare(vc, e, cx, cy, cz, r, u, s, col);
        if (Config.TARGET_ESP_COLOR.neon) {
            drawBillboardSquare(vc, e, cx, cy, cz, r, u, s * 0.85f, core);
        }
    }

    private static void drawBillboardQuad(VertexConsumer qv, MatrixStack.Entry e, float cx, float cy, float cz,
                                          Vector3f r, Vector3f u, float s, int col) {
        float ax = cx - r.x * s - u.x * s, ay = cy - r.y * s - u.y * s, az = cz - r.z * s - u.z * s;
        float bx = cx + r.x * s - u.x * s, by = cy + r.y * s - u.y * s, bz = cz + r.z * s - u.z * s;
        float dx = cx + r.x * s + u.x * s, dy = cy + r.y * s + u.y * s, dz = cz + r.z * s + u.z * s;
        float ex = cx - r.x * s + u.x * s, ey = cy - r.y * s + u.y * s, ez = cz - r.z * s + u.z * s;
        RenderUtil.quad(qv, e, ax, ay, az, bx, by, bz, dx, dy, dz, ex, ey, ez, col);
    }

    private static void drawBillboardSquare(VertexConsumer vc, MatrixStack.Entry e, float cx, float cy, float cz,
                                            Vector3f r, Vector3f u, float s, int col) {
        float ax = cx - r.x * s - u.x * s, ay = cy - r.y * s - u.y * s, az = cz - r.z * s - u.z * s;
        float bx = cx + r.x * s - u.x * s, by = cy + r.y * s - u.y * s, bz = cz + r.z * s - u.z * s;
        float dx = cx + r.x * s + u.x * s, dy = cy + r.y * s + u.y * s, dz = cz + r.z * s + u.z * s;
        float ex = cx - r.x * s + u.x * s, ey = cy - r.y * s + u.y * s, ez = cz - r.z * s + u.z * s;
        RenderUtil.line(vc, e, ax, ay, az, bx, by, bz, col);
        RenderUtil.line(vc, e, bx, by, bz, dx, dy, dz, col);
        RenderUtil.line(vc, e, dx, dy, dz, ex, ey, ez, col);
        RenderUtil.line(vc, e, ex, ey, ez, ax, ay, az, col);
    }

    // ---------- JumpCircle (slowly expanding and fading ring) ----------
    private static void jumpCirclesFill(VertexConsumer qv, MatrixStack.Entry e, Vec3d cp, long now) {
        CIRCLES.removeIf(c -> now - c.born > CIRCLE_LIFE);
        int seg = 36;
        for (JumpCircle c : CIRCLES) {
            float t = (now - c.born) / (float) CIRCLE_LIFE;
            float rOut = 0.25f + t * 1.15f;
            float rIn = Math.max(0.05f, rOut - 0.16f * (1f - t * 0.5f));
            int alpha = Math.max(6, (int) ((Config.JUMP_CIRCLE_COLOR.neon ? 140 : 95) * (1f - t)));
            float cx = (float) (c.x - cp.x), cy = (float) (c.y - cp.y), cz = (float) (c.z - cp.z);
            for (int i = 0; i < seg; i++) {
                double a1 = i * Math.PI * 2 / seg, a2 = (i + 1) * Math.PI * 2 / seg;
                int rgb = Config.color(Config.JUMP_CIRCLE_COLOR, now, i / (float) seg) & 0xFFFFFF;
                int col = (alpha << 24) | rgb;
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);
                RenderUtil.quad(qv, e,
                        cx + c1 * rIn, cy, cz + s1 * rIn,
                        cx + c2 * rIn, cy, cz + s2 * rIn,
                        cx + c2 * rOut, cy, cz + s2 * rOut,
                        cx + c1 * rOut, cy, cz + s1 * rOut, col);
            }
        }
    }

    private static void jumpCirclesLines(VertexConsumer vc, MatrixStack.Entry e, Vec3d cp, long now) {
        int seg = 36;
        for (JumpCircle c : CIRCLES) {
            float t = (now - c.born) / (float) CIRCLE_LIFE;
            if (t >= 1f) continue;
            float rOut = 0.25f + t * 1.15f;
            int alpha = Math.max(10, (int) (255 * (1f - t)));
            float cx = (float) (c.x - cp.x), cy = (float) (c.y - cp.y), cz = (float) (c.z - cp.z);
            for (int i = 0; i < seg; i++) {
                double a1 = i * Math.PI * 2 / seg, a2 = (i + 1) * Math.PI * 2 / seg;
                int rgb = Config.JUMP_CIRCLE_COLOR.neon ? 0xFFFFFF : (Config.color(Config.JUMP_CIRCLE_COLOR, now, i / (float) seg) & 0xFFFFFF);
                int col = (alpha << 24) | rgb;
                RenderUtil.line(vc, e,
                        cx + (float) Math.cos(a1) * rOut, cy, cz + (float) Math.sin(a1) * rOut,
                        cx + (float) Math.cos(a2) * rOut, cy, cz + (float) Math.sin(a2) * rOut, col);
            }
        }
    }

    // ---------- Block Overlay ----------
    private static Box targetBox(MinecraftClient mc) {
        HitResult hr = mc.crosshairTarget;
        if (!(hr instanceof BlockHitResult b) || hr.getType() != HitResult.Type.BLOCK) return null;
        BlockPos bp = b.getBlockPos();
        VoxelShape sh = mc.world.getBlockState(bp).getOutlineShape(mc.world, bp);
        if (sh.isEmpty()) return null;
        return sh.getBoundingBox().offset(bp).expand(0.002);
    }

    private static void blockFill(VertexConsumer qv, MatrixStack.Entry e, MinecraftClient mc, Vec3d cp, long now) {
        Box b = targetBox(mc);
        if (b == null) return;
        int alpha = Config.OVERLAY_COLOR.neon ? 0x55 : 0x38;
        int col = (alpha << 24) | (Config.color(Config.OVERLAY_COLOR, now, 0f) & 0xFFFFFF);
        float x1 = (float) (b.minX - cp.x), y1 = (float) (b.minY - cp.y), z1 = (float) (b.minZ - cp.z);
        float x2 = (float) (b.maxX - cp.x), y2 = (float) (b.maxY - cp.y), z2 = (float) (b.maxZ - cp.z);
        RenderUtil.quad(qv, e, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, col);
        RenderUtil.quad(qv, e, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, col);
        RenderUtil.quad(qv, e, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, col);
        RenderUtil.quad(qv, e, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, col);
        RenderUtil.quad(qv, e, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, col);
        RenderUtil.quad(qv, e, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, col);
    }

    private static void blockLines(VertexConsumer vc, MatrixStack.Entry e, MinecraftClient mc, Vec3d cp, long now) {
        Box b = targetBox(mc);
        if (b == null) return;
        int col = 0xFF000000 | (Config.OVERLAY_COLOR.neon ? 0xFFFFFF : Config.color(Config.OVERLAY_COLOR, now, 0f));
        RenderUtil.box(vc, e, (float) (b.minX - cp.x), (float) (b.minY - cp.y), (float) (b.minZ - cp.z),
                (float) (b.maxX - cp.x), (float) (b.maxY - cp.y), (float) (b.maxZ - cp.z), col);
    }

    // ---------- Predictions ----------
    private static void predictions(VertexConsumer vc, MatrixStack.Entry e, MinecraftClient mc, Vec3d cp, float td) {
        ClientPlayerEntity p = mc.player;
        ItemStack s = p.getMainHandStack();
        double speed, grav;
        int col;
        if (s.isOf(Items.ENDER_PEARL)) {
            speed = 1.5; grav = 0.03; col = 0xFFAA66FF;
        } else if (s.isOf(Items.SNOWBALL) || s.isOf(Items.EGG)) {
            speed = 1.5; grav = 0.03; col = 0xFF66E0FF;
        } else if (s.isOf(Items.SPLASH_POTION) || s.isOf(Items.LINGERING_POTION)) {
            speed = 0.5; grav = 0.05; col = 0xFFFF66AA;
        } else if (s.isOf(Items.BOW) && p.isUsingItem()) {
            speed = BowItem.getPullProgress(p.getItemUseTime()) * 3.0;
            grav = 0.05;
            col = 0xFFFFFFFF;
            if (speed < 0.3) return;
        } else {
            return;
        }
        Vec3d pos = p.getCameraPosVec(td).add(0, -0.1, 0);
        Vec3d vel = p.getRotationVec(td).multiply(speed);
        for (int i = 0; i < 150; i++) {
            Vec3d next = pos.add(vel);
            var hit = mc.world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, p));
            Vec3d end = hit.getType() == HitResult.Type.MISS ? next : hit.getPos();
            RenderUtil.line(vc, e, (float) (pos.x - cp.x), (float) (pos.y - cp.y), (float) (pos.z - cp.z),
                    (float) (end.x - cp.x), (float) (end.y - cp.y), (float) (end.z - cp.z), col);
            if (hit.getType() != HitResult.Type.MISS) {
                float hx = (float) (end.x - cp.x), hy = (float) (end.y - cp.y), hz = (float) (end.z - cp.z);
                RenderUtil.line(vc, e, hx - 0.25f, hy, hz, hx + 0.25f, hy, hz, col);
                RenderUtil.line(vc, e, hx, hy, hz - 0.25f, hx, hy, hz + 0.25f, col);
                break;
            }
            pos = next;
            vel = vel.multiply(0.99).subtract(0, grav, 0);
        }
    }

    // ---------- Compact Hit Effect Shapes ----------
    private static void fx(VertexConsumer vc, MatrixStack.Entry e, Camera cam, Vec3d cp, long now) {
        Quaternionf q = cam.getRotation();
        Vector3f r = new Vector3f(1, 0, 0).rotate(q);
        Vector3f u = new Vector3f(0, 1, 0).rotate(q);
        Iterator<Fx> it = FX.iterator();
        int n = 0;
        while (it.hasNext()) {
            Fx f = it.next();
            long age = now - f.born;
            if (age > LIFE) {
                it.remove();
                continue;
            }
            double t = age / 1000.0;
            float cx = (float) (f.x + f.vx * t - cp.x);
            float cy = (float) (f.y + f.vy * t - 2.0 * t * t - cp.y);
            float cz = (float) (f.z + f.vz * t - cp.z);
            int alpha = Math.max(8, (int) (255 * (1.0 - age / (double) LIFE)));
            int rgb = f.rainbow ? Config.color(Config.HIT_COLOR, now, n++ * 0.12f) : f.color;
            int col = (alpha << 24) | (rgb & 0xFFFFFF);
            // Compact size!
            float s = Config.hitSize * (1f + 0.2f * age / LIFE);
            Shapes.draw(vc, e, cx, cy, cz, r, u, s, f.shape, col);
            if (f.neon) {
                Shapes.draw(vc, e, cx, cy, cz, r, u, s * 0.65f, f.shape, (alpha << 24) | 0xFFFFFF);
            }
        }
    }

    // ---------- Self Nametag with HP ----------
    private static void nametag(MatrixStack ms, VertexConsumerProvider vcp, Camera cam, MinecraftClient mc, Vec3d cp, float td) {
        ClientPlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;
        float hp = p.getHealth();
        float frac = Math.max(0f, Math.min(1f, hp / Math.max(1f, p.getMaxHealth())));
        int hpColor = RenderUtil.lerpColor(0xFFE04040, 0xFF50E878, frac) & 0xFFFFFF;
        Text name = Text.literal(Config.STREAMER.enabled ? "goldi" : p.getName().getString())
                .append(Text.literal("  " + String.format(Locale.ROOT, "%.1f", hp) + " HP").setStyle(Style.EMPTY.withColor(hpColor)));
        double px = MathHelper.lerp(td, p.prevX, p.getX());
        double py = MathHelper.lerp(td, p.prevY, p.getY());
        double pz = MathHelper.lerp(td, p.prevZ, p.getZ());
        ms.push();
        ms.translate(px - cp.x, py + p.getHeight() + 0.55 - cp.y, pz - cp.z);
        ms.multiply(cam.getRotation());
        ms.scale(0.025f, -0.025f, 0.025f);
        Matrix4f m = ms.peek().getPositionMatrix();
        float x = -tr.getWidth(name) / 2f;
        tr.draw(name, x, 0, 0xFFFFFFFF, false, m, vcp, TextRenderer.TextLayerType.SEE_THROUGH, 0x40000000, 0xF000F0);
        ms.pop();
        if (vcp instanceof VertexConsumerProvider.Immediate imm) imm.draw();
    }

    // ---------- Glowing Soft Particles for SkyFX & HitEffect ----------
    private static void skyOrbsFill(VertexConsumer qv, MatrixStack.Entry e, Camera cam, Vec3d cp, long now) {
        Quaternionf q = cam.getRotation();
        Vector3f r = new Vector3f(1, 0, 0).rotate(q);
        Vector3f u = new Vector3f(0, 1, 0).rotate(q);
        int n = 0;
        for (Sky s : SKY) {
            double y = s.y + Math.sin(s.bob * 0.8 + s.phase) * 0.6;
            float tw = 0.55f + 0.45f * (float) Math.sin(now / 400.0 + s.phase);
            int rgb = Config.color(Config.SKY_COLOR, now, n++ * 0.05f) & 0xFFFFFF;
            float cx = (float) (s.x - cp.x), cy = (float) (y - cp.y), cz = (float) (s.z - cp.z);
            float sz = s.size * (Config.skySize / 0.20f);
            drawBillboardQuad(qv, e, cx, cy, cz, r, u, sz * 1.15f, ((int) (90 * tw) << 24) | rgb);
            drawBillboardQuad(qv, e, cx, cy, cz, r, u, sz * 0.50f, ((int) (200 * tw) << 24) | 0xFFFFFF);
        }
    }

    private static void fxOrbsFill(VertexConsumer qv, MatrixStack.Entry e, Camera cam, Vec3d cp, long now) {
        Quaternionf q = cam.getRotation();
        Vector3f r = new Vector3f(1, 0, 0).rotate(q);
        Vector3f u = new Vector3f(0, 1, 0).rotate(q);
        int n = 0;
        for (Fx f : FX) {
            long age = now - f.born;
            if (age > LIFE) continue;
            double t = age / 1000.0;
            float cx = (float) (f.x + f.vx * t - cp.x);
            float cy = (float) (f.y + f.vy * t - 2.0 * t * t - cp.y);
            float cz = (float) (f.z + f.vz * t - cp.z);
            float fade = 1f - age / (float) LIFE;
            int rgb = (f.rainbow ? Config.color(Config.HIT_COLOR, now, n++ * 0.12f) : f.color) & 0xFFFFFF;
            float sz = Config.hitSize * (1f + 0.2f * age / LIFE);
            drawBillboardQuad(qv, e, cx, cy, cz, r, u, sz * 1.2f, ((int) (110 * fade) << 24) | rgb);
            drawBillboardQuad(qv, e, cx, cy, cz, r, u, sz * 0.45f, ((int) (220 * fade) << 24) | 0xFFFFFF);
        }
    }

}
