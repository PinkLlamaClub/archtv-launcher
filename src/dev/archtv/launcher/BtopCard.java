package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Locale;

/** Btop-like live telemetry tile: cpu/load, mem, disk progress bars + area sparkline. */
public class BtopCard extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private final Path linePath = new Path();
    private final Path areaPath = new Path();
    private SysStats stats;

    public BtopCard(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
    }

    public void update(SysStats s) {
        stats = s;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float ins = GlassHelper.inset(false);
        card.set(ins, ins, w - ins, h - ins);
        GlassHelper.drawCard(this, c, p, card, Theme.cardRadius, false);

        float padX = Math.max(Theme.dpf(14), Theme.cardRadius * 0.6f);
        p.setStyle(Paint.Style.FILL);

        // Header
        p.setTypeface(Theme.monoBold);
        p.setTextSize(Theme.sp(9.5f));
        p.setColor(Theme.ACCENT);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText("btop", padX, Theme.dpf(21), p);

        String topRight = "";
        if (stats != null) {
            if (stats.cpuFreqMhz > 0) {
                topRight = String.format(Locale.US, "%.2f GHz · %s avail",
                        stats.cpuFreqMhz / 1000f, SysStats.fmtBytes(stats.memAvail));
            } else {
                topRight = SysStats.fmtBytes(stats.memAvail) + " avail";
            }
        }
        p.setTypeface(Theme.monoRegular);
        p.setTextSize(Theme.sp(8f));
        p.setColor(Theme.DARK_FG);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(topRight, w - padX, Theme.dpf(21), p);

        float barX = padX + Theme.sp(31f);
        float pctW = Theme.sp(34f);
        float barW = w - padX - pctW - barX;
        float barH = Theme.dpf(5.5f);

        // closer together when the card is low
        float y1 = Theme.dpf(36), gapY = Math.min(Theme.dpf(17), (h - Theme.dpf(14) - y1) / 2f);
        float y2 = y1 + gapY;
        float y3 = y2 + gapY;

        // Row 1: cpu (or fallback load if /proc/stat restricted)
        float memPct = stats != null ? stats.memPct : 0f;
        float diskPct = stats != null ? stats.diskPct : 0f;
        if (stats != null && stats.cpuFromProc && stats.cpuPct >= 0f) {
            drawMetric(c, padX, barX, w - padX, y1, barW, barH, "cpu",
                    stats.cpuPct, stats.cpuPct > 85 ? Theme.RED : Theme.ACCENT,
                    Math.round(stats.cpuPct) + "%");
        } else {
            float loadPct = 0f;
            String label = "cpu";
            String right = "--";
            if (stats != null && !stats.loadStr.isEmpty()) {
                label = "lod";
                String first = stats.loadStr.split(" ")[0];
                try {
                    float lv = Float.parseFloat(first);
                    // a TV stick has 4 cores: a load of 8 fills the bar
                    loadPct = Math.min(100f, lv * 100f / 8f);
                    right = first;
                } catch (Exception ignored) {}
            } else if (stats != null && stats.cpuFreqMhz > 0) {
                label = "clk";
                loadPct = Math.min(100f, stats.cpuFreqMhz * 100f / 2000f);
                right = String.format(Locale.US, "%.1fG", stats.cpuFreqMhz / 1000f);
            }
            int col1 = "clk".equals(label) ? Theme.ACCENT : (loadPct > 85 ? Theme.RED : Theme.ACCENT);
            drawMetric(c, padX, barX, w - padX, y1, barW, barH, label,
                    loadPct, col1, right);
        }

        // Row 2: mem
        drawMetric(c, padX, barX, w - padX, y2, barW, barH, "mem",
                memPct, memPct > 88 ? Theme.RED : Theme.GREEN, Math.round(memPct) + "%");

        // Row 3: disk
        drawMetric(c, padX, barX, w - padX, y3, barW, barH, "dsk",
                diskPct, diskPct > 90 ? Theme.RED : Theme.CYAN, Math.round(diskPct) + "%");

        // Sparkline area chart
        float sx = padX;
        float sw = w - padX * 2;
        float sy = y3 + Theme.dpf(13);
        float sh = h - sy - Theme.dpf(12);
        if (sh > Theme.dpf(10) && stats != null && stats.histCount > 0) {
            drawSparkline(c, sx, sy, sw, sh, stats.history, stats.histCount);
        }
    }

    private void drawMetric(Canvas c, float lx, float bx, float rx, float cy, float bw, float bh,
                            String name, float pct, int color, String valText) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Theme.monoRegular);
        p.setTextSize(Theme.sp(8.2f));
        p.setColor(Theme.FG);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(name, lx, cy + Theme.sp(3f), p);

        GlassHelper.drawProgressBar(c, p, bx, cy - bh * 0.5f, bw, bh, pct, color);

        p.setTextAlign(Paint.Align.RIGHT);
        p.setColor(color);
        c.drawText(valText, rx, cy + Theme.sp(3f), p);
    }

    private void drawSparkline(Canvas c, float x, float y, float w, float h, float[] vals, int count) {
        // Subtle baseline + 50% dashed guide
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Theme.dpf(0.8f));
        p.setColor(Theme.alpha(Theme.LIGHT_FG, 0.08f));
        c.drawLine(x, y + h, x + w, y + h, p);
        p.setColor(Theme.alpha(Theme.LIGHT_FG, 0.05f));
        c.drawLine(x, y + h * 0.5f, x + w, y + h * 0.5f, p);

        // Tiny sparkline label
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Theme.monoRegular);
        p.setTextSize(Theme.sp(6.8f));
        p.setColor(Theme.alpha(Theme.DARK_FG, 0.75f));
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText((stats != null && stats.cpuFromProc) ? "cpu hist" : "mem hist", x, y + Theme.dpf(6), p);

        if (count == 1) {
            float py = y + h - (Math.max(0f, Math.min(100f, vals[0])) / 100f) * h;
            p.setColor(Theme.ACCENT);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(x + w, py, Theme.dpf(2f), p);
            return;
        }

        linePath.reset();
        areaPath.reset();
        float stepX = w / (SysStats.HIST_LEN - 1);
        float startX = x + w - (count - 1) * stepX;

        for (int i = 0; i < count; i++) {
            float px = startX + i * stepX;
            float v = Math.max(0f, Math.min(100f, vals[i]));
            float py = y + h - (v / 100f) * h;
            if (i == 0) {
                linePath.moveTo(px, py);
                areaPath.moveTo(px, y + h);
                areaPath.lineTo(px, py);
            } else {
                linePath.lineTo(px, py);
                areaPath.lineTo(px, py);
            }
        }
        areaPath.lineTo(x + w, y + h);
        areaPath.close();

        // Gradient area fill
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(x, y, x, y + h,
                Theme.alpha(Theme.ACCENT, 0.30f), Theme.alpha(Theme.ACCENT, 0.02f),
                Shader.TileMode.CLAMP));
        c.drawPath(areaPath, p);
        p.setShader(null);

        // Crisp top line
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Theme.dpf(1.5f));
        p.setColor(Theme.ACCENT);
        c.drawPath(linePath, p);

        // Live endpoint dot
        float lastY = y + h - (Math.max(0f, Math.min(100f, vals[count - 1])) / 100f) * h;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.BRIGHT_FG);
        c.drawCircle(x + w, lastY, Theme.dpf(2.2f), p);
    }
}
