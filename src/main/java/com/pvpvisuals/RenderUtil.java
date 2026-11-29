package com.pvpvisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public final class RenderUtil {
    public static float guiScale = 2f, k = 1f;
    public static int fbW = 1920, fbH = 1080;
    public static boolean smooth = true;

    private static final Identifier FONT = Identifier.of("goldi", "main");
    private static final Identifier BOLD = Identifier.of("goldi", "bold");
    private static final float FONT_Y = 1.8f;

    private RenderUtil() {}

    public static void refresh(MinecraftClient mc) {
        guiScale = (float) mc.getWindow().getScaleFactor();
        fbW = mc.getWindow().getFramebufferWidth();
        fbH = mc.getWindow().getFramebufferHeight();
        k = guiScale / 2f * Config.hudScale();
        smooth = Config.FONT.index == 0;
    }

    /** Switch the draw context to native pixel coordinates. Call end() afterwards. */
    public static void begin(DrawContext ctx, MinecraftClient mc) {
        refresh(mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(1f / guiScale, 1f / guiScale);
    }

    public static void end(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
    }

    // ---------- text ----------
    public static Text styled(String s, boolean bold) {
        if (!smooth) return bold ? Text.literal(s).formatted(Formatting.BOLD) : Text.literal(s);
        Identifier f = bold ? BOLD : FONT;
        return Text.literal(s).styled(st -> st.withFont(new StyleSpriteSource.Font(f)));
    }

    public static float tw(TextRenderer tr, String s, boolean bold) {
        return tr.getWidth(styled(s, bold)) * k;
    }

    public static float th() {
        return 9f * k;
    }

    public static void text(DrawContext ctx, TextRenderer tr, String s, float x, float y, int color, boolean bold) {
        Matrix3x2fStack ms = ctx.getMatrices();
        ms.pushMatrix();
        ms.translate(x, y + (smooth ? FONT_Y * k : 0f));
        ms.scale(k, k);
        ctx.drawText(tr, styled(s, bold), 0, 0, color, false);
        ms.popMatrix();
    }

    // ---------- shapes ----------
    public static void rrect(DrawContext ctx, float fx, float fy, float fw, float fh, float fr, int color) {
        int x1 = Math.round(fx), y1 = Math.round(fy), x2 = Math.round(fx + fw), y2 = Math.round(fy + fh);
        if (x2 <= x1 || y2 <= y1) return;
        int r = Math.min(Math.round(fr), Math.min(x2 - x1, y2 - y1) / 2);
        if (r <= 0) {
            ctx.fill(x1, y1, x2, y2, color);
            return;
        }
        int a = color >>> 24, rgb = color & 0xFFFFFF;
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double inset = r - Math.sqrt(Math.max(0.0, (double) r * r - dy * dy));
            int fs = (int) Math.ceil(inset);
            double frac = fs - inset;
            ctx.fill(x1 + fs, y1 + i, x2 - fs, y1 + i + 1, color);
            ctx.fill(x1 + fs, y2 - i - 1, x2 - fs, y2 - i, color);
            if (frac > 0.05 && fs > 0) {
                int pc = ((int) (a * frac) << 24) | rgb;
                ctx.fill(x1 + fs - 1, y1 + i, x1 + fs, y1 + i + 1, pc);
                ctx.fill(x2 - fs, y1 + i, x2 - fs + 1, y1 + i + 1, pc);
                ctx.fill(x1 + fs - 1, y2 - i - 1, x1 + fs, y2 - i, pc);
                ctx.fill(x2 - fs, y2 - i - 1, x2 - fs + 1, y2 - i, pc);
            }
        }
        ctx.fill(x1, y1 + r, x2, y2 - r, color);
    }

    public static void item(DrawContext ctx, ItemStack s, float x, float y, float size) {
        Matrix3x2fStack ms = ctx.getMatrices();
        ms.pushMatrix();
        ms.translate(x, y);
        float sc = size / 16f;
        ms.scale(sc, sc);
        ctx.drawItem(s, 0, 0);
        ms.popMatrix();
    }

    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (int) (((a >>> 24) & 255) + (((b >>> 24) & 255) - ((a >>> 24) & 255)) * t);
        int ar = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int ag = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int ab = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (aa << 24) | (ar << 16) | (ag << 8) | ab;
    }

    public static int alpha(int argb, float f) {
        int a = Math.max(8, Math.min(255, (int) (((argb >>> 24) & 255) * f)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    // ---------- world lines ----------
    public static void line(VertexConsumer vc, MatrixStack.Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int argb) {
        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) {
            dx = 0; dy = 1; dz = 0;
        } else {
            dx /= len; dy /= len; dz /= len;
        }
        vc.vertex(e, x1, y1, z1).color(argb).normal(e, dx, dy, dz);
        vc.vertex(e, x2, y2, z2).color(argb).normal(e, dx, dy, dz);
    }

    public static void box(VertexConsumer vc, MatrixStack.Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int argb) {
        line(vc, e, x1, y1, z1, x2, y1, z1, argb);
        line(vc, e, x2, y1, z1, x2, y1, z2, argb);
        line(vc, e, x2, y1, z2, x1, y1, z2, argb);
        line(vc, e, x1, y1, z2, x1, y1, z1, argb);
        line(vc, e, x1, y2, z1, x2, y2, z1, argb);
        line(vc, e, x2, y2, z1, x2, y2, z2, argb);
        line(vc, e, x2, y2, z2, x1, y2, z2, argb);
        line(vc, e, x1, y2, z2, x1, y2, z1, argb);
        line(vc, e, x1, y1, z1, x1, y2, z1, argb);
        line(vc, e, x2, y1, z1, x2, y2, z1, argb);
        line(vc, e, x2, y1, z2, x2, y2, z2, argb);
        line(vc, e, x1, y1, z2, x1, y2, z2, argb);
    }

    // ---------- world quads (POSITION_COLOR), emitted with both windings ----------
    public static void quad(VertexConsumer v, MatrixStack.Entry e,
                            float ax, float ay, float az, float bx, float by, float bz,
                            float cx, float cy, float cz, float dx, float dy, float dz, int col) {
        v.vertex(e, ax, ay, az).color(col);
        v.vertex(e, bx, by, bz).color(col);
        v.vertex(e, cx, cy, cz).color(col);
        v.vertex(e, dx, dy, dz).color(col);
        v.vertex(e, dx, dy, dz).color(col);
        v.vertex(e, cx, cy, cz).color(col);
        v.vertex(e, bx, by, bz).color(col);
        v.vertex(e, ax, ay, az).color(col);
    }
}
