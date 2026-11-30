package com.pvpvisuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.math.MathHelper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public final class Config {
    public enum Category {
        VISUALS("Visuals"), HUD("HUD"), UTILITIES("Utilities"), THEMES("Themes");
        public final String label;
        Category(String label) { this.label = label; }
    }

    public static final class Module {
        public final String name;
        public final Category category;
        public final String[] values;
        public final boolean placeholder;
        public boolean action;
        public boolean enabled;
        public int index;
        public float anim;
        public int bind = -1;
        public boolean bindDown;

        // Per-HUD background style: 0 = Theme, 1 = Transparent, 2 = No BG
        public boolean isHudElem;
        public int hudBgStyle = 0;

        // Custom HSV + 2-Color Gradient + Neon
        public boolean isColor;
        public boolean useCustom;
        public float hue = 0.52f;
        public float sat = 0.85f;
        public float val = 1.0f;
        public float hue2 = 0.80f;
        public float sat2 = 0.85f;
        public float val2 = 1.0f;
        public boolean gradient = false;
        public boolean neon = false;

        Module(String name, Category category, boolean def, String[] values, int defIndex, boolean placeholder) {
            this.name = name;
            this.category = category;
            this.enabled = def;
            this.values = values;
            this.index = defIndex;
            this.placeholder = placeholder;
            this.anim = def ? 1f : 0f;
        }

        public boolean isOption() { return values != null; }
        public String value() {
            if (useCustom) return gradient ? "Mix" : (neon ? "Neon" : "Custom");
            return values[index];
        }
        public void cycle(int d) {
            useCustom = false;
            index = Math.floorMod(index + d, values.length);
        }
        public int customRgb() {
            return MathHelper.hsvToRgb(hue, sat, val) & 0xFFFFFF;
        }
        public int customRgb2() {
            return MathHelper.hsvToRgb(hue2, sat2, val2) & 0xFFFFFF;
        }
    }

    public static final List<Module> ALL = new ArrayList<>();

    public static final String[] PALETTE = {"Gold", "White", "Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Purple", "Pink", "Rainbow"};
    private static final int[] PAL_RGB = {0xFFC832, 0xFFFFFF, 0xFF4040, 0xFF8C28, 0xFFE640, 0x50E878, 0x40E0FF, 0x4080FF, 0xA050FF, 0xFF69B4, 0};
    public static final String[] HIT_STYLES = buildHitStyles();
    private static final String[] SCALES = {"80%", "100%", "120%", "150%"};
    public static final String[] ASPECT_MODES = {"4:3", "16:9", "16:10", "Custom"};
    public static final String[] LOCATOR_FILTERS = {"All", "Spawners", "Villages", "Portals", "Loot"};
    public static final String[] THEME_NAMES = {
            "White", "Black", "Glass White", "Glass Black",
            "Pink", "Purple", "Ocean", "Emerald", "Sunset", "Midnight"
    };

    public static int menuTheme = 1;

    // ---- Sliders (opened via RMB on module) ----
    public static float handX = 0.0f;       // -0.5 .. 0.5
    public static float handY = 0.0f;       // -0.5 .. 0.5
    public static float handZ = 0.0f;       // -0.5 .. 0.5
    public static float handScale = 1.0f;   // 0.5 .. 1.5
    public static float skyCount = 60f;     // 10 .. 150
    public static float skySize = 0.20f;    // 0.06 .. 0.50
    public static float hitCount = 8f;      // 2 .. 20
    public static float hitSize = 0.14f;    // 0.06 .. 0.35
    public static float aspectRatio = 1.33f; // 0.50 .. 3.00
    public static boolean gpsActive = false;
    public static int gpsX = 0, gpsZ = 0;
    public static String macroMessage = "/spawn";

    // ---- Visuals ----
    public static final Module HIT_EFFECT = toggle("Hit Effect", Category.VISUALS, true);
    public static final Module HIT_STYLE = option("Effect Style", Category.VISUALS, HIT_STYLES, 0);
    public static final Module HIT_COLOR = colorOpt("Effect Color", Category.VISUALS, 6);
    public static final Module TARGET_ESP = toggle("Target ESP", Category.VISUALS, true);
    public static final Module TARGET_ESP_COLOR = colorOpt("Target ESP Color", Category.VISUALS, 6);
    public static final Module JUMP_CIRCLE = toggle("Jump Circle", Category.VISUALS, false);
    public static final Module JUMP_CIRCLE_COLOR = colorOpt("Jump Circle Color", Category.VISUALS, 6);
    public static final Module CHINA_HAT = toggle("China Hat", Category.VISUALS, false);
    public static final Module HAT_COLOR = colorOpt("Hat Color", Category.VISUALS, 10);
    public static final Module BLOCK_OVERLAY = toggle("Block Overlay", Category.VISUALS, true);
    public static final Module OVERLAY_COLOR = colorOpt("Overlay Color", Category.VISUALS, 0);
    public static final Module TRAIL = toggle("Trail", Category.VISUALS, false);
    public static final Module TRAIL_COLOR = colorOpt("Trail Color", Category.VISUALS, 10);
    public static final Module SKY_FX = toggle("Sky Effects", Category.VISUALS, false);
    public static final Module SKY_STYLE = option("Sky Style", Category.VISUALS, Shapes.NAMES, 1);
    public static final Module SKY_COLOR = colorOpt("Sky FX Color", Category.VISUALS, 1);
    public static final Module CUSTOM_SKY = toggle("Custom Sky", Category.VISUALS, false);
    public static final Module SKY_TINT = colorOpt("Sky Color", Category.VISUALS, 9);
    public static final Module SWING_ANIM = toggle("Swing Animation", Category.VISUALS, false);
    public static final Module LOW_FIRE = toggle("Low Fire", Category.VISUALS, false);
    public static final Module NO_FLUID = toggle("No Fluid / Water", Category.VISUALS, true);
    public static final Module NO_BAD_FX = toggle("No Bad Effects", Category.VISUALS, true);
    public static final Module FULLBRIGHT = toggle("Fullbright", Category.VISUALS, false);
    public static final Module ASPECT_RATIO = toggle("Aspect Ratio", Category.VISUALS, false);
    public static final Module ASPECT_MODE = option("Aspect Mode", Category.VISUALS, ASPECT_MODES, 0);
    public static final Module SELF_NAMETAG = toggle("Self Nametag", Category.VISUALS, false);
    public static final Module PREDICTIONS = toggle("Predictions", Category.VISUALS, false);
    public static final Module STREAMER = toggle("Streamer Mode", Category.VISUALS, false);

    // ---- HUD ----
    public static final Module WATERMARK = hudToggle("Watermark", true);
    public static final Module TARGET_HUD = hudToggle("Target HUD", true);
    public static final Module EFFECTS_HUD = hudToggle("Potion HUD", true);
    public static final Module COORDS = hudToggle("Coordinates", false);
    public static final Module INFO = hudToggle("Info Panel", false);
    public static final Module KEYSTROKES = hudToggle("Keystrokes", true);
    public static final Module ARMOR_HUD = hudToggle("Armor HUD", true);
    public static final Module TOTEM_TRACKER = hudToggle("Totem Tracker", true);
    public static final Module PICKUP_LOG = hudToggle("Pickup Logger", true);
    public static final Module LOCATOR = hudToggle("Locator", false);
    public static final Module GPS = hudToggle("GPS", true);
    public static final Module LOCATOR_FILTER = option("Locator Filter", Category.HUD, LOCATOR_FILTERS, 0);
    public static final Module HUD_COLOR = colorOpt("HUD Color", Category.HUD, 6);
    public static final Module TEXT_COLOR = colorOpt("Text Color", Category.HUD, 1);
    public static final Module HUD_SCALE = option("HUD Scale", Category.HUD, SCALES, 1);
    public static final Module FONT = option("Font", Category.HUD, new String[]{"Smooth", "Minecraft"}, 0);

    // ---- Utilities ----
    public static final Module CLICK_PEARL = action("Click Pearl", Category.UTILITIES);
    public static final Module MACRO = action("Macro", Category.UTILITIES);
    public static final Module ITEM_SCROLLER = toggle("Item Scroller", Category.UTILITIES, false);
    public static final Module ITEM_SWAP = action("Item Swap", Category.UTILITIES);
    public static final Module SWAP_ITEM = option("Swap Item 1", Category.UTILITIES,
            new String[]{"Totem", "Golden Apple", "Ench. Gold Apple", "Sphere"}, 0);
    public static final Module SWAP_ITEM_2 = option("Swap Item 2", Category.UTILITIES,
            new String[]{"None", "Totem", "Golden Apple", "Ench. Gold Apple", "Sphere"}, 2);
    public static final Module ELYTRA_SWAP = action("Elytra Swap", Category.UTILITIES);
    public static final Module TAPE_MOUSE = toggle("Tape Mouse", Category.UTILITIES, false);
    public static final Module SPRINT = toggle("Sprint", Category.UTILITIES, false);
    public static final Module AUTO_RESPAWN = toggle("Auto Respawn", Category.UTILITIES, false);
    public static final Module OPTIMIZATION = toggle("Optimization", Category.UTILITIES, false);

    private Config() {}

    private static String[] buildHitStyles() {
        String[] extra = {"Crit", "Flame", "Notes", "V-Hearts"};
        String[] r = new String[Shapes.NAMES.length + extra.length];
        System.arraycopy(Shapes.NAMES, 0, r, 0, Shapes.NAMES.length);
        System.arraycopy(extra, 0, r, Shapes.NAMES.length, extra.length);
        return r;
    }

    private static Module toggle(String name, Category c, boolean def) {
        Module m = new Module(name, c, def, null, 0, false);
        ALL.add(m);
        return m;
    }

    private static Module hudToggle(String name, boolean def) {
        Module m = toggle(name, Category.HUD, def);
        m.isHudElem = true;
        return m;
    }

    private static Module action(String name, Category c) {
        Module m = new Module(name, c, true, null, 0, false);
        m.action = true;
        ALL.add(m);
        return m;
    }

    private static Module option(String name, Category c, String[] values, int def) {
        Module m = new Module(name, c, false, values, def, false);
        ALL.add(m);
        return m;
    }

    private static Module colorOpt(String name, Category c, int def) {
        Module m = new Module(name, c, false, PALETTE, def, false);
        m.isColor = true;
        ALL.add(m);
        return m;
    }

    // Theme colors: [bg, card, cardHov, tabBar, tabSel, textMain, textDim, hudPanel]
    public static int[] themeCols() {
        return switch (menuTheme) {
            case 0 -> new int[]{0xF4F2F2F5, 0xFFE4E4EA, 0xFFD6D6E0, 0xFFE0E0E6, 0xFFFFFFFF, 0xFF18181C, 0xFF686872, 0xE8F2F2F6}; // White
            case 2 -> new int[]{0xAAECECF2, 0x99FFFFFF, 0xCCFFFFFF, 0x88DCDCE4, 0xDDFFFFFF, 0xFF16161A, 0xFF5A5A64, 0x99F0F0F6}; // Glass White
            case 3 -> new int[]{0x99121216, 0x881E1E24, 0xAA2B2B34, 0x881A1A20, 0xBB343440, 0xFFF0F0F5, 0xFF90909C, 0x88101014}; // Glass Black
            case 4 -> new int[]{0xEE22141C, 0xFF301C27, 0xFF3D2432, 0xFF281620, 0xFF562E44, 0xFFFFEEF6, 0xFFB88AA2, 0xD824141E}; // Pink
            case 5 -> new int[]{0xEE181426, 0xFF241E38, 0xFF30284A, 0xFF1E1930, 0xFF423666, 0xFFF2EEFF, 0xFF9C90BC, 0xD81A1428}; // Purple
            case 6 -> new int[]{0xEE0F1B26, 0xFF172838, 0xFF20374D, 0xFF132230, 0xFF2B4B69, 0xFFEBF6FF, 0xFF84A6C4, 0xD8101E2B}; // Ocean
            case 7 -> new int[]{0xEE0F2018, 0xFF173024, 0xFF204232, 0xFF13291F, 0xFF2A5742, 0xFFECFFF5, 0xFF82B89C, 0xD810241B}; // Emerald
            case 8 -> new int[]{0xEE241512, 0xFF36201B, 0xFF472A23, 0xFF2E1B17, 0xFF5E372E, 0xFFFFF1EC, 0xFFC49688, 0xD8281713}; // Sunset
            case 9 -> new int[]{0xF20A0C14, 0xFF121624, 0xFF1A2033, 0xFF0E121D, 0xFF26304D, 0xFFE8EEFF, 0xFF7B88AD, 0xDC0B0E18}; // Midnight
            default -> new int[]{0xF2131316, 0xFF1B1B1F, 0xFF25252B, 0xFF222226, 0xFF3A3A42, 0xFFE8E8EC, 0xFF8A8A92, 0xD0101014}; // Black
        };
    }

    public static int color(Module m, long now, float offset) {
        if (m.useCustom) {
            if (m.gradient) {
                float wave = 0.5f + 0.5f * (float) Math.sin((now / 900.0) + offset * Math.PI * 2.0);
                return RenderUtil.lerpColor(0xFF000000 | m.customRgb(), 0xFF000000 | m.customRgb2(), wave) & 0xFFFFFF;
            }
            return m.customRgb();
        }
        int i = m.index;
        if (i >= PAL_RGB.length - 1) {
            float h = ((now % 3000L) / 3000f + offset) % 1f;
            if (h < 0) h += 1f;
            return MathHelper.hsvToRgb(h, 0.75f, 1f);
        }
        return PAL_RGB[i];
    }

    public static int hudColor() {
        return 0xFF000000 | color(HUD_COLOR, System.currentTimeMillis(), 0f);
    }

    public static int textColor() {
        if (TEXT_COLOR.useCustom || TEXT_COLOR.index != 1) {
            return 0xFF000000 | color(TEXT_COLOR, System.currentTimeMillis(), 0f);
        }
        return themeCols()[5];
    }

    public static float aspectRatioValue() {
        return switch (ASPECT_MODE.index) {
            case 0 -> 4f / 3f;
            case 1 -> 16f / 9f;
            case 2 -> 16f / 10f;
            default -> aspectRatio;
        };
    }

    public static float hudScale() {
        return switch (HUD_SCALE.index) {
            case 0 -> 0.8f;
            case 2 -> 1.2f;
            case 3 -> 1.5f;
            default -> 1f;
        };
    }

    public static String bindName(int b) {
        if (b < 0) return "None";
        if (b >= 1000) return "Mouse " + (b - 1000 + 1);
        try {
            return InputUtil.Type.KEYSYM.createFromCode(b).getLocalizedText().getString();
        } catch (Exception e) {
            return "Key " + b;
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("goldi.properties");
    }

    private static float getF(Properties p, String k, float def) {
        try { return Float.parseFloat(p.getProperty(k, Float.toString(def))); }
        catch (NumberFormatException e) { return def; }
    }

    public static void load() {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file())) {
            p.load(in);
        } catch (IOException e) {
            return;
        }
        try {
            menuTheme = Math.floorMod(Integer.parseInt(p.getProperty("menu.theme", "1")), THEME_NAMES.length);
        } catch (NumberFormatException ignored) {}

        handX = getF(p, "s.handX", handX);
        handY = getF(p, "s.handY", handY);
        handZ = getF(p, "s.handZ", handZ);
        handScale = getF(p, "s.handScale", handScale);
        skyCount = getF(p, "s.skyCount", skyCount);
        skySize = getF(p, "s.skySize", skySize);
        hitCount = getF(p, "s.hitCount", hitCount);
        hitSize = getF(p, "s.hitSize", hitSize);
        aspectRatio = getF(p, "s.aspectRatio", aspectRatio);
        gpsActive = Boolean.parseBoolean(p.getProperty("gps.active", "false"));
        try { gpsX = Integer.parseInt(p.getProperty("gps.x", "0")); } catch (NumberFormatException ignored) {}
        try { gpsZ = Integer.parseInt(p.getProperty("gps.z", "0")); } catch (NumberFormatException ignored) {}
        macroMessage = p.getProperty("macro.message", "/spawn");

        for (Module m : ALL) {
            if (m.placeholder) continue;
            try {
                String b = p.getProperty("b." + m.name);
                if (b != null) m.bind = Integer.parseInt(b);
            } catch (NumberFormatException ignored) {}
            if (m.isHudElem) {
                try { m.hudBgStyle = Math.floorMod(Integer.parseInt(p.getProperty("hb." + m.name, "0")), 3); }
                catch (NumberFormatException ignored) {}
            }
            if (m.isOption()) {
                try {
                    m.index = Math.floorMod(Integer.parseInt(p.getProperty("o." + m.name, Integer.toString(m.index))), m.values.length);
                } catch (NumberFormatException ignored) {}
                if (m.isColor) {
                    m.useCustom = Boolean.parseBoolean(p.getProperty("cc." + m.name, "false"));
                    m.neon = Boolean.parseBoolean(p.getProperty("cn." + m.name, "false"));
                    m.gradient = Boolean.parseBoolean(p.getProperty("cg." + m.name, "false"));
                    m.hue = getF(p, "ch." + m.name, m.hue);
                    m.sat = getF(p, "cs." + m.name, m.sat);
                    m.val = getF(p, "cv." + m.name, m.val);
                    m.hue2 = getF(p, "ch2." + m.name, m.hue2);
                    m.sat2 = getF(p, "cs2." + m.name, m.sat2);
                    m.val2 = getF(p, "cv2." + m.name, m.val2);
                }
            } else {
                String v = p.getProperty("m." + m.name);
                if (v != null) {
                    m.enabled = Boolean.parseBoolean(v);
                    m.anim = m.enabled ? 1f : 0f;
                }
            }
        }
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("menu.theme", Integer.toString(menuTheme));
        p.setProperty("s.handX", Float.toString(handX));
        p.setProperty("s.handY", Float.toString(handY));
        p.setProperty("s.handZ", Float.toString(handZ));
        p.setProperty("s.handScale", Float.toString(handScale));
        p.setProperty("s.skyCount", Float.toString(skyCount));
        p.setProperty("s.skySize", Float.toString(skySize));
        p.setProperty("s.hitCount", Float.toString(hitCount));
        p.setProperty("s.hitSize", Float.toString(hitSize));
        p.setProperty("s.aspectRatio", Float.toString(aspectRatio));
        p.setProperty("gps.active", Boolean.toString(gpsActive));
        p.setProperty("gps.x", Integer.toString(gpsX));
        p.setProperty("gps.z", Integer.toString(gpsZ));
        p.setProperty("macro.message", macroMessage != null ? macroMessage : "");
        for (Module m : ALL) {
            if (m.placeholder) continue;
            if (m.bind >= 0) p.setProperty("b." + m.name, Integer.toString(m.bind));
            if (m.isHudElem) p.setProperty("hb." + m.name, Integer.toString(m.hudBgStyle));
            if (m.isOption()) {
                p.setProperty("o." + m.name, Integer.toString(m.index));
                if (m.isColor) {
                    p.setProperty("cc." + m.name, Boolean.toString(m.useCustom));
                    p.setProperty("cn." + m.name, Boolean.toString(m.neon));
                    p.setProperty("cg." + m.name, Boolean.toString(m.gradient));
                    p.setProperty("ch." + m.name, Float.toString(m.hue));
                    p.setProperty("cs." + m.name, Float.toString(m.sat));
                    p.setProperty("cv." + m.name, Float.toString(m.val));
                    p.setProperty("ch2." + m.name, Float.toString(m.hue2));
                    p.setProperty("cs2." + m.name, Float.toString(m.sat2));
                    p.setProperty("cv2." + m.name, Float.toString(m.val2));
                }
            } else {
                p.setProperty("m." + m.name, Boolean.toString(m.enabled));
            }
        }
        try (OutputStream out = Files.newOutputStream(file())) {
            p.store(out, "goldi");
        } catch (IOException ignored) {}
    }
}
