package dev.archtv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The theme editor and the setup: the real page on the left, smaller, and a list to work through on
 * the right. Every change shows at once; it only stays after "save".
 *
 * It is one view that draws its own list, so it looks the same whatever is being changed: its sizes
 * don't follow the scale, its letters are always the bundled ones, and with colors that can't be read
 * it uses its own.
 */
final class Editor extends View {
    private static Typeface face, faceBold;

    /** One line of a list. What it can do is what is filled in. */
    private static final class Row {
        String label, help = "";
        Config.Opt opt;
        Supplier<String> value;
        Supplier<Boolean> check;
        Supplier<Integer> swatch;
        int[] dots;
        /** For a slider: where it stands, 0 to 1, and the colors along it. */
        Supplier<Float> pos;
        Supplier<int[]> bar;
        SideStep side;
        Runnable ok, menu, look;
        boolean head, strong, more;

        Row(String label) { this.label = label; }
        Row help(String s) { help = s; return this; }
        Row value(Supplier<String> s) { value = s; return this; }
        Row ok(Runnable r) { ok = r; return this; }
        Row opens(Runnable r) { ok = r; more = true; return this; }
        Row strong() { strong = true; return this; }
        boolean can() { return !head; }
    }

    private interface SideStep { void go(int dir, int times); }

    private final class Screen {
        final String title;
        final Supplier<List<Row>> make;
        List<Row> rows;
        int sel = -1;
        float scroll;
        /** Runs when Back leaves it. */
        Runnable left;
        String text = "";
        int page = MainActivity.TAB_HOME;
        boolean wander;

        Screen(String title, Supplier<List<Row>> make) {
            this.title = title;
            this.make = make;
            fill();
        }

        void fill() {
            rows = make.get();
            if (sel < 0 || sel >= rows.size() || !rows.get(sel).can()) sel = next(sel < 0 ? -1 : Math.min(sel, rows.size()) - 1, 1);
        }

        int next(int from, int dir) {
            int n = rows.size();
            for (int i = 1; i <= n; i++) {
                int at = ((from + dir * i) % n + n) % n;
                if (rows.get(at).can()) return at;
            }
            return 0;
        }

        Row row() { return rows.get(sel); }
    }

    private final MainActivity act;
    private final Config cfg;
    private final Deque<Screen> stack = new ArrayDeque<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    private Map<String, String> saved;
    private final Deque<Map<String, String>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private String lastKey = "";
    private long lastChange;

    // setup
    private boolean setup;
    private int step;
    private static final int STEPS = 10;

    Editor(MainActivity act, boolean setup) {
        super(act);
        this.act = act;
        cfg = act.cfg;
        this.setup = setup;
        saved = cfg.snapshot();
        setFocusable(true);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
        if (setup) goTo(0);
        else open(main());
    }

    static Typeface regular(Context c) {
        if (face == null) try {
            face = Typeface.createFromAsset(c.getAssets(), "fonts/JetBrainsMono-Regular.ttf");
            faceBold = Typeface.createFromAsset(c.getAssets(), "fonts/JetBrainsMono-Bold.ttf");
        } catch (RuntimeException e) {
            face = Typeface.MONOSPACE;
            faceBold = Typeface.create(face, Typeface.BOLD);
        }
        return face;
    }

    static Typeface bold(Context c) { regular(c); return faceBold; }

    // ------------------------------------------------------------------ changes

    private boolean dirty() { return !cfg.snapshot().equals(saved); }

    /** Runs a change so that it can be undone. Steps on the same setting in a row count as one. */
    private void change(String key, Runnable what) {
        Map<String, String> before = cfg.snapshot();
        what.run();
        changed(key, before);
    }

    private void changed(String key, Map<String, String> before) {
        if (before.equals(cfg.snapshot())) return;
        long now = System.currentTimeMillis();
        if (!key.equals(lastKey) || now - lastChange > 1500) {
            undo.push(before);
            while (undo.size() > 200) undo.removeLast();
        }
        redo.clear();
        lastKey = key;
        lastChange = now;
        show(key);
    }

    private void show(String key) {
        act.settingsChanged();
        for (Screen s : stack) s.fill();
        if (key.equals("animations:page") || key.equals("theme:style")) postDelayed(act::replayPage, 60);
        invalidate();
    }

    private void step(Deque<Map<String, String>> from, Deque<Map<String, String>> to, String none) {
        if (from.isEmpty()) { say(none); return; }
        to.push(cfg.snapshot());
        cfg.restore(from.pop());
        lastKey = "";
        show("");
    }
    private void undo() { step(undo, redo, "nothing to undo"); }
    private void redo() { step(redo, undo, "nothing to redo"); }

    private boolean save() {
        String err = Store.save(cfg);
        if (err != null) { say("not saved: " + err); return false; }
        saved = cfg.snapshot();
        for (Screen s : stack) s.fill();
        say("saved");
        invalidate();
        return true;
    }

    private void say(String s) { Toast.makeText(act, s, Toast.LENGTH_SHORT).show(); }

    // ------------------------------------------------------------------ lists

    private Screen top() { return stack.peek(); }

    private void open(Screen s) {
        stack.push(s);
        shown();
    }

    private void back() {
        if (setup && stack.size() == 1) { wizardBack(); return; }
        if (stack.size() == 1) { leave(); return; }
        Screen s = stack.pop();
        if (s.left != null) s.left.run();
        shown();
    }

    /** Back without undoing what was chosen. */
    private void done() {
        stack.pop();
        shown();
    }

    private void shown() {
        Screen s = top();
        s.fill();
        act.switchTab(s.page, false);
        dressPreview();
        looked();
        tell();
        invalidate();
    }

    private void looked() {
        Row row = top().row();
        if (row.look != null) row.look.run();
    }

    private void tell() {
        Row row = top().row();
        setContentDescription(row.label);
        announceForAccessibility(row.label + (row.value != null ? ", " + row.value.get() : row.check != null ? row.check.get() ? ", on" : ", off" : ""));
    }

    private void leave() {
        if (!dirty()) { act.closeEditor(); return; }
        ask("keep the changes?", "they are gone if you don't.",
                new Row("save and close").strong().ok(() -> { if (save()) act.closeEditor(); }),
                new Row("don't keep them").ok(this::discardAndClose),
                new Row("go on editing").ok(this::done));
    }

