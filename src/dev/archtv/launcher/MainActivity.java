package dev.archtv.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

/**
 * The home screen. Its pages:
 *   [1] home: the cards, the pinned apps and the dock
 *   [2] apps: every app that can be opened; menu pins and unpins
 *   [3] sys:  details about the device, and shortcuts to its settings
 * Everything is built from the settings (Theme, Config), so a change means building it again.
 * The theme editor (Editor) shows this same page smaller, next to its settings.
 */
public class MainActivity extends Activity {
    static final int TAB_HOME = 0, TAB_APPS = 1, TAB_SYS = 2;
    private static final int FILTER_ALL = 0, FILTER_TV = 1, FILTER_PINNED = 2;
    private static final long POLL_MS = 2500L;
    static final String KEY_SETUP = "setup_done";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SysStats stats = new SysStats();

    Config cfg = new Config();
    private int currentTab = TAB_HOME;
    private int drawerFilter = FILTER_ALL;
    private List<AppEntry> allApps = new ArrayList<>();
    private List<String> pinnedPkgs = new ArrayList<>();

    private FrameLayout root;
    private Stage stage;
    private Editor editor;
    private View asking;
    private TextView mistakes;

    private final List<PillButton> tabs = new ArrayList<>();
    private TextView statusRight;
    private FrameLayout bodyFrame;
    private final View[] pages = new View[3];

    private ClockCard clockCard;
    private FetchCard fetchCard;
    private BtopCard btopCard;
    private LinearLayout homeGrid;
    private TextView homeMeta;
    private final List<PillButton> dockButtons = new ArrayList<>();

    private final List<PillButton> filters = new ArrayList<>();
    private LinearLayout drawerGrid;
    private TextView drawerFooter;

    private SysInfoCard sysInfoCard;
    private TextView sysHealthText;

    /** For the remote's arrows: what is on each page, row by row. */
    private final List<List<View>> homeRows = new ArrayList<>(), drawerRows = new ArrayList<>(), sysRows = new ArrayList<>();

    static volatile boolean resumed;

    /** The page. The editor scales it down and freezes it: then it takes no focus and no taps. */
    static final class Stage extends FrameLayout {
        private boolean frozen;
        Stage(Context c) {
            super(c);
            setClipChildren(false);
        }
        void freeze(boolean on) {
            frozen = on;
            setDescendantFocusability(on ? FOCUS_BLOCK_DESCENDANTS : FOCUS_BEFORE_DESCENDANTS);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) { return frozen; }
        @Override public boolean onInterceptHoverEvent(MotionEvent e) { return frozen; }
    }

    // ------------------------------------------------------------------ what runs in the background

    private final Runnable pollTask = new Runnable() {
        @Override public void run() {
            if (editor == null && Store.changed()) readConfig();
            refreshStats();
            if (editor != null) editor.tick();
            handler.postDelayed(this, POLL_MS);
        }
    };

