import dev.archtv.launcher.Config;
import dev.archtv.launcher.Presets;

import java.util.*;

/** Checks the settings and archtv.conf. Run with tests/run.sh. */
public class ConfigTest {
    static int bad, n;
    static void eq(String what, Object got, Object want) {
        n++;
        if (!Objects.equals(got, want)) { bad++; System.out.println("FAIL " + what + "\n  got  " + got + "\n  want " + want); }
    }
    static Config read(String t, String... errors) {
        Config c = new Config();
        List<String> e = c.parse(t);
        eq("errors of: " + t.replace("\n", " | "), e.toString(), Arrays.asList(errors).toString());
        return c;
    }

    public static void main(String[] a) {
        // every default and every preset value is one the setting accepts, unchanged
        Config d = new Config();
        for (Config.Section s : Config.SECTIONS) for (Config.Opt o : s.opts) {
            eq("default " + o.key, d.put(o.key, d.show(o.key).replace("##", "#")), null);
            eq("default kept " + o.key, d.str(o.key), o.def);
        }
        for (String name : Presets.colorNames()) check(Presets.colors(name), "colors " + name);
        for (String name : Presets.styleNames()) check(Presets.style(name), "style " + name);
        eq("default colors are indigo-glass", Presets.colors("indigo-glass").get("colors:accent"), Config.opt("colors:accent").def);
        for (Map.Entry<String, String> e : Presets.colors("indigo-glass").entrySet()) eq("same default " + e.getKey(), Config.opt(e.getKey()).def, e.getValue());

        // the syntax
        Config c = read("# hello\n$mine = rgb(112233)\ngeneral {\n  gaps_in = 5 # five\n  col.active_border = rgba(33ccffee) rgba(00ff99ee) 45deg\n}\n"
                + "decoration {\n blur {\n  size = 30\n enabled = no\n }\n rounding = 20px\n}\ncolors:accent = $mine\ncolors:red = #ff0000\ngeneral:user = a ## b\n");
        eq("num", c.num("general:gaps_in"), 5f);
        eq("nested", c.num("decoration:blur:size"), 30f);
        eq("bool", c.bool("decoration:blur:enabled"), false);
        eq("unit", c.num("decoration:rounding"), 20f);
        eq("variable", Config.hex(c.color("colors:accent")), "ff112233");
        eq("css color", Config.hex(c.color("colors:red")), "ffff0000");
        eq("escaped #", c.str("general:user"), "a # b");
        eq("gradient 1", c.str("general:col.active_border"), "ee33ccff");
        eq("gradient 2", c.str("general:col.active_border2"), "ee00ff99");
        eq("angle", c.num("general:border_angle"), 45f);
        eq("untouched", c.num("general:gaps_out"), 14f);

        // writing and reading it back gives the same thing, and only what was set
        Config back = read(c.write());
        eq("round trip", back.snapshot().toString().length(), c.snapshot().toString().length());
        for (String k : c.snapshot().keySet()) eq("round trip " + k, back.str(k), c.str(k));
        eq("empty file has no sections", new Config().write().contains("{"), false);
        eq("one line for the border", c.write().contains("    col.active_border = rgba(33ccffee) rgba(00ff99ee) 45deg\n"), true);
        Config angle = read("general:border_angle = 90");
        eq("angle alone survives", read(angle.write()).snapshot().containsKey("general:border_angle") || angle.str("general:col.active_border2").equals("none"), true);
        for (String col : Presets.colorNames()) for (String st : Presets.styleNames()) {
            Config p = new Config(); p.preset("colors", col); p.preset("style", st); p.put("decoration:rounding", "7"); p.putColor("general:col.active_border", 0xFF010203);
            Config q = read(p.write());
            for (Config.Section s : Config.SECTIONS) for (Config.Opt o : s.opts) if (!q.str(o.key).equals(p.str(o.key))) eq(col + "/" + st + " " + o.key, q.str(o.key), p.str(o.key));
        }

        // mistakes are named, and don't cost the rest
        c = read("general {\n gaps_in = lots\n gaps_ot = 3\n border_size = 99\n scale = 0.9\n}\n", "line 2: gaps_in is a number, not \"lots\"",
                "line 3: there is no setting general:gaps_ot; did you mean general:gaps_out?", "line 4: border_size goes from 0 to 6, so 99 became 6");
        eq("the rest counts", c.num("general:scale"), .9f);
        read("nope {\n x = 1\n}\n", "line 1: there is no section nope");
        read("general {\n gaps_in = 3\n", "the end: general { was never closed with }");
        read("}\nhello\n", "line 1: a } too many", "line 2: expected name = value, not \"hello\"");
        read("colors:accent = blue-ish", "line 1: accent is a color such as rgb(a5b4fc) or rgba(a5b4fc80), not \"blue-ish\"");
        read("bar:position = left", "line 1: position is one of top, bottom, not \"left\"");
        c = read("bar:modules_right = clock, moon ip clock", "line 1: modules_right can have bluetooth ip memory cpu disk uptime os date clock, not \"moon\"");
        eq("list", c.list("bar:modules_right"), Arrays.asList("clock", "ip"));
        eq("empty list", read("dock:buttons = none").list("dock:buttons"), new ArrayList<String>());
        eq("empty list survives", read(read("dock:buttons = none").write()).list("dock:buttons"), new ArrayList<String>());

        // single apps
        c = read("app = org.videolan.vlc, my player, media\napp = com.example.a,,hidden\napp = com.example.b, Name\n");
        eq("app name", c.appName("org.videolan.vlc") + "/" + c.appKind("org.videolan.vlc"), "my player/media");
        eq("app kind only", c.appName("com.example.a") + "/" + c.appKind("com.example.a"), "/hidden");
        eq("app name only", c.appName("com.example.b") + "/" + c.appKind("com.example.b"), "Name/");
        eq("app unknown", c.appName("x.y") + c.appKind("x.y"), "");
        eq("apps survive", read(c.write()).snapshot(), c.snapshot());
        read("app = vlc", "line 1: app needs a package name first, such as app = org.videolan.vlc, player, media");
        read("app = a.b, c, film", "line 1: an app is one of media, game, tool, other, hidden, not \"film\"");

        // presets: a choice replaces what was set by hand on top of the last one, and nothing else
        c = new Config(); c.put("colors:red", "rgb(010101)"); c.put("general:user", "me"); c.put("decoration:rounding", "3");
        c.preset("colors", "nord");
        eq("preset clears colors", c.isSet("colors:red"), false);
        eq("preset colors", Config.hex(c.color("colors:accent")), "ff88c0d0");
        eq("preset keeps the name", c.str("general:user"), "me");
        eq("preset keeps the style", c.num("decoration:rounding"), 3f);
        c.preset("style", "tiling");
        eq("style", c.num("decoration:rounding"), 0f);
        eq("style keeps colors", c.str("theme:colors"), "nord");

        // colors
        for (int v : new int[]{0xFF000000, 0xFFFFFFFF, 0xFFA5B4FC, 0x80FF0000, 0xFF00FF99, 0xFF123456, 0xFF7F7F7F}) {
            float[] h = Config.hsl(v);
            int r = Config.fromHsl(v >>> 24, h[0], h[1], h[2]);
            for (int s = 0; s < 32; s += 8) if (Math.abs((r >>> s & 255) - (v >>> s & 255)) > 1) eq("hsl " + Config.hex(v), Config.hex(r), Config.hex(v));
        }
        String[][] cols = {{"rgb(a5b4fc)", "ffa5b4fc"}, {"rgba(a5b4fc80)", "80a5b4fc"}, {"rgb(1, 2, 3)", "ff010203"}, {"rgba(255,0,0,0.5)", "80ff0000"}, {"0x80112233", "80112233"},
                {"#a5b4fc", "ffa5b4fc"}, {"A5B4FC", "ffa5b4fc"}, {"rgb(300,0,0)", null}, {"rgb(12)", null}, {"rgba(a5b4fc)", null}, {"", null}, {"rgb(", null}};
        for (String[] x : cols) { Integer v = Config.parseColor(x[0]); eq("color " + x[0], v == null ? null : Config.hex(v), x[1]); }

        System.out.println(bad == 0 ? n + " checks passed" : bad + " of " + n + " checks failed");
        if (bad > 0) System.exit(1);
    }

    static void check(Map<String, String> m, String what) {
        Config c = new Config();
        for (Map.Entry<String, String> e : m.entrySet()) {
            String v = e.getValue(), raw = Config.opt(e.getKey()).type == Config.Type.COLOR ? Config.showColor(v) : v;
            eq(what + " " + e.getKey(), c.put(e.getKey(), raw), null);
            eq(what + " " + e.getKey() + " kept", c.str(e.getKey()), v);
        }
    }
}