    private void discardAndClose() {
        cfg.restore(saved);
        Theme.apply(act, cfg);
        act.closeEditor();
    }

    /** The Home button. */
    void home() {
        if (setup) { if (step == 0) finishSetup(false); else if (stack.size() == 1) skip(); }
        else if (!dirty()) act.closeEditor();
        else if (!top().title.equals("keep the changes?")) leave();
    }

    private void ask(String title, String text, Row... rows) {
        Screen s = new Screen(title, () -> Arrays.asList(rows));
        s.text = text;
        open(s);
    }

    private static Row head(String s) {
        Row h = new Row(s);
        h.head = true;
        return h;
    }

    private Screen main() {
        return new Screen("theme editor", () -> {
            List<Row> l = new ArrayList<>();
            l.add(new Row("save").strong().value(() -> dirty() ? "not saved yet" : "all saved").ok(this::save)
                    .help("Writes archtv.conf. Until then a restart brings the old look back."));
            l.add(new Row("undo").value(() -> undo.isEmpty() ? "" : String.valueOf(undo.size())).ok(this::undo)
                    .help("One step back. The rewind button does the same from anywhere, and fast forward brings it back."));
            l.add(head("settings"));
            for (Config.Section s : Config.SECTIONS) l.add(new Row(s.name).help(s.help).value(() -> {
                int n = 0;
                for (Config.Opt o : s.opts) if (cfg.isSet(o.key) && !cfg.str(o.key).equals(cfg.fallback(o.key))) n++;
                return n == 0 ? "" : n + " changed";
            }).opens(() -> open(section(s))));
            l.add(head("apps"));
            l.add(new Row("choose apps").help("Which apps are on the home page, and in which order.").value(() -> act.pins().size() + " pinned").opens(() -> open(pins(false))));
            l.add(new Row("names and kinds").help("Give an app another name, choose its dot's color, or hide it from the list of all apps.").opens(() -> open(names())));
            l.add(head("looks"));
            l.add(new Row("saved looks").help("Keep this look under a name, and switch between the ones you kept.").value(() -> String.valueOf(Store.looks().size())).opens(() -> open(looks())));
            l.add(new Row("the file").help("Where the settings are, for changing them from a computer.").opens(this::file));
            l.add(new Row("setup").help("The questions from the first start again.").opens(() -> {
                if (dirty()) { say("save or undo your changes first"); return; }
                setup = true;
                goTo(0);
            }));
            l.add(new Row("start over").help("Puts every setting back to how it was after installing. Your pinned apps stay.").opens(() ->
                    ask("start over?", "Every setting goes back to how it was after installing. You can still undo it, or leave without saving.",
                            new Row("yes, start over").ok(() -> { done(); change("*", () -> act.useSettings(Store.defaults())); }),
                            new Row("no").ok(this::done))));
            l.add(new Row("close").ok(this::leave).help("Back to the home page. Asks first if something isn't saved."));
            return l;
        });
    }

    private Screen section(Config.Section s) {
        Screen sc = new Screen(s.name, () -> {
            List<Row> l = new ArrayList<>();
            for (Config.Opt o : s.opts) if (!o.key.equals("apps:pins")) l.add(row(o));
            return l;
        });
        sc.page = "apps".equals(s.page) ? MainActivity.TAB_APPS : MainActivity.TAB_HOME;
        sc.wander = s.name.equals("animations");
        return sc;
    }

    /** One setting, with the way of changing it that suits it. */
    private Row row(Config.Opt o) {
        Row row = new Row(o.label);
        row.opt = o;
        row.help = o.help;
        row.menu = () -> change("reset " + o.key, () -> cfg.unset(o.key));
        switch (o.type) {
            case BOOL:
                row.check = () -> cfg.bool(o.key);
                row.ok = () -> change(o.key, () -> cfg.put(o.key, String.valueOf(!cfg.bool(o.key))));
                row.side = (d, n) -> change(o.key, () -> cfg.put(o.key, String.valueOf(d > 0)));
                break;
            case NUM:
                row.value = () -> cfg.str(o.key);
                row.pos = () -> (cfg.num(o.key) - o.min) / (o.max - o.min);
                row.side = (d, n) -> change(o.key, () -> {
                    float v = cfg.num(o.key) + d * o.step * speed(n, (o.max - o.min) / o.step);
                    cfg.put(o.key, Config.fmt(Math.max(o.min, Math.min(o.max, Math.round(v / o.step) * o.step))));
                });
                break;
            case COLOR:
                row.swatch = () -> cfg.color(o.key);
                row.opens(() -> open(color(o)));
                break;
            case TEXT:
                row.value = () -> cfg.str(o.key).isEmpty() ? "-" : cfg.str(o.key);
                row.opens(() -> act.ask(o.label, cfg.str(o.key), s -> change(o.key, () -> cfg.put(o.key, s))));
                break;
            case LIST:
                row.value = () -> cfg.list(o.key).isEmpty() ? "none" : String.join(" ", cfg.list(o.key));
                row.opens(() -> open(list(o)));
                break;
            default:
                row.value = () -> choiceName(o, cfg.str(o.key));
                row.side = (d, n) -> {
                    String[] c = choices(o);
                    if (c.length == 0 || n > 0 && n % 4 != 0) return;
                    int at = Arrays.asList(c).indexOf(cfg.str(o.key));
                    choose(o, c[((at < 0 ? 0 : at + d) + c.length) % c.length]);
                };
                row.opens(() -> {
                    if (choices(o).length == 0) say("nothing to choose from yet: see docs/config.md");
                    else open(choice(o));
                });
        }
        return row;
    }

    /** Held down, a slider goes faster, but not over a short range. */
    private static int speed(int times, float steps) { return steps < 24 || times < 12 ? 1 : times < 30 ? 2 : 4; }

    private String[] choices(Config.Opt o) {
        if (o.key.equals("font:family")) return Theme.fontChoices();
        if (o.key.equals("background:image")) return Store.wallpapers();
        return o.choices;
    }

