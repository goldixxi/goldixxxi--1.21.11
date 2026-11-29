package com.pvpvisuals;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class Shapes {
    public static final String[] NAMES = {
            "Cross", "Circle", "Plus", "Square", "Triangle", "Star", "Heart", "Dollar",
            "Sad Face", "Smile", "Lightning", "Crown", "Snowflake", "Diamond", "Skull"
    };

    public static final float[][][] DATA = new float[NAMES.length][][];

    static {
        for (int i = 0; i < NAMES.length; i++) DATA[i] = build(NAMES[i]);
    }

    private Shapes() {}

    private static float[] p(float... v) { return v; }

    private static float[] arc(float cx, float cy, float r, double a0, double a1, int n) {
        float[] out = new float[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            double a = a0 + (a1 - a0) * i / n;
            out[i * 2] = cx + (float) Math.cos(a) * r;
            out[i * 2 + 1] = cy + (float) Math.sin(a) * r;
        }
        return out;
    }

    private static float[] circle(float cx, float cy, float r, int n) {
        return arc(cx, cy, r, 0, Math.PI * 2, n);
    }

    private static float[][] build(String name) {
        List<float[]> l = new ArrayList<>();
        switch (name) {
            case "Cross" -> { l.add(p(-1, -1, 1, 1)); l.add(p(-1, 1, 1, -1)); }
            case "Circle" -> l.add(circle(0, 0, 1, 20));
            case "Plus" -> { l.add(p(-1, 0, 1, 0)); l.add(p(0, -1, 0, 1)); }
            case "Square" -> l.add(p(-1, -1, 1, -1, 1, 1, -1, 1, -1, -1));
            case "Triangle" -> l.add(p(0, 1, -0.87f, -0.5f, 0.87f, -0.5f, 0, 1));
            case "Star" -> {
                float[] s = new float[12];
                for (int i = 0; i <= 5; i++) {
                    double a = Math.PI / 2 + i * Math.PI * 4 / 5;
                    s[i * 2] = (float) Math.cos(a);
                    s[i * 2 + 1] = (float) Math.sin(a);
                }
                l.add(s);
            }
            case "Heart" -> {
                int n = 32;
                float[] h = new float[(n + 1) * 2];
                for (int i = 0; i <= n; i++) {
                    double t = Math.PI * 2 * i / n;
                    double x = 16 * Math.pow(Math.sin(t), 3);
                    double y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t);
                    h[i * 2] = (float) (x / 17.0);
                    h[i * 2 + 1] = (float) (y / 17.0 + 0.05);
                }
                l.add(h);
            }
            case "Dollar" -> {
                l.add(p(0.6f, 0.55f, 0.3f, 0.8f, -0.3f, 0.8f, -0.6f, 0.5f, -0.4f, 0.15f, 0.4f, -0.15f,
                        0.6f, -0.5f, 0.3f, -0.8f, -0.3f, -0.8f, -0.6f, -0.55f));
                l.add(p(0, 1, 0, -1));
            }
            case "Sad Face" -> {
                l.add(circle(0, 0, 1, 20));
                l.add(p(-0.42f, 0.38f, -0.26f, 0.22f)); l.add(p(-0.42f, 0.22f, -0.26f, 0.38f));
                l.add(p(0.26f, 0.38f, 0.42f, 0.22f)); l.add(p(0.26f, 0.22f, 0.42f, 0.38f));
                l.add(arc(0, -0.75f, 0.5f, Math.toRadians(30), Math.toRadians(150), 8));
                l.add(p(0.34f, 0.12f, 0.34f, -0.2f));
            }
            case "Smile" -> {
                l.add(circle(0, 0, 1, 20));
                l.add(p(-0.42f, 0.38f, -0.26f, 0.22f)); l.add(p(-0.42f, 0.22f, -0.26f, 0.38f));
                l.add(p(0.26f, 0.38f, 0.42f, 0.22f)); l.add(p(0.26f, 0.22f, 0.42f, 0.38f));
                l.add(arc(0, -0.05f, 0.55f, Math.toRadians(200), Math.toRadians(340), 8));
            }
            case "Lightning" -> l.add(p(0.25f, 1, -0.45f, 0.05f, 0.05f, 0.05f, -0.25f, -1, 0.5f, -0.1f, 0, -0.1f, 0.25f, 1));
            case "Crown" -> l.add(p(-1, -0.6f, -1, 0.5f, -0.5f, -0.05f, 0, 0.7f, 0.5f, -0.05f, 1, 0.5f, 1, -0.6f, -1, -0.6f));
            case "Snowflake" -> {
                for (int i = 0; i < 3; i++) {
                    double a = i * Math.PI / 3;
                    float x = (float) Math.cos(a), y = (float) Math.sin(a);
                    l.add(p(-x, -y, x, y));
                }
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    float tx = (float) Math.cos(a) * 0.75f, ty = (float) Math.sin(a) * 0.75f;
                    float ax = (float) Math.cos(a + 0.5) * 0.3f, ay = (float) Math.sin(a + 0.5) * 0.3f;
                    float bx = (float) Math.cos(a - 0.5) * 0.3f, by = (float) Math.sin(a - 0.5) * 0.3f;
                    l.add(p(tx + ax, ty + ay, tx, ty, tx + bx, ty + by));
                }
            }
            case "Diamond" -> l.add(p(0, 1, 0.7f, 0, 0, -1, -0.7f, 0, 0, 1));
            case "Skull" -> {
                l.add(arc(0, 0.2f, 0.8f, Math.toRadians(-20), Math.toRadians(200), 14));
                l.add(p(-0.75f, -0.05f, -0.45f, -0.45f, -0.45f, -0.9f, 0.45f, -0.9f, 0.45f, -0.45f, 0.75f, -0.05f));
                l.add(p(-0.45f, 0.35f, -0.15f, 0.35f, -0.15f, 0.05f, -0.45f, 0.05f, -0.45f, 0.35f));
                l.add(p(0.15f, 0.35f, 0.45f, 0.35f, 0.45f, 0.05f, 0.15f, 0.05f, 0.15f, 0.35f));
                l.add(p(0, -0.1f, -0.1f, -0.3f, 0.1f, -0.3f, 0, -0.1f));
                l.add(p(-0.15f, -0.6f, -0.15f, -0.9f)); l.add(p(0.15f, -0.6f, 0.15f, -0.9f));
            }
            default -> l.add(p(-1, -1, 1, 1));
        }
        return l.toArray(new float[0][]);
    }

    public static void draw(VertexConsumer vc, MatrixStack.Entry e, float cx, float cy, float cz,
                            Vector3f r, Vector3f u, float s, int shape, int col) {
        for (float[] pl : DATA[shape]) {
            for (int i = 0; i + 3 < pl.length; i += 2) {
                float a1 = pl[i] * s, b1 = pl[i + 1] * s, a2 = pl[i + 2] * s, b2 = pl[i + 3] * s;
                RenderUtil.line(vc, e,
                        cx + r.x * a1 + u.x * b1, cy + r.y * a1 + u.y * b1, cz + r.z * a1 + u.z * b1,
                        cx + r.x * a2 + u.x * b2, cy + r.y * a2 + u.y * b2, cz + r.z * a2 + u.z * b2, col);
            }
        }
    }
}
