package com.pvpvisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GoldiScreen extends Screen {
    private static final float W = 420, H = 296, ROW_H = 27, COL_W = 190, PAD = 14, TOP = 42, FOOT = 10;

    private static Config.Category tab = Config.Category.VISUALS;
    private static float savedOx = -1, savedOy = -1;

    private int scrollRow;
    private Config.Module binding;
    private Config.Module colorPopup;
    private int colorSlot = 0; // 0 = Color 1, 1 = Color 2
    private int pickerDrag = 0; // 1 = SV, 2 = Hue

    private Config.Module settingsPopup; // RMB popup for SwingAnim / SkyFx / HitEffect / HUD elems
    private int activeSlider = -1;
    private int gpsField = -1; // 0 = X, 1 = Z
    private String gpsXStr = "0", gpsZStr = "0";
    private boolean macroFocused = false;
    private String macroStr = "";

    private boolean menuDrag = false;
    private float menuDragOffX, menuDragOffY;
    private Hud.Elem dragging;
    private float ox, oy;

    public GoldiScreen() {
        super(Text.literal("goldy"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        Config.save();
        Hud.savePositions();
    }

    private float k() { return RenderUtil.k; }

    private void layout() {
        float k = k();
        if (savedOx < 0 || savedOy < 0) {
            ox = (RenderUtil.fbW - W * k) / 2f;
            oy = (RenderUtil.fbH - H * k) / 2f;
        } else {
            ox = Math.max(0, Math.min(savedOx, Math.max(0, RenderUtil.fbW - W * k)));
            oy = Math.max(0, Math.min(savedOy, Math.max(0, RenderUtil.fbH - H * k)));
        }
    }

    private List<Config.Module> list() {
        List<Config.Module> l = new ArrayList<>();
        for (Config.Module m : Config.ALL) if (m.category == tab) l.add(m);
        return l;
    }

    private int visibleRows() { return (int) ((H - TOP - FOOT) / ROW_H); }
    private int maxScroll(int n) { return Math.max(0, (n + 1) / 2 - visibleRows()); }

    private boolean rowVisible(int i) {
        int row = i / 2 - scrollRow;
        return row >= 0 && row < visibleRows();
    }

    private float[] rowRect(int i) {
        int row = i / 2 - scrollRow;
        float x = ox + (PAD + (i % 2) * (COL_W + 12)) * k();
        float y = oy + (TOP + row * ROW_H) * k();
        return new float[]{x, y, COL_W * k(), (ROW_H - 4) * k()};
    }

    private float tabX() { return ox + (W * k() - 264 * k()) / 2f; }

    private boolean hasRmbSettings(Config.Module m) {
        return m.isHudElem || m == Config.SWING_ANIM || m == Config.SKY_FX || m == Config.HIT_EFFECT || m == Config.ASPECT_RATIO || m == Config.MACRO;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        RenderUtil.begin(ctx, mc);
        layout();
        TextRenderer tr = textRenderer;
        float k = k();
        float nmx = mx * RenderUtil.guiScale, nmy = my * RenderUtil.guiScale;
        int accent = Config.hudColor();
        int[] tc = Config.themeCols();

        ctx.fill(0, 0, RenderUtil.fbW, RenderUtil.fbH, 0x40000000);
        RenderUtil.rrect(ctx, ox - 2 * k, oy - 2 * k, W * k + 4 * k, H * k + 4 * k, 16 * k, (accent & 0xFFFFFF) | 0x38000000);
        RenderUtil.rrect(ctx, ox, oy, W * k, H * k, 14 * k, tc[0]);

        RenderUtil.rrect(ctx, ox + 10 * k, oy + 12 * k, 10 * k, 10 * k, 5 * k, 0xFFFF5F57);
        RenderUtil.text(ctx, tr, "goldy", ox + 27 * k, oy + 12.5f * k, accent, true);

        // 4 tabs
        float tx = tabX(), tw = 66 * k;
        RenderUtil.rrect(ctx, tx - 3 * k, oy + 5 * k, 264 * k + 6 * k, 28 * k, 14 * k, tc[3]);
        Config.Category[] cats = Config.Category.values();
        for (int i = 0; i < cats.length; i++) {
            float bx = tx + i * tw;
            boolean sel = cats[i] == tab;
            if (sel) RenderUtil.rrect(ctx, bx, oy + 8 * k, tw, 22 * k, 11 * k, tc[4]);
            String label = cats[i].label;
            float lw = RenderUtil.tw(tr, label, sel);
            RenderUtil.text(ctx, tr, label, bx + (tw - lw) / 2f, oy + 8 * k + (22 * k - RenderUtil.th()) / 2f,
                    sel ? tc[5] : tc[6], sel);
        }

        // G badge
        float bd = 18 * k;
        RenderUtil.rrect(ctx, ox + W * k - 14 * k - bd, oy + 8 * k, bd, bd, bd / 2f, accent);
        float gw = RenderUtil.tw(tr, "G", true);
        RenderUtil.text(ctx, tr, "G", ox + W * k - 14 * k - bd + (bd - gw) / 2f, oy + 8 * k + (bd - RenderUtil.th()) / 2f, 0xFF141414, true);

        if (tab == Config.Category.THEMES) {
            renderThemes(ctx, tr, k, nmx, nmy, tc, accent);
        } else {
            renderModules(ctx, tr, k, nmx, nmy, tc, accent);
        }

        if (colorPopup != null) {
            renderColorPicker(ctx, tr, k, accent);
        } else if (settingsPopup != null) {
            renderSettingsPopup(ctx, tr, k, accent, tc);
        }

        RenderUtil.end(ctx);
    }

    private void renderThemes(DrawContext ctx, TextRenderer tr, float k, float nmx, float nmy, int[] tc, int accent) {
        int[] swatches = {
                0xFFFFFFFF, 0xFF141418, 0xAAFFFFFF, 0x9916161C,
                0xFFFFB6D5, 0xFFB59CFF, 0xFF2874A6, 0xFF2ECC71,
                0xFFE67E22, 0xFF1B264F
        };
        float cw = 186 * k, ch = 36 * k;
        for (int i = 0; i < Config.THEME_NAMES.length; i++) {
            int col = i % 2, row = i / 2;
            float x = ox + (PAD + col * 198) * k;
            float y = oy + (TOP + 4 + row * 42) * k;
            boolean sel = Config.menuTheme == i;
            boolean hov = nmx >= x && nmx < x + cw && nmy >= y && nmy < y + ch;
            if (sel) RenderUtil.rrect(ctx, x - 1.5f * k, y - 1.5f * k, cw + 3 * k, ch + 3 * k, 9 * k, accent);
            RenderUtil.rrect(ctx, x, y, cw, ch, 8 * k, hov ? tc[2] : tc[1]);
            RenderUtil.rrect(ctx, x + 5 * k, y + 5 * k, 26 * k, ch - 10 * k, 6 * k, swatches[i]);
            RenderUtil.text(ctx, tr, Config.THEME_NAMES[i], x + 38 * k, y + (ch - RenderUtil.th()) / 2f, tc[5], sel);
        }
        // Quick button to open 2-Color Mix Palette for Menu & Watermarks
        float bx = ox + PAD * k, by = oy + (TOP + 4 + 5 * 42) * k, bw = W * k - PAD * 2 * k, bh = 26 * k;
        RenderUtil.rrect(ctx, bx, by, bw, bh, 8 * k, tc[1]);
        String lbl = "Mix 2 Colors (Menu & Watermarks)";
        RenderUtil.text(ctx, tr, lbl, bx + (bw - RenderUtil.tw(tr, lbl, true)) / 2f, by + (bh - RenderUtil.th()) / 2f, accent, true);
    }

    private void renderModules(DrawContext ctx, TextRenderer tr, float k, float nmx, float nmy, int[] tc, int accent) {
        List<Config.Module> mods = list();
        scrollRow = Math.max(0, Math.min(scrollRow, maxScroll(mods.size())));
        boolean noPopup = colorPopup == null && settingsPopup == null;
        for (int i = 0; i < mods.size(); i++) {
            if (!rowVisible(i)) continue;
            Config.Module m = mods.get(i);
            float[] r = rowRect(i);
            float rx = r[0], ry = r[1], rw = r[2], rh = r[3];
            boolean hov = noPopup && nmx >= rx && nmx < rx + rw && nmy >= ry && nmy < ry + rh;
            RenderUtil.rrect(ctx, rx, ry, rw, rh, 7 * k, hov ? tc[2] : tc[1]);
            float ty = ry + (rh - RenderUtil.th()) / 2f;
            RenderUtil.text(ctx, tr, m.name, rx + 10 * k, ty, m.placeholder ? tc[6] : tc[5], false);

            if (binding == m) {
                String s = "press a key...";
                RenderUtil.text(ctx, tr, s, rx + rw - 10 * k - RenderUtil.tw(tr, s, false), ty, accent, false);
            } else if (m.isOption()) {
                String v = m.value();
                float pw = RenderUtil.tw(tr, v, false) + (m.isColor ? 26 * k : 16 * k);
                float ph = 18 * k;
                float px = rx + rw - 8 * k - pw;
                RenderUtil.rrect(ctx, px, ry + (rh - ph) / 2f, pw, ph, 9 * k, tc[3]);
                if (m.isColor) {
                    int c = 0xFF000000 | Config.color(m, System.currentTimeMillis(), 0f);
                    RenderUtil.rrect(ctx, px + 5 * k, ry + (rh - 10 * k) / 2f, 10 * k, 10 * k, 5 * k, c);
                    RenderUtil.text(ctx, tr, v, px + 19 * k, ty, accent, false);
                } else {
                    RenderUtil.text(ctx, tr, v, px + 8 * k, ty, accent, false);
                }
            } else {
                m.anim += ((m.enabled ? 1f : 0f) - m.anim) * 0.3f;
                float sw = 28 * k, sh = 14 * k;
                float sx = rx + rw - 10 * k - sw, sy = ry + (rh - sh) / 2f;
                RenderUtil.rrect(ctx, sx, sy, sw, sh, sh / 2f, RenderUtil.lerpColor(tc[3], accent, m.anim));
                float kn = sh - 4 * k;
                float kx = sx + 2 * k + (sw - 4 * k - kn) * m.anim;
                RenderUtil.rrect(ctx, kx, sy + 2 * k, kn, kn, kn / 2f, 0xFFFFFFFF);
                if (m.bind >= 0) {
                    String b = Config.bindName(m.bind);
                    RenderUtil.text(ctx, tr, b, sx - 8 * k - RenderUtil.tw(tr, b, false), ty, tc[6], false);
                } else if (hasRmbSettings(m)) {
                    RenderUtil.text(ctx, tr, "...", sx - 12 * k, ty - 1 * k, tc[6], false);
                }
            }
        }
    }

    // ---------- RMB Settings Popup (Sliders & HUD BG Style) ----------
    private float[] settingsRect() {
        float k = k();
        float pw = 216 * k;
        int count = sliderCount(settingsPopup);
        float ph = (settingsPopup == Config.GPS ? 168 : (settingsPopup == Config.MACRO ? 124 : (settingsPopup.isHudElem ? 84 : (46 + count * 30)))) * k;
        return new float[]{ox + (W * k - pw) / 2f, oy + (H * k - ph) / 2f, pw, ph};
    }

    private int sliderCount(Config.Module m) {
        if (m == Config.SWING_ANIM) return 4;
        if (m == Config.SKY_FX || m == Config.HIT_EFFECT) return 2;
        if (m == Config.ASPECT_RATIO) return 1;
        return 0;
    }

    private String sliderName(Config.Module m, int idx) {
        if (m == Config.SWING_ANIM) return switch (idx) {
            case 0 -> "Hand X";
            case 1 -> "Hand Y";
            case 2 -> "Hand Z";
            default -> "Hand Scale";
        };
        if (m == Config.SKY_FX) return idx == 0 ? "Count" : "Size";
        if (m == Config.ASPECT_RATIO) return "Custom Ratio";
        return idx == 0 ? "Count" : "Size";
    }

    private float sliderNorm(Config.Module m, int idx) {
        if (m == Config.SWING_ANIM) return switch (idx) {
            case 0 -> (Config.handX + 0.5f) / 1.0f;
            case 1 -> (Config.handY + 0.5f) / 1.0f;
            case 2 -> (Config.handZ + 0.5f) / 1.0f;
            default -> (Config.handScale - 0.5f) / 1.0f;
        };
        if (m == Config.SKY_FX) return idx == 0 ? (Config.skyCount - 10f) / 140f : (Config.skySize - 0.06f) / 0.44f;
        if (m == Config.ASPECT_RATIO) return (Config.aspectRatio - 0.5f) / 2.5f;
        return idx == 0 ? (Config.hitCount - 2f) / 18f : (Config.hitSize - 0.06f) / 0.29f;
    }

    private String sliderValStr(Config.Module m, int idx) {
        if (m == Config.SWING_ANIM) return switch (idx) {
            case 0 -> String.format(Locale.ROOT, "%.2f", Config.handX);
            case 1 -> String.format(Locale.ROOT, "%.2f", Config.handY);
            case 2 -> String.format(Locale.ROOT, "%.2f", Config.handZ);
            default -> Math.round(Config.handScale * 100) + "%";
        };
        if (m == Config.SKY_FX) return idx == 0 ? String.valueOf(Math.round(Config.skyCount)) : String.format(Locale.ROOT, "%.2f", Config.skySize);
        if (m == Config.ASPECT_RATIO) return String.format(Locale.ROOT, "%.2f", Config.aspectRatio);
        return idx == 0 ? String.valueOf(Math.round(Config.hitCount)) : String.format(Locale.ROOT, "%.2f", Config.hitSize);
    }

    private void setSliderNorm(Config.Module m, int idx, float t) {
        t = Math.max(0f, Math.min(1f, t));
        if (m == Config.SWING_ANIM) {
            switch (idx) {
                case 0 -> Config.handX = -0.5f + t;
                case 1 -> Config.handY = -0.5f + t;
                case 2 -> Config.handZ = -0.5f + t;
                default -> Config.handScale = 0.5f + t;
            }
        } else if (m == Config.SKY_FX) {
            if (idx == 0) Config.skyCount = 10f + t * 140f;
            else Config.skySize = 0.06f + t * 0.44f;
        } else if (m == Config.ASPECT_RATIO) {
            Config.aspectRatio = 0.5f + t * 2.5f;
            Config.ASPECT_MODE.index = 3;
        } else if (m == Config.HIT_EFFECT) {
            if (idx == 0) Config.hitCount = 2f + t * 18f;
            else Config.hitSize = 0.06f + t * 0.29f;
        }
    }

    private void renderSettingsPopup(DrawContext ctx, TextRenderer tr, float k, int accent, int[] tc) {
        float[] r = settingsRect();
        float px = r[0], py = r[1], pw = r[2], ph = r[3];
        RenderUtil.rrect(ctx, px - 2 * k, py - 2 * k, pw + 4 * k, ph + 4 * k, 12 * k, (accent & 0xFFFFFF) | 0x60000000);
        RenderUtil.rrect(ctx, px, py, pw, ph, 10 * k, tc[0]);
        RenderUtil.text(ctx, tr, settingsPopup.name + " Settings", px + 10 * k, py + 9 * k, accent, true);

        if (settingsPopup == Config.MACRO) {
            RenderUtil.text(ctx, tr, "Chat Message / Command", px + 10 * k, py + 26 * k, tc[6], false);
            float fx = px + 10 * k, fy = py + 40 * k, fw = pw - 20 * k, fh = 24 * k;
            RenderUtil.rrect(ctx, fx, fy, fw, fh, 6 * k, macroFocused ? tc[2] : tc[1]);
            if (macroFocused) RenderUtil.rrect(ctx, fx, fy + fh - 2 * k, fw, 2 * k, 1 * k, accent);
            String disp = macroStr + (macroFocused ? "_" : "");
            if (disp.isEmpty()) disp = "/spawn";
            while (disp.length() > 1 && RenderUtil.tw(tr, disp, false) > fw - 12 * k) {
                disp = disp.substring(1);
            }
            RenderUtil.text(ctx, tr, disp, fx + 6 * k, fy + (fh - RenderUtil.th()) / 2f,
                    macroStr.isEmpty() && !macroFocused ? tc[6] : tc[5], false);

            float bw = (pw - 26 * k) / 2f, bh = 24 * k, by = fy + fh + 12 * k;
            boolean isBind = (binding == Config.MACRO);
            RenderUtil.rrect(ctx, fx, by, bw, bh, 6 * k, isBind ? accent : tc[1]);
            String bLbl = isBind ? "Press key..." : ("Key: " + (Config.MACRO.bind < 0 ? "NONE" : Config.bindName(Config.MACRO.bind)));
            RenderUtil.text(ctx, tr, bLbl, fx + (bw - RenderUtil.tw(tr, bLbl, isBind)) / 2f,
                    by + (bh - RenderUtil.th()) / 2f, isBind ? 0xFF101014 : tc[5], isBind);

            float sx = fx + bw + 6 * k;
            RenderUtil.rrect(ctx, sx, by, bw, bh, 6 * k, accent);
            String sLbl = "Save";
            RenderUtil.text(ctx, tr, sLbl, sx + (bw - RenderUtil.tw(tr, sLbl, true)) / 2f,
                    by + (bh - RenderUtil.th()) / 2f, 0xFF101014, true);

            RenderUtil.text(ctx, tr, "Tip: Backspace clears keybind", px + 10 * k, by + bh + 10 * k, tc[6], false);
            return;
        }

        if (settingsPopup == Config.GPS) {
            // X and Z input boxes
            float fw = (pw - 26 * k) / 2f, fh = 22 * k, fy = py + 28 * k;
            float x1 = px + 10 * k, x2 = px + 16 * k + fw;
            RenderUtil.rrect(ctx, x1, fy, fw, fh, 6 * k, gpsField == 0 ? tc[2] : tc[1]);
            if (gpsField == 0) RenderUtil.rrect(ctx, x1, fy + fh - 2 * k, fw, 2 * k, 1 * k, accent);
            String xs = "X: " + gpsXStr + (gpsField == 0 ? "_" : "");
            RenderUtil.text(ctx, tr, xs, x1 + 6 * k, fy + (fh - RenderUtil.th()) / 2f, tc[5], false);

            RenderUtil.rrect(ctx, x2, fy, fw, fh, 6 * k, gpsField == 1 ? tc[2] : tc[1]);
            if (gpsField == 1) RenderUtil.rrect(ctx, x2, fy + fh - 2 * k, fw, 2 * k, 1 * k, accent);
            String zs = "Z: " + gpsZStr + (gpsField == 1 ? "_" : "");
            RenderUtil.text(ctx, tr, zs, x2 + 6 * k, fy + (fh - RenderUtil.th()) / 2f, tc[5], false);

            // Set Here & Active toggle buttons
            float by1 = fy + fh + 8 * k, bh1 = 22 * k;
            RenderUtil.rrect(ctx, x1, by1, fw, bh1, 6 * k, tc[1]);
            String hLbl = "Set Here";
            RenderUtil.text(ctx, tr, hLbl, x1 + (fw - RenderUtil.tw(tr, hLbl, false)) / 2f, by1 + (bh1 - RenderUtil.th()) / 2f, accent, false);

            RenderUtil.rrect(ctx, x2, by1, fw, bh1, 6 * k, Config.gpsActive ? accent : tc[1]);
            String aLbl = Config.gpsActive ? "GPS: ON" : "GPS: OFF";
            RenderUtil.text(ctx, tr, aLbl, x2 + (fw - RenderUtil.tw(tr, aLbl, true)) / 2f, by1 + (bh1 - RenderUtil.th()) / 2f,
                    Config.gpsActive ? 0xFF101014 : tc[5], true);

            // Apply button
            float by2 = by1 + bh1 + 6 * k;
            RenderUtil.rrect(ctx, x1, by2, pw - 20 * k, 20 * k, 6 * k, tc[3]);
            String apLbl = "Apply Coordinates";
            RenderUtil.text(ctx, tr, apLbl, px + (pw - RenderUtil.tw(tr, apLbl, true)) / 2f, by2 + (20 * k - RenderUtil.th()) / 2f, accent, true);

            // Background style
            RenderUtil.text(ctx, tr, "Background Style", px + 10 * k, by2 + 26 * k, tc[6], false);
            String[] opts = {"Theme", "Glass", "No BG"};
            float bw = (pw - 28 * k) / 3f, bh = 22 * k, by = by2 + 40 * k;
            for (int i = 0; i < 3; i++) {
                float bx = px + 10 * k + i * (bw + 4 * k);
                boolean sel = settingsPopup.hudBgStyle == i;
                RenderUtil.rrect(ctx, bx, by, bw, bh, 6 * k, sel ? accent : tc[1]);
                RenderUtil.text(ctx, tr, opts[i], bx + (bw - RenderUtil.tw(tr, opts[i], sel)) / 2f,
                        by + (bh - RenderUtil.th()) / 2f, sel ? 0xFF101014 : tc[5], sel);
            }
            return;
        }

        if (settingsPopup.isHudElem) {
            RenderUtil.text(ctx, tr, "Background Style", px + 10 * k, py + 28 * k, tc[6], false);
            String[] opts = {"Theme", "Glass", "No BG"};
            float bw = (pw - 28 * k) / 3f, bh = 24 * k, by = py + 44 * k;
            for (int i = 0; i < 3; i++) {
                float bx = px + 10 * k + i * (bw + 4 * k);
                boolean sel = settingsPopup.hudBgStyle == i;
                RenderUtil.rrect(ctx, bx, by, bw, bh, 6 * k, sel ? accent : tc[1]);
                RenderUtil.text(ctx, tr, opts[i], bx + (bw - RenderUtil.tw(tr, opts[i], sel)) / 2f,
                        by + (bh - RenderUtil.th()) / 2f, sel ? 0xFF101014 : tc[5], sel);
            }
            return;
        }

        int count = sliderCount(settingsPopup);
        for (int i = 0; i < count; i++) {
            float sy = py + (32 + i * 30) * k;
            float sx = px + 12 * k, sw = pw - 24 * k;
            String lbl = sliderName(settingsPopup, i);
            String val = sliderValStr(settingsPopup, i);
            RenderUtil.text(ctx, tr, lbl, sx, sy, tc[5], false);
            RenderUtil.text(ctx, tr, val, sx + sw - RenderUtil.tw(tr, val, false), sy, accent, false);

            float barY = sy + 14 * k, barH = 5 * k;
            float norm = sliderNorm(settingsPopup, i);
            RenderUtil.rrect(ctx, sx, barY, sw, barH, 2.5f * k, tc[3]);
            RenderUtil.rrect(ctx, sx, barY, Math.max(barH, sw * norm), barH, 2.5f * k, accent);
            RenderUtil.rrect(ctx, sx + sw * norm - 4 * k, barY - 2.5f * k, 8 * k, 10 * k, 4 * k, 0xFFFFFFFF);
        }
    }

    // ---------- 2-Color Mix + Neon Color Picker Popup ----------
    private float[] pickerRect() {
        float k = k();
        float pw = 210 * k, ph = 224 * k;
        return new float[]{ox + (W * k - pw) / 2f, oy + (H * k - ph) / 2f, pw, ph};
    }

    private void renderColorPicker(DrawContext ctx, TextRenderer tr, float k, int accent) {
        float[] pr = pickerRect();
        float px = pr[0], py = pr[1], pw = pr[2], ph = pr[3];
        RenderUtil.rrect(ctx, px - 2 * k, py - 2 * k, pw + 4 * k, ph + 4 * k, 12 * k, (accent & 0xFFFFFF) | 0x60000000);
        RenderUtil.rrect(ctx, px, py, pw, ph, 10 * k, 0xF8151519);

        RenderUtil.text(ctx, tr, colorPopup.name, px + 10 * k, py + 8 * k, 0xFFFFFFFF, true);

        // Color 1 / Color 2 selector tabs
        float sx = px + 10 * k, sw = pw - 20 * k;
        float tabY = py + 24 * k, tabW = (sw - 6 * k) / 2f, tabH = 18 * k;
        RenderUtil.rrect(ctx, sx, tabY, tabW, tabH, 5 * k, colorSlot == 0 ? 0xFF343440 : 0xFF202028);
        RenderUtil.rrect(ctx, sx + 5 * k, tabY + 4 * k, 10 * k, 10 * k, 5 * k, 0xFF000000 | colorPopup.customRgb());
        RenderUtil.text(ctx, tr, "Color 1", sx + 19 * k, tabY + (tabH - RenderUtil.th()) / 2f, 0xFFFFFFFF, colorSlot == 0);

        float t2x = sx + tabW + 6 * k;
        RenderUtil.rrect(ctx, t2x, tabY, tabW, tabH, 5 * k, colorSlot == 1 ? 0xFF343440 : 0xFF202028);
        RenderUtil.rrect(ctx, t2x + 5 * k, tabY + 4 * k, 10 * k, 10 * k, 5 * k, 0xFF000000 | colorPopup.customRgb2());
        RenderUtil.text(ctx, tr, "Color 2", t2x + 19 * k, tabY + (tabH - RenderUtil.th()) / 2f, 0xFFFFFFFF, colorSlot == 1);

        float curH = colorSlot == 0 ? colorPopup.hue : colorPopup.hue2;
        float curS = colorSlot == 0 ? colorPopup.sat : colorPopup.sat2;
        float curV = colorSlot == 0 ? colorPopup.val : colorPopup.val2;

        // SV Square
        float sy = tabY + tabH + 8 * k, sh = 96 * k;
        int cols = 18, rows = 12;
        float cw = sw / cols, ch = sh / rows;
        for (int r = 0; r < rows; r++) {
            float v = 1f - (r + 0.5f) / rows;
            for (int c = 0; c < cols; c++) {
                float s = (c + 0.5f) / cols;
                int rgb = 0xFF000000 | MathHelper.hsvToRgb(curH, s, v);
                ctx.fill(Math.round(sx + c * cw), Math.round(sy + r * ch),
                        Math.round(sx + (c + 1) * cw), Math.round(sy + (r + 1) * ch), rgb);
            }
        }
        float cx = sx + curS * sw, cy = sy + (1f - curV) * sh;
        RenderUtil.rrect(ctx, cx - 4 * k, cy - 4 * k, 8 * k, 8 * k, 4 * k, 0xFFFFFFFF);
        RenderUtil.rrect(ctx, cx - 2.5f * k, cy - 2.5f * k, 5 * k, 5 * k, 2.5f * k, 0xFF000000 | MathHelper.hsvToRgb(curH, curS, curV));

        // Hue Bar
        float hy = sy + sh + 9 * k, hh = 12 * k;
        int hSteps = 36;
        float hStepW = sw / hSteps;
        for (int i = 0; i < hSteps; i++) {
            int rgb = 0xFF000000 | MathHelper.hsvToRgb(i / (float) hSteps, 1f, 1f);
            ctx.fill(Math.round(sx + i * hStepW), Math.round(hy),
                    Math.round(sx + (i + 1) * hStepW), Math.round(hy + hh), rgb);
        }
        float hCur = sx + curH * sw;
        RenderUtil.rrect(ctx, hCur - 2 * k, hy - 2 * k, 4 * k, hh + 4 * k, 2 * k, 0xFFFFFFFF);

        // 3 bottom buttons: Mix 2, Neon, Preset
        float by = hy + hh + 10 * k, bw = (sw - 8 * k) / 3f, bh = 22 * k;
        int mixBg = colorPopup.gradient ? (0xFF000000 | Config.color(colorPopup, System.currentTimeMillis(), 0f)) : 0xFF282830;
        RenderUtil.rrect(ctx, sx, by, bw, bh, 6 * k, mixBg);
        String mLbl = colorPopup.gradient ? "Mix: ON" : "Mix";
        RenderUtil.text(ctx, tr, mLbl, sx + (bw - RenderUtil.tw(tr, mLbl, true)) / 2f, by + (bh - RenderUtil.th()) / 2f,
                colorPopup.gradient ? 0xFF101014 : 0xFFFFFFFF, true);

        float nx = sx + bw + 4 * k;
        int neonBg = colorPopup.neon ? (0xFF000000 | colorPopup.customRgb()) : 0xFF282830;
        RenderUtil.rrect(ctx, nx, by, bw, bh, 6 * k, neonBg);
        String nLbl = colorPopup.neon ? "Neon" : "Normal";
        RenderUtil.text(ctx, tr, nLbl, nx + (bw - RenderUtil.tw(tr, nLbl, true)) / 2f, by + (bh - RenderUtil.th()) / 2f,
                colorPopup.neon ? 0xFF101014 : 0xFFFFFFFF, true);

        float rx = sx + (bw + 4 * k) * 2;
        RenderUtil.rrect(ctx, rx, by, bw, bh, 6 * k, 0xFF282830);
        String rLbl = "Preset";
        RenderUtil.text(ctx, tr, rLbl, rx + (bw - RenderUtil.tw(tr, rLbl, false)) / 2f, by + (bh - RenderUtil.th()) / 2f, 0xFFD0D0D8, false);
    }

    private void updatePicker(double mx, double my) {
        if (colorPopup == null) return;
        float k = k();
        float[] pr = pickerRect();
        float sx = pr[0] + 10 * k, sw = pr[2] - 20 * k;
        float sy = pr[1] + 50 * k, sh = 96 * k;
        if (pickerDrag == 1) {
            float s = (float) Math.max(0, Math.min(1, (mx - sx) / sw));
            float v = (float) Math.max(0, Math.min(1, 1.0 - (my - sy) / sh));
            if (colorSlot == 0) { colorPopup.sat = s; colorPopup.val = v; }
            else { colorPopup.sat2 = s; colorPopup.val2 = v; colorPopup.gradient = true; }
            colorPopup.useCustom = true;
        } else if (pickerDrag == 2) {
            float h = (float) Math.max(0, Math.min(0.999, (mx - sx) / sw));
            if (colorSlot == 0) colorPopup.hue = h;
            else { colorPopup.hue2 = h; colorPopup.gradient = true; }
            colorPopup.useCustom = true;
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mxG = click.x(), myG = click.y();
        int button = click.button();
        MinecraftClient mc = MinecraftClient.getInstance();
        RenderUtil.refresh(mc);
        layout();
        float k = k();
        double mx = mxG * RenderUtil.guiScale, my = myG * RenderUtil.guiScale;

        // 1) Color Picker Popup
        if (colorPopup != null) {
            float[] pr = pickerRect();
            if (mx < pr[0] || mx > pr[0] + pr[2] || my < pr[1] || my > pr[1] + pr[3]) {
                colorPopup = null;
                Config.save();
                return true;
            }
            float sx = pr[0] + 10 * k, sw = pr[2] - 20 * k;
            float tabY = pr[1] + 24 * k, tabW = (sw - 6 * k) / 2f, tabH = 18 * k;
            if (my >= tabY && my <= tabY + tabH) {
                if (mx >= sx && mx <= sx + tabW) colorSlot = 0;
                else if (mx >= sx + tabW + 6 * k && mx <= sx + sw) colorSlot = 1;
                return true;
            }
            float sy = tabY + tabH + 8 * k, sh = 96 * k;
            if (mx >= sx && mx <= sx + sw && my >= sy && my <= sy + sh) {
                pickerDrag = 1;
                updatePicker(mx, my);
                return true;
            }
            float hy = sy + sh + 9 * k, hh = 12 * k;
            if (mx >= sx && mx <= sx + sw && my >= hy - 4 * k && my <= hy + hh + 4 * k) {
                pickerDrag = 2;
                updatePicker(mx, my);
                return true;
            }
            float by = hy + hh + 10 * k, bw = (sw - 8 * k) / 3f, bh = 22 * k;
            if (my >= by && my <= by + bh) {
                if (mx >= sx && mx <= sx + bw) {
                    colorPopup.gradient = !colorPopup.gradient;
                    colorPopup.useCustom = true;
                    Config.save();
                } else if (mx >= sx + bw + 4 * k && mx <= sx + bw * 2 + 4 * k) {
                    colorPopup.neon = !colorPopup.neon;
                    colorPopup.useCustom = true;
                    Config.save();
                } else if (mx >= sx + (bw + 4 * k) * 2 && mx <= sx + sw) {
                    colorPopup.useCustom = false;
                    colorPopup.neon = false;
                    colorPopup.gradient = false;
                    Config.save();
                }
            }
            return true;
        }

        // 2) Settings Popup (Sliders / HUD BG / GPS)
        if (settingsPopup != null) {
            float[] r = settingsRect();
            if (mx < r[0] || mx > r[0] + r[2] || my < r[1] || my > r[1] + r[3]) {
                if (settingsPopup == Config.GPS) applyGpsInputs();
                if (settingsPopup == Config.MACRO) { Config.macroMessage = macroStr; macroFocused = false; }
                settingsPopup = null;
                activeSlider = -1;
                gpsField = -1;
                Config.save();
                return true;
            }
            if (settingsPopup == Config.MACRO) {
                float px = r[0], py = r[1], pw = r[2];
                float fx = px + 10 * k, fy = py + 40 * k, fw = pw - 20 * k, fh = 24 * k;
                if (mx >= fx && mx <= fx + fw && my >= fy && my <= fy + fh) {
                    macroFocused = true;
                    return true;
                }
                float bw = (pw - 26 * k) / 2f, bh = 24 * k, by = fy + fh + 12 * k;
                if (my >= by && my <= by + bh) {
                    if (mx >= fx && mx <= fx + bw) {
                        macroFocused = false;
                        Config.macroMessage = macroStr;
                        binding = Config.MACRO;
                        return true;
                    }
                    float sx = fx + bw + 6 * k;
                    if (mx >= sx && mx <= sx + bw) {
                        Config.macroMessage = macroStr;
                        macroFocused = false;
                        settingsPopup = null;
                        Config.save();
                        return true;
                    }
                }
                macroFocused = false;
                return true;
            }
            if (settingsPopup == Config.GPS) {
                float px = r[0], py = r[1], pw = r[2];
                float fw = (pw - 26 * k) / 2f, fh = 22 * k, fy = py + 28 * k;
                float x1 = px + 10 * k, x2 = px + 16 * k + fw;
                if (my >= fy && my <= fy + fh) {
                    if (mx >= x1 && mx <= x1 + fw) gpsField = 0;
                    else if (mx >= x2 && mx <= x2 + fw) gpsField = 1;
                    return true;
                }
                float by1 = fy + fh + 8 * k, bh1 = 22 * k;
                if (my >= by1 && my <= by1 + bh1) {
                    if (mx >= x1 && mx <= x1 + fw && mc.player != null) {
                        Config.gpsX = (int) Math.floor(mc.player.getX());
                        Config.gpsZ = (int) Math.floor(mc.player.getZ());
                        gpsXStr = Integer.toString(Config.gpsX);
                        gpsZStr = Integer.toString(Config.gpsZ);
                        Config.gpsActive = true;
                        Config.GPS.enabled = true;
                        gpsField = -1;
                        Config.save();
                    } else if (mx >= x2 && mx <= x2 + fw) {
                        applyGpsInputs();
                        Config.gpsActive = !Config.gpsActive;
                        if (Config.gpsActive) Config.GPS.enabled = true;
                        gpsField = -1;
                        Config.save();
                    }
                    return true;
                }
                float by2 = by1 + bh1 + 6 * k;
                if (my >= by2 && my <= by2 + 20 * k && mx >= x1 && mx <= px + pw - 10 * k) {
                    applyGpsInputs();
                    Config.gpsActive = true;
                    Config.GPS.enabled = true;
                    gpsField = -1;
                    Config.save();
                    return true;
                }
                float bw = (pw - 28 * k) / 3f, bh = 22 * k, by = by2 + 40 * k;
                if (my >= by && my <= by + bh) {
                    for (int i = 0; i < 3; i++) {
                        float bx = px + 10 * k + i * (bw + 4 * k);
                        if (mx >= bx && mx <= bx + bw) {
                            settingsPopup.hudBgStyle = i;
                            Config.save();
                            return true;
                        }
                    }
                }
                return true;
            }
            if (settingsPopup.isHudElem) {
                float bw = (r[2] - 28 * k) / 3f, bh = 24 * k, by = r[1] + 44 * k;
                if (my >= by && my <= by + bh) {
                    for (int i = 0; i < 3; i++) {
                        float bx = r[0] + 10 * k + i * (bw + 4 * k);
                        if (mx >= bx && mx <= bx + bw) {
                            settingsPopup.hudBgStyle = i;
                            Config.save();
                            return true;
                        }
                    }
                }
                return true;
            }
            int count = sliderCount(settingsPopup);
            float sx = r[0] + 12 * k, sw = r[2] - 24 * k;
            for (int i = 0; i < count; i++) {
                float sy = r[1] + (32 + i * 30) * k;
                if (mx >= sx - 6 * k && mx <= sx + sw + 6 * k && my >= sy + 8 * k && my <= sy + 24 * k) {
                    activeSlider = i;
                    setSliderNorm(settingsPopup, i, (float) ((mx - sx) / sw));
                    return true;
                }
            }
            return true;
        }

        if (binding != null) {
            if (button >= 2) {
                binding.bind = 1000 + button;
                Config.save();
            }
            binding = null;
            return true;
        }

        // Close dot
        double dx = mx - (ox + 15 * k), dy = my - (oy + 17 * k);
        if (dx * dx + dy * dy <= 49 * k * k) {
            close();
            return true;
        }

        boolean inside = mx >= ox && mx < ox + W * k && my >= oy && my < oy + H * k;
        if (!inside) {
            Hud.Elem e = Hud.elemAt(mx, my);
            if (e != null) {
                if (button == 1) {
                    e.reset();
                    Hud.savePositions();
                } else if (button == 0) {
                    dragging = e;
                }
                return true;
            }
            return super.mouseClicked(click, doubled);
        }

        // Tabs
        float tx = tabX(), tw = 66 * k;
        Config.Category[] cats = Config.Category.values();
        for (int i = 0; i < cats.length; i++) {
            float bx = tx + i * tw;
            if (mx >= bx && mx < bx + tw && my >= oy + 8 * k && my < oy + 30 * k) {
                tab = cats[i];
                scrollRow = 0;
                return true;
            }
        }

        // Drag menu by header bar!
        if (button == 0 && my >= oy && my < oy + 36 * k) {
            menuDrag = true;
            menuDragOffX = (float) mx - ox;
            menuDragOffY = (float) my - oy;
            return true;
        }

        if (tab == Config.Category.THEMES) {
            float cw = 186 * k, ch = 36 * k;
            for (int i = 0; i < Config.THEME_NAMES.length; i++) {
                int col = i % 2, row = i / 2;
                float x = ox + (PAD + col * 198) * k;
                float y = oy + (TOP + 4 + row * 42) * k;
                if (mx >= x && mx < x + cw && my >= y && my < y + ch) {
                    Config.menuTheme = i;
                    Config.save();
                    return true;
                }
            }
            float bx = ox + PAD * k, by = oy + (TOP + 4 + 5 * 42) * k, bw = W * k - PAD * 2 * k, bh = 26 * k;
            if (mx >= bx && mx <= bx + bw && my >= by && my <= by + bh) {
                colorPopup = Config.HUD_COLOR;
                colorSlot = 0;
                return true;
            }
            return true;
        }

        List<Config.Module> mods = list();
        for (int i = 0; i < mods.size(); i++) {
            if (!rowVisible(i)) continue;
            float[] r = rowRect(i);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                Config.Module m = mods.get(i);
                if (button == 2) {
                    if (!m.isOption() && !m.placeholder) binding = m;
                } else if (button == 1 && m.isColor) {
                    colorPopup = m;
                    colorSlot = 0;
                } else if (button == 1 && hasRmbSettings(m)) {
                    settingsPopup = m;
                    if (m == Config.GPS) { gpsXStr = Integer.toString(Config.gpsX); gpsZStr = Integer.toString(Config.gpsZ); gpsField = 0; }
                    if (m == Config.MACRO) { macroStr = Config.macroMessage != null ? Config.macroMessage : ""; macroFocused = true; }
                } else if (m.isOption()) {
                    m.cycle(button == 1 ? -1 : 1);
                } else if (!m.placeholder && button == 0) {
                    m.enabled = !m.enabled;
                }
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dxG, double dyG) {
        double mxG = click.x(), myG = click.y();
        int button = click.button();
        double mx = mxG * RenderUtil.guiScale, my = myG * RenderUtil.guiScale;
        if (pickerDrag != 0 && colorPopup != null) {
            updatePicker(mx, my);
            return true;
        }
        if (activeSlider >= 0 && settingsPopup != null) {
            float k = k();
            float[] r = settingsRect();
            float sx = r[0] + 12 * k, sw = r[2] - 24 * k;
            setSliderNorm(settingsPopup, activeSlider, (float) ((mx - sx) / sw));
            return true;
        }
        if (menuDrag && button == 0) {
            savedOx = (float) mx - menuDragOffX;
            savedOy = (float) my - menuDragOffY;
            layout();
            return true;
        }
        if (dragging != null && button == 0) {
            float s = RenderUtil.guiScale;
            dragging.moveTo(dragging.x + (float) dxG * s, dragging.y + (float) dyG * s);
            return true;
        }
        return super.mouseDragged(click, dxG, dyG);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (pickerDrag != 0) { pickerDrag = 0; Config.save(); return true; }
        if (activeSlider >= 0) { activeSlider = -1; Config.save(); return true; }
        if (menuDrag) { menuDrag = false; return true; }
        if (dragging != null) { dragging = null; Hud.savePositions(); return true; }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (colorPopup != null || settingsPopup != null || tab == Config.Category.THEMES) return true;
        scrollRow -= (int) Math.signum(vertical);
        scrollRow = Math.max(0, Math.min(scrollRow, maxScroll(list().size())));
        return true;
    }

    private void applyGpsInputs() {
        try { Config.gpsX = Integer.parseInt(gpsXStr.isEmpty() || gpsXStr.equals("-") ? "0" : gpsXStr); } catch (NumberFormatException ignored) {}
        try { Config.gpsZ = Integer.parseInt(gpsZStr.isEmpty() || gpsZStr.equals("-") ? "0" : gpsZStr); } catch (NumberFormatException ignored) {}
        gpsXStr = Integer.toString(Config.gpsX);
        gpsZStr = Integer.toString(Config.gpsZ);
    }

    @Override
    public boolean charTyped(CharInput input) {
        char chr = (char) input.codepoint();
        if (settingsPopup == Config.MACRO && macroFocused && binding == null) {
            if (chr >= 32 && chr != 127 && macroStr.length() < 120) {
                macroStr += chr;
                return true;
            }
        }
        if (settingsPopup == Config.GPS && gpsField >= 0) {
            if ((chr >= '0' && chr <= '9') || chr == '-') {
                String cur = gpsField == 0 ? gpsXStr : gpsZStr;
                if (chr == '-' && !cur.isEmpty()) return true;
                if (cur.length() < 8) {
                    if (gpsField == 0) gpsXStr = cur + chr;
                    else gpsZStr = cur + chr;
                }
                return true;
            }
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();
        if (settingsPopup == Config.MACRO && macroFocused && binding == null) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!macroStr.isEmpty()) macroStr = macroStr.substring(0, macroStr.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                Config.macroMessage = macroStr;
                macroFocused = false;
                Config.save();
                return true;
            }
        }
        if (settingsPopup == Config.GPS && gpsField >= 0) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (gpsField == 0 && !gpsXStr.isEmpty()) gpsXStr = gpsXStr.substring(0, gpsXStr.length() - 1);
                else if (gpsField == 1 && !gpsZStr.isEmpty()) gpsZStr = gpsZStr.substring(0, gpsZStr.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_TAB) {
                gpsField = gpsField == 0 ? 1 : 0;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                applyGpsInputs();
                Config.gpsActive = true;
                Config.GPS.enabled = true;
                gpsField = -1;
                Config.save();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && (colorPopup != null || settingsPopup != null)) {
            if (settingsPopup == Config.GPS) applyGpsInputs();
            if (settingsPopup == Config.MACRO) { Config.macroMessage = macroStr; macroFocused = false; }
            colorPopup = null;
            settingsPopup = null;
            gpsField = -1;
            Config.save();
            return true;
        }
        if (binding != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                // cancel
            } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                binding.bind = -1;
            } else {
                binding.bind = keyCode;
            }
            binding = null;
            Config.save();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }
}
