package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** The clock card: a greeting, the time as large as it is set to (or as fits), the date and the uptime. */
public class ClockCard extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private long uptimeSec = 0;

    public ClockCard(Context ctx) { super(ctx); }

    public void update(SysStats stats) {
        if (stats != null) uptimeSec = stats.uptimeSec;
        invalidate();
    }

    static Date now() { return new Date(); }

    /** The time in the chosen way, such as 20:15 or 8:15. */
    static String time(Date d) {
        return new SimpleDateFormat(half() ? "h:mm" : "HH:mm", Locale.US).format(d);
    }

    static String amPm(Date d) {
        return half() ? new SimpleDateFormat("a", Locale.US).format(d).toLowerCase(Locale.ROOT) : "";
    }

    static String date(Date d) {
        String s = new SimpleDateFormat(Theme.cfg.str("clock:date_format"), Locale.US).format(d);
        return Theme.cfg.bool("apps:lowercase") ? s.toLowerCase(Locale.ROOT) : s;
    }

    private static boolean half() { return Theme.cfg.str("clock:format").equals("12h"); }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        Config cfg = Theme.cfg;
        float ins = GlassHelper.inset(false);
        card.set(ins, ins, w - ins, h - ins);
        GlassHelper.drawCard(this, c, p, card, Theme.cardRadius, false);

        float padX = Math.max(Theme.dpf(16), Theme.cardRadius * 0.6f);
        Date now = now();
        Calendar cal = Calendar.getInstance();
        cal.setTime(now);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        boolean top = cfg.bool("clock:greeting") || cfg.bool("clock:chip");
        p.setStyle(Paint.Style.FILL);

        if (cfg.bool("clock:greeting")) {
            String greeting = hour < 5 ? "good night" : hour < 12 ? "good morning" : hour < 18 ? "good afternoon" : "good evening";
            p.setTypeface(Theme.monoMedium);
            p.setTextSize(Theme.sp(9.5f));
            p.setColor(Theme.ACCENT);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(greeting, padX, Theme.dpf(23), p);
        }
        if (cfg.bool("clock:chip")) {
            String chip = "local";
            p.setTypeface(Theme.monoRegular);
            p.setTextSize(Theme.sp(7.8f));
            float cw = p.measureText(chip) + Theme.dpf(12), cr = Math.min(Theme.dpf(6), Theme.cardRadius);
            RectF r = new RectF(w - padX - cw, Theme.dpf(12), w - padX, Theme.dpf(26));
            p.setColor(Theme.alpha(Theme.ACCENT, 0.12f));
            c.drawRoundRect(r, cr, cr, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Theme.dpf(0.8f));
            p.setColor(Theme.alpha(Theme.ACCENT, 0.35f));
            c.drawRoundRect(r, cr, cr, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.ACCENT);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(chip, r.centerX(), r.centerY() + Theme.sp(2.7f), p);
        }

        // the time, no larger than there is room for
        String t = time(now), side = cfg.bool("clock:seconds") ? ":" + new SimpleDateFormat("ss", Locale.US).format(now) : "";
        String ap = amPm(now);
        if (!ap.isEmpty()) side = side + (side.isEmpty() ? "" : " ") + ap;
        String weight = cfg.str("clock:weight");
        Typeface face = weight.equals("bold") ? Theme.monoBold : weight.equals("regular") ? Theme.monoRegular : Theme.monoLight;
        float from = top ? Theme.dpf(30) : Theme.dpf(10), to = h - Theme.dpf(30);
        float size = Theme.sp(cfg.num("clock:size"));
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(face);
        p.setTextSize(100f);
        float wide = p.measureText(t) / 100f + (side.isEmpty() ? 0f : (p.measureText(side) * 0.3f + 8f) / 100f);
        size = Math.min(size, Math.min((w - padX * 2f) / wide, (to - from) / 0.76f));
        if (size > 0) {
            p.setTextSize(size);
            float x = padX - size * 0.04f, y = (from + to) / 2f + size * 0.36f;
            int colon = t.indexOf(':');
            p.setColor(Theme.BRIGHT_FG);
            c.drawText(t, 0, colon, x, y, p);
            x += p.measureText(t, 0, colon);
            p.setColor(Theme.ACCENT);
            c.drawText(":", x - size * 0.04f, y - size * 0.05f, p);
            x += p.measureText(":") - size * 0.08f;
            p.setColor(Theme.BRIGHT_FG);
            c.drawText(t, colon + 1, t.length(), x, y, p);
            x += p.measureText(t, colon + 1, t.length());
            p.setTextSize(size * 0.3f);
            p.setColor(Theme.alpha(Theme.DARK_FG, 0.85f));
            c.drawText(side, x + size * 0.08f, y - size * 0.04f, p);
        }

        // date and uptime
        p.setTypeface(Theme.monoRegular);
        float room = w - padX * 2f;
        if (cfg.bool("clock:uptime")) {
            String up = "up " + SysStats.fmtUptime(uptimeSec);
            p.setColor(Theme.DARK_FG);
            p.setTextSize(Theme.sp(8.5f));
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(up, w - padX, h - Theme.dpf(15), p);
            room -= p.measureText(up) + Theme.dpf(8);
        }
        p.setTextSize(Theme.sp(9.5f));
        p.setColor(Theme.FG);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(GlassHelper.fit(p, date(now), room), padX, h - Theme.dpf(15), p);
    }
}
