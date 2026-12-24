package dev.archtv.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every setting with its range and default, and archtv.conf, which is written like Hyprland's config.
 * There is no Android in here, so tests/run.sh can check it on any computer.
 *
 * A setting that isn't set follows the chosen style and colors (Presets), then its default.
 */
public final class Config {
    public enum Type { BOOL, NUM, CHOICE, COLOR, TEXT, LIST }

    public static final class Opt {
        public final String key, label, help, def;
        public final Type type;
        public final float min, max, step;
        public final String[] choices;

        Opt(String key, String label, Type type, String def, float min, float max, float step, String[] choices, String help) {
            this.key = key; this.label = label; this.type = type; this.def = def;
            this.min = min; this.max = max; this.step = step; this.choices = choices; this.help = help;
        }
    }

    public static final class Section {
        public final String name, help;
        /** Which page shows these settings best: home, apps, or null for any. */
        public final String page;
        public final List<Opt> opts = new ArrayList<>();
        Section(String name, String page, String help) { this.name = name; this.page = page; this.help = help; }
    }

    public static final List<Section> SECTIONS = new ArrayList<>();
    private static final Map<String, Opt> OPTS = new LinkedHashMap<>();
    /** For the second border color: the same as the first. */
    public static final String NONE = "none";
    private static final String B1 = "general:col.active_border", B2 = "general:col.active_border2", BA = "general:border_angle";

    // ------------------------------------------------------------------ the settings