    private String choiceName(Config.Opt o, String v) {
        if (o.key.equals("background:image") && v.isEmpty()) return Store.wallpapers().length == 0 ? "none there yet" : Store.wallpapers()[0];
        if (o.key.equals("clock:date_format")) return new java.text.SimpleDateFormat(v, java.util.Locale.US).format(ClockCard.now());
        return v;
    }

    private void set(Config.Opt o, String v) {
        if (o.key.equals("theme:colors")) cfg.preset("colors", v);
        else if (o.key.equals("theme:style")) cfg.preset("style", v);
        else {
            cfg.put(o.key, v);
            if (o.key.equals("background:image")) cfg.put("background:type", "image");
        }
    }

    private void choose(Config.Opt o, String v) { change(o.key, () -> set(o, v)); }

    /** The values of a setting. Going over one shows it; ok keeps it, back doesn't. */
    private Screen choice(Config.Opt o) {
        Map<String, String> before = cfg.snapshot();
        String was = cfg.str(o.key);
        Screen s = new Screen(o.label, () -> {
            List<Row> l = new ArrayList<>();
            for (String c : choices(o)) l.add(option(o, c, choiceName(o, c), before, was, () -> {
                changed("choice " + o.key, before);
                done();
            }));
            return l;
        });
        s.sel = Math.max(0, Arrays.asList(choices(o)).indexOf(was));
        s.left = () -> { cfg.restore(before); show(""); };
        s.wander = o.key.startsWith("animations:");
        return s;
    }

    private Row option(Config.Opt o, String v, String name, Map<String, String> before, String was, Runnable ok) {
        Row row = new Row(name);
        row.ok = ok;
        row.look = () -> {
            // the one that was chosen brings back what was changed on top of it, too
            cfg.restore(before);
            if (!v.equals(was)) set(o, v);
            act.settingsChanged();
            if (o.key.equals("animations:page")) postDelayed(act::replayPage, 60);
        };
        row.help = o.key.equals("theme:style") ? Presets.about(v) : o.key.equals("background:type") ? background(v) : setup ? "" : o.help;
        if (o.key.equals("theme:colors")) row.dots = Presets.swatches(v);
        if (v.equals(was)) row.value = () -> "now";
        return row;
    }

    private static String background(String v) {
        switch (v) {
            case "gradient": return "from dark to light, corner to corner";
            case "hills": return "hills at night, with a moon";
            case "stars": return "a clear night";
            case "waves": return "soft bands of light";
            case "grid": return "rows of dots, brighter in the middle";
            case "solid": return "one plain color";
            default: return "a picture of your own, from the wallpapers folder";
        }
    }

    /** A list setting: what is in it and in which order. */
    private Screen list(Config.Opt o) {
        List<String> order = new ArrayList<>();
        return new Screen(o.label, () -> {
            List<Row> l = new ArrayList<>();
            List<String> in = cfg.list(o.key);
            arrange(order, in, Arrays.asList(o.choices));
            for (String c : order) l.add(member(c, c, order, in, o.help + ". Left and right move it", now -> change(o.key, () -> cfg.put(o.key, now.isEmpty() ? Config.NONE : String.join(" ", now)))));
            return l;
        });
    }

    /** The lines keep their places when one is switched on or off; only moving or undo changes them. */
    private static void arrange(List<String> order, List<String> in, List<String> all) {
        List<String> shown = new ArrayList<>(order);
        shown.retainAll(in);
        if (!order.isEmpty() && shown.equals(in)) return;
        order.clear();
        order.addAll(in);
        for (String c : all) if (!order.contains(c)) order.add(c);
    }

    /** One entry of a list: ok puts it in or takes it out, left and right move it. */
    private Row member(String id, String label, List<String> order, List<String> in, String help, Consumer<List<String>> set) {
        Row row = new Row(label).help(help);
        row.check = () -> in.contains(id);
        row.ok = () -> {
            List<String> now = new ArrayList<>(order);
            now.removeIf(x -> x.equals(id) == in.contains(x));
            set.accept(now);
            top().fill();
        };
        row.side = (d, n) -> {
            int at = order.indexOf(id);
            if (at + d < 0 || at + d >= order.size()) return;
            order.remove(at);
            order.add(at + d, id);
            List<String> now = new ArrayList<>(order);
            now.retainAll(in);
            if (!now.equals(in)) set.accept(now);
            Screen s = top();
            s.sel += d;
            s.fill();
        };
        return row;
    }

    private Screen pins(boolean wizard) {
        List<String> order = new ArrayList<>();
        Screen s = new Screen(wizard ? "your apps" : "choose apps", () -> {
            List<Row> l = new ArrayList<>();
            if (wizard) l.add(new Row("next").strong().ok(() -> goTo(step + 1)).help("Go on when the apps you want are switched on."));
            List<String> pins = new ArrayList<>(), all = new ArrayList<>();
            for (String pkg : act.pins()) if (app(pkg) != null) pins.add(pkg);
            for (AppEntry e : act.apps()) if (!e.hidden()) all.add(e.pkg);
            arrange(order, pins, all);
            for (String pkg : order) l.add(member(pkg, app(pkg).name(), order, pins,
                    (pins.indexOf(pkg) >= AppEntry.maxPins() ? "The home page is full, so this one doesn't show. " : "") + "Ok adds or removes it, left and right move it. Kept right away.", act::setPins));
            return l;
        });
        s.text = "The home page has room for " + AppEntry.maxPins() + ".";
        return s;
    }

    private AppEntry app(String pkg) {
        for (AppEntry e : act.apps()) if (e.pkg.equals(pkg)) return e;
        return null;
    }

    private Screen names() {
        Screen s = new Screen("names and kinds", () -> {
            List<Row> l = new ArrayList<>();
            for (AppEntry e : act.apps()) l.add(new Row(e.name()).help(e.pkg).value(() -> e.hidden() ? "hidden" : e.kind()).opens(() -> open(one(e))));
            if (l.isEmpty()) l.add(new Row("no apps").ok(this::done));
            return l;
        });
        s.page = MainActivity.TAB_APPS;
        return s;
    }

