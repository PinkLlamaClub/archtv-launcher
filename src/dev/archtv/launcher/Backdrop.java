package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

/**
 * The background, drawn once into a picture of the screen's size, and a small blurred copy that shows
 * through the cards. Both are only made again when a setting they depend on changes.
 */
public class Backdrop extends View {
    /** The blurred copy, or null when cards aren't frosted. */
    public static Bitmap frost;

    private static Bitmap screen;
    private static String screenKey = "", frostKey = "";
    private static final int SMALL_W = 480;

    private final Paint p = new Paint();

    public Backdrop(Context ctx) { super(ctx); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) { prepare(w, h); }

    @Override
    protected void onDraw(Canvas c) {
        if (screen != null) c.drawBitmap(screen, 0, 0, p);
    }

    /** Makes the background for the current settings, unless it is there already. */
    public static void prepare(int w, int h) {
        if (w <= 0 || h <= 0) return;
        Config c = Theme.cfg;
        String type = c.str("background:type");
        boolean plain = type.equals("gradient") || type.equals("solid");
        String colors = Theme.BG + "," + Theme.DARKER_BG + "," + Theme.SURFACE + "," + Theme.ACCENT + "," + Theme.activeBorder + "," + Theme.MAGENTA + "," + Theme.CYAN;
        String img = c.str("background:image");
        String key = w + "x" + h + type + c.str("background:blur") + (type.equals("image")
                ? img + Store.wallpaperStamp(img) + c.str("background:dim") + colors : colors + c.str("background:aura"));
        if (!key.equals(screenKey)) {
            screenKey = key;
            frostKey = null;   // the old background's frosting goes too, also when the new one has none
            try {
                screen = draw(type, w, h, c);
                float soft = c.num("background:blur");
                if (soft > 0) stretch(blurred(screen, soft), screen);
            } catch (OutOfMemoryError e) {
                screen = null;
            }
        }
        boolean wantFrost = c.bool("decoration:blur:enabled") && !plain && screen != null;
        String fk = wantFrost ? key + "/" + c.str("decoration:blur:size") : "";
        if (!fk.equals(frostKey) || (wantFrost && frost == null)) {
            frostKey = fk;
            frost = wantFrost ? blurred(screen, c.num("decoration:blur:size")) : null;
        }
    }

    private static Bitmap draw(String type, int w, int h, Config c) {
        if (type.equals("image")) {
            Bitmap b = picture(c.str("background:image"), w, h, c.num("background:dim"));
            if (b != null) return b;
            type = "gradient";
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        if (type.equals("solid")) {
            k.drawColor(Theme.BG);
            return b;
        }
        boolean sky = !type.equals("gradient");
        p.setShader(sky
                ? new LinearGradient(0, 0, 0, h, new int[]{Theme.DARKER_BG, Theme.BG, Theme.mix(Theme.BG, Theme.activeBorder, 0.22f)}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, w, h, new int[]{Theme.DARKER_BG, Theme.BG, Theme.BG_END}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        k.drawRect(0, 0, w, h, p);
        if (c.bool("background:aura")) {
            glow(k, p, w * 0.14f, h * 0.08f, Math.max(w, h) * 0.58f, Theme.activeBorder, 0.16f);
            glow(k, p, w * 0.88f, h * 0.90f, Math.max(w, h) * 0.50f, Theme.MAGENTA, 0.10f);
        }
        p.setShader(null);
        switch (type) {
            case "hills": hills(k, p, w, h); break;
            case "stars": stars(k, p, w, h, 320, 1f); break;
            case "waves": waves(k, p, w, h); break;
            case "grid": grid(k, p, w, h); break;
            default:
        }
        return b;
    }

    private static void glow(Canvas k, Paint p, float x, float y, float r, int color, float a) {
        p.setColor(0xFF000000);   // a shader takes the paint's opacity
        p.setShader(new RadialGradient(x, y, r, Theme.alpha(color, a), Theme.alpha(color, 0f), Shader.TileMode.CLAMP));
        k.drawRect(x - r, y - r, x + r, y + r, p);
        p.setShader(null);
    }

    private static void stars(Canvas k, Paint p, int w, int h, int n, float down) {
        Random r = new Random(7);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            float x = r.nextFloat() * w, y = (float) Math.pow(r.nextFloat(), 1.2) * h * down, s = h / 1080f * (0.7f + 1.9f * r.nextFloat() * r.nextFloat());
            int col = i % 9 == 0 ? Theme.CYAN : i % 7 == 0 ? Theme.MAGENTA : Theme.BRIGHT_FG;
            if (i % 40 == 0) glow(k, p, x, y, s * 9, col, 0.35f);
            p.setColor(Theme.alpha(col, 0.25f + 0.6f * r.nextFloat()));
            k.drawCircle(x, y, s, p);
        }
    }

    private static void hills(Canvas k, Paint p, int w, int h) {
        stars(k, p, w, h, 110, 0.5f);
        float mx = w * 0.72f, my = h * 0.27f, mr = h * 0.075f;
        glow(k, p, mx, my, mr * 5, Theme.ACCENT, 0.30f);
        p.setColor(Theme.mix(Theme.BG, Theme.mix(Theme.ACCENT, Theme.BRIGHT_FG, 0.5f), 0.62f));
        k.drawCircle(mx, my, mr, p);
        for (int layer = 0; layer < 4; layer++) {
            float base = h * (0.60f + layer * 0.115f), amp = h * (0.10f - layer * 0.014f);
            Path a = new Path();
            a.moveTo(0, h);
            for (int x = 0; x <= w + 8; x += 8) {
                double t = (double) x / w * Math.PI * 2;
                a.lineTo(x, (float) (base - amp * (0.55 * Math.sin(t * (1.3 + layer * 0.45) + layer * 1.9) + 0.3 * Math.sin(t * (3.1 + layer) + layer * 0.7)
                        + 0.12 * Math.sin(t * 9.5 + layer * 3))));
            }
            a.lineTo(w + 8, h);
            a.close();
            p.setColor(Theme.mix(Theme.mix(Theme.BG, Theme.activeBorder, 0.34f), Theme.DARKER_BG, layer / 3.4f));
            k.drawPath(a, p);
        }
    }

    private static void waves(Canvas k, Paint p, int w, int h) {
        int[] cols = {Theme.activeBorder, Theme.MAGENTA, Theme.CYAN, Theme.ACCENT, Theme.activeBorder};
        for (int i = 0; i < 5; i++) {
            float base = h * (0.42f + i * 0.12f), amp = h * 0.085f;
            Path a = new Path();
            a.moveTo(0, h);
            for (int x = 0; x <= w + 8; x += 8) {
                double t = (double) x / w * Math.PI * 2;
                a.lineTo(x, (float) (base + amp * Math.sin(t * (0.8 + i * 0.17) + i * 1.25) + amp * 0.35 * Math.sin(t * 2.1 + i)));
            }
            a.lineTo(w + 8, h);
            a.close();
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, base - amp, 0, h, Theme.alpha(cols[i], 0.20f), Theme.alpha(cols[i], 0.02f), Shader.TileMode.CLAMP));
            k.drawPath(a, p);
        }
        p.setShader(null);
    }

