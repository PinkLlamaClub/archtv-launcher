package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** The buttons: pages in the bar, filters, the dock and the sys page. */
public class PillButton extends View {
    public enum IconKind {
        NONE, SETTINGS, BLUETOOTH, NETWORK, APPS, AMAZON, ACCESSIBILITY, DISPLAY, RESET, THEME
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private String text;
    private boolean active;
    private final IconKind icon;
    private int accentColor = Theme.activeBorder;

    public PillButton(Context ctx, String text, IconKind icon) {
        super(ctx);
        this.text = text;
        this.icon = icon;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        setClickable(true);
        setWillNotDraw(false);
        setOnFocusChangeListener((v, hasFocus) -> {
            float s = hasFocus ? 1f + (Theme.focusScale - 1f) * 0.9f : 1f;
            v.animate().scaleX(s).scaleY(s).setDuration(Theme.animMs).setInterpolator(Theme.curve).start();
            v.invalidate();
        });
    }

    public void setActive(boolean active) {
        if (this.active != active) {
            this.active = active;
            invalidate();
        }
    }

    public void setText(String text) {
        this.text = text;
        invalidate();
    }

    public void setAccentColor(int color) {
        this.accentColor = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        boolean focused = isFocused();
        float ins = Math.max(Theme.dpf(1f), GlassHelper.inset(true));
        rect.set(ins, ins, w - ins, h - ins);
        float rad = Math.min(rect.height() * 0.5f, Theme.cardRadius * 0.8f);

        // Frost + tint in one pass; an active pill is opaque, so it needs no frost
        if (active) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(accentColor);
            c.drawRoundRect(rect, rad, rad, p);
        } else if (focused) {
            GlassHelper.drawFrost(this, c, p, rect, rad,
                    Theme.mix(Theme.alpha(Theme.SURFACE, 0.85f), Theme.alpha(accentColor, 0.85f), 0.30f));
        } else {
            GlassHelper.drawFrost(this, c, p, rect, rad, Theme.alpha(Theme.SURFACE, Theme.inactiveOpacity));
        }

        float bw = focused ? Theme.borderActive * 0.9f : Theme.border;
        if (bw > 0f) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(bw);
            p.setColor(focused && active ? Theme.BRIGHT_FG : focused || active ? accentColor : Theme.inactiveBorder);
            c.drawRoundRect(rect, rad, rad, p);
        }

        p.setStyle(Paint.Style.FILL);
        p.setTypeface((focused || active) ? Theme.monoBold : Theme.monoMedium);
        p.setTextSize(Theme.sp(8.6f));
        float textW = p.measureText(text);
        float iconW = icon == IconKind.NONE ? 0f : Theme.dpf(14f);
        String shown = GlassHelper.fit(p, text, w - iconW - Theme.dpf(8f));
        textW = p.measureText(shown);
        float totalW = iconW + textW;
        float startX = rect.centerX() - totalW * 0.5f;
        float cy = rect.centerY();

        int fg = active ? Theme.DARK_BG : focused ? Theme.BRIGHT_FG : Theme.FG;
        if (icon != IconKind.NONE) {
            drawIcon(c, startX + Theme.dpf(4.8f), cy, Theme.dpf(4.8f), fg);
            startX += iconW;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(fg);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(shown, startX, cy + Theme.sp(3.1f), p);
    }

