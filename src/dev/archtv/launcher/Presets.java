package dev.archtv.launcher;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** The ready-made colors and styles. A theme of your own can be added here, or saved in archtv.conf. */
public final class Presets {
    /** background, its dark end, cards, text, dim, bright, accent, active border, its second color (0: none),
     *  red, orange, yellow, green, cyan, blue, magenta */
    private static final Map<String, int[]> COLORS = new LinkedHashMap<>();
    private static final Map<String, String[]> STYLES = new LinkedHashMap<>();
    private static final Map<String, String> ABOUT = new HashMap<>();
    private static final Map<String, Map<String, String>> DONE = new HashMap<>();

    static {
        c("indigo-glass", 0x12131f, 0x07081a, 0x1e1d2e, 0xcdc8e6, 0x8a86a8, 0xe6e3f5, 0xa5b4fc, 0x818cf8, 0, 0xe08a9e, 0xefd6ad, 0xe6c99a, 0x9ccfa8, 0x8cc8d8, 0x8fa4ef, 0xb9a3f0);
        c("arch", 0x0f1720, 0x080d13, 0x18222d, 0xd3dbe3, 0x7f8d9b, 0xf2f6fa, 0x3fb0ea, 0x1793d1, 0, 0xe06c75, 0xe5a06a, 0xe5c07b, 0x7fc98f, 0x56c2d6, 0x1793d1, 0xb48ee0);
        c("hyprland", 0x11151c, 0x090c11, 0x1a2029, 0xd6dee8, 0x7d8999, 0xf4f8fc, 0x5cd6ff, 0x33ccff, 0x00ff99, 0xff6b81, 0xffa657, 0xffd866, 0x00ff99, 0x33ccff, 0x6ea8fe, 0xc792ea);
        c("catppuccin", 0x1e1e2e, 0x11111b, 0x313244, 0xcdd6f4, 0x9399b2, 0xf5e0dc, 0xcba6f7, 0xcba6f7, 0x89b4fa, 0xf38ba8, 0xfab387, 0xf9e2af, 0xa6e3a1, 0x94e2d5, 0x89b4fa, 0xf5c2e7);
        c("tokyo-night", 0x1a1b26, 0x101119, 0x24283b, 0xc0caf5, 0x7a83ab, 0xe4e9ff, 0x7aa2f7, 0x7aa2f7, 0xbb9af7, 0xf7768e, 0xff9e64, 0xe0af68, 0x9ece6a, 0x7dcfff, 0x7aa2f7, 0xbb9af7);
        c("nord", 0x2e3440, 0x20242d, 0x3b4252, 0xd8dee9, 0x94a0b5, 0xeceff4, 0x88c0d0, 0x88c0d0, 0, 0xd0717b, 0xd08770, 0xebcb8b, 0xa3be8c, 0x8fbcbb, 0x81a1c1, 0xb48ead);
        c("gruvbox", 0x282828, 0x1a1a19, 0x3c3836, 0xebdbb2, 0xa89984, 0xfbf1c7, 0xfabd2f, 0xfe8019, 0, 0xfb4934, 0xfe8019, 0xfabd2f, 0xb8bb26, 0x8ec07c, 0x83a598, 0xd3869b);
        c("dracula", 0x282a36, 0x191a21, 0x383a4c, 0xf8f8f2, 0x949bc0, 0xffffff, 0xbd93f9, 0xff79c6, 0xbd93f9, 0xff6e6e, 0xffb86c, 0xf1fa8c, 0x50fa7b, 0x8be9fd, 0x8fa6e8, 0xff79c6);
        c("rose-pine", 0x191724, 0x100e18, 0x26233a, 0xe0def4, 0x908caa, 0xf6f4ff, 0xebbcba, 0xebbcba, 0xc4a7e7, 0xeb6f92, 0xea9a97, 0xf6c177, 0x7fc4a4, 0x9ccfd8, 0x5fa8c4, 0xc4a7e7);
        c("forest", 0x101a15, 0x07100b, 0x1a2a21, 0xd3e4d3, 0x86a08c, 0xeaf5e8, 0xa8d8a0, 0x6fbf73, 0, 0xe08a8a, 0xe6b98a, 0xe0d08a, 0x9cd6a0, 0x7cc7b0, 0x8fb4d8, 0x9cc77a);
        c("ember", 0x1c1310, 0x100a08, 0x2c1e19, 0xebd9cb, 0xa68b7c, 0xfaeee4, 0xf2b880, 0xe8834a, 0, 0xe57373, 0xe8a27c, 0xf0c674, 0xa9c98a, 0xe8a27c, 0x9db4d6, 0xd9737a);
        c("mono", 0x101010, 0x050505, 0x1d1d1d, 0xd0d0d0, 0x858585, 0xffffff, 0xe8e8e8, 0xffffff, 0, 0xe0a0a0, 0xd8c0a8, 0xd8d0a8, 0xb0d0b0, 0xb0c8d0, 0xb0b8d8, 0xc8b8d8);

        s("glass", "frosted cards, soft corners, a glow");
        s("tiling", "square and close together, nothing moves",
                "general:gaps_in", "5", "general:gaps_out", "8", "general:border_size", "2", "decoration:rounding", "0", "bar:rounding", "0",
                "decoration:inactive_opacity", "0.9", "decoration:active_opacity", "1", "decoration:blur:enabled", "false", "decoration:glow:enabled", "false",
                "decoration:sheen", "false", "decoration:accent_bar", "false", "animations:enabled", "false", "animations:focus_scale", "1", "apps:gap", "5", "drawer:gap", "5");
        s("hypr", "round corners, thick borders, springy motion",
                "general:gaps_in", "10", "general:gaps_out", "20", "general:border_size", "0", "general:border_size_active", "3", "decoration:rounding", "10",
                "decoration:glow:enabled", "false", "decoration:sheen", "false", "decoration:accent_bar", "false",
                "animations:speed", "220", "animations:curve", "overshoot", "animations:page", "slide", "apps:gap", "10", "drawer:gap", "10");
        s("bubble", "very round, wide gaps",
                "general:gaps_in", "14", "general:gaps_out", "22", "decoration:rounding", "28", "bar:rounding", "20", "decoration:glow:range", "8",
                "animations:speed", "240", "animations:curve", "overshoot", "animations:focus_scale", "1.07", "animations:page", "popin", "apps:gap", "12", "drawer:gap", "12");
        s("flat", "no borders, only the selected app stands out",
                "general:border_size", "0", "general:border_size_active", "2.5", "decoration:inactive_opacity", "0.35", "decoration:sheen", "false",
                "decoration:glow:enabled", "false", "decoration:accent_bar", "false");
        s("cinema", "apps only, large",
                "general:layout", "none", "general:gaps_out", "26", "general:border_size", "0", "decoration:inactive_opacity", "0.3", "decoration:sheen", "false", "decoration:accent_bar", "false",
                "bar:opacity", "0", "bar:modules_right", "clock", "dock:enabled", "false", "apps:header", "false", "apps:dots", "false", "apps:gap", "14",
                "animations:focus_scale", "1.08", "animations:speed", "200");
    }