    static {
        sec("theme", null, "ready-made looks to start from");
        choice("colors", "colors", "indigo-glass", Presets.colorNames(), "a ready-made set of colors");
        choice("style", "style", "glass", Presets.styleNames(), "a ready-made set of gaps, borders, corners and motion");
        text("name", "theme name", "", "what the fetch card calls it; empty shows the colors' name");

        sec("general", "home", "the name, layout, gaps and borders");
        text("user", "name", "archtv", "the name at the top, before the @");
        text("host", "host", "", "after the @; empty shows the device's code name");
        choice("logo", "logo", "arch", new String[]{"arch", "play", "star", "heart", "hexagon", "none"}, "at the top and on the fetch card");
        choice("layout", "cards", "left", new String[]{"left", "right", "none"}, "which side the cards are on, or apps only");
        num("gaps_in", "gap between cards", 10, 0, 40, 1, "between the cards");
        num("gaps_out", "gap at the edge", 14, 0, 60, 1, "around everything; raise it if the TV cuts off the edges");
        num("border_size", "border", 1, 0, 6, .5f, "thickness of a normal border");
        num("border_size_active", "active border", 2, 0, 8, .5f, "thickness on the selected app or button");
        color("col.active_border", "active border color", "ff818cf8", "the border of what is selected");
        color("col.active_border2", "second border color", NONE, "makes the active border a gradient; none for a single color");
        num("border_angle", "gradient angle", 45, 0, 345, 15, "which way the border's gradient runs");
        color("col.inactive_border", "border color", "6ba5b4fc", "the border of everything else");
        num("scale", "scale", 1, .8f, 1.25f, .05f, "makes everything larger or smaller");

        sec("decoration", "home", "corners, glass and glow");
        num("rounding", "rounding", 14, 0, 40, 1, "how round the corners are; 0 is square");
        num("inactive_opacity", "card opacity", .55f, 0, 1, .05f, "how much of the background a card hides");
        num("active_opacity", "selected opacity", .9f, 0, 1, .05f, "the same for what is selected");
        bool("blur:enabled", "blur", true, "frosted cards; shows with a picture or a drawn background");
        num("blur:size", "blur size", 24, 2, 60, 2, "how soft the frosting is");
        bool("glow:enabled", "glow", true, "a soft light around what is selected");
        num("glow:range", "glow size", 4, 1, 20, 1, "how far the glow reaches");
        color("glow:color", "glow color", "4d818cf8", "the color of the glow");
        bool("sheen", "sheen", true, "a thin light line along the top of a card");
        bool("accent_bar", "accent bar", true, "the short bar at the top of the selected app");

        sec("animations", "home", "how things move");
        bool("enabled", "animations", true, "off makes every change instant");
        num("speed", "duration", 130, 0, 600, 10, "milliseconds; lower is faster");
        choice("curve", "curve", "ease", new String[]{"ease", "linear", "overshoot", "bounce"}, "how a movement starts and stops");
        num("focus_scale", "selected size", 1.045f, 1, 1.2f, .005f, "how much the selected app grows");
        choice("page", "page change", "none", new String[]{"none", "fade", "slide", "popin"}, "what happens when the page changes");

        sec("colors", "home", "each color by itself; they start from the ready-made set");
        color("accent", "accent", "ffa5b4fc", "titles, bars and highlights");
        color("background", "background", "ff12131f", "the middle of the background");
        color("background_dark", "background, dark end", "ff07081a", "the dark corner, and the bar at the top");
        color("surface", "cards", "ff1e1d2e", "inside cards and buttons");
        color("text", "text", "ffcdc8e6", "normal text");
        color("text_dim", "text, dim", "ff8a86a8", "details and hints");
        color("text_bright", "text, bright", "ffe6e3f5", "the clock and what is selected");
        color("red", "red", "ffe08a9e", "warnings, and the dot of media apps");
        color("orange", "orange", "ffefd6ad", "");
        color("yellow", "yellow", "ffe6c99a", "");
        color("green", "green", "ff9ccfa8", "memory, and the network address");
        color("cyan", "cyan", "ff8cc8d8", "storage, bluetooth, and the dot of tools");
        color("blue", "blue", "ff8fa4ef", "");
        color("magenta", "magenta", "ffb9a3f0", "the dot of games");

        sec("background", "home", "a picture of your own, or one drawn in the theme's colors");
        choice("type", "kind", "gradient", new String[]{"gradient", "hills", "stars", "waves", "grid", "solid", "image"}, "image uses a picture from the wallpapers folder");
        dyn("image", "picture", "", "from the wallpapers folder; docs/config.md says how to copy one there");
        num("dim", "dim picture", .2f, 0, .9f, .05f, "darkens a picture so text stays readable");
        num("blur", "blur background", 0, 0, 40, 2, "softens the whole background");
        bool("aura", "aura", true, "soft light in the corners of the gradient");

        sec("bar", "home", "the bar with the pages and the status");
        bool("enabled", "show the bar", true, "without it, menu on \"all apps\" changes the page");
        choice("position", "position", "top", new String[]{"top", "bottom"}, "");
        num("height", "height", 36, 28, 60, 1, "");
        num("rounding", "rounding", 12, 0, 30, 1, "");
        num("opacity", "opacity", .85f, 0, 1, .05f, "");
        list("modules_left", "left side", "logo name tabs", "logo name tabs", "what is on the left, in order");
        list("modules_right", "right side", "bluetooth ip memory os clock", "bluetooth ip memory cpu disk uptime os date clock", "what is on the right, in order");
        text("separator", "separator", "·", "between the modules on the right");
        text("bluetooth_name", "speaker's name", "", "shown instead of the Bluetooth speaker's own name");

        sec("clock", "home", "the clock card, and the time in the bar");
        choice("format", "hours", "24h", new String[]{"24h", "12h"}, "");
        bool("seconds", "seconds", true, "on the card");
        num("size", "size", 50, 24, 90, 2, "as large as the card has room for");
        choice("weight", "weight", "light", new String[]{"light", "regular", "bold"}, "");
        choice("date_format", "date", "EEEE d MMMM", new String[]{"EEEE d MMMM", "EEEE, MMMM d", "EEE d MMM", "d MMMM yyyy", "yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy"}, "");
        bool("chip", "\"local\" mark", true, "the small mark that says nothing goes online");
        bool("greeting", "greeting", true, "good morning, good evening");
        bool("uptime", "uptime", true, "how long the TV device has been on");

        sec("cards", "home", "what is beside the apps");
        list("show", "cards", "clock fetch btop", "clock fetch btop", "which cards, from top to bottom");
        num("width", "width", 34, 22, 50, 1, "percent of the screen");
        list("fetch_rows", "fetch lines", "os host kernel res abi memory disk packages", "os android host kernel res abi memory disk packages uptime ip", "the lines on the fetch card");
        bool("fetch_logo", "fetch logo", true, "the logo on the fetch card");
        bool("swatches", "color dots", true, "the theme's colors at the bottom of the fetch card");

        sec("apps", "home", "the apps on the home page");
        num("columns", "across", 4, 2, 7, 1, "apps in a row");
        num("rows", "down", 3, 1, 5, 1, "rows of apps");
        num("gap", "gap between apps", 6, 0, 30, 1, "");
        choice("art", "picture", "banner", new String[]{"banner", "icon"}, "wide banners where an app has one, or icons only");
        bool("labels", "names", true, "the app's name under its picture");
        bool("lowercase", "lowercase names", true, "off shows names as the apps write them");
        bool("dots", "color dots", true, "red for media, magenta for games, cyan for tools");
        bool("header", "header", true, "the line above the apps");
        text("title", "header text", "launch", "");
        text("pins", "first pins", "", "package names to pin on a new install; empty takes the installed apps");

        sec("drawer", "apps", "the page with all apps");
        num("columns", "across", 5, 3, 8, 1, "apps in a row");
        num("height", "app height", 88, 60, 160, 4, "");
        num("gap", "gap between apps", 8, 0, 30, 1, "");
        bool("footer", "footer", true, "the selected app's package name");

        sec("dock", "home", "the buttons under the apps");
        bool("enabled", "show the dock", true, "");
        list("buttons", "buttons", "settings bluetooth network apps theme", "settings bluetooth network apps display accessibility amazon theme", "which buttons, in order");
        num("height", "height", 46, 34, 70, 1, "");

        sec("font", "home", "the letters");
        dyn("family", "font", "JetBrains Mono", "also takes .ttf and .otf files from the fonts folder");
        num("scale", "size", 1, .8f, 1.25f, .05f, "of the text only");

        sec("misc", "home", "everything else");
        choice("start_page", "first page", "home", new String[]{"home", "apps", "sys"}, "the page after a start");
        num("cursor_size", "pointer size", 1, .5f, 2.5f, .1f, "with a mouse or an air remote");
        bool("setup", "setup on first start", true, "shows the setup once on a new install");
        text("tip", "note", "", "a note of your own at the bottom of the sys page");
    }