    private void drawIcon(Canvas c, float cx, float cy, float r, int color) {
        p.setShader(null);
        p.setColor(color);
        p.setStrokeWidth(Theme.dpf(1.25f));
        switch (icon) {
            case SETTINGS:
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, r * 0.68f, p);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3.0;
                    c.drawLine((float) (cx + Math.cos(a) * r * 0.68), (float) (cy + Math.sin(a) * r * 0.68),
                            (float) (cx + Math.cos(a) * r * 1.12), (float) (cy + Math.sin(a) * r * 1.12), p);
                }
                break;
            case BLUETOOTH: {
                p.setStyle(Paint.Style.STROKE);
                Path bt = new Path();
                bt.moveTo(cx - r * 0.45f, cy - r * 0.45f);
                bt.lineTo(cx + r * 0.45f, cy + r * 0.45f);
                bt.lineTo(cx, cy + r * 0.95f);
                bt.lineTo(cx, cy - r * 0.95f);
                bt.lineTo(cx + r * 0.45f, cy - r * 0.45f);
                bt.lineTo(cx - r * 0.45f, cy + r * 0.45f);
                c.drawPath(bt, p);
                break;
            }
            case NETWORK:
                p.setStyle(Paint.Style.STROKE);
                c.drawArc(new RectF(cx - r, cy - r * 0.55f, cx + r, cy + r * 1.45f), 220, 100, false, p);
                c.drawArc(new RectF(cx - r * 0.62f, cy - r * 0.1f, cx + r * 0.62f, cy + r * 1.15f), 220, 100, false, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy + r * 0.55f, r * 0.18f, p);
                break;
            case APPS:
                p.setStyle(Paint.Style.FILL);
                float d = r * 0.42f;
                c.drawRect(cx - r * 0.72f, cy - r * 0.72f, cx - r * 0.72f + d * 1.3f, cy - r * 0.72f + d * 1.3f, p);
                c.drawRect(cx + r * 0.18f, cy - r * 0.72f, cx + r * 0.18f + d * 1.3f, cy - r * 0.72f + d * 1.3f, p);
                c.drawRect(cx - r * 0.72f, cy + r * 0.18f, cx - r * 0.72f + d * 1.3f, cy + r * 0.18f + d * 1.3f, p);
                c.drawRect(cx + r * 0.18f, cy + r * 0.18f, cx + r * 0.18f + d * 1.3f, cy + r * 0.18f + d * 1.3f, p);
                break;
            case AMAZON:
                p.setStyle(Paint.Style.STROKE);
                c.drawRoundRect(new RectF(cx - r * 0.8f, cy - r * 0.75f, cx + r * 0.8f, cy + r * 0.75f),
                        r * 0.3f, r * 0.3f, p);
                c.drawLine(cx - r * 0.35f, cy, cx + r * 0.35f, cy, p);
                c.drawLine(cx + r * 0.08f, cy - r * 0.28f, cx + r * 0.38f, cy, p);
                c.drawLine(cx + r * 0.08f, cy + r * 0.28f, cx + r * 0.38f, cy, p);
                break;
            case ACCESSIBILITY:
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, r * 0.85f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - r * 0.3f, r * 0.2f, p);
                p.setStyle(Paint.Style.STROKE);
                c.drawLine(cx - r * 0.48f, cy, cx + r * 0.48f, cy, p);
                c.drawLine(cx, cy, cx - r * 0.26f, cy + r * 0.55f, p);
                c.drawLine(cx, cy, cx + r * 0.26f, cy + r * 0.55f, p);
                break;
            case DISPLAY:
                p.setStyle(Paint.Style.STROKE);
                c.drawRoundRect(new RectF(cx - r * 0.9f, cy - r * 0.65f, cx + r * 0.9f, cy + r * 0.45f),
                        r * 0.2f, r * 0.2f, p);
                c.drawLine(cx - r * 0.45f, cy + r * 0.78f, cx + r * 0.45f, cy + r * 0.78f, p);
                break;
            case RESET:
                p.setStyle(Paint.Style.STROKE);
                c.drawArc(new RectF(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f),
                        -60, 290, false, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + r * 0.38f, cy - r * 0.64f, r * 0.18f, p);
                break;
            case THEME:
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, r * 0.9f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawArc(new RectF(cx - r * 0.9f, cy - r * 0.9f, cx + r * 0.9f, cy + r * 0.9f), 90, 180, true, p);
                break;
            default:
                break;
        }
    }
}