    private static void c(String name, int... v) { COLORS.put(name, v); }
    private static void s(String name, String about, String... kv) { STYLES.put(name, kv); ABOUT.put(name, about); }

    public static String[] colorNames() { return COLORS.keySet().toArray(new String[0]); }
    public static String[] styleNames() { return STYLES.keySet().toArray(new String[0]); }
    public static String about(String style) { return ABOUT.get(style); }

    /** A few colors that stand for the whole set. */
    public static int[] swatches(String name) {
        int[] v = COLORS.get(name);
        int o = 0xFF000000;
        return new int[]{o | v[0], o | v[2], o | v[6], o | (v[8] != 0 ? v[8] : v[7]), o | v[9], o | v[12], o | v[11]};
    }

    public static Map<String, String> colors(String name) {
        Map<String, String> m = DONE.get("c:" + name);
        if (m != null) return m;
        int[] v = COLORS.get(name);
        if (v == null) return Collections.emptyMap();
        m = new LinkedHashMap<>();
        String[] keys = {"background", "background_dark", "surface", "text", "text_dim", "text_bright", "accent", null, null,
                "red", "orange", "yellow", "green", "cyan", "blue", "magenta"};
        for (int i = 0; i < v.length; i++) if (keys[i] != null) m.put("colors:" + keys[i], Config.hex(0xFF000000 | v[i]));
        m.put("general:col.active_border", Config.hex(0xFF000000 | v[7]));
        m.put("general:col.active_border2", v[8] == 0 ? Config.NONE : Config.hex(0xFF000000 | v[8]));
        m.put("general:col.inactive_border", Config.hex(0x6B000000 | v[6]));
        m.put("decoration:glow:color", Config.hex(0x4D000000 | v[7]));
        DONE.put("c:" + name, m);
        return m;
    }

    public static Map<String, String> style(String name) {
        Map<String, String> m = DONE.get("s:" + name);
        if (m != null) return m;
        String[] kv = STYLES.get(name);
        if (kv == null) return Collections.emptyMap();
        m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        DONE.put("s:" + name, m);
        return m;
    }

    private Presets() {}
}
