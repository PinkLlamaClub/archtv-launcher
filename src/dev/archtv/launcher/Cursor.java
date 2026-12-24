package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.PointerIcon;

/** The mouse pointer inside archtv (for a mouse or an air remote): an arrow in the accent color with a soft glow. */
public final class Cursor {
    public static PointerIcon make(Context ctx) {
        float u = Theme.dpf(1.35f) * Theme.cfg.num("misc:cursor_size");   // one unit of the arrow's 13x20 outline
        float pad = Theme.dpf(6f);           // room for the glow
        int w = Math.round(13 * u + pad * 2), h = Math.round(20 * u + pad * 2);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Path a = new Path();
        a.moveTo(0, 0);
        a.lineTo(0, 17);
        a.lineTo(4.3f, 13.2f);
        a.lineTo(7.3f, 19.6f);
        a.lineTo(10.2f, 18.3f);
        a.lineTo(7.3f, 12.2f);
        a.lineTo(12.8f, 12.2f);
        a.close();
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(u, u);
        m.postTranslate(pad, pad);
        a.transform(m);

        // glow
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.alpha(Theme.activeBorder, 0.55f));
        p.setMaskFilter(new BlurMaskFilter(Theme.dpf(4f), BlurMaskFilter.Blur.NORMAL));
        c.drawPath(a, p);
        p.setMaskFilter(null);

        // body: accent to magenta
        p.setShader(new LinearGradient(pad, pad, pad + 13 * u, pad + 20 * u,
                Theme.ACCENT, Theme.MAGENTA, Shader.TileMode.CLAMP));
        c.drawPath(a, p);
        p.setShader(null);

        // dark outline so it reads on light tiles
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(Theme.dpf(1.1f));
        p.setColor(Theme.DARKER_BG);
        c.drawPath(a, p);

        return PointerIcon.create(b, pad, pad);
    }

    private Cursor() {}
}