    private Screen one(AppEntry e) {
        String key = "app:" + e.pkg;
        Screen s = new Screen(e.name(), () -> {
            List<Row> l = new ArrayList<>();
            Row name = new Row("name").help("Empty brings its own name back.").value(e::name);
            name.opens(() -> act.ask("a name for " + e.label, cfg.appName(e.pkg), t -> change(key, () -> cfg.setApp(e.pkg, t, cfg.appKind(e.pkg)))));
            l.add(name);
            l.add(head("its dot's color"));
            for (String k : Config.KINDS) {
                Row row = new Row(k.equals("hidden") ? "hide it" : k).help(k.equals("hidden") ? "Not in the list of all apps. It stays under \"pinned\" if it is pinned." : "");
                row.check = () -> k.equals("hidden") ? e.hidden() : !e.hidden() && e.kind().equals(k);
                row.ok = () -> change(key, () -> cfg.setApp(e.pkg, cfg.appName(e.pkg), k.equals("hidden") && e.hidden() ? "" : k));
                l.add(row);
            }
            return l;
        });
        s.page = MainActivity.TAB_APPS;
        return s;
    }

    private Screen looks() {
        return new Screen("saved looks", () -> {
            List<Row> l = new ArrayList<>();
            l.add(new Row("save this look as…").strong().help("Keeps every setting as it is now under a name.").ok(() -> act.ask("a name for this look", Theme.name, s -> {
                String err = Store.saveLook(s, cfg);
                say(err == null ? "kept as " + Store.fileName(s) : "not kept: " + err);
                top().fill();
                invalidate();
            })));
            List<String> all = Store.looks();
            if (!all.isEmpty()) l.add(head("ok uses it, menu deletes it"));
            for (String n : all) {
                Row row = new Row(n).help("looks/" + n + ".conf");
                row.ok = () -> {
                    Config c = Store.look(n);
                    if (c == null) say("can't be read");
                    else change("look", () -> act.useSettings(c));
                };
                row.menu = () -> ask("delete " + n + "?", "Its file is removed. The look you have now stays.",
                        new Row("yes, delete it").ok(() -> { Store.deleteLook(n); done(); }), new Row("no").ok(this::done));
                l.add(row);
            }
            return l;
        });
    }

    private void file() {
        String f = Store.conf().getPath(), dir = f.substring(0, f.lastIndexOf('/'));
        ask("the file", dir + "\n\narchtv.conf has the settings. Pictures go in wallpapers, .ttf and .otf files in fonts. "
                + "From a computer with adb:\n\nadb pull " + f + "\nadb push archtv.conf " + dir + "/\nadb push picture.jpg " + dir + "/wallpapers/\n\n"
                + "A changed file shows within a few seconds. " + (Store.conf().exists() ? "" : "It is made the first time you save."),
                new Row("ok").ok(this::done));
    }

    // ------------------------------------------------------------------ colors

    private Screen color(Config.Opt o) {
        int start = cfg.color(o.key);
        if (start == 0) start = 0xFF000000 | cfg.color("general:col.active_border");
        float[] c = Config.hsl(start);
        float[] a = {(start >>> 24) / 255f};
        boolean clear = o.key.startsWith("general:") || o.key.startsWith("decoration:");
        Runnable put = () -> change("color " + o.key, () -> cfg.putColor(o.key, Config.fromHsl(Math.round(a[0] * 255f), c[0], c[1], c[2])));
        Consumer<Integer> take = v -> {
            float[] h = Config.hsl(v);
            System.arraycopy(h, 0, c, 0, 3);
            if (!clear) a[0] = 1f;
        };
        Screen s = new Screen(o.label, () -> {
            // changed by something other than these sliders, such as undo
            int now = cfg.color(o.key);
            if (now != 0 && now != Config.fromHsl(Math.round(a[0] * 255f), c[0], c[1], c[2])) {
                System.arraycopy(Config.hsl(now), 0, c, 0, 3);
                a[0] = (now >>> 24) / 255f;
            }
            List<Row> l = new ArrayList<>();
            Row hue = new Row("hue").help("The color itself: red, green, blue and all between.").value(() -> Math.round(c[0]) + "°");
            hue.pos = () -> c[0] / 360f;
            hue.bar = () -> { int[] b = new int[13]; for (int i = 0; i < 13; i++) b[i] = Config.fromHsl(255, i * 30 % 360, Math.max(0.55f, c[1]), 0.6f); return b; };
            hue.side = (d, n) -> { c[0] = (c[0] + d * (n < 10 ? 3 : 8) + 360f) % 360f; put.run(); };
            l.add(hue);
            Row sat = new Row("strength").help("From gray to a full color.").value(() -> Math.round(c[1] * 100) + "%");
            sat.pos = () -> c[1];
            sat.bar = () -> new int[]{Config.fromHsl(255, c[0], 0, c[2]), Config.fromHsl(255, c[0], 1, c[2])};
            sat.side = (d, n) -> { c[1] = clamp(c[1] + d * (n < 10 ? 0.02f : 0.05f)); put.run(); };
            l.add(sat);
            Row light = new Row("lightness").help("From black to white.").value(() -> Math.round(c[2] * 100) + "%");
            light.pos = () -> c[2];
            light.bar = () -> new int[]{0xFF000000, Config.fromHsl(255, c[0], c[1], 0.5f), 0xFFFFFFFF};
            light.side = (d, n) -> { c[2] = clamp(c[2] + d * (n < 10 ? 0.01f : 0.04f)); put.run(); };
            l.add(light);
            if (clear) {
                Row al = new Row("opacity").help("How much of what is behind it shows through.").value(() -> Math.round(a[0] * 100) + "%");
                al.pos = () -> a[0];
                al.bar = () -> { int v = Config.fromHsl(255, c[0], c[1], c[2]); return new int[]{v & 0xFFFFFF, v}; };
                al.side = (d, n) -> { a[0] = clamp(a[0] + d * (n < 10 ? 0.02f : 0.05f)); put.run(); };
                l.add(al);
            }
            l.add(new Row("type a code").help("Such as a5b4fc, rgb(165, 180, 252) or rgba(a5b4fc80).").value(() -> cfg.show(o.key).split(" ")[0]).opens(() ->
                    act.ask(o.label, cfg.show(o.key).split(" ")[0], t -> {
                        Integer v = Config.parseColor(t);
                        if (v == null) { say("that isn't a color"); return; }
                        take.accept(v);
                        if (clear) a[0] = (v >>> 24) / 255f;
                        put.run();
                    })));
            if (o.def.equals(Config.NONE)) l.add(new Row("none").help("One color instead of a gradient.").ok(() -> { change("none", () -> cfg.put(o.key, Config.NONE)); done(); }));
            l.add(head("from the theme"));
            for (Config.Opt t : Config.section("colors").opts) {
                if (t == o) continue;
                Row row = new Row(t.label).help("Takes the same color as \"" + t.label + "\".");
                row.swatch = () -> cfg.color(t.key);
                row.ok = () -> { take.accept(cfg.color(t.key)); put.run(); };
                l.add(row);
            }
            return l;
        });
        return s;
    }

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    // ------------------------------------------------------------------ the setup