    private static void sec(String name, String page, String help) { SECTIONS.add(new Section(name, page, help)); }
    private static void add(String k, String label, Type t, String def, float min, float max, float step, String[] ch, String help) {
        Section s = SECTIONS.get(SECTIONS.size() - 1);
        Opt o = new Opt(s.name + ":" + k, label, t, def, min, max, step, ch, help);
        s.opts.add(o);
        OPTS.put(o.key, o);
    }
    private static void bool(String k, String l, boolean d, String h) { add(k, l, Type.BOOL, String.valueOf(d), 0, 1, 1, null, h); }
    private static void num(String k, String l, float d, float min, float max, float step, String h) { add(k, l, Type.NUM, fmt(d), min, max, step, null, h); }
    private static void choice(String k, String l, String d, String[] c, String h) { add(k, l, Type.CHOICE, d, 0, 0, 0, c, h); }
    private static void color(String k, String l, String d, String h) { add(k, l, Type.COLOR, d, 0, 0, 0, null, h); }
    private static void text(String k, String l, String d, String h) { add(k, l, Type.TEXT, d, 0, 0, 0, null, h); }
    private static void list(String k, String l, String d, String all, String h) { add(k, l, Type.LIST, d, 0, 0, 0, all.split(" "), h); }
    /** A choice whose values are only known on the device. */
    private static void dyn(String k, String l, String d, String h) { add(k, l, Type.CHOICE, d, 0, 0, 0, null, h); }

    public static Opt opt(String key) {
        Opt o = OPTS.get(key);
        if (o == null) throw new IllegalArgumentException(key);
        return o;
    }

    public static Section section(String name) {
        for (Section s : SECTIONS) if (s.name.equals(name)) return s;
        return null;
    }

    // ------------------------------------------------------------------ values

