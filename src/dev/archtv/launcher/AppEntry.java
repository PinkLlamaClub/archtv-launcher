package dev.archtv.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Installed app entry + pinned order persistence + safe direct Fire OS launcher helpers. */
public final class AppEntry {
    public static final String PREFS = "archtv_prefs";
    public static final String KEY_PINS = "pinned_pkgs";

    /** How many apps fit on the home page; the last cell is kept for "all apps". */
    public static int maxPins() {
        return Math.round(Theme.cfg.num("apps:columns")) * Math.round(Theme.cfg.num("apps:rows")) - 1;
    }

    private static final Map<String, String> FRIENDLY_LABELS = new HashMap<>();
    static {
        FRIENDLY_LABELS.put("com.brave.browser", "brave");
        FRIENDLY_LABELS.put("com.retroarch", "retroarch");
        FRIENDLY_LABELS.put("com.limelight", "moonlight");
        FRIENDLY_LABELS.put("com.valvesoftware.steamlink", "steam link");
        FRIENDLY_LABELS.put("org.videolan.vlc", "vlc");
        FRIENDLY_LABELS.put("org.localsend.localsend_app", "localsend");
        FRIENDLY_LABELS.put("tv.pluto.android", "pluto tv");
        FRIENDLY_LABELS.put("com.tubitv.ott", "tubi");
        FRIENDLY_LABELS.put("com.esaba.downloader", "downloader");
        FRIENDLY_LABELS.put("com.spocky.projengmenu", "projectivy");
        FRIENDLY_LABELS.put("com.amazon.firebat", "prime video");
        FRIENDLY_LABELS.put("com.amazon.tv.launcher", "amazon home");
    }

    private static final Set<String> MEDIA_PKGS = new HashSet<>(Arrays.asList(
            "org.videolan.vlc", "org.xbmc.kodi", "tv.pluto.android", "com.tubitv.ott",
            "com.amazon.firebat", "com.amazon.audiohome"
    ));
    private static final Set<String> GAME_PKGS = new HashSet<>(Arrays.asList(
            "com.retroarch", "com.limelight", "com.valvesoftware.steamlink"
    ));
    private static final Set<String> TOOL_PKGS = new HashSet<>(Arrays.asList(
            "com.brave.browser", "org.localsend.localsend_app", "com.esaba.downloader",
            "org.liskovsoft.androidtv.rukeyboard"
    ));

    /** Packages hidden from the "all apps" drawer as system clutter. */
    private static final Set<String> HIDDEN_SYSTEM = new HashSet<>(Arrays.asList(
            "dev.archtv.launcher",
            "com.amazon.tv.launcher",
            "com.amazon.hedwig",
            "com.amazon.ssm",
            "com.amazon.ftv.profilepicker",
            "com.amazon.ftv.screensaver",
            "com.amazon.venezia",
            "com.amazon.firetv.troubleshooting",
            "com.amazon.whasettings"
    ));

    public final String pkg;
    public final String activity;
    public final String label;
    public final boolean leanback;
    public final boolean isAllAppsTile;
    public final Drawable banner;
    public final Drawable icon;

    public AppEntry(String pkg, String activity, String label, boolean leanback,
                    Drawable banner, Drawable icon, boolean isAllAppsTile) {
        this.pkg = pkg;
        this.activity = activity;
        this.label = label;
        this.leanback = leanback;
        this.banner = banner;
        this.icon = icon;
        this.isAllAppsTile = isAllAppsTile;
    }

    public static AppEntry allAppsTile() {
        return new AppEntry("__all_apps__", "", "all apps", true, null, null, true);
    }

    /** media, game, tool or other: from the settings, else from the lists above. */
    public String kind() {
        String k = Theme.cfg.appKind(pkg);
        if (!k.isEmpty() && !k.equals("hidden")) return k;
        return MEDIA_PKGS.contains(pkg) ? "media" : GAME_PKGS.contains(pkg) ? "game" : TOOL_PKGS.contains(pkg) ? "tool" : "other";
    }

    public int color() {
        switch (kind()) {
            case "media": return Theme.RED;
            case "game": return Theme.MAGENTA;
            case "tool": return Theme.CYAN;
            default: return Theme.ACCENT;
        }
    }

    public boolean hidden() { return Theme.cfg.appKind(pkg).equals("hidden"); }

