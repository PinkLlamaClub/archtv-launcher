package dev.archtv.launcher;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The files on the device, in Android/media/dev.archtv.launcher: Fire OS keeps adb out of Android/data.
 * There are
 * archtv.conf, and the folders wallpapers, fonts and looks. A build can carry its own starting
 * settings in assets/archtv.conf and a picture in assets/wall.jpg.
 */
public final class Store {
    public static final String BUILT_IN = "built-in";
    private static final String CONF = "archtv.conf";

    private static File dir;
    private static AssetManager assets;
    private static long seen;
    /** What was wrong with the file when it was last read. */
    public static List<String> errors = new ArrayList<>();

    public static void init(Context ctx) {
        if (dir != null) return;
        assets = ctx.getAssets();
        dir = ctx.getFilesDir();
        for (File d : ctx.getExternalMediaDirs()) if (d != null) { dir = d; break; }
        for (String s : new String[]{"wallpapers", "fonts", "looks"}) new File(dir, s).mkdirs();
        try { new File(dir, ".nomedia").createNewFile(); } catch (IOException e) { Log.w("ArchTV", "in " + dir, e); }   // not for photo apps
    }

    public static File conf() { return new File(dir, CONF); }
    public static File folder(String name) { return new File(dir, name); }

    // ------------------------------------------------------------------ archtv.conf

    private static long stamp() {
        File f = conf();
        return f.exists() ? f.lastModified() * 31 + f.length() : 0;
    }

    /** Whether the file was changed by something other than save(). */
    public static boolean changed() { return stamp() != seen; }

    /** The settings from the file, or a new install's. */
    public static Config load() {
        Config c = new Config();
        seen = stamp();
        File f = conf();
        try {
            if (f.exists()) errors = c.parse(read(new FileInputStream(f)));
            else return defaults();
        } catch (IOException e) {
            errors = new ArrayList<>(Collections.singletonList("can't be read: " + e.getMessage()));
            Log.w("ArchTV", "reading " + f, e);
        }
        for (String s : errors) Log.w("ArchTV", CONF + ": " + s);
        return c;
    }

    /** What this build starts with. */
    public static Config defaults() {
        Config c = new Config();
        errors = new ArrayList<>();
        try {
            errors = c.parse(read(assets.open(CONF)));
        } catch (IOException none) {
            // most builds don't have one
        }
        return c;
    }

    /** Returns what went wrong, or null. The file before it is kept as archtv.conf.bak. */
    public static String save(Config c) {
        File f = conf(), tmp = new File(dir, CONF + ".new"), bak = new File(dir, CONF + ".bak");
        try {
            write(tmp, c.write());
            if (f.exists()) {
                bak.delete();
                if (!f.renameTo(bak)) return "can't keep a copy of the old file";
            }
            if (!tmp.renameTo(f)) return "can't write " + f;
            seen = stamp();
            errors = new ArrayList<>();
            return null;
        } catch (IOException e) {
            Log.w("ArchTV", "saving " + f, e);
            return why(e, dir);
        }
    }

    // ------------------------------------------------------------------ saved looks

    public static List<String> looks() {
        List<String> out = new ArrayList<>();
        for (String n : list("looks", ".conf")) out.add(n.substring(0, n.length() - 5));
        return out;
    }

    public static String saveLook(String name, Config c) {
        try {
            write(new File(folder("looks"), fileName(name) + ".conf"), c.write());
            return null;
        } catch (IOException e) {
            return why(e, folder("looks"));
        }
    }

    public static Config look(String name) {
        Config c = new Config();
        try {
            c.parse(read(new FileInputStream(new File(folder("looks"), name + ".conf"))));
        } catch (IOException e) {
            return null;
        }
        return c;
    }

    public static boolean deleteLook(String name) { return new File(folder("looks"), name + ".conf").delete(); }

    public static String fileName(String s) {
        s = s.trim().replaceAll("[^\\p{L}\\p{N} ._-]", "").replaceAll("^\\.+", "").trim();
        return s.isEmpty() ? "look" : s.length() > 40 ? s.substring(0, 40) : s;
    }

    // ------------------------------------------------------------------ wallpapers and fonts

    /** The pictures that can be chosen. */
    public static String[] wallpapers() {
        List<String> out = new ArrayList<>();
        if (hasBuiltIn()) out.add(BUILT_IN);
        out.addAll(list("wallpapers", ".jpg", ".jpeg", ".png", ".webp"));
        return out.toArray(new String[0]);
    }

    private static boolean hasBuiltIn() {
        try (InputStream in = assets.open("wall.jpg")) { return true; } catch (IOException e) { return false; }
    }

    /** The chosen picture; without a choice, or when it is gone, the first one there is. Null: there is none. */
    public static InputStream wallpaper(String name) {
        String[] all = wallpapers();
        if (all.length == 0) return null;
        if (!Arrays.asList(all).contains(name)) name = all[0];
        try {
            return name.equals(BUILT_IN) ? assets.open("wall.jpg") : new FileInputStream(new File(folder("wallpapers"), name));
        } catch (IOException e) {
            Log.w("ArchTV", "wallpaper " + name, e);
            return null;
        }
    }

    /** Changes when the picture's file does. */
    public static long wallpaperStamp(String name) {
        File f = new File(folder("wallpapers"), name);
        return f.lastModified() * 31 + f.length();
    }

    public static String[] fonts() { return list("fonts", ".ttf", ".otf").toArray(new String[0]); }
    public static File font(String name) {
        File f = new File(folder("fonts"), name);
        return name.contains(".") && !name.contains("/") && f.isFile() ? f : null;
    }

    private static List<String> list(String folder, String... ends) {
        List<String> out = new ArrayList<>();
        String[] names = dir == null ? null : new File(dir, folder).list();
        if (names != null) for (String n : names)
            for (String e : ends) if (n.toLowerCase(Locale.ROOT).endsWith(e) && !n.startsWith(".")) { out.add(n); break; }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream i = in; ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8).replace("\uFEFF", "");
        }
    }

    private static String why(IOException e, File in) {
        String m = String.valueOf(e.getMessage());
        return m.contains("EACCES") || m.contains("EPERM") ? "Android won't let the launcher write in its folder " + in.getName()
                : m.contains("ENOSPC") ? "there is no space left" : m.substring(m.lastIndexOf(": ") + 1).trim();
    }

    private static void write(File f, String s) throws IOException {
        if (f.exists() && !f.canWrite()) f.delete();   // one that came from a computer
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
    }

    private Store() {}
}
