package com.pvpvisuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class Hud {
    public enum Anchor { TOP_LEFT, TOP_CENTER, TOP_RIGHT, LEFT, RIGHT, CENTER, BOTTOM_RIGHT }

    public interface Drawer {
        void draw(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr);
    }

    public static final class Elem {
        public final String name;
        public final Config.Module module;
        final Anchor anchor;
        final float dy;
        final Drawer drawer;
        public float x, y, w, h, xf, yf;
        public boolean placed, visible;

        Elem(String name, Config.Module module, Anchor anchor, float dy, Drawer drawer) {
            this.name = name;
            this.module = module;
            this.anchor = anchor;
            this.dy = dy;
            this.drawer = drawer;
        }

        void place(float w, float h) {
            this.w = w;
            this.h = h;
            this.visible = true;
            float k = RenderUtil.k;
            int fw = RenderUtil.fbW, fh = RenderUtil.fbH;
            if (placed) {
                x = Math.max(0, Math.min(xf * fw, Math.max(0, fw - w)));
                y = Math.max(0, Math.min(yf * fh, Math.max(0, fh - h)));
                return;
            }
            float m = 8 * k;
            switch (anchor) {
                case TOP_LEFT, LEFT -> { x = m; y = dy * k; }
                case TOP_CENTER -> { x = (fw - w) / 2f; y = dy * k; }
                case TOP_RIGHT -> { x = fw - w - m; y = dy * k; }
                case RIGHT -> { x = fw - w - m; y = fh / 2f + dy * k; }
                case CENTER -> { x = (fw - w) / 2f; y = fh / 2f + dy * k; }
                case BOTTOM_RIGHT -> { x = fw - w - m; y = fh - h - dy * k; }
            }
        }

        public void moveTo(float nx, float ny) {
            x = Math.max(0, Math.min(nx, Math.max(0, RenderUtil.fbW - w)));
            y = Math.max(0, Math.min(ny, Math.max(0, RenderUtil.fbH - h)));
            xf = x / RenderUtil.fbW;
            yf = y / RenderUtil.fbH;
            placed = true;
        }

        public void reset() { placed = false; }
    }

    public static final List<Elem> ELEMS = new ArrayList<>();

    private record Pickup(String text, long time) {}

    private static final Deque<Long> LMB = new ArrayDeque<>();
    private static final Deque<Long> RMB = new ArrayDeque<>();
    private static boolean lastL, lastR;
    private static final List<Pickup> PICKUPS = new ArrayList<>();
    private static final Map<Item, Integer> PREV = new HashMap<>();
    private static int joinTicks;
    private static LivingEntity target, lastTarget;
    private static long targetTime;
    private static float hpAnim, bps;

    // Chat dragging state
    private static Elem chatDrag;
    private static float chatOffX, chatOffY;
    private static boolean chatLastL, chatLastR;

    static {
        el("Watermark", Config.WATERMARK, Anchor.TOP_CENTER, 8, Hud::watermark);
        el("Target HUD", Config.TARGET_HUD, Anchor.CENTER, 70, Hud::targetHud);
        el("Potion HUD", Config.EFFECTS_HUD, Anchor.TOP_RIGHT, 8, Hud::effects);
        el("Coordinates", Config.COORDS, Anchor.TOP_LEFT, 8, Hud::coords);
        el("Info Panel", Config.INFO, Anchor.LEFT, 56, Hud::info);
        el("Keystrokes", Config.KEYSTROKES, Anchor.LEFT, 120, Hud::keystrokes);
        el("Armor HUD", Config.ARMOR_HUD, Anchor.RIGHT, -50, Hud::armor);
        el("Totem Tracker", Config.TOTEM_TRACKER, Anchor.RIGHT, 60, Hud::totems);
        el("Pickup Log", Config.PICKUP_LOG, Anchor.BOTTOM_RIGHT, 80, Hud::pickups);
        el("Locator", Config.LOCATOR, Anchor.TOP_LEFT, 72, Hud::locator);
        el("GPS", Config.GPS, Anchor.TOP_CENTER, 38, Hud::gps);
    }

    private Hud() {}

    private static void el(String name, Config.Module m, Anchor a, float dy, Drawer d) {
        ELEMS.add(new Elem(name, m, a, dy, d));
    }

    public static LivingEntity getTarget() {
        return target;
    }

    public static void setTarget(LivingEntity t) {
        target = t;
        targetTime = System.currentTimeMillis();
    }

    private static Path posFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("goldi-hud.properties");
    }

    public static void loadPositions() {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(posFile())) {
            p.load(in);
        } catch (IOException e) {
            return;
        }
        for (Elem e : ELEMS) {
            String sx = p.getProperty(e.name + ".x"), sy = p.getProperty(e.name + ".y");
            if (sx != null && sy != null) {
                try {
                    e.xf = Float.parseFloat(sx);
                    e.yf = Float.parseFloat(sy);
                    e.placed = true;
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    public static void savePositions() {
        Properties p = new Properties();
        for (Elem e : ELEMS) {
            if (!e.placed) continue;
            p.setProperty(e.name + ".x", Float.toString(e.xf));
            p.setProperty(e.name + ".y", Float.toString(e.yf));
        }
        try (OutputStream out = Files.newOutputStream(posFile())) {
            p.store(out, "goldi hud positions");
        } catch (IOException ignored) {}
    }

    public static Elem elemAt(double nx, double ny) {
        for (int i = ELEMS.size() - 1; i >= 0; i--) {
            Elem e = ELEMS.get(i);
            if (e.visible && nx >= e.x && nx <= e.x + e.w && ny >= e.y && ny <= e.y + e.h) return e;
        }
        return null;
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null) {
            PREV.clear();
            joinTicks = 0;
            return;
        }
        Map<Item, Integer> cur = new HashMap<>();
        PlayerInventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty()) cur.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        if (joinTicks < 40) {
            joinTicks++;
        } else if (Config.PICKUP_LOG.enabled && mc.currentScreen == null) {
            for (Map.Entry<Item, Integer> e : cur.entrySet()) {
                int d = e.getValue() - PREV.getOrDefault(e.getKey(), 0);
                if (d > 0) {
                    PICKUPS.add(new Pickup("+" + d + " " + e.getKey().getName().getString(), System.currentTimeMillis()));
                    if (PICKUPS.size() > 8) PICKUPS.remove(0);
                }
            }
        }
        PREV.clear();
        PREV.putAll(cur);

        double sp = Math.hypot(mc.player.getX() - mc.player.lastX, mc.player.getZ() - mc.player.lastZ) * 20.0;
        bps += (float) (sp - bps) * 0.2f;
    }

    private static void updateTarget(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (mc.crosshairTarget instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le && le != mc.player) {
            target = le;
            targetTime = now;
        }
        if (target != null && (now - targetTime > 4000 || target.isRemoved() || !target.isAlive())) target = null;
    }

    // Drag HUD elements directly while ChatScreen is open!
    private static void updateChatDrag(MinecraftClient mc) {
        if (!(mc.currentScreen instanceof ChatScreen)) {
            if (chatDrag != null) {
                chatDrag = null;
                savePositions();
            }
            chatLastL = chatLastR = false;
            return;
        }
        long h = mc.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        double mx = mc.mouse.getX();
        double my = mc.mouse.getY();

        if (l && !chatLastL) {
            Elem hit = elemAt(mx, my);
            if (hit != null) {
                chatDrag = hit;
                chatOffX = (float) mx - hit.x;
                chatOffY = (float) my - hit.y;
            }
        } else if (l && chatDrag != null) {
            chatDrag.moveTo((float) mx - chatOffX, (float) my - chatOffY);
        } else if (!l && chatDrag != null) {
            chatDrag = null;
            savePositions();
        }

        if (r && !chatLastR) {
            Elem hit = elemAt(mx, my);
            if (hit != null) {
                hit.reset();
                savePositions();
            }
        }
        chatLastL = l;
        chatLastR = r;
    }

    private static void panelBg(DrawContext ctx, Config.Module m, float x, float y, float w, float h, float r) {
        int style = m.hudBgStyle; // 0 = Theme, 1 = Transparent, 2 = No BG
        if (style == 2) return;
        int themePanel = Config.themeCols()[7];
        int bg = (style == 1) ? ((0x55 << 24) | (themePanel & 0xFFFFFF)) : themePanel;
        if (Config.HUD_COLOR.neon) {
            int glow = (Config.hudColor() & 0xFFFFFF) | 0x45000000;
            RenderUtil.rrect(ctx, x - 1.5f * RenderUtil.k, y - 1.5f * RenderUtil.k,
                    w + 3f * RenderUtil.k, h + 3f * RenderUtil.k, r + 1.5f * RenderUtil.k, glow);
        }
        RenderUtil.rrect(ctx, x, y, w, h, r, bg);
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        if (mc.options.hudHidden && !editing) return;
        TextRenderer tr = mc.textRenderer;
        updateClicks(mc);
        updateTarget(mc);

        RenderUtil.begin(ctx, mc);
        updateChatDrag(mc);
        for (Elem e : ELEMS) {
            e.visible = false;
            if (e.module.enabled) e.drawer.draw(e, ctx, mc, tr);
        }
        RenderUtil.end(ctx);
    }

    // Tiny crisp vector icons for Watermark & Potions
    private static void iconUser(DrawContext ctx, float x, float y, float s, int col) {
        float hr = s * 0.24f;
        RenderUtil.rrect(ctx, x + s * 0.5f - hr, y + s * 0.12f, hr * 2f, hr * 2f, hr, col);
        RenderUtil.rrect(ctx, x + s * 0.14f, y + s * 0.56f, s * 0.72f, s * 0.34f, s * 0.17f, col);
    }

    private static void iconPing(DrawContext ctx, float x, float y, float s, int col) {
        float bw = Math.max(1.5f, s * 0.18f);
        float gap = s * 0.11f;
        float bx = x + s * 0.12f;
        RenderUtil.rrect(ctx, bx, y + s * 0.58f, bw, s * 0.32f, bw * 0.4f, col);
        RenderUtil.rrect(ctx, bx + bw + gap, y + s * 0.38f, bw, s * 0.52f, bw * 0.4f, col);
        RenderUtil.rrect(ctx, bx + (bw + gap) * 2f, y + s * 0.16f, bw, s * 0.74f, bw * 0.4f, col);
    }

    private static void iconGamepad(DrawContext ctx, float x, float y, float s, int col) {
        RenderUtil.rrect(ctx, x + s * 0.08f, y + s * 0.26f, s * 0.84f, s * 0.48f, s * 0.22f, col);
        int cut = 0xFF101016;
        float d = Math.max(1f, s * 0.14f);
        RenderUtil.rrect(ctx, x + s * 0.25f, y + s * 0.43f, d, d, d * 0.4f, cut);
        RenderUtil.rrect(ctx, x + s * 0.62f, y + s * 0.43f, d, d, d * 0.4f, cut);
    }

    private static void iconPotion(DrawContext ctx, float x, float y, float s, int col) {
        RenderUtil.rrect(ctx, x + s * 0.35f, y + s * 0.10f, s * 0.30f, s * 0.20f, s * 0.06f, col);
        RenderUtil.rrect(ctx, x + s * 0.20f, y + s * 0.28f, s * 0.60f, s * 0.62f, s * 0.26f, col);
    }

    // Watermark matching screenshot: [G] goldy  [user] nick  [ping] 71MS  [gamepad] 303FPS
    private static void watermark(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        float k = RenderUtil.k;
        String brand = "goldy";
        String user = Config.STREAMER.enabled ? "Player" : (mc.player != null ? mc.player.getName().getString() : "Player");
        String pingStr = ping(mc) + "MS";
        String fpsStr = mc.getCurrentFps() + "FPS";

        float pad = 9 * k, h = 23 * k, ic = 10 * k, icGap = 4.5f * k, secGap = 9 * k;
        float logoW = RenderUtil.tw(tr, "G", true) + 2 * k;
        float bW = RenderUtil.tw(tr, brand, true);
        float uW = RenderUtil.tw(tr, user, false);
        float pW = RenderUtil.tw(tr, pingStr, false);
        float fW = RenderUtil.tw(tr, fpsStr, false);

        float w = pad + logoW + 4 * k + bW + secGap + ic + icGap + uW + secGap + ic + icGap + pW + secGap + ic + icGap + fW + pad;
        e.place(w, h);

        float x = e.x, y = e.y, cy = y + h / 2f;
        int iconCol = Config.HUD_COLOR.useCustom ? Config.hudColor() : 0xFFAAB4FF;
        int txt = Config.textColor();
        float ty = cy - RenderUtil.th() / 2f;

        panelBg(ctx, e.module, x, y, w, h, 8 * k);
        float cx = x + pad;

        RenderUtil.text(ctx, tr, "G", cx, ty, iconCol, true);
        cx += logoW + 4 * k;
        RenderUtil.text(ctx, tr, brand, cx, ty, txt, true);
        cx += bW + secGap;

        iconUser(ctx, cx, cy - ic / 2f, ic, iconCol);
        cx += ic + icGap;
        RenderUtil.text(ctx, tr, user, cx, ty, txt, false);
        cx += uW + secGap;

        iconPing(ctx, cx, cy - ic / 2f, ic, iconCol);
        cx += ic + icGap;
        RenderUtil.text(ctx, tr, pingStr, cx, ty, txt, false);
        cx += pW + secGap;

        iconGamepad(ctx, cx, cy - ic / 2f, ic, iconCol);
        cx += ic + icGap;
        RenderUtil.text(ctx, tr, fpsStr, cx, ty, txt, false);
    }

    // Target HUD matching screenshot: Head | Name + Armor Row | Big HP + Held Item
    private static void targetHud(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        LivingEntity ent = null;
        String name;
        float hp, max;
        AbstractClientPlayerEntity pl = null;
        if (target != null) {
            ent = target;
            name = target.getName().getString();
            hp = target.getHealth() + target.getAbsorptionAmount();
            max = Math.max(1f, target.getMaxHealth());
            if (target instanceof AbstractClientPlayerEntity a) pl = a;
            if (target != lastTarget) {
                hpAnim = hp;
                lastTarget = target;
            }
        } else if (editing) {
            ent = mc.player;
            name = Config.STREAMER.enabled ? "Player" : mc.player.getName().getString();
            hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
            max = Math.max(1f, mc.player.getMaxHealth());
            pl = mc.player;
            hpAnim = hp;
        } else {
            lastTarget = null;
            return;
        }
        hpAnim += (hp - hpAnim) * 0.15f;
        if (Math.abs(hp - hpAnim) < 0.05f) hpAnim = hp;

        float k = RenderUtil.k, pad = 7 * k, head = 28 * k;
        String hpStr = Integer.toString(Math.max(0, Math.round(hp)));
        float armorRowW = 4 * 14 * k + 3 * 3 * k;
        float nameW = RenderUtil.tw(tr, name, true);
        float midW = Math.max(nameW, armorRowW);
        float rightW = Math.max(20 * k, RenderUtil.tw(tr, hpStr, true) + 4 * k);
        float w = Math.max(138 * k, pad + head + 8 * k + midW + 10 * k + rightW + pad);
        float h = pad + head + 6 * k + 3 * k + pad;
        e.place(w, h);

        float x = e.x, y = e.y;
        int txt = Config.textColor();
        float frac = Math.max(0f, Math.min(1f, hpAnim / max));
        int hpCol = frac > 0.6f ? 0xFF55E878 : (frac > 0.3f ? 0xFFFFB833 : 0xFFFF4D4D);
        int barCol = Config.HUD_COLOR.useCustom ? Config.hudColor() : hpCol;

        panelBg(ctx, e.module, x, y, w, h, 8 * k);

        float tx = x + pad;
        if (pl != null) {
            PlayerSkinDrawer.draw(ctx, pl.getSkin(), Math.round(x + pad), Math.round(y + pad), Math.round(head));
            tx += head + 8 * k;
        }

        RenderUtil.text(ctx, tr, name, tx, y + pad + 1 * k, txt, true);

        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        float ax = tx, ay = y + pad + 13 * k, itemSz = 12 * k;
        for (int i = 0; i < slots.length; i++) {
            ItemStack st = ent != null ? ent.getEquippedStack(slots[i]) : ItemStack.EMPTY;
            if (!st.isEmpty()) {
                RenderUtil.item(ctx, st, ax, ay, itemSz);
                float durFrac = st.isDamageable() ? Math.max(0f, 1f - (st.getDamage() / (float) Math.max(1, st.getMaxDamage()))) : 1f;
                int durCol = durFrac > 0.5f ? 0xFF55E878 : (durFrac > 0.25f ? 0xFFFFB833 : 0xFFFF4D4D);
                RenderUtil.rrect(ctx, ax + 1 * k, ay + itemSz + 1.5f * k, itemSz - 2 * k, 1.5f * k, 0.7f * k, 0x40FFFFFF);
                RenderUtil.rrect(ctx, ax + 1 * k, ay + itemSz + 1.5f * k, Math.max(1.5f * k, (itemSz - 2 * k) * durFrac), 1.5f * k, 0.7f * k, durCol);
            } else {
                RenderUtil.rrect(ctx, ax + 1 * k, ay + itemSz + 1.5f * k, itemSz - 2 * k, 1.5f * k, 0.7f * k, 0x25FFFFFF);
            }
            ax += 14 * k + 2.5f * k;
        }

        float rx = x + w - pad - RenderUtil.tw(tr, hpStr, true);
        RenderUtil.text(ctx, tr, hpStr, rx, y + pad + 1 * k, hpCol, true);
        if (ent != null && !ent.getMainHandStack().isEmpty()) {
            RenderUtil.item(ctx, ent.getMainHandStack(), x + w - pad - 13 * k, ay, 12 * k);
        }

        float bx = x + pad, by = y + h - pad - 3 * k, bw = w - pad * 2, bh = 3 * k;
        RenderUtil.rrect(ctx, bx, by, bw, bh, bh / 2f, 0x30FFFFFF);
        if (frac > 0.01f) {
            RenderUtil.rrect(ctx, bx, by, Math.max(bh, bw * frac), bh, bh / 2f, barCol);
        }
    }

    private static String roman(int amp) {
        int a = amp + 1;
        return switch (a) {
            case 1 -> "";
            case 2 -> " II";
            case 3 -> " III";
            case 4 -> " IV";
            case 5 -> " V";
            default -> " " + a;
        };
    }

    private static String fmtTime(int ticks) {
        int sec = Math.max(0, ticks / 20);
        return (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
    }

    private static void effects(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        List<String> names = new ArrayList<>(), times = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
        List<Boolean> harmful = new ArrayList<>(), lowTime = new ArrayList<>();
        Collection<StatusEffectInstance> list = mc.player.getStatusEffects();
        for (StatusEffectInstance s : list) {
            names.add(s.getEffectType().value().getName().getString() + roman(s.getAmplifier()));
            int dur = s.getDuration();
            times.add(dur < 0 ? "∞" : fmtTime(dur));
            cols.add(0xFF000000 | s.getEffectType().value().getColor());
            harmful.add(s.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL);
            lowTime.add(dur >= 0 && dur < 200);
        }
        if (names.isEmpty()) {
            if (!editing) return;
            names.add("Night Vision"); times.add("0:15"); cols.add(0xFF5566FF); harmful.add(false); lowTime.add(false);
            names.add("Slowness"); times.add("0:21"); cols.add(0xFF8B9BB4); harmful.add(true); lowTime.add(false);
            names.add("Absorption"); times.add("1:43"); cols.add(0xFF33B5E5); harmful.add(false); lowTime.add(false);
        }
        float k = RenderUtil.k, pad = 9 * k, row = 16 * k, dot = 8 * k;
        float nameW = 0, timeW = 0;
        for (int i = 0; i < names.size(); i++) {
            nameW = Math.max(nameW, RenderUtil.tw(tr, names.get(i), false));
            timeW = Math.max(timeW, RenderUtil.tw(tr, times.get(i), false));
        }
        float titleH = 18 * k, badgePad = 5 * k;
        float w = Math.max(134 * k, pad * 2 + dot + 7 * k + nameW + 16 * k + timeW + badgePad * 2);
        float h = pad * 2 + titleH + names.size() * row - 2 * k;
        e.place(w, h);
        float x = e.x, y = e.y;
        int txt = Config.textColor();
        int iconCol = Config.HUD_COLOR.useCustom ? Config.hudColor() : 0xFFAAB4FF;
        panelBg(ctx, e.module, x, y, w, h, 8 * k);

        RenderUtil.text(ctx, tr, "Potions", x + pad, y + pad - 1 * k, txt, true);
        iconPotion(ctx, x + w - pad - 10 * k, y + pad - 1 * k, 10 * k, iconCol);
        RenderUtil.rrect(ctx, x + pad, y + pad + 13 * k, w - pad * 2, 1 * k, 0.5f * k, 0x1EFFFFFF);

        for (int i = 0; i < names.size(); i++) {
            float ry = y + pad + titleH + i * row;
            RenderUtil.rrect(ctx, x + pad, ry + (row - dot) / 2f - 1.5f * k, dot, dot, dot / 2f, cols.get(i));
            int nameCol = harmful.get(i) ? 0xFFFF4D4D : txt;
            RenderUtil.text(ctx, tr, names.get(i), x + pad + dot + 7 * k, ry, nameCol, false);

            String ts = times.get(i);
            float tw = RenderUtil.tw(tr, ts, false);
            float bw = tw + badgePad * 2;
            float bx = x + w - pad - bw;
            RenderUtil.rrect(ctx, bx, ry - 1.5f * k, bw, 12.5f * k, 4 * k, 0x22FFFFFF);
            int tCol = lowTime.get(i) ? 0xFFFF6B6B : 0xFFD0D4E0;
            RenderUtil.text(ctx, tr, ts, bx + badgePad, ry, tCol, false);
        }
    }

    private static void statPanel(Elem e, DrawContext ctx, TextRenderer tr, String[] labels, String[] values) {
        float k = RenderUtil.k, pad = 9 * k, row = 15 * k;
        float lw = 0, vw = 0;
        for (int i = 0; i < labels.length; i++) {
            lw = Math.max(lw, RenderUtil.tw(tr, labels[i], false));
            vw = Math.max(vw, RenderUtil.tw(tr, values[i], false));
        }
        float w = pad * 2 + lw + 12 * k + vw;
        float h = pad * 2 + labels.length * row - 2 * k;
        e.place(w, h);
        panelBg(ctx, e.module, e.x, e.y, w, h, 10 * k);
        int accent = Config.hudColor();
        int txt = Config.textColor();
        for (int i = 0; i < labels.length; i++) {
            float ry = e.y + pad + i * row;
            RenderUtil.text(ctx, tr, labels[i], e.x + pad, ry, accent, false);
            RenderUtil.text(ctx, tr, values[i], e.x + pad + lw + 12 * k, ry, txt, false);
        }
    }

    private static void coords(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        var p = mc.player;
        String face = p.getHorizontalFacing().asString();
        face = Character.toUpperCase(face.charAt(0)) + face.substring(1);
        statPanel(e, ctx, tr, new String[]{"XYZ", "Facing", "BPS"}, new String[]{
                String.format(Locale.ROOT, "%.0f  %.0f  %.0f", p.getX(), p.getY(), p.getZ()),
                face,
                String.format(Locale.ROOT, "%.1f", bps)});
    }

    private static void info(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        statPanel(e, ctx, tr, new String[]{"FPS", "Ping", "CPS"}, new String[]{
                Integer.toString(mc.getCurrentFps()),
                ping(mc) + " ms",
                cps(LMB) + " | " + cps(RMB)});
    }

    private static void key(DrawContext ctx, TextRenderer tr, float x, float y, float w, float h, String label, boolean on, int accent) {
        float k = RenderUtil.k;
        int tp = Config.themeCols()[7]; int bg = Config.KEYSTROKES.hudBgStyle == 2 ? 0x00000000 : (Config.KEYSTROKES.hudBgStyle == 1 ? ((0x50 << 24) | (tp & 0xFFFFFF)) : tp);
        RenderUtil.rrect(ctx, x, y, w, h, 6 * k, on ? RenderUtil.alpha(accent, 0.9f) : bg);
        float tw = RenderUtil.tw(tr, label, true);
        RenderUtil.text(ctx, tr, label, x + (w - tw) / 2f, y + (h - RenderUtil.th()) / 2f, on ? 0xFF141414 : Config.textColor(), true);
    }

    private static void keystrokes(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        float k = RenderUtil.k, s = 24 * k, g = 3 * k, sp = 15 * k;
        float w = 3 * s + 2 * g, h = 3 * s + 3 * g + sp;
        e.place(w, h);
        float x = e.x, y = e.y;
        int ac = Config.hudColor();
        key(ctx, tr, x + s + g, y, s, s, "W", mc.options.forwardKey.isPressed(), ac);
        key(ctx, tr, x, y + s + g, s, s, "A", mc.options.leftKey.isPressed(), ac);
        key(ctx, tr, x + s + g, y + s + g, s, s, "S", mc.options.backKey.isPressed(), ac);
        key(ctx, tr, x + 2 * (s + g), y + s + g, s, s, "D", mc.options.rightKey.isPressed(), ac);
        float bw = (w - g) / 2f;
        key(ctx, tr, x, y + 2 * (s + g), bw, s, "LMB " + cps(LMB), mc.options.attackKey.isPressed(), ac);
        key(ctx, tr, x + bw + g, y + 2 * (s + g), bw, s, "RMB " + cps(RMB), mc.options.useKey.isPressed(), ac);
        key(ctx, tr, x, y + 3 * (s + g), w, sp, "SPACE", mc.options.jumpKey.isPressed(), ac);
    }

    private static void armor(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        List<ItemStack> items = new ArrayList<>();
        for (EquipmentSlot sl : slots) {
            ItemStack st = mc.player.getEquippedStack(sl);
            if (!st.isEmpty()) items.add(st);
        }
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        if (items.isEmpty()) {
            if (!editing) return;
            items.add(new ItemStack(Items.DIAMOND_HELMET));
            items.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
        }
        float k = RenderUtil.k, pad = 8 * k, ic = 18 * k, row = 22 * k;
        float w = pad * 2 + ic + 6 * k + RenderUtil.tw(tr, "100%", false);
        float h = pad * 2 + items.size() * row - 4 * k;
        e.place(w, h);
        panelBg(ctx, e.module, e.x, e.y, w, h, 10 * k);
        for (int i = 0; i < items.size(); i++) {
            ItemStack st = items.get(i);
            float iy = e.y + pad + i * row;
            RenderUtil.item(ctx, st, e.x + pad, iy, ic);
            if (st.isDamageable()) {
                int left = st.getMaxDamage() - st.getDamage();
                float f = Math.max(0f, Math.min(1f, left / (float) st.getMaxDamage()));
                int col = RenderUtil.lerpColor(0xFFE04040, 0xFF50E878, f);
                RenderUtil.text(ctx, tr, (int) (f * 100) + "%", e.x + pad + ic + 6 * k, iy + (ic - RenderUtil.th()) / 2f, col, false);
            }
        }
    }

    private static void totems(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        int count = 0;
        PlayerInventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.isOf(Items.TOTEM_OF_UNDYING)) count += s.getCount();
        }
        float k = RenderUtil.k, pad = 8 * k, ic = 18 * k;
        String t = "x" + count;
        float w = pad * 2 + ic + 6 * k + RenderUtil.tw(tr, t, true);
        float h = pad * 2 + ic;
        e.place(w, h);
        panelBg(ctx, e.module, e.x, e.y, w, h, 10 * k);
        RenderUtil.item(ctx, new ItemStack(Items.TOTEM_OF_UNDYING), e.x + pad, e.y + pad, ic);
        RenderUtil.text(ctx, tr, t, e.x + pad + ic + 6 * k, e.y + pad + (ic - RenderUtil.th()) / 2f,
                count == 0 ? 0xFFFF5555 : Config.hudColor(), true);
    }

    private static void gps(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        if (!Config.gpsActive && !editing) return;

        float k = RenderUtil.k, pad = 8 * k, arrowBox = 16 * k;
        int tx = Config.gpsActive ? Config.gpsX : 120;
        int tz = Config.gpsActive ? Config.gpsZ : -80;

        double dx = (tx + 0.5) - mc.player.getX();
        double dz = (tz + 0.5) - mc.player.getZ();
        int dist = (int) Math.round(Math.hypot(dx, dz));

        // Target yaw in Minecraft degrees (0 = +Z, 90 = -X, -90 = +X, 180 = -Z)
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        float relAngle = (float) (targetYaw - mc.player.getYaw());

        String info = "GPS  " + tx + ", " + tz + "  " + dist + "m";
        float w = pad + arrowBox + 6 * k + RenderUtil.tw(tr, info, true) + pad;
        float h = 24 * k;
        e.place(w, h);

        panelBg(ctx, e.module, e.x, e.y, w, h, 9 * k);
        int accent = Config.hudColor();
        int txt = Config.textColor();

        // Rotating arrow pointing toward target
        float acx = e.x + pad + arrowBox / 2f;
        float acy = e.y + h / 2f;
        var ms = ctx.getMatrices();
        ms.pushMatrix();
        ms.translate(acx, acy);
        ms.rotate((float) Math.toRadians(relAngle));
        // Draw crisp pointer triangle using thin horizontal slices
        int s = Math.max(3, Math.round(5.5f * k));
        for (int row = -s; row <= s; row++) {
            float t = (row + s) / (float) (2 * s); // 0 at tip (top), 1 at base (bottom)
            int halfW = Math.max(1, Math.round(t * s * 0.75f));
            ctx.fill(-halfW, row, halfW, row + 1, accent);
        }
        ms.popMatrix();

        RenderUtil.text(ctx, tr, info, e.x + pad + arrowBox + 6 * k, e.y + (h - RenderUtil.th()) / 2f, txt, true);
    }

    private static void locator(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        List<Locator.Entry> list = new ArrayList<>(Locator.FOUND);
        if (list.isEmpty()) {
            if (!editing) {
                float k = RenderUtil.k, pad = 8 * k;
                String empty = "Locator: none nearby";
                float w = pad * 2 + RenderUtil.tw(tr, empty, false);
                float h = pad * 2 + RenderUtil.th();
                e.place(w, h);
                panelBg(ctx, e.module, e.x, e.y, w, h, 10 * k);
                RenderUtil.text(ctx, tr, empty, e.x + pad, e.y + pad, 0xFFB0B0B8, false);
                return;
            }
            list.add(new Locator.Entry("Spawner", 0xFFFF5555, new net.minecraft.util.math.BlockPos(120, 42, -85), 34));
            list.add(new Locator.Entry("Village", 0xFF55FF55, new net.minecraft.util.math.BlockPos(240, 68, 15), 92));
        }
        float k = RenderUtil.k, pad = 9 * k, row = 15 * k, titleH = 16 * k;
        float maxW = RenderUtil.tw(tr, "Locator (" + Config.LOCATOR_FILTER.value() + ")", true);
        List<String> cats = new ArrayList<>(), coords = new ArrayList<>();
        for (Locator.Entry en : list) {
            String c = "[" + en.category() + "] ";
            String s = en.pos().getX() + " " + en.pos().getY() + " " + en.pos().getZ() + " (" + en.dist() + "m)";
            cats.add(c);
            coords.add(s);
            maxW = Math.max(maxW, RenderUtil.tw(tr, c, true) + RenderUtil.tw(tr, s, false));
        }
        float w = pad * 2 + maxW;
        float h = pad * 2 + titleH + list.size() * row - 2 * k;
        e.place(w, h);
        panelBg(ctx, e.module, e.x, e.y, w, h, 10 * k);
        RenderUtil.text(ctx, tr, "Locator (" + Config.LOCATOR_FILTER.value() + ")", e.x + pad, e.y + pad - 1 * k, Config.hudColor(), true);
        int txt = Config.textColor();
        for (int i = 0; i < list.size(); i++) {
            float ry = e.y + pad + titleH + i * row;
            String c = cats.get(i);
            RenderUtil.text(ctx, tr, c, e.x + pad, ry, list.get(i).color(), true);
            RenderUtil.text(ctx, tr, coords.get(i), e.x + pad + RenderUtil.tw(tr, c, true), ry, txt, false);
        }
    }

    private static void pickups(Elem e, DrawContext ctx, MinecraftClient mc, TextRenderer tr) {
        long now = System.currentTimeMillis();
        PICKUPS.removeIf(p -> now - p.time() > 4000);
        boolean editing = mc.currentScreen instanceof GoldiScreen || mc.currentScreen instanceof ChatScreen;
        List<Pickup> list = new ArrayList<>(PICKUPS);
        if (list.isEmpty()) {
            if (!editing) return;
            list.add(new Pickup("+3 Diamond", now));
        }
        float k = RenderUtil.k, pad = 8 * k, row = 15 * k;
        float tw = 0;
        for (Pickup p : list) tw = Math.max(tw, RenderUtil.tw(tr, p.text(), false));
        float w = pad * 2 + tw;
        float h = pad * 2 + list.size() * row - 2 * k;
        e.place(w, h);
        panelBg(ctx, e.module, e.x, e.y, w, h, 10 * k);
        int txt = Config.textColor();
        for (int i = 0; i < list.size(); i++) {
            Pickup p = list.get(list.size() - 1 - i);
            long age = now - p.time();
            float f = age > 3000 ? Math.max(0.1f, (4000 - age) / 1000f) : 1f;
            RenderUtil.text(ctx, tr, p.text(), e.x + pad, e.y + pad + i * row, RenderUtil.alpha(txt, f), false);
        }
    }

    private static void updateClicks(MinecraftClient mc) {
        if (mc.currentScreen != null) {
            lastL = lastR = false;
            return;
        }
        long h = mc.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        long now = System.currentTimeMillis();
        if (l && !lastL) LMB.addLast(now);
        if (r && !lastR) RMB.addLast(now);
        lastL = l;
        lastR = r;
    }

    private static int cps(Deque<Long> q) {
        long now = System.currentTimeMillis();
        while (!q.isEmpty() && now - q.peekFirst() > 1000) q.pollFirst();
        return q.size();
    }

    private static int ping(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? 0 : e.getLatency();
    }
}
