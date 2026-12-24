import dev.archtv.launcher.Config;
import dev.archtv.launcher.Presets;

/** Prints docs/config.md, so that the guide always has every setting there is. */
public class Docs {
    static final StringBuilder b = new StringBuilder();
    static void p(String s) { b.append(s).append('\n'); }

    public static void main(String[] a) {
        p("# archtv.conf");
        p("");
        p("The theme editor on the TV saves this file, and you can also write it yourself. The syntax is Hyprland's. A");
        p("setting you leave out keeps its standard value.");
        p("");
        p("<!-- Made by tests/run.sh docs from Config.java and Presets.java. Edit those instead. -->");
        p("");
        p("## Where it is");
        p("");
        p("On the TV, in `/sdcard/Android/media/dev.archtv.launcher/`:");
        p("");
        p("| | |");
        p("|---|---|");
        p("| `archtv.conf` | the settings; made the first time you save in the editor |");
        p("| `archtv.conf.bak` | the ones before the last save |");
        p("| `wallpapers/` | your pictures: .jpg, .png or .webp |");
        p("| `fonts/` | your fonts: .ttf or .otf |");
        p("| `looks/` | the looks you saved under a name |");
        p("");
        p("```sh");
        p("F=/sdcard/Android/media/dev.archtv.launcher");
        p("adb pull $F/archtv.conf          # get it");
        p("adb push archtv.conf $F/         # put it back: it shows within a few seconds");
        p("adb push picture.jpg $F/wallpapers/");
        p("adb push font.ttf $F/fonts/");
        p("adb shell rm $F/archtv.conf      # back to the standard look");
        p("```");
        p("");
        p("If something in the file is wrong, the TV says which line at the top of the screen, and the rest still counts.");
        p("Saving in the editor writes the file anew, so your own comments and variables don't survive that.");
        p("");
        p("## An example");
        p("");
        p("```ini");
        p("# comments start with #");
        p("$hot = rgb(ff6b81)");
        p("");
        p("theme {");
        p("    colors = tokyo-night");
        p("    style = hypr");
        p("}");
        p("");
        p("general {");
        p("    user = living-room");
        p("    gaps_out = 24");
        p("    col.active_border = $hot rgba(33ccffee) 45deg");
        p("}");
        p("");
        p("decoration {");
        p("    rounding = 16");
        p("    blur {");
        p("        size = 30");
        p("    }");
        p("}");
        p("");
        p("bar:position = bottom              # a section can also stand before the name");
        p("");
        p("app = org.videolan.vlc, player, media");
        p("```");
        p("");
        p("**Colors** are `rgb(a5b4fc)`, `rgba(a5b4fc80)`, `rgb(165, 180, 252)`, `0xffa5b4fc` or `#a5b4fc`. `yes`, `on`, `true` and `1`");
        p("mean the same. A `#` inside a text is written `##`.");
        p("");
        p("**`app = package, name, kind`** renames an app or gives its dot another color. The kind is one of");
        p("`" + String.join("`, `", Config.KINDS) + "`; leave the name or the kind empty to keep it.");
        p("");
        p("## Colors and styles");
        p("");
        p("`theme:colors` and `theme:style` are ready-made sets. Whatever you set yourself goes on top of them.");
        p("");
        p("Colors: `" + String.join("`, `", Presets.colorNames()) + "`");
        p("");
        p("| Style | |");
        p("|---|---|");
        for (String s : Presets.styleNames()) p("| `" + s + "` | " + Presets.about(s) + " |");
        p("");
        p("## Every setting");
        for (Config.Section s : Config.SECTIONS) {
            p("");
            p("### " + s.name);
            p("");
            p(Character.toUpperCase(s.help.charAt(0)) + s.help.substring(1) + ".");
            p("");
            p("| Name | Values | Standard | |");
            p("|---|---|---|---|");
            for (Config.Opt o : s.opts) {
                String name = o.key.substring(s.name.length() + 1), vals, def;
                Config c = new Config();
                switch (o.type) {
                    case BOOL: vals = "yes, no"; break;
                    case NUM: vals = Config.fmt(o.min) + " to " + Config.fmt(o.max); break;
                    case COLOR: vals = o.key.equals("general:col.active_border") ? "one or two colors and an angle" : "a color"; break;
                    case TEXT: vals = "text"; break;
                    case LIST: vals = "any of: " + String.join(" ", o.choices); break;
                    default: vals = o.choices == null ? "a name" : o.key.equals("theme:colors") || o.key.equals("theme:style") ? "see above" : String.join(", ", o.choices);
                }
                def = c.show(o.key);
                if (o.key.equals("general:col.active_border2") || o.key.equals("general:border_angle")) vals += " (part of `col.active_border`)";
                p("| `" + name + "` | " + vals + " | " + (def.isEmpty() ? "" : "`" + def + "`") + " | " + o.help + " |");
            }
        }
        System.out.print(b);
    }
}
