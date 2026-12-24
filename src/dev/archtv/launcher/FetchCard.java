package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.view.View;

import java.util.List;

/** The fetch card: the logo, the chosen lines about the device, the theme's name and its colors. */
public class FetchCard extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private SysStats stats;

    public FetchCard(Context ctx) { super(ctx); }

    public void update(SysStats s) {
        stats = s;
        invalidate();
    }

    /** {short name, value} of a line. */
    private String[] line(String id) {
        SysStats s = stats;
        switch (id) {
            case "os": return new String[]{"os", s.osLabel};
            case "android": return new String[]{"droid", Build.VERSION.RELEASE + " (api " + Build.VERSION.SDK_INT + ")"};
            case "host": return new String[]{"host", s.host + " (" + s.device + ")"};
            case "kernel": return new String[]{"kern", s.kernel};
            case "res": return new String[]{"res", s.res};
            case "abi": return new String[]{"abi", s.abi};
            case "memory": return new String[]{"mem", SysStats.fmtBytes(s.memUsed) + " / " + SysStats.fmtBytes(s.memTotal)};
            case "disk": return new String[]{"disk", SysStats.fmtBytes(s.diskAvail) + " free"};
            case "packages": return new String[]{"pkgs", s.pkgCount + " installed"};
            case "uptime": return new String[]{"up", SysStats.fmtUptime(s.uptimeSec)};
            default: return new String[]{"ip", s.ip};
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        Config cfg = Theme.cfg;
        float ins = GlassHelper.inset(false);
        card.set(ins, ins, w - ins, h - ins);
        GlassHelper.drawCard(this, c, p, card, Theme.cardRadius, false);

        float padX = Math.max(Theme.dpf(14), Theme.cardRadius * 0.6f);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Theme.monoBold);
        p.setTextSize(Theme.sp(9.5f));
        p.setColor(Theme.ACCENT);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText("fetch", padX, Theme.dpf(21), p);
        float used = p.measureText("fetch") + Theme.dpf(10);

        p.setTypeface(Theme.monoRegular);
        p.setTextSize(Theme.sp(8.5f));
        p.setColor(Theme.DARK_FG);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(GlassHelper.fit(p, cfg.str("general:user") + "@" + SysStats.hostName(), w - padX * 2 - used), w - padX, Theme.dpf(21), p);

        p.setColor(Theme.alpha(Theme.LIGHT_FG, 0.08f));
        c.drawRect(padX, Theme.dpf(28), w - padX, Theme.dpf(29), p);

        float botY = h - Theme.dpf(14);
        float keyX = padX;
        if (cfg.bool("cards:fetch_logo") && !cfg.str("general:logo").equals("none")) {
            float size = Math.min(Theme.dpf(66), Math.min(h * 0.45f, w * 0.24f));
            Logo.draw(c, p, padX + size * 0.46f, h * 0.50f, size);
            keyX += size + Theme.dpf(6);
        }

        List<String> rows = cfg.list("cards:fetch_rows");
        if (stats != null && !rows.isEmpty()) {
            float valX = keyX + Theme.sp(38f), first = Theme.dpf(47);
            float step = Math.min(Theme.dpf(16.2f) * Math.max(1f, Theme.sp(1f) / Theme.dpf(1f)), rows.size() < 2 ? Theme.dpf(16.2f) : (botY - Theme.dpf(16) - first) / (rows.size() - 1));
            float text = Math.min(Theme.sp(8.3f), step * 0.72f);
            if (text > Theme.sp(3f)) for (int i = 0; i < rows.size(); i++) {
                String[] l = line(rows.get(i));
                p.setTextAlign(Paint.Align.LEFT);
                p.setTextSize(text);
                p.setTypeface(Theme.monoMedium);
                p.setColor(Theme.ACCENT);
                c.drawText(l[0], keyX, first + i * step, p);
                p.setTypeface(Theme.monoRegular);
                p.setColor(Theme.FG);
                c.drawText(GlassHelper.fit(p, l[1], w - padX - valX), valX, first + i * step, p);
            }
        }

        // the theme's name and colors
        float endX = w - padX;
        if (cfg.bool("cards:swatches")) {
            int[] sw = Theme.swatches();
            float dotR = Theme.dpf(3.8f), gap = Theme.dpf(11f), startX = endX - dotR - (sw.length - 1) * gap;
            for (int i = 0; i < sw.length; i++) {
                p.setColor(sw[i]);
                if (Theme.cardRadius < Theme.dpf(2)) c.drawRect(startX + i * gap - dotR, botY - dotR, startX + i * gap + dotR, botY + dotR, p);
                else c.drawCircle(startX + i * gap, botY, dotR, p);
            }
            endX = startX - dotR - Theme.dpf(8);
        }
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(Theme.monoRegular);
        p.setTextSize(Theme.sp(8f));
        p.setColor(Theme.DARK_FG);
        c.drawText(GlassHelper.fit(p, Theme.name, endX - padX), padX, botY + Theme.sp(3), p);
    }
}
