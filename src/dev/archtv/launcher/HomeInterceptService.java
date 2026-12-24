package dev.archtv.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * Replaces Amazon's stock Home screen cleanly via AccessibilityService:
 * - Redirects com.amazon.tv.launcher HomeActivity_vNext / firehomestarter to MainActivity.
 * - Never blocks Fire OS Settings (MainSettingsActivity or com.amazon.tv.settings.v2),
 *   so settings opened directly or by a script over adb keep working.
 * - Never steals focus while the screen is dark (PowerManager.isInteractive() == false).
 * - Supports a clean escape hatch to browse the stock Amazon Home temporarily.
 */
public class HomeInterceptService extends AccessibilityService {
    private static volatile boolean connected = false;
    private static volatile long allowSettingsUntilMs = 0;
    private static volatile boolean allowAmazonHome = false;
    private static volatile long lastRedirectMs = 0;
    // Whether the most recent window change (other than systemui overlays) was Amazon's home.
    private static volatile boolean amazonHomeOnTop = false;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    // Re-checks after a redirect or a skip: a Home press can race archtv's own resume
    // (e.g. a second press while a cold-started Amazon home is still coming up).
    private final Runnable recheck = new Runnable() {
        @Override public void run() {
            if (!amazonHomeOnTop || MainActivity.resumed || allowAmazonHome) return;
            if (SystemClock.elapsedRealtime() < allowSettingsUntilMs) return;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) return;
            Log.i("ArchTV", "recheck: Amazon home still in front, redirecting");
            redirect();
        }
    };

    public static boolean isConnected() {
        return connected;
    }

    public static boolean isEnabledInSettings(Context ctx) {
        try {
            String enabled = Settings.Secure.getString(
                    ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(enabled)) return false;
            String target = ctx.getPackageName() + "/" + HomeInterceptService.class.getName();
            String shortTarget = ctx.getPackageName() + "/.HomeInterceptService";
            return enabled.contains(target) || enabled.contains(shortTarget);
        } catch (Exception e) {
            return false;
        }
    }

    public static void allowSettingsPass(long durationMs) {
        allowSettingsUntilMs = SystemClock.elapsedRealtime() + durationMs;
    }

    public static void allowAmazonHome() {
        allowAmazonHome = true;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        Log.i("ArchTV", "HomeInterceptService connected");
        // On cold boot, Amazon Home may already be up before this service finishes binding.
        if (SystemClock.elapsedRealtime() < 120_000L) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isInteractive()) {
                Intent home = new Intent(this, MainActivity.class);
                home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                try {
                    startActivity(home);
                } catch (Exception ignored) {}
            }
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        connected = false;
        Log.i("ArchTV", "HomeInterceptService unbound");
        return super.onUnbind(intent);
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence pkgCs = event.getPackageName();
        CharSequence clsCs = event.getClassName();
        if (pkgCs == null || clsCs == null) return;
        String pkg = pkgCs.toString();
        String cls = clsCs.toString();

        if (!"com.android.systemui".equals(pkg)) {
            amazonHomeOnTop = ("com.amazon.tv.launcher".equals(pkg) && cls.contains("HomeActivity"))
                    || "com.amazon.firehomestarter".equals(pkg);
        }

        // Let Settings pass through cleanly even when routed via HomeActivity_vNext.
        if ("com.amazon.tv.settings.v2".equals(pkg)
                || cls.contains("MainSettingsActivity")
                || cls.contains("CTSDummySettingsHandler")
                || cls.contains("SettingsActivity")) {
            allowSettingsPass(1200);
            return;
        }

        // Clear any pending Settings grace on leaving Settings/launcher into another app.
        if (!"com.amazon.tv.launcher".equals(pkg)
                && !"com.amazon.firehomestarter".equals(pkg)
                && !"com.android.systemui".equals(pkg)) {
            allowSettingsUntilMs = 0;
        }

        // Stock Amazon Home was opened on purpose: keep allowing it until another app is opened.
        if (allowAmazonHome) {
            if (!"com.amazon.tv.launcher".equals(pkg)
                    && !"com.amazon.firehomestarter".equals(pkg)
                    && !"com.android.systemui".equals(pkg)) {
                allowAmazonHome = false;
            } else {
                return;
            }
        }

        boolean isAmazonHome = ("com.amazon.tv.launcher".equals(pkg)
                && (cls.contains("HomeActivity") || cls.equals("com.amazon.tv.launcher.ui.HomeActivity_vNext")))
                || "com.amazon.firehomestarter".equals(pkg);

        if (!isAmazonHome) return;

        long now = SystemClock.elapsedRealtime();
        if (now < allowSettingsUntilMs) return;

        // Respect dark-screen wakeups (e.g. a script over adb while the TV is in standby).
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return;

        // Amazon home often reports its window twice per Home press; the second report comes
        // after archtv is already back in front, and redirecting again re-runs pause/resume.
        // Either way, look again shortly in case that view of things was stale.
        if (MainActivity.resumed || now - lastRedirectMs < 120) {
            Log.i("ArchTV", "skip redirect (resumed=" + MainActivity.resumed + "), rechecking");
            scheduleRecheck();
            return;
        }
        Log.i("ArchTV", "intercepted " + pkg + "/" + cls);
        redirect();
    }

    private void scheduleRecheck() {
        handler.removeCallbacks(recheck);
        handler.postDelayed(recheck, 400);
        handler.postDelayed(recheck, 1200);
    }

    private void redirect() {
        lastRedirectMs = SystemClock.elapsedRealtime();
        Intent home = new Intent(this, MainActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            startActivity(home);
        } catch (Exception e) {
            Log.w("ArchTV", "redirect failed", e);
        }
        scheduleRecheck();
    }
}