    /** The name to show: the one given in the settings, else a short one, else the app's own. */
    public String name() {
        String n = Theme.cfg.appName(pkg);
        if (!n.isEmpty()) return n;
        if (!Theme.cfg.bool("apps:lowercase")) return label;
        n = FRIENDLY_LABELS.get(pkg);
        return n != null ? n : label.toLowerCase(Locale.ROOT);
    }

    public static boolean hasLauncherActivity(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat).setPackage(pkg);
                if (!pm.queryIntentActivities(i, 0).isEmpty()) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    /** Until something is pinned by hand: the apps that were installed on the device, TV apps first. */
    private static List<String> defaultPins(Context ctx, List<AppEntry> apps) {
        String chosen = Theme.cfg.str("apps:pins");
        if (!chosen.isEmpty()) return split(chosen);
        PackageManager pm = ctx.getPackageManager();
        List<String> tv = new ArrayList<>(), other = new ArrayList<>();
        for (AppEntry e : apps) {
            try {
                int flags = pm.getApplicationInfo(e.pkg, 0).flags;
                if ((flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            } catch (PackageManager.NameNotFoundException gone) {
                continue;
            }
            (e.leanback ? tv : other).add(e.pkg);
        }
        tv.addAll(other);
        return new ArrayList<>(tv.subList(0, Math.min(maxPins(), tv.size())));
    }

    public static List<String> loadPins(Context ctx, List<AppEntry> apps) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_PINS, null);
        if (raw == null) return defaultPins(ctx, apps);
        return split(raw);
    }

    private static List<String> split(String raw) {
        List<String> out = new ArrayList<>();
        for (String t : raw.trim().split("[,\\s]+")) if (!t.isEmpty() && !out.contains(t)) out.add(t);
        return out;
    }

