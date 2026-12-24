package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.animation.BounceInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import java.io.File;
import java.util.Arrays;

/**
 * The settings (Config) in the form the drawing code uses. apply() fills everything in again, so a
 * change shows at once; nothing here is a fixed value. The defaults are in Config and Presets.
 */
public final class Theme {
    public static Config cfg = new Config();

    public static String name = "";
    public static int ACCENT, BG, DARK_BG, DARKER_BG, BG_END, SURFACE, MUTED;
    public static int FG, DARK_FG, LIGHT_FG, BRIGHT_FG;
    public static int RED, YELLOW, ORANGE, GREEN, CYAN, BLUE, MAGENTA;

    // borders and corners, in pixels
    public static int activeBorder, activeBorder2, inactiveBorder;
    public static float borderAngle, border, borderActive, cardRadius, tileRadius;
    public static float inactiveOpacity, activeOpacity;
    public static boolean glow, sheen, accentBar;
    public static float glowRange;
    public static int glowColor;

    // motion
    public static int animMs;
    public static float focusScale;
    public static Interpolator curve;

    public static Typeface monoLight, monoRegular, monoMedium, monoBold;
    private static String fontNow;

    private static float density = 2f, scaledDensity = 2f;
    private static float scale = 1f, textScale = 1f;

    public static void apply(Context ctx, Config c) {
        cfg = c;
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        density = dm.density;
        scaledDensity = dm.scaledDensity;
        scale = c.num("general:scale");
        textScale = c.num("font:scale");

        name = c.str("theme:name").isEmpty() ? c.str("theme:colors") : c.str("theme:name");
        ACCENT = c.color("colors:accent");
        BG = c.color("colors:background");
        DARKER_BG = c.color("colors:background_dark");
        SURFACE = c.color("colors:surface");
        FG = c.color("colors:text");
        DARK_FG = c.color("colors:text_dim");
        BRIGHT_FG = c.color("colors:text_bright");
        RED = c.color("colors:red");
        ORANGE = c.color("colors:orange");
        YELLOW = c.color("colors:yellow");
        GREEN = c.color("colors:green");
        CYAN = c.color("colors:cyan");
        BLUE = c.color("colors:blue");
        MAGENTA = c.color("colors:magenta");
        // the ones in between
        DARK_BG = mix(DARKER_BG, BG, 0.4f);
        BG_END = mix(BG, SURFACE, 0.45f);
        MUTED = mix(BG, DARK_FG, 0.47f);
        LIGHT_FG = mix(FG, ACCENT, 0.42f);

        activeBorder = c.color("general:col.active_border");
        activeBorder2 = c.color("general:col.active_border2");
        inactiveBorder = c.color("general:col.inactive_border");
        borderAngle = c.num("general:border_angle");
        border = dpf(c.num("general:border_size"));
        borderActive = dpf(c.num("general:border_size_active"));
        cardRadius = dpf(c.num("decoration:rounding"));
        tileRadius = cardRadius * 0.86f;
        inactiveOpacity = c.num("decoration:inactive_opacity");
        activeOpacity = c.num("decoration:active_opacity");
        glow = c.bool("decoration:glow:enabled");
        glowRange = dpf(c.num("decoration:glow:range"));
        glowColor = c.color("decoration:glow:color");
        sheen = c.bool("decoration:sheen");
        accentBar = c.bool("decoration:accent_bar");

        animMs = c.bool("animations:enabled") ? Math.round(c.num("animations:speed")) : 0;
        focusScale = c.num("animations:focus_scale");
        switch (c.str("animations:curve")) {
            case "linear": curve = new LinearInterpolator(); break;
            case "overshoot": curve = new OvershootInterpolator(2.2f); break;
            case "bounce": curve = new BounceInterpolator(); break;
            default: curve = new PathInterpolator(0.25f, 0.1f, 0.25f, 1f);
        }
        fonts(ctx, c.str("font:family"));
    }

    // ------------------------------------------------------------------ fonts

    public static final String BUNDLED_FONT = "JetBrains Mono";
    private static final String[] SYSTEM_FONTS = {"monospace", "sans-serif", "sans-serif-condensed", "serif", "casual"};

    /** Every font that can be chosen: the bundled one, Android's, and the files in the fonts folder. */
    public static String[] fontChoices() {
        String[] files = Store.fonts();
        String[] out = new String[1 + SYSTEM_FONTS.length + files.length];
        out[0] = BUNDLED_FONT;
        System.arraycopy(SYSTEM_FONTS, 0, out, 1, SYSTEM_FONTS.length);
        System.arraycopy(files, 0, out, 1 + SYSTEM_FONTS.length, files.length);
        return out;
    }

    private static void fonts(Context ctx, String family) {
        if (family.equals(fontNow)) return;
        fontNow = family;
        try {
            if (family.equals(BUNDLED_FONT)) {
                monoLight = Typeface.createFromAsset(ctx.getAssets(), "fonts/JetBrainsMono-Light.ttf");
                monoRegular = Typeface.createFromAsset(ctx.getAssets(), "fonts/JetBrainsMono-Regular.ttf");
                monoMedium = Typeface.createFromAsset(ctx.getAssets(), "fonts/JetBrainsMono-Medium.ttf");
                monoBold = Typeface.createFromAsset(ctx.getAssets(), "fonts/JetBrainsMono-Bold.ttf");
                return;
            }
            File f = Store.font(family);
            if (f != null) {
                Typeface t = Typeface.createFromFile(f);
                monoLight = monoRegular = monoMedium = t;
                monoBold = Typeface.create(t, Typeface.BOLD);
                return;
            }
            if (Arrays.asList(SYSTEM_FONTS).contains(family)) {
                Typeface t = Typeface.create(family, Typeface.NORMAL);
                monoLight = Typeface.create(t, 300, false);
                monoRegular = t;
                monoMedium = Typeface.create(t, 500, false);
                monoBold = Typeface.create(t, 700, false);
                return;
            }
        } catch (RuntimeException e) {
            android.util.Log.w("ArchTV", "font " + family, e);
        }
        // a font that isn't there (any more), or a broken file
        if (family.equals(BUNDLED_FONT)) {
            monoLight = monoRegular = monoMedium = Typeface.MONOSPACE;
            monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        } else {
            fonts(ctx, BUNDLED_FONT);
            fontNow = family;
        }
    }

    // ------------------------------------------------------------------ sizes and colors

    public static int dp(float v) { return Math.round(v * density * scale); }
    public static float dpf(float v) { return v * density * scale; }
    public static float sp(float v) { return v * scaledDensity * scale * textScale; }

    /** A text's size, letters and color in one go. */
    public static void text(TextView t, float size, Typeface face, int color) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(size));
        t.setTypeface(face);
        t.setTextColor(color);
    }

    public static int alpha(int color, float a) {
        int al = Math.max(0, Math.min(255, Math.round(a * 255f)));
        return (color & 0x00FFFFFF) | (al << 24);
    }

    public static int mix(int c1, int c2, float t) {
        return Config.mix(c1, c2, Math.max(0f, Math.min(1f, t)));
    }

    /** The colors a fetch card ends with. */
    public static int[] swatches() {
        return new int[]{RED, ORANGE, YELLOW, GREEN, CYAN, BLUE, MAGENTA, ACCENT};
    }

    private Theme() {}
}