    private void goTo(int to) {
        step = Math.max(0, Math.min(STEPS - 1, to));
        stack.clear();
        open(wizard(step));
    }

    private void wizardBack() {
        if (step > 0) goTo(step - 1);
        else skip();
    }

    private void skip() {
        ask("leave the setup?", "What you have chosen so far isn't kept. The setup is also on the sys page.",
                new Row("leave it").ok(() -> finishSetup(false)),
                new Row("go on with it").strong().ok(this::done));
    }

    private void finishSetup(boolean keep) {
        if (keep && !save()) return;
        act.getSharedPreferences(AppEntry.PREFS, Context.MODE_PRIVATE).edit().putBoolean(MainActivity.KEY_SETUP, true).apply();
        if (!keep) { discardAndClose(); return; }
        setup = false;
        act.closeEditor();
    }

    private Screen wizard(int n) {
        Screen s;
        switch (n) {
            case 0:
                s = new Screen("hello", () -> Arrays.asList(
                        new Row("start").strong().ok(() -> goTo(1)).help("Ok goes on, Back goes back. What you choose shows on the left at once."),
                        new Row("skip").ok(() -> finishSetup(false)).help("Uses it as it is. The setup is also on the sys page, for later.")));
                s.text = "This sets up your home screen: the look, the name, your apps and the Home button. It takes about a minute, and everything can be changed later.";
                return s;
            case 1: return question("colors", "theme:colors", null, "Which colors?");
            case 2: return question("style", "theme:style", null, "Corners, borders, gaps and motion.");
            case 3: return question("background", "background:type", null, "Drawn in the theme's colors. A picture of your own can be added later.");
            case 4: return question("cards", "general:layout", new String[]{"cards on the left", "cards on the right", "apps only"}, "The clock and the details about the device, or just your apps.");
            case 5: return question("clock", "clock:format", new String[]{"24 hours, 20:15", "12 hours, 8:15 pm"}, "");
            case 6: {
                Map<String, String> before = cfg.snapshot();
                String was = cfg.str("general:user");
                Config.Opt o = Config.opt("general:user");
                s = new Screen("name", () -> {
                    List<Row> l = new ArrayList<>();
                    List<String> names = new ArrayList<>(Arrays.asList(was));
                    for (String x : new String[]{"archtv", "living-room", "bedroom", "movie-night", "home"}) if (!names.contains(x)) names.add(x);
                    for (String x : names) l.add(option(o, x, x, before, was, () -> goTo(step + 1)));
                    l.add(new Row("type your own").opens(() -> act.ask("the name at the top", cfg.str(o.key), t -> {
                        if (!t.isEmpty()) cfg.put(o.key, t);
                        act.settingsChanged();
                        goTo(step + 1);
                    })));
                    return l;
                });
                s.text = "The name at the top.";
                return s;
            }
            case 7: return pins(true);
            case 8:
                s = new Screen("the home button", () -> {
                    List<Row> l = new ArrayList<>();
                    l.add(new Row("next").strong().ok(() -> goTo(step + 1)).value(() -> act.homeButtonWorks() ? "it works" : "off for now"));
                    if (!act.homeButtonWorks()) l.add(new Row("open the settings").help("Look for \"archtv home intercept\". Fire TV doesn't list it: there it takes a computer.").opens(() -> AppEntry.openAccessibilitySettings(act)));
                    return l;
                });
                s.text = act.homeButtonWorks() ? "The Home button already brings you here."
                        : "To bring you here, the Home button needs archtv's accessibility service. It sees which window opens, never what is in it.\n\nOn Fire TV, switch it on from a computer:\n\n"
                        + "adb shell settings put secure enabled_accessibility_services " + act.getPackageName() + "/" + HomeInterceptService.class.getName() + "\n"
                        + "adb shell settings put secure accessibility_enabled 1\n\nThe first line replaces other services that are on.";
                return s;
            default:
                s = new Screen("done", () -> Arrays.asList(
                        new Row("finish").strong().ok(() -> finishSetup(true)).help("Saves it and opens your home screen."),
                        new Row("change more").help("Saves it and opens the theme editor, with every setting there is.").opens(() -> {
                            if (!save()) return;
                            act.getSharedPreferences(AppEntry.PREFS, Context.MODE_PRIVATE).edit().putBoolean(MainActivity.KEY_SETUP, true).apply();
                            setup = false;
                            undo.clear();
                            redo.clear();
                            stack.clear();
                            open(main());
                        })));
                s.text = "That's it. Menu on an app pins or unpins it. The theme editor is the \"theme\" button under your apps, and on the sys page.";
                return s;
        }
    }

    /** A step with one choice. The last one left is what counts. */
    private Screen question(String title, String key, String[] names, String text) {
        Config.Opt o = Config.opt(key);
        Map<String, String> before = cfg.snapshot();
        String was = cfg.str(key);
        List<String> c = new ArrayList<>(Arrays.asList(o.choices));
        if (key.equals("background:type") && Store.wallpapers().length == 0) c.remove("image");
        Screen s = new Screen(title, () -> {
            List<Row> l = new ArrayList<>();
            for (int i = 0; i < c.size(); i++) l.add(option(o, c.get(i), names == null ? c.get(i) : names[i], before, was, () -> goTo(step + 1)));
            return l;
        });
        s.sel = Math.max(0, c.indexOf(was));
        s.text = text;
        return s;
    }