    private static void grid(Canvas k, Paint p, int w, int h) {
        float s = h / 18f;
        p.setStyle(Paint.Style.FILL);
        for (float y = s / 2; y < h; y += s) for (float x = s / 2; x < w; x += s) {
            double d = Math.hypot(x - w * 0.5, y - h * 0.55) / (w * 0.6);
            p.setColor(Theme.alpha(Theme.ACCENT, (float) Math.max(0.04, 0.34 * (1 - d))));
            k.drawCircle(x, y, h / 1080f * 2.1f, p);
        }
    }

    /** The picture, filling the screen, with the dim laid over it. */
    private static Bitmap picture(String name, int w, int h, float dim) {
        try (InputStream in = Store.wallpaper(name)) {
            if (in == null) return null;
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) raw.write(buf, 0, n);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw.toByteArray(), 0, raw.size(), o);
            if (o.outWidth <= 0) return null;
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap src = BitmapFactory.decodeByteArray(raw.toByteArray(), 0, raw.size(), o);
            if (src == null) return null;
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(out);
            c.drawColor(Theme.BG);
            float s = Math.max((float) w / src.getWidth(), (float) h / src.getHeight());
            float dw = src.getWidth() * s, dh = src.getHeight() * s;
            c.drawBitmap(src, null, new RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG));
            c.drawColor(Theme.alpha(Theme.DARKER_BG, dim));
            src.recycle();
            return out;
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("ArchTV", "wallpaper " + name, e);
            return null;
        }
    }

    // ------------------------------------------------------------------ blur

    /** A small, soft copy: three box blurs come close to a real one, and are quick at this size. */
    static Bitmap blurred(Bitmap src, float size) {
        int w = SMALL_W, h = Math.max(1, Math.round((float) src.getHeight() / src.getWidth() * w));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        Bitmap half = Bitmap.createScaledBitmap(src, w * 2, h * 2, true);   // in two steps, or fine detail turns to noise
        c.drawBitmap(half, null, new RectF(0, 0, w, h), p);
        int r = Math.round(size / 2f * 0.98f);
        if (r < 1) return b;
        int[] a = new int[w * h], t = new int[w * h];
        b.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) {
            box(a, t, w, h, r);     // across, turned on its side
            box(t, a, h, w, r);     // the other way, and back
        }
        b.setPixels(a, 0, w, 0, 0, w, h);
        return b;
    }

    /** Averages each row of {@code in} over 2r+1 pixels and writes it as a column of {@code out}. */
    private static void box(int[] in, int[] out, int w, int h, int r) {
        int n = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int o = y * w, cr = 0, cg = 0, cb = 0;
            for (int i = -r; i <= r; i++) {
                int v = in[o + Math.max(0, Math.min(w - 1, i))];
                cr += v >> 16 & 255; cg += v >> 8 & 255; cb += v & 255;
            }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xFF000000 | cr / n << 16 | cg / n << 8 | cb / n;
                int add = in[o + Math.min(w - 1, x + r + 1)], sub = in[o + Math.max(0, x - r)];
                cr += (add >> 16 & 255) - (sub >> 16 & 255);
                cg += (add >> 8 & 255) - (sub >> 8 & 255);
                cb += (add & 255) - (sub & 255);
            }
        }
    }

    private static void stretch(Bitmap small, Bitmap onto) {
        new Canvas(onto).drawBitmap(small, null, new RectF(0, 0, onto.getWidth(), onto.getHeight()), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG));
    }
}
