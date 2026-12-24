package dev.archtv.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewParent;

/** Draws the surface that cards, apps and buttons share: frosted glass, a border and a glow. */
public final class GlassHelper {
    private static final Matrix M = new Matrix();

    /** The blurred background as paint, lined up with where {@code v} sits on the page, or null. */
    private static Shader frostShader(View v) {
        Bitmap b = Backdrop.frost;
        if (v == null || b == null) return null;
        // up to the page: the editor shows the page smaller, so places in the window don't help
        float x = 0, y = 0;
        View at = v;
        while (!(at instanceof MainActivity.Stage)) {
            x += at.getLeft();
            y += at.getTop();
            ViewParent up = at.getParent();
            if (!(up instanceof View)) return null;
            at = (View) up;
            x -= at.getScrollX();
            y -= at.getScrollY();
        }
        float w = at.getWidth(), h = at.getHeight();
        if (w <= 0 || h <= 0) return null;
        M.setScale(w / b.getWidth(), h / b.getHeight());
        M.postTranslate(-x, -y);
        BitmapShader bs = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        bs.setLocalMatrix(M);
        return bs;
    }

    /**
     * Frost with a translucent tint laid over it in the same pass (one fill instead of two:
     * a TV stick's GPU is fill-rate bound).
     */
    public static void drawFrost(View v, Canvas c, Paint p, RectF rect, float radius, int tint) {
        Shader fs = frostShader(v);
        p.setStyle(Paint.Style.FILL);
        if (fs == null) {
            p.setShader(null);
            p.setColor(tint);
        } else {
            p.setShader(fs);
            p.setColor(0xFF000000);
            p.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_OVER));
        }
        c.drawRoundRect(rect, radius, radius, p);
        p.setShader(null);
        p.setColorFilter(null);
    }

    /** Frost with a vertical gradient tint over it, in one pass. */
    private static void drawFrostGradient(View v, Canvas c, Paint p, RectF rect, float radius, int top, int bot) {
        Shader grad = new LinearGradient(rect.left, rect.top, rect.left, rect.bottom, top, bot, Shader.TileMode.CLAMP);
        Shader fs = frostShader(v);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(fs == null ? grad : new ComposeShader(fs, grad, PorterDuff.Mode.SRC_OVER));
        c.drawRoundRect(rect, radius, radius, p);
        p.setShader(null);
    }

    /** How far a surface stays inside its view, so that its border isn't cut off. */
    public static float inset(boolean canFocus) {
        return Math.max(Theme.dpf(0.5f), (canFocus ? Math.max(Theme.border, Theme.borderActive) : Theme.border) * 0.5f);
    }

    public static void drawCard(View v, Canvas c, Paint p, RectF rect, float radius, boolean focused) {
        radius = Math.min(radius, Math.min(rect.width(), rect.height()) * 0.5f);
        if (focused) drawGlow(c, p, rect, radius);

        float op = focused ? Theme.activeOpacity : Theme.inactiveOpacity;
        float up = op <= 0f || op >= 1f ? 0f : focused ? 0.02f : 0.06f;
        int topFill = Theme.alpha(focused ? Theme.mix(Theme.SURFACE, Theme.activeBorder, 0.16f) : Theme.SURFACE, op - up * 0.5f);
        int botFill = Theme.alpha(focused ? Theme.mix(Theme.DARK_BG, Theme.activeBorder, 0.08f) : Theme.DARK_BG, op + up * 0.5f);
        drawFrostGradient(v, c, p, rect, radius, topFill, botFill);

        if (Theme.sheen) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Theme.dpf(1f));
            p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.top,
                    new int[]{0x00FFFFFF, Theme.alpha(Theme.BRIGHT_FG, focused ? 0.22f : 0.09f), 0x00FFFFFF},
                    new float[]{0.08f, 0.5f, 0.92f}, Shader.TileMode.CLAMP));
            float y = rect.top + (focused ? Theme.borderActive : Theme.border) * 0.5f + Theme.dpf(0.3f);
            c.drawLine(rect.left + radius, y, rect.right - radius, y, p);
            p.setShader(null);
        }
        drawBorder(c, p, rect, radius, focused);
    }

    /** A soft light outside the edge, thinner the farther out. */
    public static void drawGlow(Canvas c, Paint p, RectF rect, float radius) {
        if (!Theme.glow) return;
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float a = (Theme.glowColor >>> 24) / 255f;
        int n = Theme.glowRange > Theme.dpf(6f) ? 6 : 3;
        for (int i = 1; i <= n; i++) {
            p.setStrokeWidth(Theme.borderActive + 2f * Theme.glowRange * i / n);
            p.setColor(Theme.alpha(Theme.glowColor, a * 1.6f / n * (1f - (i - 1f) / n)));
            c.drawRoundRect(rect, radius, radius, p);
        }
    }

    public static void drawBorder(Canvas c, Paint p, RectF rect, float radius, boolean focused) {
        float width = focused ? Theme.borderActive : Theme.border;
        if (width <= 0f) return;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setShader(null);
        if (!focused) p.setColor(Theme.inactiveBorder);
        else if (Theme.activeBorder2 == 0) p.setColor(Theme.activeBorder);
        else {
            p.setColor(0xFF000000);
            p.setShader(gradient(rect, Theme.activeBorder, Theme.activeBorder2, Theme.borderAngle));
        }
        c.drawRoundRect(rect, radius, radius, p);
        p.setShader(null);
    }

    public static Shader gradient(RectF r, int from, int to, float angle) {
        double t = Math.toRadians(angle);
        float dx = (float) Math.cos(t), dy = (float) Math.sin(t);
        float half = (Math.abs(dx) * r.width() + Math.abs(dy) * r.height()) * 0.5f;
        return new LinearGradient(r.centerX() - dx * half, r.centerY() - dy * half, r.centerX() + dx * half, r.centerY() + dy * half, from, to, Shader.TileMode.CLAMP);
    }

    public static void drawProgressBar(Canvas c, Paint p, float x, float y, float w, float h, float pct, int color) {
        float r = Math.min(h * 0.5f, Theme.cardRadius);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.alpha(Theme.FG, 0.12f));
        c.drawRoundRect(new RectF(x, y, x + w, y + h), r, r, p);
        float clamped = Math.max(0f, Math.min(100f, pct));
        if (clamped > 0.5f) {
            float fw = Math.max(h, w * clamped / 100f);
            p.setColor(color);
            c.drawRoundRect(new RectF(x, y, Math.min(x + w, x + fw), y + h), r, r, p);
        }
    }

    /** Shortens a text that is wider than {@code max}. */
    public static String fit(Paint p, String s, float max) {
        if (s == null) return "-";
        if (p.measureText(s) <= max) return s;
        int n = s.length();
        while (n > 1 && p.measureText(s, 0, n) + p.measureText("…") > max) n--;
        return s.substring(0, n).trim() + "…";
    }

    private GlassHelper() {}
}