    /** Only what was set by hand or by the file, in one plain form each: numbers, true/false, aarrggbb. */
    private Map<String, String> set = new LinkedHashMap<>();

    public Map<String, String> snapshot() { return new LinkedHashMap<>(set); }
    public void restore(Map<String, String> m) { set = new LinkedHashMap<>(m); }
    public boolean isSet(String key) { return set.containsKey(key); }
    public int count() { return set.size(); }

    /** What a setting is when it isn't set by hand. */
    public String fallback(String key) {
        if (!key.startsWith("theme:")) {
            String v = Presets.style(str("theme:style")).get(key);
            if (v == null) v = Presets.colors(str("theme:colors")).get(key);
            if (v != null) return v;
        }
        return opt(key).def;
    }

    public String str(String key) {
        String v = set.get(key);
        return v != null ? v : fallback(key);
    }
    public float num(String key) { return Float.parseFloat(str(key)); }
    public boolean bool(String key) { return "true".equals(str(key)); }
    public int color(String key) { String v = str(key); return NONE.equals(v) ? 0 : (int) Long.parseLong(v, 16); }
    public List<String> list(String key) {
        String v = str(key).trim();
        return v.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(v.split(" ")));
    }

    public void unset(String key) { set.remove(key); }

    /** Sets a value written the way the file has it. Returns what is wrong with it, or null. */
    public String put(String key, String raw) {
        Opt o = OPTS.get(key);
        if (o == null) return "there is no setting " + key + near(key);
        raw = raw.trim();
        String name = key.substring(key.indexOf(':') + 1);
        switch (o.type) {
            case BOOL: {
                String v = raw.toLowerCase(Locale.ROOT);
                if (Arrays.asList("true", "yes", "on", "1").contains(v)) set.put(key, "true");
                else if (Arrays.asList("false", "no", "off", "0").contains(v)) set.put(key, "false");
                else return name + " is yes or no, not " + quote(raw);
                return null;
            }
            case NUM: {
                float f;
                try { f = Float.parseFloat(raw.replaceAll("(?i)(px|dp|ms|deg|%)$", "").trim()); }
                catch (NumberFormatException e) { return name + " is a number, not " + quote(raw); }
                if (Float.isNaN(f) || Float.isInfinite(f)) return name + " is a number, not " + quote(raw);
                float in = Math.max(o.min, Math.min(o.max, f));
                set.put(key, fmt(in));
                return in == f ? null : name + " goes from " + fmt(o.min) + " to " + fmt(o.max) + ", so " + raw + " became " + fmt(in);
            }
            case COLOR: {
                if (key.equals(B1)) return putBorder(raw);
                if (key.equals(B2) && raw.equalsIgnoreCase(NONE)) { set.put(key, NONE); return null; }
                Integer c = parseColor(raw);
                if (c == null) return name + " is a color such as rgb(a5b4fc) or rgba(a5b4fc80), not " + quote(raw);
                set.put(key, hex(c));
                return null;
            }
            case CHOICE: {
                if (o.choices != null) {
                    String hit = null;
                    for (String c : o.choices) if (c.equalsIgnoreCase(raw)) hit = c;
                    if (hit == null) return name + " is one of " + String.join(", ", o.choices) + ", not " + quote(raw);
                    raw = hit;
                }
                set.put(key, raw);
                return null;
            }
            case LIST: {
                List<String> out = new ArrayList<>();
                String bad = null;
                for (String w : raw.toLowerCase(Locale.ROOT).split("[\\s,]+")) {
                    if (w.isEmpty() || w.equals(NONE) || out.contains(w)) continue;
                    if (Arrays.asList(o.choices).contains(w)) out.add(w);
                    else if (bad == null) bad = name + " can have " + String.join(" ", o.choices) + ", not " + quote(w);
                }
                set.put(key, String.join(" ", out));
                return bad;
            }
            default:
                set.put(key, raw);
                return null;
        }
    }

    /** One color, or as in Hyprland: rgba(33ccffee) rgba(00ff99ee) 45deg */
    private String putBorder(String raw) {
        List<Integer> cs = new ArrayList<>();
        String angle = null;
        for (String w : raw.replaceAll("\\s*,\\s*", ",").split("\\s+")) {
            if (w.matches("-?\\d+(\\.\\d+)?deg")) { angle = w; continue; }
            Integer c = parseColor(w);
            if (c == null) return "col.active_border is one or two colors and an angle, such as rgb(33ccff) rgb(00ff99) 45deg, not " + quote(raw);
            cs.add(c);
        }
        if (cs.isEmpty()) return "col.active_border needs a color";
        set.put(B1, hex(cs.get(0)));
        set.put(B2, cs.size() > 1 ? hex(cs.get(1)) : NONE);
        if (angle != null) {
            float a = Float.parseFloat(angle.replace("deg", "")) % 360f;
            set.put(BA, fmt(a < 0 ? a + 360f : a));
        }
        return cs.size() > 2 ? "col.active_border can have two colors; the others were left out" : null;
    }

    /** In the editor: only the first color of the border. */
    public void putColor(String key, int c) { set.put(key, hex(c)); }

    /** Chooses ready-made colors or a style, and lets go of what was set by hand on top of the old one. */
    public void preset(String which, String name) {
        String err = put("theme:" + which, name);
        if (err != null) throw new IllegalArgumentException(err);
        if (which.equals("colors")) {
            set.keySet().removeIf(k -> k.startsWith("colors:") || Presets.colors("indigo-glass").containsKey(k));
            set.remove("theme:name");
        } else {
            for (String s : Presets.styleNames()) set.keySet().removeAll(Presets.style(s).keySet());
        }
    }

    // ------------------------------------------------------------------ single apps

    public static final List<String> KINDS = Arrays.asList("media", "game", "tool", "other", "hidden");

    /** app = package, name, kind. An empty name or kind leaves that as it is. */
    private String putApp(String raw) {
        String[] p = raw.split(",", 3);
        String pkg = p[0].trim(), name = p.length > 1 ? p[1].trim() : "", kind = p.length > 2 ? p[2].trim().toLowerCase(Locale.ROOT) : "";
        if (!pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) return "app needs a package name first, such as app = org.videolan.vlc, player, media";
        String bad = kind.isEmpty() || KINDS.contains(kind) ? null : "an app is one of " + String.join(", ", KINDS) + ", not " + quote(kind);
        setApp(pkg, name, bad == null ? kind : "");
        return bad;
    }

    public void setApp(String pkg, String name, String kind) {
        name = name.replace(',', ' ').trim();
        if (name.isEmpty() && kind.isEmpty()) set.remove("app:" + pkg);
        else set.put("app:" + pkg, name + "," + kind);
    }
    /** The name given to an app, or "". */
    public String appName(String pkg) { String v = set.get("app:" + pkg); return v == null ? "" : v.substring(0, v.indexOf(',')); }
    /** The kind given to an app, or "". */
    public String appKind(String pkg) { String v = set.get("app:" + pkg); return v == null ? "" : v.substring(v.indexOf(',') + 1); }

    // ------------------------------------------------------------------ archtv.conf

    /** Reads a whole file. What is wrong comes back as "line 3: ...", and the rest still counts. */
    public List<String> parse(String text) {
        set.clear();
        List<String> errors = new ArrayList<>();
        List<String> at = new ArrayList<>();
        Map<String, String> vars = new HashMap<>();
        String[] lines = text.split("\r?\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String l = uncomment(lines[i]).trim();
            if (l.isEmpty()) continue;
            String err = null;
            if (l.equals("}")) {
                if (at.isEmpty()) err = "a } too many";
                else at.remove(at.size() - 1);
            } else if (l.endsWith("{")) {
                String name = l.substring(0, l.length() - 1).trim();
                at.add(name);
                if (name.isEmpty()) err = "a { needs a name before it";
                else if (at.size() == 1 && section(name) == null) err = "there is no section " + name;
            } else {
                int eq = l.indexOf('=');
                if (eq <= 0) err = "expected name = value, not " + quote(l);
                else {
                    String k = l.substring(0, eq).trim(), v = l.substring(eq + 1).trim();
                    if (k.startsWith("$")) vars.put(k.substring(1), fill(v, vars));
                    else {
                        if (at.isEmpty() && k.equals("app")) err = putApp(fill(v, vars));
                        else {
                        String key = at.isEmpty() ? k : String.join(":", at) + ":" + k;
                        if (at.isEmpty() || section(at.get(0)) != null) err = put(key, fill(v, vars));
                        }
                    }
                }
            }
            if (err != null) errors.add("line " + (i + 1) + ": " + err);
        }
        if (!at.isEmpty()) errors.add("the end: " + at.get(at.size() - 1) + " { was never closed with }");
        return errors;
    }

    /** What the editor saves: only what differs from the defaults, by section. */
    public String write() {
        StringBuilder b = new StringBuilder("# archtv.conf, saved by the theme editor. The syntax is Hyprland's.\n"
                + "# You can edit it too: docs/config.md has every setting. A change shows within a few seconds.\n"
                + "# Saving in the editor writes this file anew; the one before it is kept as archtv.conf.bak.\n");
        for (Section s : SECTIONS) {
            StringBuilder body = new StringBuilder();
            String open = "";
            for (Opt o : s.opts) {
                if (o.key.equals(B2) || o.key.equals(BA)) continue;
                boolean border = o.key.equals(B1) && (isSet(B1) || isSet(B2) || isSet(BA));
                if (!isSet(o.key) && !border) continue;
                String name = o.key.substring(s.name.length() + 1), group = "";
                int c = name.indexOf(':');
                if (c > 0) { group = name.substring(0, c); name = name.substring(c + 1); }
                if (!group.equals(open)) {
                    if (!open.isEmpty()) body.append("    }\n");
                    if (!group.isEmpty()) body.append("    ").append(group).append(" {\n");
                    open = group;
                }
                String v = o.key.equals(B1) ? show(B1) + (NONE.equals(str(B2)) ? "" : " " + show(B2) + " " + str(BA) + "deg") : show(o.key);
                body.append(open.isEmpty() ? "    " : "        ").append(name).append(" = ").append(v).append('\n');
            }
            if (!open.isEmpty()) body.append("    }\n");
            if (body.length() > 0) b.append('\n').append(s.name).append(" {\n").append(body).append("}\n");
        }
        boolean first = true;
        for (String k : set.keySet()) {
            if (!k.startsWith("app:")) continue;
            String pkg = k.substring(4);
            b.append(first ? "\n" : "").append("app = ").append(pkg).append(", ").append(appName(pkg).replace("#", "##")).append(", ").append(appKind(pkg)).append('\n');
            first = false;
        }
        return b.toString();
    }

    /** A value the way the file has it. */
    public String show(String key) {
        String v = str(key);
        switch (opt(key).type) {
            case COLOR: return showColor(v);
            case BOOL: return "true".equals(v) ? "yes" : "no";
            case LIST: return v.isEmpty() ? NONE : v;
            default: return v.replace("#", "##");
        }
    }

    public static String showColor(String v) {
        if (NONE.equals(v)) return v;
        return v.startsWith("ff") ? "rgb(" + v.substring(2) + ")" : "rgba(" + v.substring(2) + v.substring(0, 2) + ")";
    }

    private static String uncomment(String l) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.length(); i++) {
            char c = l.charAt(i);
            if (c == '#') {
                boolean color = l.substring(i).matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?\\s*(#[^#].*)?") && b.toString().trim().endsWith("=");
                if (i + 1 < l.length() && l.charAt(i + 1) == '#') { b.append('#'); i++; continue; }
                if (!color) break;
            }
            b.append(c);
        }
        return b.toString();
    }

    private static String fill(String v, Map<String, String> vars) {
        if (v.indexOf('$') < 0) return v;
        List<String> names = new ArrayList<>(vars.keySet());
        Collections.sort(names, (a, b) -> b.length() - a.length());
        for (String n : names) v = v.replace("$" + n, vars.get(n));
        return v;
    }

    // ------------------------------------------------------------------ helpers

    private static String quote(String s) { return "\"" + (s.length() > 40 ? s.substring(0, 40) + "…" : s) + "\""; }

    /** "Did you mean": the setting whose name is closest. */
    private static String near(String key) {
        String best = null;
        int d = 4;
        for (String k : OPTS.keySet()) {
            int n = distance(k, key);
            if (n < d) { d = n; best = k; }
        }
        return best == null ? "" : "; did you mean " + best + "?";
    }

    private static int distance(String a, String b) {
        int[] p = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int prev = p[0];
            p[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int t = p[j];
                p[j] = Math.min(Math.min(p[j], p[j - 1]) + 1, prev + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                prev = t;
            }
        }
        return p[b.length()];
    }

    public static String fmt(float f) {
        String s = String.format(Locale.US, "%.3f", f);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s.equals("-0") ? "0" : s;
    }

    public static String hex(int argb) { return String.format(Locale.US, "%08x", argb); }

    /** rgb(rrggbb), rgba(rrggbbaa), rgb(r, g, b), rgba(r, g, b, a), 0xaarrggbb, #rrggbb, #rrggbbaa or rrggbb */
    public static Integer parseColor(String s) {
        s = s.trim().toLowerCase(Locale.ROOT);
        try {
            if (s.startsWith("0x") && s.length() == 10) return (int) Long.parseLong(s.substring(2), 16);
            boolean a = s.startsWith("rgba("), fn = a || s.startsWith("rgb(");
            if (fn) {
                if (!s.endsWith(")")) return null;
                String in = s.substring(s.indexOf('(') + 1, s.length() - 1).trim();
                if (in.contains(",")) {
                    String[] p = in.split(",");
                    if (p.length != (a ? 4 : 3)) return null;
                    int v = 0;
                    for (int i = 0; i < 3; i++) v = v << 8 | byteOf(Integer.parseInt(p[i].trim()));
                    return v | (a ? byteOf(Math.round(Float.parseFloat(p[3].trim()) * 255f)) : 255) << 24;
                }
                s = in;
                if (s.length() != (a ? 8 : 6)) return null;
            } else if (s.startsWith("#")) s = s.substring(1);
            if (!s.matches("[0-9a-f]+")) return null;
            if (s.length() == 6) return 0xFF000000 | Integer.parseInt(s, 16);
            if (s.length() == 8) {
                long v = Long.parseLong(s, 16);
                return (int) (v >> 8 | (v & 255) << 24);
            }
        } catch (NumberFormatException ignored) {}
        return null;
    }

    private static int byteOf(int v) {
        if (v < 0 || v > 255) throw new NumberFormatException();
        return v;
    }

    // ------------------------------------------------------------------ colors as hue, saturation, lightness

    /** {hue 0-360, saturation 0-1, lightness 0-1} */
    public static float[] hsl(int c) {
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        float hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b)), l = (hi + lo) / 2f, d = hi - lo;
        if (d == 0) return new float[]{0, 0, l};
        float s = d / (1f - Math.abs(2f * l - 1f));
        float h = hi == r ? ((g - b) / d + 6f) % 6f : hi == g ? (b - r) / d + 2f : (r - g) / d + 4f;
        return new float[]{h * 60f, Math.min(1f, s), l};
    }

    public static int fromHsl(int alpha, float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s, x = c * (1f - Math.abs(h / 60f % 2f - 1f)), m = l - c / 2f;
        float r = 0, g = 0, b = 0;
        switch ((int) (h / 60f) % 6) {
            case 0: r = c; g = x; break;
            case 1: r = x; g = c; break;
            case 2: g = c; b = x; break;
            case 3: g = x; b = c; break;
            case 4: r = x; b = c; break;
            default: r = c; b = x;
        }
        return alpha << 24 | Math.round((r + m) * 255f) << 16 | Math.round((g + m) * 255f) << 8 | Math.round((b + m) * 255f);
    }

    public static int mix(int a, int b, float t) {
        int v = 0;
        for (int s = 24; s >= 0; s -= 8) v = v << 8 | Math.round((a >>> s & 255) * (1 - t) + (b >>> s & 255) * t);
        return v;
    }
}