    // ------------------------------------------------------------------ the preview

    private int selected = 1;

    /** Makes one of the preview's apps look selected, so that the settings for that show. */
    void dressPreview() {
        List<AppTileView> t = act.shownTiles();
        if (t.isEmpty()) return;
        selected = Math.min(selected, t.size() - 1);
        t.get(selected).showSelected(true, false);
        removeCallbacks(wander);
        if (!stack.isEmpty() && top().wander) postDelayed(wander, 700);
    }

    /** Under animations, the selection moves by itself. */
    private final Runnable wander = new Runnable() {
        @Override public void run() {
            List<AppTileView> t = act.shownTiles();
            if (t.size() < 2 || stack.isEmpty() || !top().wander) return;
            int n = Math.min(4, t.size());
            if (selected < t.size()) t.get(selected).showSelected(false, true);
            selected = (selected + 1) % n;
            t.get(selected).showSelected(true, true);
            postDelayed(this, 700 + Theme.animMs);
        }
    };

    /** Now and then: the home button may have been switched on meanwhile. */
    void tick() {
        if (setup && step == 8 && stack.size() == 1) {
            top().fill();
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(wander);
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------------ keys and taps

    @Override
    public boolean onKeyDown(int k, KeyEvent e) {
        Screen s = top();
        Row row = s.row();
        int n = e.getRepeatCount();
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: select(s.next(s.sel, -1)); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: select(s.next(s.sel, 1)); return true;
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_CHANNEL_UP: jump(-8); return true;
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: jump(8); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                int d = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (row.side != null) { row.side.go(d, n); invalidate(); }
                else if (n > 0) return true;
                else if (d > 0 && row.more) row.ok.run();
                else if (d < 0 && !setup && stack.size() > 1) back();
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_BUTTON_A:
                if (n == 0 && row.ok != null) { row.ok.run(); invalidate(); }
                return true;
            case KeyEvent.KEYCODE_MENU: case KeyEvent.KEYCODE_DEL:
                if (n == 0 && row.menu != null) { row.menu.run(); invalidate(); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND: if (n == 0 && !setup) undo(); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: if (n == 0 && !setup) redo(); return true;
            case KeyEvent.KEYCODE_Z: if (e.isCtrlPressed() && !setup) { undo(); return true; } return false;
            case KeyEvent.KEYCODE_Y: if (e.isCtrlPressed() && !setup) { redo(); return true; } return false;
            case KeyEvent.KEYCODE_S: if (e.isCtrlPressed() && !setup) { save(); return true; } return false;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE: case KeyEvent.KEYCODE_BUTTON_B:
                if (n == 0) back();
                return true;
            default: return false;
        }
    }

    @Override
    public boolean onKeyUp(int k, KeyEvent e) { return k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU; }

    private void jump(int by) {
        Screen s = top();
        int to = Math.max(0, Math.min(s.rows.size() - 1, s.sel + by));
        select(s.rows.get(to).can() ? to : s.next(to, by > 0 ? 1 : -1));
    }

    private void select(int to) {
        Screen s = top();
        if (to == s.sel) return;
        s.sel = to;
        lastKey = "";
        looked();
        tell();
        invalidate();
    }

    private float downY, downScroll;
    private boolean dragged;

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        Screen s = top();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getY();
                downScroll = s.scroll;
                dragged = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getY() - downY) > 8 * u) dragged = true;
                if (dragged && e.getX() > panelX) {
                    s.scroll = Math.max(0, Math.min(Math.max(0, s.rows.size() * rowH - listH), downScroll + downY - e.getY()));
                    free = true;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP: {
                if (dragged || e.getX() < panelX) return true;
                if (e.getY() < listY) { if (e.getX() < panelX + panelW * 0.5f) back(); return true; }
                int i = (int) ((e.getY() - listY + s.scroll) / rowH);
                if (i < 0 || i >= s.rows.size() || !s.rows.get(i).can()) return true;
                boolean again = i == s.sel;
                select(i);
                Row row = s.rows.get(i);
                float x = (e.getX() - panelX) / panelW;
                if (row.side != null && row.check == null && x > 0.45f && !(row.more && x < 0.6f)) row.side.go(x > 0.78f ? 1 : -1, 0);
                else if (row.ok != null && (again || row.check != null || row.look == null)) row.ok.run();
                invalidate();
                return true;
            }
            default: return super.onTouchEvent(e);
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(e);
        Screen s = top();
        select(s.next(s.sel, e.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0 ? -1 : 1));
        return true;
    }

    // ------------------------------------------------------------------ drawing

