package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * One app: its TV banner (16:9) or its icon, its name, and a dot in the color of its kind.
 * Everything about how it looks comes from Theme and the "apps" settings.
 */
public class AppTileView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private final RectF artRect = new RectF();
    private final Path clipPath = new Path();
    private final AppEntry entry;
    private boolean pinnedBadge = false;
    private final boolean compact;
    private boolean shownSelected;

    public AppTileView(Context ctx, AppEntry entry, boolean compact) {
        super(ctx);
        this.entry = entry;
        this.compact = compact;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);   // or Android draws a gray square over it
        setClickable(true);
        setWillNotDraw(false);
        setOnFocusChangeListener((v, hasFocus) -> {
            grow(hasFocus);
        });
    }

    private void grow(boolean on) {
        float s = on ? Theme.focusScale : 1f;
        animate().scaleX(s).scaleY(s).setDuration(Theme.animMs).setInterpolator(Theme.curve).start();
        setTranslationZ(on ? Theme.dpf(10f) : 0f);
        invalidate();
    }

    /** For the editor's preview: looks selected without being it. */
    public void showSelected(boolean on, boolean moving) {
        shownSelected = on;
        grow(on);
        if (!moving) {
            animate().cancel();
            setScaleX(on ? Theme.focusScale : 1f);
            setScaleY(on ? Theme.focusScale : 1f);
        }
    }

    public AppEntry getEntry() {
        return entry;
    }

    public void setPinnedBadge(boolean pinned) {
        if (this.pinnedBadge != pinned) {
            this.pinnedBadge = pinned;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        boolean focused = isFocused() || shownSelected;
        Config cfg = Theme.cfg;
        float ins = Math.max(Theme.dpf(1f), GlassHelper.inset(true)) + Theme.dpf(1f);
        card.set(ins, ins, w - ins, h - ins);
        float rad = Theme.tileRadius;
        GlassHelper.drawCard(this, c, p, card, rad, focused);

        if (focused && Theme.accentBar) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.ACCENT);
            float bw = card.width() * 0.34f;
            c.drawRoundRect(new RectF(card.centerX() - bw * 0.5f, card.top + Theme.dpf(2f),
                    card.centerX() + bw * 0.5f, card.top + Theme.dpf(4.2f)),
                    Theme.dpf(2f), Theme.dpf(2f), p);
        }

        int kind = entry.color();
        boolean dots = cfg.bool("apps:dots"), labels = cfg.bool("apps:labels");
        if (!entry.isAllAppsTile && dots) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(kind, focused ? 1.0f : 0.72f));
            c.drawCircle(card.right - Theme.dpf(10), card.top + Theme.dpf(10), Theme.dpf(2.6f), p);
        }

        // Pinned marker dot (top-left, drawer view)
        if (pinnedBadge) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(Theme.ACCENT, 0.22f));
            RectF badge = new RectF(card.left + Theme.dpf(6), card.top + Theme.dpf(5.5f),
                    card.left + Theme.dpf(32), card.top + Theme.dpf(16.5f));
            c.drawRoundRect(badge, Theme.dpf(4), Theme.dpf(4), p);
            p.setTypeface(Theme.monoBold);
            p.setTextSize(Theme.sp(6.5f));
            p.setColor(Theme.ACCENT);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("pin", badge.centerX(), badge.centerY() + Theme.dpf(2.3f), p);
        }

        // narrow tiles need their room for the picture
        float side = Math.min(Theme.dpf(compact ? 9f : 11f), card.width() * 0.09f);
        float topArea = dots || pinnedBadge ? Theme.dpf(compact ? 11f : 13f) : side;
        float labelArea = labels ? Theme.sp(compact ? 22f : 25f) : topArea;
        float availW = card.width() - side * 2f;
        float availH = card.height() - topArea - labelArea;
        if (availH < Theme.sp(16f)) {   // too low for both: the picture says more than the name
            labels = false;
            topArea = Math.min(topArea, card.height() * 0.12f);
            availH = card.height() - topArea * 2f;
        }
        if (availW <= 0 || availH <= 0) return;
        float artR = Math.max(0f, Math.min(Theme.tileRadius - Theme.dpf(4f), Theme.dpf(16f)));

        if (entry.isAllAppsTile) {
            drawAllAppsGlyph(c, card.centerX(), card.top + topArea + availH * 0.5f,
                    Math.min(availW, availH) * 0.72f, focused);
        } else if (entry.banner != null && (entry.icon == null || cfg.str("apps:art").equals("banner"))) {
            // a 16:9 TV banner with rounded corners
            float bw = availW;
            float bh = bw * 9f / 16f;
            if (bh > availH) {
                bh = availH;
                bw = bh * 16f / 9f;
            }
            float bx = card.centerX() - bw * 0.5f;
            float by = card.top + topArea + (availH - bh) * 0.5f;
            artRect.set(bx, by, bx + bw, by + bh);

            int save = c.save();
            clipPath.reset();
            clipPath.addRoundRect(artRect, artR, artR, Path.Direction.CW);
            c.clipPath(clipPath);
            Drawable d = entry.banner;
            d.setBounds(Math.round(bx), Math.round(by), Math.round(bx + bw), Math.round(by + bh));
            d.draw(c);
            c.restoreToCount(save);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Theme.dpf(0.8f));
            p.setColor(Theme.alpha(focused ? Theme.BRIGHT_FG : Theme.LIGHT_FG, focused ? 0.35f : 0.14f));
            c.drawRoundRect(artRect, artR, artR, p);
        } else {
            // the icon on a soft patch of its kind's color
            float sz = Math.min(availW, availH) * 0.90f;
            float ix = card.centerX() - sz * 0.5f;
            float iy = card.top + topArea + (availH - sz) * 0.5f;
            artRect.set(ix - Theme.dpf(4), iy - Theme.dpf(4), ix + sz + Theme.dpf(4), iy + sz + Theme.dpf(4));
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(kind, focused ? 0.18f : 0.10f));
            c.drawRoundRect(artRect, artR, artR, p);
            if (entry.icon != null) {
                int save = c.save();
                clipPath.reset();
                clipPath.addRoundRect(new RectF(ix, iy, ix + sz, iy + sz), artR, artR, Path.Direction.CW);
                c.clipPath(clipPath);
                entry.icon.setBounds(new Rect(Math.round(ix), Math.round(iy), Math.round(ix + sz), Math.round(iy + sz)));
                entry.icon.draw(c);
                c.restoreToCount(save);
            }
        }

        if (!labels) return;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(focused ? Theme.monoBold : Theme.monoMedium);
        p.setTextSize(Theme.sp(compact ? 8.6f : 9.4f));
        p.setColor(focused ? Theme.BRIGHT_FG : Theme.FG);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(GlassHelper.fit(p, entry.name(), card.width() - Theme.dpf(12)), card.centerX(),
                card.bottom - Theme.sp(compact ? 8f : 9.5f), p);
    }

    private void drawAllAppsGlyph(Canvas c, float cx, float cy, float size, boolean focused) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        float gap = size * 0.16f;
        float cell = (size - gap * 2f) / 3f;
        float startX = cx - size * 0.5f;
        float startY = cy - size * 0.5f;
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 3; col++) {
                float x = startX + col * (cell + gap);
                float y = startY + r * (cell + gap);
                p.setColor(focused
                        ? ((r + col) % 2 == 0 ? Theme.ACCENT : Theme.CYAN)
                        : Theme.alpha(Theme.ACCENT, 0.45f + (r == 1 && col == 1 ? 0.35f : 0f)));
                c.drawRoundRect(new RectF(x, y, x + cell, y + cell),
                        Math.min(Theme.dpf(2.5f), Theme.tileRadius), Math.min(Theme.dpf(2.5f), Theme.tileRadius), p);
            }
        }
    }
}