    /** The clock shows seconds: redraw it on each second boundary while it is on screen. */
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clockCard != null && currentTab == TAB_HOME) clockCard.invalidate();
            handler.postDelayed(this, 1000L - (System.currentTimeMillis() % 1000L) + 5L);
        }
    };

    /** Loading every app's label, icon and banner takes a TV stick 60-150 ms, so the list is
     *  kept between Home presses and reloaded only after a package is added, removed or changed. */
    private volatile boolean appsDirty = false;
    private List<AppEntry> gridsBuiltFor;
    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // Fire OS flips components of Amazon background packages (com.amazon.ceviche) on every
            // Home press; a change only matters to a package that is, or now becomes, launchable.
            if (Intent.ACTION_PACKAGE_CHANGED.equals(i.getAction()) && i.getData() != null) {
                String pkg = i.getData().getSchemeSpecificPart();
                if (!isListed(pkg) && !AppEntry.hasLauncherActivity(c, pkg)) return;
            }
            appsDirty = true;
        }
    };

    private boolean isListed(String pkg) {
        for (AppEntry e : allApps) if (e.pkg.equals(pkg)) return true;
        return false;
    }

    // ------------------------------------------------------------------ start and stop

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Store.init(this);
        stats.initStatic(this);
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addAction(Intent.ACTION_PACKAGE_REPLACED);
        pf.addDataScheme("package");
        registerReceiver(pkgReceiver, pf);

        root = new FrameLayout(this);
        stage = new Stage(this);
        root.addView(stage, matchParent());
        setContentView(root);
        // The background covers the whole window: skip the window's own fill
        getWindow().setBackgroundDrawable(null);

        cfg = Store.load();
        Theme.apply(this, cfg);
        reloadApps();
        currentTab = startPage();
        rebuild();
        boolean asked = open(getIntent());
        showMistakes();
        if (!asked && !Store.conf().exists() && cfg.bool("misc:setup")
                && !getSharedPreferences(AppEntry.PREFS, MODE_PRIVATE).getBoolean(KEY_SETUP, false)) openEditor(true);
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) {}
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        overridePendingTransition(0, 0);
        if (editor != null && intent.getStringExtra("page") == null) {
            if (asking != null) endAsk();
            editor.home();
            return;
        }
        open(intent);
        refreshStats();
    }

    /**
     * Another device can open a page over adb:
     * am start -n dev.archtv.launcher/.MainActivity --es page home|apps|sys|theme|setup
     */
    private boolean open(Intent i) {
        String pg = i != null ? i.getStringExtra("page") : null;
        boolean theme = "theme".equals(pg), setup = "setup".equals(pg);
        if (theme || setup) {
            if (editor == null) openEditor(setup);
            return true;
        }
        if (editor != null) closeEditor();
        switchTab("apps".equals(pg) ? TAB_APPS : "sys".equals(pg) ? TAB_SYS : "home".equals(pg) ? TAB_HOME : startPage(), true);
        return pg != null;
    }

    private int startPage() {
        String p = cfg.str("misc:start_page");
        return p.equals("apps") ? TAB_APPS : p.equals("sys") ? TAB_SYS : TAB_HOME;
    }

    @Override
    protected void onResume() {
        super.onResume();
        long t0 = SystemClock.uptimeMillis();
        if (appsDirty) {
            appsDirty = false;
            reloadApps();
        }
        if (editor == null && Store.changed()) readConfig();
        else if (gridsBuiltFor != allApps) fillGrids();
        refreshStats();
        Log.i("ArchTV", "resume: " + (SystemClock.uptimeMillis() - t0) + " ms");
        handler.removeCallbacks(pollTask);
        handler.postDelayed(pollTask, POLL_MS);
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
        resumed = true;
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(pollTask);
        handler.removeCallbacks(clockTick);
        super.onPause();
    }

    // ------------------------------------------------------------------ settings

    /** archtv.conf was changed from outside, or is read for the first time. */
    private void readConfig() {
        cfg = Store.load();
        Theme.apply(this, cfg);
        pinnedPkgs = AppEntry.loadPins(this, allApps);
        rebuild();
        focusContent();
        showMistakes();
    }

    /** Like Hyprland, says at the top what is wrong with the file. */
    private void showMistakes() {
        if (mistakes != null) root.removeView(mistakes);
        mistakes = null;
        List<String> all = Store.errors;
        if (all.isEmpty()) return;
        StringBuilder b = new StringBuilder("archtv.conf");
        for (int i = 0; i < Math.min(4, all.size()); i++) b.append("\n").append(all.get(i));
        if (all.size() > 4) b.append("\nand ").append(all.size() - 4).append(" more");
        TextView t = new TextView(this);
        t.setText(b);
        Theme.text(t, 9f, Theme.monoRegular, 0xFFFFE9EC);
        t.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xF2401820);
        g.setStroke(Theme.dp(1.5f), 0xFFE0566E);
        g.setCornerRadius(Math.min(Theme.cardRadius, Theme.dpf(12)));
        t.setBackground(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Theme.dp(8);
        root.addView(t, lp);
        mistakes = t;
        handler.postDelayed(() -> { if (mistakes == t) { root.removeView(t); mistakes = null; } }, 20000);
    }

    private boolean pending;

    /** The editor changed a setting: show it, at most once a frame however fast the changes come. */
    void settingsChanged() {
        if (pending) return;
        pending = true;
        handler.post(() -> {
            pending = false;
            Theme.apply(this, cfg);
            rebuild();
            if (editor == null) focusContent();   // closed in the meantime
        });
    }

    /** For the editor: settings taken from a saved look, or the ones the app starts with. */
    void useSettings(Config c) { cfg.restore(c.snapshot()); }

    void openEditor(boolean setup) {
        if (editor != null) return;
        if (mistakes != null) root.removeView(mistakes);
        editor = new Editor(this, setup);
        stage.freeze(true);
        root.addView(editor, 0, matchParent());
        rebuild();
        switchTab(TAB_HOME, false);
        editor.requestFocus();
    }

    void closeEditor() {
        if (editor == null) return;
        root.removeView(editor);
        editor = null;
        stage.freeze(false);
        stage.setScaleX(1f);
        stage.setScaleY(1f);
        stage.setTranslationX(0f);
        stage.setTranslationY(0f);
        rebuild();
        switchTab(TAB_HOME, true);
    }

    /** Puts the page into the editor's frame. */
    void placeStage(float x, float y, float scale) {
        stage.setPivotX(0f);
        stage.setPivotY(0f);
        stage.setScaleX(scale);
        stage.setScaleY(scale);
        stage.setTranslationX(x);
        stage.setTranslationY(y);
    }

    List<AppEntry> apps() { return allApps; }
    List<String> pins() { return pinnedPkgs; }

    void setPins(List<String> pins) {
        AppEntry.savePins(this, pins);
        pinnedPkgs = AppEntry.loadPins(this, allApps);
        fillGrids();
    }

    boolean homeButtonWorks() { return HomeInterceptService.isConnected(); }

    // ------------------------------------------------------------------ typing

    /** Asks for a line of text with the device's keyboard. Back leaves it as it was. */
    void ask(String title, String now, Consumer<String> done) {
        endAsk();
        float u = root.getHeight() / 540f;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * u);
        box.setPadding(pad, pad, pad, pad);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF12131F);
        g.setStroke(Math.round(1.5f * u), 0xFF818CF8);
        g.setCornerRadius(10 * u);
        box.setBackground(g);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFA5B4FC);
        t.setTypeface(Editor.bold(this));
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 12 * u);
        box.addView(t);
        EditText e = new EditText(this);
        e.setText(now);
        e.setSelectAllOnFocus(true);
        e.setSingleLine(true);
        e.setTextColor(0xFFE6E3F5);
        e.setTypeface(Editor.regular(this));
        e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 15 * u);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setOnEditorActionListener((v, action, ev) -> {
            if (ev != null && ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            String s = e.getText().toString().trim();
            endAsk();
            if (action != EditorInfo.IME_ACTION_PREVIOUS) done.accept(s);   // Fire TV's keyboard sends that for Back
            return true;
        });
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView hint = new TextView(this);
        hint.setText("next, done or enter keeps it, back leaves it as it was");
        hint.setTextColor(0xFF8A86A8);
        hint.setTypeface(Editor.regular(this));
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 9.5f * u);
        box.addView(hint);
        FrameLayout back = new FrameLayout(this);
        back.setBackgroundColor(0xB0000000);
        back.setClickable(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(460 * u), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Math.round(50 * u);
        back.addView(box, lp);
        root.addView(back, matchParent());
        asking = back;
        e.requestFocus();
        e.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null && asking == back) im.showSoftInput(e, 0);
        }, 120);
    }

    private void endAsk() {
        if (asking == null) return;
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(asking.getWindowToken(), 0);
        root.removeView(asking);
        asking = null;
        if (editor != null) editor.requestFocus();
    }

    // ------------------------------------------------------------------ keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (asking != null) {
            if (k != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
            if (e.getAction() == KeyEvent.ACTION_UP) endAsk();
            return true;
        }
        if (editor != null) return editor.dispatchKeyEvent(e) || super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && !e.hasModifiers(KeyEvent.META_ALT_ON)) {
            if (k == KeyEvent.KEYCODE_DPAD_UP) return move(0, -1);
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) return move(0, 1);
            if (k == KeyEvent.KEYCODE_DPAD_LEFT) return move(-1, 0);
            if (k == KeyEvent.KEYCODE_DPAD_RIGHT) return move(1, 0);
        }
        return super.dispatchKeyEvent(e);
    }

    /** The rows of the page on screen, from top to bottom, with the bar where it is. */
    private List<List<View>> rows() {
        List<List<View>> out = new ArrayList<>(currentTab == TAB_HOME ? homeRows : currentTab == TAB_APPS ? drawerRows : sysRows);
        if (!tabs.isEmpty()) {
            boolean bottom = cfg.str("bar:position").equals("bottom");
            out.add(bottom ? out.size() : 0, new ArrayList<>(tabs));
        }
        return out;
    }

    /** One step with the remote's arrows: along the row, or to what is nearest in the next one. */
    private boolean move(int dx, int dy) {
        View cur = getCurrentFocus();
        List<List<View>> rows = rows();
        for (int r = 0; r < rows.size(); r++) {
            int c = rows.get(r).indexOf(cur);
            if (c < 0) continue;
            View to = null;
            if (dx != 0) {
                if (c + dx >= 0 && c + dx < rows.get(r).size()) to = rows.get(r).get(c + dx);
            } else {
                for (int n = r + dy; n >= 0 && n < rows.size() && to == null; n += dy) {
                    float best = Float.MAX_VALUE;
                    for (View v : rows.get(n)) {
                        float d = Math.abs(centerX(v) - centerX(cur));
                        if (d < best - 1f) { best = d; to = v; }
                    }
                }
            }
            if (to != null && to.requestFocus()) {
                to.playSoundEffect(SoundEffectConstants.getContantForFocusDirection(
                        dx < 0 ? View.FOCUS_LEFT : dx > 0 ? View.FOCUS_RIGHT : dy < 0 ? View.FOCUS_UP : View.FOCUS_DOWN));
            }
            return true;
        }
        focusContent();
        return true;
    }

    private static float centerX(View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        return at[0] + v.getWidth() * v.getScaleX() * 0.5f;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (currentTab != TAB_HOME) switchTab(TAB_HOME, true);
            return true; // on home, Back does nothing: it would fall through to Amazon's screen
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View focused = getCurrentFocus();
            if (focused instanceof AppTileView && !((AppTileView) focused).getEntry().isAllAppsTile) {
                handlePinToggle(((AppTileView) focused).getEntry());
            } else {
                switchTab((currentTab + 1) % 3, true);
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ apps and pins

    private void reloadApps() {
        allApps = AppEntry.loadAll(this);
        pinnedPkgs = AppEntry.loadPins(this, allApps);
    }

    private void handlePinToggle(AppEntry entry) {
        boolean nowPinned = AppEntry.togglePin(this, allApps, entry.pkg);
        pinnedPkgs = AppEntry.loadPins(this, allApps);
        boolean room = pinnedPkgs.indexOf(entry.pkg) < AppEntry.maxPins();
        Toast.makeText(this, (nowPinned ? "pinned " : "unpinned ") + entry.name() + (nowPinned && !room ? ", but the home page is full" : ""), Toast.LENGTH_SHORT).show();
        fillGrids();
        View found = null;
        for (List<View> row : currentTab == TAB_APPS ? drawerRows : homeRows)
            for (View v : row) if (v instanceof AppTileView && ((AppTileView) v).getEntry().pkg.equals(entry.pkg)) found = v;
        if (found != null) found.requestFocus();
        else focusContent();
    }

    private void fillGrids() {
        gridsBuiltFor = allApps;
        if (pages[TAB_HOME] != null) fillHomeGrid();
        if (pages[TAB_APPS] != null) fillDrawer();
        if (editor != null) editor.dressPreview();
    }

    // ------------------------------------------------------------------ building the page

    private void rebuild() {
        View d = getWindow().getDecorView();
        int w = root.getWidth() > 0 ? root.getWidth() : d.getWidth(), h = root.getHeight() > 0 ? root.getHeight() : d.getHeight();
        Backdrop.prepare(w, h);
        root.setPointerIcon(Cursor.make(this));
        stage.removeAllViews();
        for (int i = 0; i < pages.length; i++) pages[i] = null;
        tabs.clear();
        homeRows.clear();
        drawerRows.clear();
        sysRows.clear();
        clockCard = null;
        fetchCard = null;
        btopCard = null;
        sysInfoCard = null;
        sysHealthText = null;
        statusRight = null;
        homeGrid = null;
        drawerGrid = null;
        gridsBuiltFor = allApps;

        stage.addView(new Backdrop(this), matchParent());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        int out = Theme.dp(cfg.num("general:gaps_out"));
        col.setPadding(out, out, out, out);

        bodyFrame = new FrameLayout(this);
        bodyFrame.setClipChildren(false);
        bodyFrame.setClipToPadding(false);
        col.addView(bodyFrame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (cfg.bool("bar:enabled")) {
            boolean bottom = cfg.str("bar:position").equals("bottom");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(cfg.num("bar:height")));
            if (bottom) lp.topMargin = gapIn(); else lp.bottomMargin = gapIn();
            col.addView(buildBar(), bottom ? 1 : 0, lp);
        }
        stage.addView(col, matchParent());
        show(currentTab);
        refreshStats();
        // the other pages follow when there is time, so that the first one is up sooner
        handler.removeCallbacks(others);
        if (editor == null) handler.postDelayed(others, 400);
        else editor.dressPreview();
    }

    private final Runnable others = () -> {
        for (int i = 0; i < pages.length; i++) page(i);
    };

    private int gapIn() { return Theme.dp(cfg.num("general:gaps_in")); }

    /** Builds a page the first time it is needed. */
    private View page(int tab) {
        if (pages[tab] == null) {
            pages[tab] = tab == TAB_HOME ? buildHomeView() : tab == TAB_APPS ? buildAppsView() : buildSysView();
            pages[tab].setVisibility(tab == currentTab ? View.VISIBLE : View.GONE);
            bodyFrame.addView(pages[tab], matchParent());
            showStats();
        }
        return pages[tab];
    }

    private View show(int tab) {
        currentTab = tab;
        View v = page(tab);
        for (int i = 0; i < pages.length; i++) if (pages[i] != null) pages[i].setVisibility(i == tab ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).setActive(i == tab);
        return v;
    }

    void switchTab(int tab, boolean focus) {
        int from = currentTab;
        View v = show(tab);
        if (from != tab) playPage(v, tab > from ? 1 : -1);
        if (tab != TAB_HOME || focus) refreshStats();
        if (focus) focusContent();
    }

    /** The page change, as set under animations. */
    private void playPage(View v, int dir) {
        String kind = cfg.str("animations:page");
        if (Theme.animMs == 0 || kind.equals("none")) return;
        v.animate().cancel();
        v.setAlpha(0f);
        if (kind.equals("slide")) v.setTranslationX(dir * bodyFrame.getWidth() * 0.22f);
        if (kind.equals("popin")) {
            v.setScaleX(0.88f);
            v.setScaleY(0.88f);
        }
        v.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f).setDuration(Math.max(120, Theme.animMs * 3 / 2)).setInterpolator(Theme.curve).start();
    }

    void replayPage() { playPage(page(currentTab), 1); }

    private void focusContent() {
        if (editor != null || asking != null) return;
        int tab = currentTab;
        bodyFrame.post(() -> {
            if (editor != null || tab != currentTab) return;
            List<List<View>> rows = tab == TAB_HOME ? homeRows : tab == TAB_APPS ? drawerRows : sysRows;
            // on the apps page the first row is the filters
            List<View> row = rows.isEmpty() ? null : rows.get(tab == TAB_APPS && rows.size() > 1 ? 1 : 0);
            if (row != null && !row.isEmpty()) row.get(0).requestFocus();
        });
    }

    /** The apps on the page the editor shows, to make one look selected. */
    List<AppTileView> shownTiles() {
        List<AppTileView> out = new ArrayList<>();
        for (List<View> row : currentTab == TAB_APPS ? drawerRows : homeRows) for (View v : row) if (v instanceof AppTileView) out.add((AppTileView) v);
        return out;
    }

    // ------------------------------------------------------------------ the bar

    private View buildBar() {
        FrameLayout bar = new FrameLayout(this);
        bar.setClipChildren(false);
        bar.addView(new BarBgView(this), matchParent());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(12), 0, Theme.dp(12), 0);
        row.setClipChildren(false);

        for (String m : cfg.list("bar:modules_left")) {
            if (m.equals("logo") && !cfg.str("general:logo").equals("none")) {
                View logo = new View(this) {
                    private final Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override protected void onDraw(Canvas c) {
                        Logo.draw(c, lp, getWidth() * 0.5f, getHeight() * 0.5f, Theme.dpf(16));
                    }
                };
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Theme.dp(20), Theme.dp(20));
                lp.rightMargin = Theme.dp(7);
                row.addView(logo, lp);
            } else if (m.equals("name")) {
                TextView name = new TextView(this);
                SpannableStringBuilder sb = new SpannableStringBuilder();
                appendColored(sb, cfg.str("general:user"), Theme.BRIGHT_FG);
                sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                appendColored(sb, "@" + SysStats.hostName(), Theme.DARK_FG);
                name.setText(sb);
                Theme.text(name, 9.6f, Theme.monoRegular, Theme.BRIGHT_FG);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setMaxWidth(Theme.dp(260));
                LinearLayout.LayoutParams lp = wrap();
                lp.rightMargin = Theme.dp(14);
                row.addView(name, lp);
            } else if (m.equals("tabs")) {
                String[] names = {"1 home", "2 apps", "3 sys"};
                for (int i = 0; i < names.length; i++) {
                    final int tab = i;
                    PillButton b = new PillButton(this, names[i], PillButton.IconKind.NONE);
                    b.setId(View.generateViewId());
                    b.setOnClickListener(v -> switchTab(tab, true));
                    tabs.add(b);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Theme.dp(i == 2 ? 60 : 66), Math.min(Theme.dp(24), Theme.dp(cfg.num("bar:height") - 6)));
                    lp.rightMargin = Theme.dp(i == 2 ? 14 : 6);
                    row.addView(b, lp);
                }
            }
        }

        statusRight = new TextView(this);
        Theme.text(statusRight, 8.8f, Theme.monoRegular, Theme.FG);
        statusRight.setSingleLine(true);
        statusRight.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        statusRight.setEllipsize(TextUtils.TruncateAt.START);
        row.addView(statusRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        bar.addView(row, matchParent());
        return bar;
    }

    private CharSequence status() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String sep = cfg.str("bar:separator");
        for (String m : cfg.list("bar:modules_right")) {
            if (m.equals("bluetooth") && !stats.btConnected) continue;
            if (m.equals("cpu") && !stats.cpuFromProc && stats.cpuFreqMhz <= 0) continue;
            if (sb.length() > 0) appendColored(sb, sep.isEmpty() ? "   " : "  " + sep + "  ", Theme.MUTED);
            switch (m) {
                case "bluetooth": appendColored(sb, "bt:" + stats.speaker(), Theme.CYAN); break;
                case "ip": appendColored(sb, stats.ip, "offline".equals(stats.ip) ? Theme.DARK_FG : Theme.GREEN); break;
                case "memory": appendColored(sb, "mem " + Math.round(stats.memPct) + "%", stats.memPct > 88 ? Theme.RED : Theme.FG); break;
                case "cpu": appendColored(sb, "cpu " + (stats.cpuFromProc && stats.cpuPct >= 0 ? Math.round(stats.cpuPct) + "%"
                        : String.format(java.util.Locale.US, "%.1f GHz", stats.cpuFreqMhz / 1000f)), Theme.FG); break;
                case "disk": appendColored(sb, SysStats.fmtBytes(stats.diskAvail) + " free", Theme.CYAN); break;
                case "uptime": appendColored(sb, "up " + SysStats.fmtUptime(stats.uptimeSec), Theme.DARK_FG); break;
                case "os": appendColored(sb, stats.osLabel.replace("fire os ", "fos "), Theme.DARK_FG); break;
                case "date": appendColored(sb, ClockCard.date(ClockCard.now()), Theme.FG); break;
                default: {
                    Date now = ClockCard.now();
                    String t = ClockCard.time(now), ap = ClockCard.amPm(now);
                    int c = t.indexOf(':');
                    appendColored(sb, t.substring(0, c), Theme.BRIGHT_FG);
                    appendColored(sb, ":", Theme.ACCENT);
                    appendColored(sb, t.substring(c + 1) + (ap.isEmpty() ? "" : " " + ap), Theme.BRIGHT_FG);
                }
            }
        }
        return sb;
    }

    // ------------------------------------------------------------------ [1] home

    private View buildHomeView() {
        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setClipChildren(false);
        split.setClipToPadding(false);
        homeRows.clear();
        dockButtons.clear();

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setClipChildren(false);
        right.setClipToPadding(false);

        FrameLayout panel = new FrameLayout(this);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.addView(new GlassPanelView(this), matchParent());
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setClipChildren(false);
        inner.setClipToPadding(false);
        int side = Math.max(Theme.dp(12), Math.round(Theme.cardRadius * 0.45f)), ends = Math.max(Theme.dp(10), Math.round(Theme.cardRadius * 0.45f));
        inner.setPadding(side, ends, side, ends);

        homeMeta = null;
        if (cfg.bool("apps:header")) {
            LinearLayout hdr = new LinearLayout(this);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            hdr.setPadding(Theme.dp(4), 0, Theme.dp(4), Theme.dp(6));
            TextView title = new TextView(this);
            title.setText(cfg.str("apps:title"));
            title.setSingleLine(true);
            Theme.text(title, 9.5f, Theme.monoBold, Theme.ACCENT);
            hdr.addView(title);
            hdr.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            homeMeta = new TextView(this);
            homeMeta.setSingleLine(true);
            Theme.text(homeMeta, 8f, Theme.monoRegular, Theme.DARK_FG);
            hdr.addView(homeMeta);
            inner.addView(hdr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(Theme.dp(20), Math.round(Theme.sp(19f)))));
        }

        homeGrid = new LinearLayout(this);
        homeGrid.setOrientation(LinearLayout.VERTICAL);
        homeGrid.setClipChildren(false);
        homeGrid.setClipToPadding(false);
        inner.addView(homeGrid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        panel.addView(inner, matchParent());
        right.addView(panel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View dock = buildDock();
        if (dock != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(cfg.num("dock:height")));
            lp.topMargin = gapIn();
            right.addView(dock, lp);
        }

        View cards = buildCards();
        float share = cfg.num("cards:width") / 100f;
        split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - share));
        if (cards != null) {
            boolean onRight = cfg.str("general:layout").equals("right");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, share);
            if (onRight) lp.leftMargin = gapIn(); else lp.rightMargin = gapIn();
            split.addView(cards, onRight ? 1 : 0, lp);
        }
        fillHomeGrid();
        return split;
    }

    private View buildCards() {
        clockCard = null;
        fetchCard = null;
        btopCard = null;
        List<String> show = cfg.list("cards:show");
        if (show.isEmpty() || cfg.str("general:layout").equals("none")) return null;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < show.size(); i++) {
            View card;
            float weight;
            switch (show.get(i)) {
                case "clock": card = clockCard = new ClockCard(this); weight = 1.05f; break;
                case "fetch": card = fetchCard = new FetchCard(this); weight = 1.66f; break;
                default: card = btopCard = new BtopCard(this); weight = 1.12f;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight);
            if (i > 0) lp.topMargin = gapIn();
            col.addView(card, lp);
        }
        return col;
    }

    private View buildDock() {
        List<String> show = cfg.list("dock:buttons");
        if (show.isEmpty() || !cfg.bool("dock:enabled")) return null;
        FrameLayout dock = new FrameLayout(this);
        dock.setClipChildren(false);
        dock.addView(new GlassPanelView(this), matchParent());
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(8), Theme.dp(6), Theme.dp(8), Theme.dp(6));
        row.setClipChildren(false);
        for (String b : show) {
            PillButton p;
            switch (b) {
                case "settings": p = button("settings", PillButton.IconKind.SETTINGS, Theme.ACCENT, v -> AppEntry.openSettings(this)); break;
                case "bluetooth": p = button("bluetooth", PillButton.IconKind.BLUETOOTH, Theme.CYAN, v -> AppEntry.openBluetooth(this)); break;
                case "network": p = button("network", PillButton.IconKind.NETWORK, Theme.GREEN, v -> AppEntry.openNetwork(this)); break;
                case "apps": p = button("apps mgr", PillButton.IconKind.APPS, Theme.MAGENTA, v -> AppEntry.openAppsManager(this)); break;
                case "display": p = button("display", PillButton.IconKind.DISPLAY, Theme.BLUE, v -> AppEntry.openDisplaySound(this)); break;
                case "accessibility": p = button("access", PillButton.IconKind.ACCESSIBILITY, Theme.YELLOW, v -> AppEntry.openAccessibilitySettings(this)); break;
                case "amazon": p = button("amazon", PillButton.IconKind.AMAZON, Theme.ORANGE, v -> AppEntry.openAmazonHome(this)); break;
                default: p = button("theme", PillButton.IconKind.THEME, Theme.activeBorder, v -> openEditor(false));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (!dockButtons.isEmpty()) lp.leftMargin = Theme.dp(7);
            dockButtons.add(p);
            row.addView(p, lp);
        }
        dock.addView(row, matchParent());
        return dock;
    }

    private PillButton button(String label, PillButton.IconKind icon, int accent, View.OnClickListener click) {
        PillButton b = new PillButton(this, label, icon);
        b.setAccentColor(accent);
        b.setOnClickListener(click);
        return b;
    }

    private void fillHomeGrid() {
        if (homeGrid == null) return;
        homeGrid.removeAllViews();
        homeRows.clear();
        int cols = Math.round(cfg.num("apps:columns")), rows = Math.round(cfg.num("apps:rows")), gap = Theme.dp(cfg.num("apps:gap"));

        List<AppEntry> tiles = new ArrayList<>();
        for (String pkg : pinnedPkgs) {
            if (tiles.size() >= cols * rows - 1) break;
            for (AppEntry e : allApps) if (e.pkg.equals(pkg)) { tiles.add(e); break; }
        }
        tiles.add(AppEntry.allAppsTile());
        if (homeMeta != null) homeMeta.setText(allApps.size() + " apps · ok launch · menu unpin");

        int idx = 0;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = row();
            List<View> nav = new ArrayList<>();
            for (int c = 0; c < cols; c++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (c < cols - 1) lp.rightMargin = gap;
                if (idx < tiles.size()) {
                    final AppEntry e = tiles.get(idx++);
                    AppTileView tv = new AppTileView(this, e, rows > 3 || cols > 4);
                    tv.setId(View.generateViewId());
                    tv.setOnClickListener(v -> { if (e.isAllAppsTile) switchTab(TAB_APPS, true); else AppEntry.launch(this, e); });
                    if (!e.isAllAppsTile) tv.setOnLongClickListener(v -> { handlePinToggle(e); return true; });
                    nav.add(tv);
                    row.addView(tv, lp);
                } else {
                    row.addView(new View(this), lp);
                }
            }
            if (!nav.isEmpty()) homeRows.add(nav);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (r < rows - 1) rlp.bottomMargin = gap;
            homeGrid.addView(row, rlp);
        }
        if (!dockButtons.isEmpty()) homeRows.add(new ArrayList<>(dockButtons));
    }

    // ------------------------------------------------------------------ [2] apps

    private View buildAppsView() {
        FrameLayout panel = new FrameLayout(this);
        panel.setClipChildren(false);
        panel.addView(new GlassPanelView(this), matchParent());

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setClipChildren(false);
        inner.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Theme.dp(4), 0, Theme.dp(4), Theme.dp(8));
        TextView title = new TextView(this);
        title.setText("all apps");
        Theme.text(title, 10f, Theme.monoBold, Theme.ACCENT);
        LinearLayout.LayoutParams tLp = wrap();
        tLp.rightMargin = Theme.dp(14);
        top.addView(title, tLp);

        filters.clear();
        String[] names = {"all", "tv", "pinned"};
        int[] widths = {58, 48, 72};
        for (int i = 0; i < names.length; i++) {
            final int f = i;
            PillButton b = new PillButton(this, names[i], PillButton.IconKind.NONE);
            b.setId(View.generateViewId());
            b.setOnClickListener(v -> { drawerFilter = f; fillDrawer(); });
            filters.add(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Theme.dp(widths[i]), Theme.dp(23));
            lp.rightMargin = Theme.dp(6);
            top.addView(b, lp);
        }
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView hint = new TextView(this);
        hint.setText("ok launch · menu pin/unpin · back home");
        Theme.text(hint, 8f, Theme.monoRegular, Theme.DARK_FG);
        top.addView(hint);
        inner.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(32)));

        // in a frame that clips it, so that rows never overlap the footer
        FrameLayout clip = new FrameLayout(this);
        ScrollView sv = scroller();
        drawerGrid = new LinearLayout(this);
        drawerGrid.setOrientation(LinearLayout.VERTICAL);
        drawerGrid.setClipChildren(false);
        drawerGrid.setClipToPadding(false);
        drawerGrid.setPadding(Theme.dp(6), Theme.dp(6), Theme.dp(6), Theme.dp(8));
        sv.addView(drawerGrid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        clip.addView(sv, matchParent());
        inner.addView(clip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        drawerFooter = null;
        if (cfg.bool("drawer:footer")) {
            drawerFooter = new TextView(this);
            drawerFooter.setText("select an app");
            drawerFooter.setSingleLine(true);
            Theme.text(drawerFooter, 8f, Theme.monoRegular, Theme.DARK_FG);
            drawerFooter.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(4), 0);
            inner.addView(drawerFooter, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(18)));
        }
        panel.addView(inner, matchParent());
        fillDrawer();
        return panel;
    }

    /** Scrolls a little further than the selected one's edge, as it grows and glows. */
    private ScrollView scroller() {
        ScrollView sv = new ScrollView(this) {
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) {
                r.inset(0, -Theme.dp(10));
                return super.computeScrollDeltaToGetChildRectOnScreen(r);
            }
        };
        sv.setVerticalScrollBarEnabled(false);
        return sv;
    }

    private void fillDrawer() {
        if (drawerGrid == null) return;
        drawerGrid.removeAllViews();
        drawerRows.clear();
        drawerRows.add(new ArrayList<>(filters));
        for (int i = 0; i < filters.size(); i++) filters.get(i).setActive(drawerFilter == i);

        List<AppEntry> shown = new ArrayList<>();
        for (AppEntry e : allApps) {
            if (drawerFilter == FILTER_TV && !e.leanback) continue;
            if (drawerFilter == FILTER_PINNED ? !pinnedPkgs.contains(e.pkg) : e.hidden()) continue;
            shown.add(e);
        }
        AppEntry.sort(shown);

        final int cols = Math.round(cfg.num("drawer:columns"));
        int tileH = Theme.dp(cfg.num("drawer:height")), gap = Theme.dp(cfg.num("drawer:gap"));
        for (int idx = 0; idx < shown.size(); ) {
            LinearLayout row = row();
            List<View> nav = new ArrayList<>();
            for (int c = 0; c < cols; c++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, tileH, 1f);
                if (c < cols - 1) lp.rightMargin = gap;
                if (idx < shown.size()) {
                    final AppEntry e = shown.get(idx++);
                    AppTileView tv = new AppTileView(this, e, true);
                    tv.setId(View.generateViewId());
                    tv.setPinnedBadge(pinnedPkgs.contains(e.pkg));
                    tv.setOnClickListener(v -> AppEntry.launch(this, e));
                    tv.setOnLongClickListener(v -> { handlePinToggle(e); return true; });
                    View.OnFocusChangeListener base = tv.getOnFocusChangeListener();
                    tv.setOnFocusChangeListener((v, on) -> {
                        base.onFocusChange(v, on);
                        if (on && drawerFooter != null) drawerFooter.setText(e.pkg + "  ·  " + (e.leanback ? "tv" : "android") + (pinnedPkgs.contains(e.pkg) ? "  ·  pinned" : ""));
                    });
                    nav.add(tv);
                    row.addView(tv, lp);
                } else {
                    row.addView(new View(this), lp);
                }
            }
            drawerRows.add(nav);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, tileH);
            rlp.bottomMargin = gap;
            drawerGrid.addView(row, rlp);
        }
    }

    // ------------------------------------------------------------------ [3] sys

    private View buildSysView() {
        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setClipChildren(false);
        sysRows.clear();

        sysInfoCard = new SysInfoCard(this);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lLp.rightMargin = gapIn();
        split.addView(sysInfoCard, lLp);

        FrameLayout panel = new FrameLayout(this);
        panel.setClipChildren(false);
        panel.addView(new GlassPanelView(this), matchParent());
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(Theme.dp(16), Theme.dp(14), Theme.dp(16), Theme.dp(14));
        inner.setClipChildren(false);
        inner.setClipToPadding(false);   // the selected button grows into it

        TextView title = new TextView(this);
        title.setText("control & health");
        Theme.text(title, 10f, Theme.monoBold, Theme.ACCENT);
        inner.addView(title);

        sysHealthText = new TextView(this);
        Theme.text(sysHealthText, 8.8f, Theme.monoRegular, Theme.FG);
        sysHealthText.setLineSpacing(Theme.dpf(3), 1f);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = Theme.dp(8);
        hLp.bottomMargin = Theme.dp(12);
        inner.addView(sysHealthText, hLp);

        sysRow(inner, button("theme editor", PillButton.IconKind.THEME, Theme.activeBorder, v -> openEditor(false)),
                button("setup", PillButton.IconKind.RESET, Theme.ACCENT, v -> openEditor(true)));
        sysRow(inner, button("fire os settings", PillButton.IconKind.SETTINGS, Theme.ACCENT, v -> AppEntry.openSettings(this)),
                button("bluetooth devices", PillButton.IconKind.BLUETOOTH, Theme.CYAN, v -> AppEntry.openBluetooth(this)));
        sysRow(inner, button("network / wifi", PillButton.IconKind.NETWORK, Theme.GREEN, v -> AppEntry.openNetwork(this)),
                button("display & sound", PillButton.IconKind.DISPLAY, Theme.BLUE, v -> AppEntry.openDisplaySound(this)));
        sysRow(inner, button("manage apps", PillButton.IconKind.APPS, Theme.MAGENTA, v -> AppEntry.openAppsManager(this)),
                button("accessibility", PillButton.IconKind.ACCESSIBILITY, Theme.YELLOW, v -> AppEntry.openAccessibilitySettings(this)));
        sysRow(inner, button("reset pinned apps", PillButton.IconKind.RESET, Theme.RED, v -> {
            AppEntry.resetPins(this);
            pinnedPkgs = AppEntry.loadPins(this, allApps);
            fillGrids();
            Toast.makeText(this, "pins reset to default", Toast.LENGTH_SHORT).show();
        }), button("stock amazon home", PillButton.IconKind.AMAZON, Theme.ORANGE, v -> AppEntry.openAmazonHome(this)));

        TextView note = new TextView(this);
        String tip = cfg.str("misc:tip");
        note.setText((tip.isEmpty() ? "" : tip + "\n\n") + "archtv v" + version() + "  ·  " + Theme.name + "  ·  offline  ·  zero telemetry");
        Theme.text(note, 7.8f, Theme.monoRegular, Theme.DARK_FG);
        LinearLayout.LayoutParams nLp = wrap();
        nLp.topMargin = Theme.dp(6);
        inner.addView(note, nLp);

        // scrolls when a large scale leaves too little room
        ScrollView sv = scroller();
        panel.setClipChildren(true);
        sv.addView(inner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams sLp = matchParent();
        int in = Theme.dp(2);
        sLp.setMargins(in, in, in, in);
        panel.addView(sv, sLp);
        split.addView(panel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return split;
    }

    String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    private void sysRow(LinearLayout parent, PillButton a, PillButton b) {
        LinearLayout r = row();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.rightMargin = Theme.dp(8);
        r.addView(a, lp);
        r.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(40));
        rlp.bottomMargin = Theme.dp(8);
        parent.addView(r, rlp);
        List<View> nav = new ArrayList<>();
        nav.add(a);
        nav.add(b);
        sysRows.add(nav);
    }

    // ------------------------------------------------------------------ live details

    private void refreshStats() {
        stats.sample(this);
        showStats();
    }

    private void showStats() {
        if (clockCard != null) clockCard.update(stats);
        if (fetchCard != null) fetchCard.update(stats);
        if (btopCard != null) btopCard.update(stats);
        if (sysInfoCard != null) sysInfoCard.update(stats);
        if (statusRight != null) statusRight.setText(status());
        if (sysHealthText != null) {
            String state = HomeInterceptService.isConnected() ? "active (intercepting Home)"
                    : HomeInterceptService.isEnabledInSettings(this) ? "enabled (waiting to bind)"
                    : "inactive — see setup";
            int bad = Store.errors.size();
            sysHealthText.setText("home intercept  : " + state + "\n"
                    + "pinned tiles    : " + pinnedPkgs.size() + " / " + AppEntry.maxPins() + "  (" + allApps.size() + " launchable)\n"
                    + "network mode    : offline (no INTERNET permission)\n"
                    + "bluetooth audio : " + (stats.btConnected ? "connected (" + stats.speaker() + ")" : "not connected") + "\n"
                    + "archtv.conf     : " + (bad > 0 ? bad + (bad == 1 ? " mistake: " : " mistakes, first: ") + Store.errors.get(0)
                    : Store.conf().exists() ? cfg.count() + (cfg.count() == 1 ? " setting" : " settings") : "none yet, using the defaults"));
        }
    }

    private static void appendColored(SpannableStringBuilder sb, String s, int color) {
        int start = sb.length();
        sb.append(s);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setClipChildren(false);
        r.setClipToPadding(false);
        return r;
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** The bar's background strip. */
    private static class BarBgView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        BarBgView(Context ctx) { super(ctx); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), in = Theme.dpf(0.5f);
            float op = Theme.cfg.num("bar:opacity"), rad = Math.min(Theme.dpf(Theme.cfg.num("bar:rounding")), h * 0.5f);
            if (w <= 0 || h <= 0 || op <= 0f) return;
            r.set(in, in, w - in, h - in);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(Theme.DARKER_BG, op));
            c.drawRoundRect(r, rad, rad, p);
            if (Theme.border <= 0f) return;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Theme.border);
            p.setColor(Theme.mix(Theme.alpha(Theme.LIGHT_FG, 0.12f), Theme.inactiveBorder, 0.25f));
            c.drawRoundRect(r, rad, rad, p);
        }
    }

    /** The card behind the apps, the dock and the settings. */
    private static class GlassPanelView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        GlassPanelView(Context ctx) { super(ctx); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), in = GlassHelper.inset(false);
            if (w <= 0 || h <= 0) return;
            r.set(in, in, w - in, h - in);
            GlassHelper.drawCard(this, c, p, r, Theme.cardRadius, false);
        }
    }

    /** Page 3's left half: everything about the device. */
    private static class SysInfoCard extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private SysStats stats;

        SysInfoCard(Context ctx) { super(ctx); }

        void update(SysStats s) {
            stats = s;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), in = GlassHelper.inset(false);
            if (w <= 0 || h <= 0) return;
            r.set(in, in, w - in, h - in);
            GlassHelper.drawCard(this, c, p, r, Theme.cardRadius, false);

            float padX = Theme.dpf(18);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Theme.monoBold);
            p.setTextSize(Theme.sp(10f));
            p.setColor(Theme.ACCENT);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText("system / fastfetch", padX, Theme.dpf(28), p);

            boolean logo = !Theme.cfg.str("general:logo").equals("none");
            Logo.draw(c, p, padX + Theme.dpf(28), Theme.dpf(78), Theme.dpf(48));
            float nameX = padX + (logo ? Theme.dpf(70) : 0f), room = w - padX - nameX;
            p.setTypeface(Theme.monoBold);
            p.setTextSize(Theme.sp(13f));
            p.setColor(Theme.BRIGHT_FG);
            c.drawText(GlassHelper.fit(p, Theme.cfg.str("general:user") + " @ " + SysStats.hostName(), room), nameX, Theme.dpf(72), p);
            p.setTypeface(Theme.monoRegular);
            p.setTextSize(Theme.sp(8.8f));
            p.setColor(Theme.DARK_FG);
            c.drawText(GlassHelper.fit(p, "theme: " + Theme.name + "  ·  font: " + Theme.cfg.str("font:family"), room), nameX, Theme.dpf(89), p);

            p.setColor(Theme.alpha(Theme.LIGHT_FG, 0.10f));
            c.drawRect(padX, Theme.dpf(114), w - padX, Theme.dpf(115), p);
            if (stats == null) return;

            String[][] rows = {
                    {"device", device(stats)},
                    {"os", stats.osLabel + (stats.buildId.isEmpty() ? "" : "  [" + stats.buildId + "]")},
                    {"android", android()},
                    {"kernel", stats.kernel},
                    {"arch / abi", stats.abi},
                    {"display", stats.res + " @ " + getResources().getDisplayMetrics().densityDpi + " dpi"},
                    {"uptime", SysStats.fmtUptime(stats.uptimeSec)},
                    {"cpu clock", stats.cpuFreqMhz > 0 ? stats.cpuFreqMhz + " MHz" : "n/a"},
                    {"load avg", !stats.loadStr.isEmpty() ? stats.loadStr : "restricted"},
                    {"memory", SysStats.fmtBytes(stats.memUsed) + " / " + SysStats.fmtBytes(stats.memTotal) + "  (" + SysStats.fmtBytes(stats.memAvail) + " free)"},
                    {"storage", SysStats.fmtBytes(stats.diskUsed) + " / " + SysStats.fmtBytes(stats.diskTotal) + "  (" + SysStats.fmtBytes(stats.diskAvail) + " free)"},
                    {"lan ip", stats.ip},
                    {"bluetooth", stats.btConnected ? "connected · " + stats.speaker() : "idle"},
                    {"packages", stats.pkgCount + " total installed"}};
            float y = Theme.dpf(138), step = Math.min(Theme.dpf(21), (h - Theme.dpf(12) - y) / (rows.length - 1));
            float vx = padX + Theme.sp(92f), size = Math.min(Theme.sp(8.8f), step * 0.75f);
            if (size < Theme.sp(3f)) return;
            for (String[] row : rows) {
                p.setTextSize(size);
                p.setTypeface(Theme.monoMedium);
                p.setColor(Theme.ACCENT);
                c.drawText(row[0], padX, y, p);
                p.setTypeface(Theme.monoRegular);
                p.setColor(Theme.FG);
                c.drawText(GlassHelper.fit(p, row[1], w - padX - vx), vx, y, p);
                y += step;
            }
        }

        private static String device(SysStats s) { return Build.MANUFACTURER + " " + Build.MODEL + " (" + s.device + ")"; }
        private static String android() { return "android " + Build.VERSION.RELEASE + " (api " + Build.VERSION.SDK_INT + ")"; }
    }
}