    private float u, panelX, panelW, listY, listH, rowH, viewX, viewY, viewW, viewH;
    private boolean free;
    private int bg, fg, dim, bright, accent, line, panel;

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        u = h / 540f;
        float gap = 18 * u;
        panelW = 330 * u;
        panelX = w - gap - panelW;
        viewX = gap;
        viewY = 48 * u;
        viewW = panelX - gap * 2;
        float scale = Math.min(viewW / w, 330 * u / h);
        viewW = w * scale;
        viewH = h * scale;
        rowH = 25 * u;
        listY = 58 * u;
        listH = h - listY - 26 * u;
        act.placeStage(viewX, viewY, scale);
    }

    /** The theme's colors, unless they can't be told apart. */
    private void colors() {
        bg = Theme.DARKER_BG; fg = Theme.FG; dim = Theme.DARK_FG; bright = Theme.BRIGHT_FG; accent = Theme.ACCENT; panel = Theme.mix(Theme.BG, Theme.SURFACE, 0.5f);
        if (contrast(fg, panel) < 4 || contrast(dim, panel) < 2.4 || contrast(bright, panel) < 4 || contrast(accent, panel) < 2.4 || contrast(fg, bg) < 4 || contrast(dim, bg) < 2.4) {
            bg = 0xFF07081A; fg = 0xFFCDC8E6; dim = 0xFF8A86A8; bright = 0xFFE6E3F5; accent = 0xFFA5B4FC; panel = 0xFF181826;
        }
        line = Theme.alpha(fg, 0.12f);
    }

    static double contrast(int a, int b) {
        double x = light(a), y = light(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double light(int c) {
        double out = 0;
        double[] w = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < 3; i++) {
            double v = (c >> (16 - 8 * i) & 255) / 255.0;
            out += w[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return out;
    }

    private void type(float size, boolean bold, int color, Paint.Align align) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(bold ? bold(getContext()) : regular(getContext()));
        p.setTextSize(size * u);
        p.setColor(color);
        p.setTextAlign(align);
    }

    private StaticLayout lay(String s, float width, float size, boolean bold, int color) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(bold ? bold(getContext()) : regular(getContext()));
        t.setTextSize(size * u);
        t.setColor(color);
        return StaticLayout.Builder.obtain(s, 0, s.length(), t, Math.round(width)).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2.5f * u, 1f).build();
    }

    private float height(String s, float width, float size) { return lay(s, width, size, false, fg).getHeight(); }

    private float flow(Canvas c, String s, float x, float y, float width, float size, boolean bold, int color) {
        if (s.isEmpty()) return y;
        StaticLayout l = lay(s, width, size, bold, color);
        c.save();
        c.translate(x, y);
        l.draw(c);
        c.restore();
        return y + l.getHeight();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (stack.isEmpty() || u == 0) return;
        colors();
        Screen s = top();
        c.drawColor(bg);

        // above the preview
        type(13, true, bright, Paint.Align.LEFT);
        String title = setup ? "setup" : "theme editor";
        c.drawText(title, viewX, 32 * u, p);
        float after = viewX + p.measureText(title) + 12 * u;
        type(9.5f, false, dim, Paint.Align.LEFT);
        if (setup) {
            for (int i = 0; i < STEPS; i++) {
                p.setColor(i <= step ? accent : line);
                c.drawRoundRect(after + i * 14 * u, 25.5f * u, after + i * 14 * u + 10 * u, 28.5f * u, 1.5f * u, 1.5f * u, p);
            }
        } else {
            boolean d = dirty();
            p.setColor(d ? 0xFFE6C99A : dim);
            c.drawText(d ? "● not saved yet" : "saved", after, 31.5f * u, p);
        }

        // a frame around the preview
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * u);
        p.setColor(Theme.alpha(accent, 0.5f));
        float m = 2 * u;
        c.drawRoundRect(viewX - m, viewY - m, viewX + viewW + m, viewY + viewH + m, 3 * u, 3 * u, p);

        about(c, s);

        // the list
        p.setStyle(Paint.Style.FILL);
        p.setColor(panel);
        r.set(panelX, 18 * u, panelX + panelW, getHeight() - 18 * u);
        c.drawRoundRect(r, 10 * u, 10 * u, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u);
        p.setColor(line);
        c.drawRoundRect(r, 10 * u, 10 * u, p);
        type(12, true, accent, Paint.Align.LEFT);
        boolean canBack = stack.size() > 1 || setup && step > 0;
        c.drawText((canBack ? "‹ " : "") + GlassHelper.fit(p, s.title, panelW - 80 * u), panelX + 14 * u, 41 * u, p);
        if (setup && stack.size() == 1) {
            type(9.5f, false, dim, Paint.Align.RIGHT);
            c.drawText((step + 1) + " of " + STEPS, panelX + panelW - 14 * u, 41 * u, p);
        }

        float full = s.rows.size() * rowH;
        if (!free) {
            float at = s.sel * rowH;
            if (s.sel <= 1) s.scroll = 0;
            s.scroll = Math.max(at + rowH * 2.5f - listH, Math.min(s.scroll, at - rowH * 1.5f));
        }
        free = false;
        s.scroll = Math.max(0, Math.min(Math.max(0, full - listH), s.scroll));
        c.save();
        c.clipRect(panelX, listY, panelX + panelW, listY + listH);
        for (int i = 0; i < s.rows.size(); i++) {
            float y = listY + i * rowH - s.scroll;
            if (y + rowH >= listY && y <= listY + listH) row(c, s.rows.get(i), y, i == s.sel);
        }
        c.restore();
        if (full > listH) {
            float h = Math.max(14 * u, listH * listH / full), y = listY + (listH - h) * s.scroll / (full - listH);
            type(9, false, Theme.alpha(fg, 0.22f), Paint.Align.LEFT);
            c.drawRoundRect(panelX + panelW - 5 * u, y, panelX + panelW - 3 * u, y + h, u, u, p);
        }
    }

    /** Below the preview: what the selected line is about, and which buttons do what. */
    private void about(Canvas c, Screen s) {
        Row row = s.row();
        float x = viewX, y = viewY + viewH + 14 * u, width = viewW, bottom = getHeight() - 20 * u;
        c.save();
        c.clipRect(x, y - 4 * u, x + width + 4 * u, bottom - 14 * u);
        if (!s.text.isEmpty()) {
            float size = 10;
            while (size > 6.5f && height(s.text, width, size) > bottom - 18 * u - y) size -= 0.5f;
            y = flow(c, s.text, x, y, width, size, false, fg) + 8 * u;
        }
        if (row.opt != null || !row.help.isEmpty()) {
            y = flow(c, row.label, x, y, width, 11, true, bright) + 2 * u;
            if (!row.help.isEmpty()) {
                String h = row.help;
                if (h.contains(" ")) h = Character.toUpperCase(h.charAt(0)) + h.substring(1) + (h.endsWith(".") ? "" : ".");
                y = flow(c, h, x, y, width, 10, false, fg) + 5 * u;
            }
            if (row.opt != null) {
                Config.Opt o = row.opt;
                String was = cfg.fallback(o.key);
                String now = cfg.show(o.key), std = o.type == Config.Type.COLOR ? Config.showColor(was) : o.type == Config.Type.BOOL ? was.equals("true") ? "yes" : "no" : was.isEmpty() ? "empty" : was;
                String more = o.type == Config.Type.NUM ? "   from " + Config.fmt(o.min) + " to " + Config.fmt(o.max) : "";
                flow(c, o.key + " = " + now + "\nstandard: " + std + more, x, y, width, 8.8f, false, dim);
            }
        }
        c.restore();

        List<String> keys = new ArrayList<>();
        if (row.side != null) keys.add(row.pos != null || row.opt != null ? "◀ ▶ change" : row.check != null ? "◀ ▶ move" : "◀ ▶ change");
        if (row.ok != null) keys.add(row.check != null ? "ok on/off" : row.more ? "ok open" : "ok " + (row.look != null ? "choose" : "do it"));
        if (row.menu != null) keys.add(row.opt != null ? "menu standard" : "menu delete");
        if (!setup && !undo.isEmpty()) keys.add("⏪ undo");
        keys.add(stack.size() > 1 || setup ? "back" : "back close");
        type(9, false, dim, Paint.Align.LEFT);
        c.drawText(String.join("   ·   ", keys).replace("⏪", "rewind"), x, bottom, p);
    }

    private void row(Canvas c, Row row, float y, boolean on) {
        float x = panelX + 14 * u, right = panelX + panelW - 14 * u, mid = y + rowH / 2f, base = mid + 3.8f * u;
        if (row.head) {
            type(8.6f, true, dim, Paint.Align.LEFT);
            c.drawText(row.label, x, base + 3 * u, p);
            return;
        }
        if (on) {
            r.set(panelX + 6 * u, y + u, panelX + panelW - 8 * u, y + rowH - u);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(accent, 0.17f));
            c.drawRoundRect(r, 5 * u, 5 * u, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.3f * u);
            p.setColor(accent);
            c.drawRoundRect(r, 5 * u, 5 * u, p);
        }
        boolean hand = row.opt != null && cfg.isSet(row.opt.key) && !cfg.str(row.opt.key).equals(cfg.fallback(row.opt.key));

        float end = right;
        if (row.more && row.side == null) {
            type(10.5f, false, dim, Paint.Align.RIGHT);
            c.drawText("›", end, base, p);
            end -= 11 * u;
        }
        if (row.check != null) {
            boolean yes = row.check.get();
            r.set(end - 22 * u, mid - 6 * u, end, mid + 6 * u);
            type(9, false, yes ? accent : Theme.alpha(fg, 0.18f), Paint.Align.LEFT);
            c.drawRoundRect(r, 6 * u, 6 * u, p);
            p.setColor(yes ? panel : dim);
            c.drawCircle(yes ? r.right - 6 * u : r.left + 6 * u, mid, 4 * u, p);
            end = r.left - 8 * u;
        }
        if (row.swatch != null) end = swatch(c, row.swatch.get(), end, mid) - 8 * u;
        if (row.dots != null) {
            for (int i = row.dots.length - 1; i >= 0; i--) {
                type(9, false, row.dots[i], Paint.Align.LEFT);
                c.drawCircle(end - 5 * u, mid, 5 * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.7f * u);
                p.setColor(Theme.alpha(fg, 0.35f));
                c.drawCircle(end - 5 * u, mid, 5 * u, p);
                end -= 12.5f * u;
            }
            end -= 4 * u;
        }

        // the name first, so that a long value gives way to it
        type(10.5f, on || row.strong, on ? bright : row.strong ? accent : fg, Paint.Align.LEFT);
        String label = GlassHelper.fit(p, row.label, Math.max(end - x, 60 * u));
        c.drawText(label, x, base, p);
        float used = x + p.measureText(label) + 10 * u;
        if (hand) {
            p.setColor(accent);
            c.drawCircle(panelX + 10 * u, mid, 1.8f * u, p);
        }

        String v = row.value == null ? "" : row.value.get();
        if (row.pos != null) {
            type(9.8f, false, on ? bright : dim, Paint.Align.RIGHT);
            c.drawText(v, end, base, p);
            slider(c, row, end - 42 * u - 92 * u, end - 42 * u, mid, on);
        } else if (!v.isEmpty()) {
            type(9.8f, false, on ? bright : dim, Paint.Align.RIGHT);
            boolean arrows = on && row.side != null;
            v = GlassHelper.fit(p, v, end - used - (arrows ? 26 * u : 0));
            c.drawText(arrows ? "‹ " + v + " ›" : v, end, base, p);
        }
    }

    private void slider(Canvas c, Row row, float a, float b, float y, boolean on) {
        int[] cols = row.bar == null ? null : row.bar.get();
        float h = cols == null ? 1.6f * u : 4.5f * u, at = a + (b - a) * clamp(row.pos.get());
        type(9, false, Theme.alpha(fg, 0.18f), Paint.Align.LEFT);
        if (cols != null) {
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(a, 0, b, 0, cols, null, Shader.TileMode.CLAMP));
        }
        c.drawRoundRect(a, y - h, b, y + h, h, h, p);
        p.setShader(null);
        if (cols == null) {
            p.setColor(on ? accent : Theme.alpha(accent, 0.6f));
            c.drawRoundRect(a, y - h, at, y + h, h, h, p);
        }
        float k = (on ? 5.2f : 4.2f) * u;
        p.setColor(bright);
        c.drawCircle(at, y, k, p);
        if (cols != null) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * u);
            p.setColor(0xFF000000);
            c.drawCircle(at, y, k, p);
        }
    }

    /** A color, over squares where it lets things through. Returns where it starts. */
    private float swatch(Canvas c, int color, float end, float mid) {
        float w = 34 * u, h = 13 * u;
        r.set(end - w, mid - h / 2, end, mid + h / 2);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        if (color == 0) {
            type(9.8f, false, dim, Paint.Align.RIGHT);
            c.drawText("none", end, mid + 3.8f * u, p);
            return r.left;
        }
        if (color >>> 24 < 255) {
            float q = h / 2;
            for (int i = 0; i * q < w - 0.5f; i++) for (int j = 0; j < 2; j++) {
                p.setColor((i + j) % 2 == 0 ? 0xFF9A9A9A : 0xFF5A5A5A);
                c.drawRect(r.left + i * q, r.top + j * q, Math.min(r.right, r.left + (i + 1) * q), r.top + (j + 1) * q, p);
            }
        }
        p.setColor(color);
        c.drawRect(r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(0.8f * u);
        p.setColor(Theme.alpha(fg, 0.35f));
        c.drawRect(r, p);
        return r.left;
    }
}
