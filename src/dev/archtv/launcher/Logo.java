package dev.archtv.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** The logo at the top and on the fetch card, drawn as a shape so it is sharp at any size. */
public final class Logo {
    private static final float BASE_MIN_X = 18.6f;
    private static final float BASE_MIN_Y = 18.0f;
    private static final float BASE_SIZE = 70.8f;

    private static Path path(String kind, float cx, float cy, float size) {
        Path p = new Path();
        float r = size * 0.5f;
        switch (kind) {
            case "play":
                p.moveTo(cx - r * 0.62f, cy - r * 0.86f);
                p.lineTo(cx + r * 0.92f, cy);
                p.lineTo(cx - r * 0.62f, cy + r * 0.86f);
                p.close();
                return p;
            case "star":
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI / 5 * i - Math.PI / 2;
                    float d = i % 2 == 0 ? r : r * 0.42f;
                    float x = (float) (cx + Math.cos(a) * d), y = (float) (cy + r * 0.06 + Math.sin(a) * d);
                    if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                p.close();
                return p;
            case "heart":
                p.moveTo(cx, cy + r * 0.88f);
                p.cubicTo(cx - r * 1.45f, cy - r * 0.05f, cx - r * 0.75f, cy - r * 1.25f, cx, cy - r * 0.42f);
                p.cubicTo(cx + r * 0.75f, cy - r * 1.25f, cx + r * 1.45f, cy - r * 0.05f, cx, cy + r * 0.88f);
                p.close();
                return p;
            case "hexagon":
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI / 3 * i - Math.PI / 2;
                    float x = (float) (cx + Math.cos(a) * r), y = (float) (cy + Math.sin(a) * r);
                    if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                p.close();
                p.addCircle(cx, cy, r * 0.42f, Path.Direction.CCW);
                p.setFillType(Path.FillType.EVEN_ODD);
                return p;
            default:
        }
        // Normalized Arch silhouette inside [18.6..88.5, 18..88.8]
        p.moveTo(54.0f, 18.0f);
        p.cubicTo(50.8f, 25.8f, 48.9f, 30.9f, 45.4f, 38.4f);
        p.cubicTo(47.6f, 40.7f, 50.2f, 43.4f, 54.5f, 46.4f);
        p.cubicTo(49.9f, 44.5f, 46.7f, 42.6f, 44.4f, 40.6f);
        p.cubicTo(39.9f, 49.9f, 32.9f, 63.2f, 18.6f, 88.8f);
        p.cubicTo(29.8f, 82.4f, 38.5f, 78.4f, 46.6f, 76.8f);
        p.cubicTo(46.2f, 75.3f, 46.0f, 73.7f, 46.1f, 72.0f);
        p.lineTo(46.1f, 71.6f);
        p.cubicTo(46.3f, 64.8f, 49.8f, 59.5f, 54.0f, 59.9f);
        p.cubicTo(58.2f, 60.2f, 61.5f, 66.0f, 61.2f, 72.8f);
        p.cubicTo(61.2f, 74.1f, 61.0f, 75.4f, 60.8f, 76.6f);
        p.cubicTo(68.8f, 78.1f, 77.4f, 82.1f, 88.5f, 88.5f);
        p.cubicTo(86.3f, 84.4f, 84.3f, 80.8f, 82.4f, 77.3f);
        p.cubicTo(79.4f, 75.0f, 76.3f, 72.0f, 70.0f, 68.7f);
        p.cubicTo(74.3f, 69.8f, 77.4f, 71.2f, 79.9f, 72.6f);
        p.cubicTo(60.7f, 37.0f, 59.2f, 32.2f, 54.0f, 18.0f);
        p.close();

        float s = size / BASE_SIZE;
        Matrix m = new Matrix();
        m.postTranslate(-(BASE_MIN_X + BASE_SIZE * 0.5f), -(BASE_MIN_Y + BASE_SIZE * 0.5f));
        m.postScale(s, s);
        m.postTranslate(cx, cy);
        p.transform(m);
        return p;
    }

    /** Draws the chosen logo from the accent color to cyan. */
    public static void draw(Canvas c, Paint paint, float cx, float cy, float size) {
        String kind = Theme.cfg.str("general:logo");
        if (kind.equals("none")) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(cx, cy - size * 0.5f, cx, cy + size * 0.5f, Theme.ACCENT, Theme.CYAN, Shader.TileMode.CLAMP));
        c.drawPath(path(kind, cx, cy, size), paint);
        paint.setShader(null);
    }

    private Logo() {}
}