    public static void savePins(Context ctx, List<String> pins) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pins.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(pins.get(i));
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_PINS, sb.toString()).apply();
    }

    public static boolean togglePin(Context ctx, List<AppEntry> apps, String pkg) {
        List<String> pins = loadPins(ctx, apps);
        boolean nowPinned;
        if (pins.contains(pkg)) {
            pins.remove(pkg);
            nowPinned = false;
        } else {
            pins.add(pkg);
            nowPinned = true;
        }
        savePins(ctx, pins);
        return nowPinned;
    }

    public static void resetPins(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PINS).apply();
    }

    public static List<AppEntry> loadAll(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, AppEntry> map = new LinkedHashMap<>();

        // Prefer LEANBACK_LAUNCHER entries first so TV banners/activities win.
        Intent leanbackIntent = new Intent(Intent.ACTION_MAIN);
        leanbackIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> lbList = pm.queryIntentActivities(leanbackIntent, 0);
        for (ResolveInfo ri : lbList) {
            addResolveInfo(pm, ri, true, map);
        }

        // Add standard LAUNCHER apps not already captured (phone apps, sideloaded ones).
        Intent regIntent = new Intent(Intent.ACTION_MAIN);
        regIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> regList = pm.queryIntentActivities(regIntent, 0);
        for (ResolveInfo ri : regList) {
            if (ri.activityInfo == null) continue;
            if (!map.containsKey(ri.activityInfo.packageName)) {
                addResolveInfo(pm, ri, false, map);
            }
        }

        List<AppEntry> out = new ArrayList<>(map.values());
        sort(out);
        return out;
    }

    public static void sort(List<AppEntry> apps) {
        Collections.sort(apps, (a, b) -> a.name().compareToIgnoreCase(b.name()));
    }

    private static void addResolveInfo(PackageManager pm, ResolveInfo ri, boolean leanback,
                                       Map<String, AppEntry> map) {
        ActivityInfo ai = ri.activityInfo;
        if (ai == null) return;
        String pkg = ai.packageName;
        if (HIDDEN_SYSTEM.contains(pkg)) return;

        // Avoid duplicate Amazon audiohome helper activity; prefer .MainActivity.
        if (map.containsKey(pkg)) {
            if (!ai.name.endsWith(".MainActivity")) return;
        }

        CharSequence cs = ri.loadLabel(pm);
        String label = (cs != null ? cs.toString() : pkg).trim();

        Drawable banner = null;
        try {
            banner = pm.getActivityBanner(new ComponentName(pkg, ai.name));
        } catch (Exception ignored) {}
        if (banner == null) {
            try {
                banner = pm.getApplicationBanner(pkg);
            } catch (Exception ignored) {}
        }

        Drawable icon = null;
        try {
            icon = ri.loadIcon(pm);
        } catch (Exception ignored) {}

        banner = shrink(pm, banner, 320, 180);
        icon = shrink(pm, icon, 192, 192);
        map.put(pkg, new AppEntry(pkg, ai.name, label, leanback,
                banner, icon, false));
    }

    /** Tiles show banners at ~240x135 and icons at ~130 px, but apps ship them up to 1280x720
     *  (3.6 MB decoded each): keep a copy at about tile size so RAM and GPU textures stay small. */
    private static Drawable shrink(PackageManager pm, Drawable d, int maxW, int maxH) {
        if (d == null) return null;
        try {
            int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
            if (w <= 0 || h <= 0) return d;
            float s = Math.min(1f, Math.min((float) maxW / w, (float) maxH / h));
            if (s >= 1f && !(d instanceof android.graphics.drawable.BitmapDrawable)) {
                s = 1f; // small vector/adaptive drawable: rasterise once at its own size
            } else if (s >= 1f) {
                return d; // a bitmap already small enough
            }
            int tw = Math.max(1, Math.round(w * s)), th = Math.max(1, Math.round(h * s));
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(tw, th,
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            d.setBounds(0, 0, tw, th);
            d.draw(c);
            return new android.graphics.drawable.BitmapDrawable(null, b);
        } catch (Throwable t) {
            return d;
        }
    }

    public static boolean launch(Context ctx, AppEntry entry) {
        if (entry == null || entry.isAllAppsTile) return false;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(entry.leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER);
            i.setComponent(new ComponentName(entry.pkg, entry.activity));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            try {
                Intent fallback = ctx.getPackageManager().getLaunchIntentForPackage(entry.pkg);
                if (fallback != null) {
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(fallback);
                    return true;
                }
            } catch (Exception ignored) {}
            return false;
        }
    }

    public static boolean launchComponent(Context ctx, String pkg, String cls) {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(pkg, cls));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void openSettings(Context ctx) {
        HomeInterceptService.allowSettingsPass(4000);
        if (!launchComponent(ctx, "com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.MainSettingsActivity")) {
            launchComponent(ctx, "com.amazon.tv.settings.v2", "com.amazon.tv.settings.v2.tv.device.DeviceActivity");
        }
    }

    public static void openBluetooth(Context ctx) {
        HomeInterceptService.allowSettingsPass(4000);
        if (!launchComponent(ctx, "com.amazon.tv.settings.v2",
                "com.amazon.tv.settings.v2.tv.controllers_bluetooth_devices.ControllersAndBluetoothActivity")) {
            openSettings(ctx);
        }
    }

    public static void openNetwork(Context ctx) {
        HomeInterceptService.allowSettingsPass(4000);
        if (!launchComponent(ctx, "com.amazon.tv.settings.v2",
                "com.amazon.tv.settings.v2.tv.network.NetworkActivity")) {
            openSettings(ctx);
        }
    }

    public static void openDisplaySound(Context ctx) {
        HomeInterceptService.allowSettingsPass(4000);
        if (!launchComponent(ctx, "com.amazon.tv.settings.v2",
                "com.amazon.tv.settings.v2.tv.display_sounds.DisplayAndSoundsActivity")) {
            openSettings(ctx);
        }
    }

    public static void openAppsManager(Context ctx) {
        HomeInterceptService.allowSettingsPass(4000);
        if (!launchComponent(ctx, "com.amazon.tv.settings.v2",
                "com.amazon.tv.settings.v2.tv.applications.ApplicationsActivity")) {
            openSettings(ctx);
        }
    }

    public static void openAccessibilitySettings(Context ctx) {
        HomeInterceptService.allowSettingsPass(4000);
        try {
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            openSettings(ctx);
        }
    }

    public static void openAppInfo(Context ctx, String pkg) {
        HomeInterceptService.allowSettingsPass(4000);
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            openAppsManager(ctx);
        }
    }

    public static void openAmazonHome(Context ctx) {
        HomeInterceptService.allowAmazonHome();
        if (!launchComponent(ctx, "com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.HomeActivity_vNext")) {
            launchComponent(ctx, "com.amazon.firehomestarter", "com.amazon.firehomestarter.HomeStarterActivity");
        }
    }
}
