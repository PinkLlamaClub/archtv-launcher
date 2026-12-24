package dev.archtv.launcher;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;

import java.io.BufferedReader;
import java.io.FileReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Set;

/** 100% offline system stats collector for fetch, btop, and the top bar. */
public final class SysStats {
    public String host = "tv";
    public String device = deviceName();
    public String osLabel = "";
    public String buildId = "";
    public String kernel = "";
    public String res = "1920x1080";
    public String abi = "armeabi-v7a";
    public String ip = "offline";
    public String btDevice = "";
    public boolean btConnected = false;

    public long uptimeSec = 0;
    public long memTotal = 0;
    public long memUsed = 0;
    public long memAvail = 0;
    public float memPct = 0f;

    public long diskTotal = 0;
    public long diskUsed = 0;
    public long diskAvail = 0;
    public float diskPct = 0f;

    public boolean cpuFromProc = false;
    public float cpuPct = -1f;       // -1 when SELinux hides /proc/stat
    public String loadStr = "";
    public int cpuFreqMhz = 0;
    public int pkgCount = 0;

    // Sparkline ring buffer (30 samples, 0..100). Tracks CPU if readable, else RAM%.
    public static final int HIST_LEN = 32;
    public final float[] history = new float[HIST_LEN];
    public int histCount = 0;

    private long prevCpuTotal = 0;
    private long prevCpuIdle = 0;
    private boolean staticInit = false;

    /** What stands after the @: the one from the settings, else the device's code name. */
    public static String hostName() {
        String h = Theme.cfg.str("general:host");
        return h.isEmpty() ? deviceName() : h;
    }

    /** The Bluetooth speaker's name: the one from the settings, else its own. */
    public String speaker() {
        String n = Theme.cfg.str("bar:bluetooth_name");
        return n.isEmpty() ? btDevice : n;
    }

    private static String deviceName() {
        return Build.DEVICE != null && !Build.DEVICE.isEmpty() ? Build.DEVICE.toLowerCase(Locale.ROOT) : "tv";
    }

    /** "8.1.0.0" from Amazon's build number (RS8100.1234N), else what the system property says, else "". */
    static String fireOsVersion(String maker, String build, String prop) {
        if ("Amazon".equalsIgnoreCase(maker) && build != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^[A-Z]{2}(\\d)(\\d)(\\d)(\\d)\\b").matcher(build);
            if (m.find()) return m.group(1) + "." + m.group(2) + "." + m.group(3) + "." + m.group(4);
        }
        return prop != null ? prop : "";
    }

    public void initStatic(Context ctx) {
        if (staticInit) return;
        staticInit = true;
        host = Build.MODEL != null ? Build.MODEL.toLowerCase(Locale.ROOT) : "tv";
        buildId = Build.DISPLAY != null ? Build.DISPLAY : "";
        String fos = fireOsVersion(Build.MANUFACTURER, buildId, readProp("ro.build.version.fireos"));
        osLabel = fos.isEmpty() ? ("android " + Build.VERSION.RELEASE) : ("fire os " + fos);
        abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0] : "armeabi-v7a";
        kernel = readKernelShort();

        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        res = dm.widthPixels + "x" + dm.heightPixels;

        try {
            PackageManager pm = ctx.getPackageManager();
            pkgCount = pm.getInstalledApplications(0).size();
        } catch (Exception ignored) {
            pkgCount = 0;
        }
    }

    public void sample(Context ctx) {
        initStatic(ctx);
        uptimeSec = SystemClock.elapsedRealtime() / 1000L;

        // Memory (always allowed on Android)
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                memTotal = mi.totalMem;
                memAvail = mi.availMem;
                memUsed = Math.max(0L, memTotal - memAvail);
                memPct = memTotal > 0 ? (memUsed * 100f / memTotal) : 0f;
            }
        } catch (Exception ignored) {}

        // Storage /data (always allowed on Android)
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            diskTotal = sf.getTotalBytes();
            diskAvail = sf.getAvailableBytes();
            diskUsed = Math.max(0L, diskTotal - diskAvail);
            diskPct = diskTotal > 0 ? (diskUsed * 100f / diskTotal) : 0f;
        } catch (Exception ignored) {}

        // CPU% from /proc/stat (may be blocked by SELinux for untrusted apps on Android 11)
        sampleCpuStat();
        sampleLoadAvg();
        cpuFreqMhz = readCpuFreqMhz();

        // Network IP (offline local interface scan)
        ip = readLocalIp(ctx);

        // Bluetooth speaker or headphones
        sampleBluetooth();

        // Append sparkline sample
        float v = (cpuFromProc && cpuPct >= 0f) ? cpuPct : memPct;
        if (histCount < HIST_LEN) {
            history[histCount++] = v;
        } else {
            System.arraycopy(history, 1, history, 0, HIST_LEN - 1);
            history[HIST_LEN - 1] = v;
        }
    }

    private void sampleCpuStat() {
        String line = readFirstLine("/proc/stat");
        if (line == null || !line.startsWith("cpu ")) {
            cpuFromProc = false;
            return;
        }
        try {
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 5) return;
            long total = 0;
            for (int i = 1; i < parts.length; i++) {
                total += Long.parseLong(parts[i]);
            }
            long idle = Long.parseLong(parts[4]);
            if (parts.length > 5) idle += Long.parseLong(parts[5]);
            if (prevCpuTotal > 0 && total > prevCpuTotal) {
                long dt = total - prevCpuTotal;
                long di = idle - prevCpuIdle;
                cpuPct = Math.max(0f, Math.min(100f, 100f * (1f - (float) di / (float) dt)));
                cpuFromProc = true;
            }
            prevCpuTotal = total;
            prevCpuIdle = idle;
        } catch (Exception e) {
            cpuFromProc = false;
        }
    }

    private void sampleLoadAvg() {
        String line = readFirstLine("/proc/loadavg");
        if (line == null || line.isEmpty()) {
            loadStr = "";
            return;
        }
        String[] parts = line.trim().split("\\s+");
        if (parts.length >= 3) {
            loadStr = parts[0] + " " + parts[1] + " " + parts[2];
        } else {
            loadStr = parts[0];
        }
    }

    private int readCpuFreqMhz() {
        String s = readFirstLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq");
        if (s == null) return 0;
        try {
            return Math.round(Long.parseLong(s.trim()) / 1000f);
        } catch (Exception e) {
            return 0;
        }
    }

    private String readKernelShort() {
        String s = readFirstLine("/proc/version");
        if (s != null && s.startsWith("Linux version ")) {
            String rest = s.substring("Linux version ".length());
            int sp = rest.indexOf(' ');
            if (sp > 0) rest = rest.substring(0, sp);
            int dash = rest.indexOf("-g");
            if (dash > 0) rest = rest.substring(0, dash);
            return rest;
        }
        String prop = System.getProperty("os.version");
        if (prop != null && !prop.isEmpty()) {
            int dash = prop.indexOf("-g");
            return dash > 0 ? prop.substring(0, dash) : prop;
        }
        return "linux 5.10";
    }

    private String readLocalIp(Context ctx) {
        // 1. ConnectivityManager + LinkProperties (works cleanly offline without INTERNET permission)
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network active = cm.getActiveNetwork();
                if (active != null) {
                    LinkProperties lp = cm.getLinkProperties(active);
                    if (lp != null) {
                        for (LinkAddress la : lp.getLinkAddresses()) {
                            InetAddress addr = la.getAddress();
                            if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                                return addr.getHostAddress();
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        // 2. WifiManager IP fallback (needs only ACCESS_WIFI_STATE)
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                WifiInfo wi = wm.getConnectionInfo();
                if (wi != null) {
                    int ipInt = wi.getIpAddress();
                    if (ipInt != 0) {
                        return (ipInt & 0xFF) + "." + ((ipInt >> 8) & 0xFF) + "."
                                + ((ipInt >> 16) & 0xFF) + "." + ((ipInt >> 24) & 0xFF);
                    }
                }
            }
        } catch (Exception ignored) {}
        // 3. Interface fallback
        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            if (nics == null) return "offline";
            for (NetworkInterface nic : Collections.list(nics)) {
                if (!nic.isUp() || nic.isLoopback()) continue;
                for (InetAddress addr : Collections.list(nic.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return "offline";
    }

    private void sampleBluetooth() {
        btConnected = false;
        btDevice = "";
        try {
            BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
            if (ba == null || !ba.isEnabled()) return;
            int a2dpState = ba.getProfileConnectionState(BluetoothProfile.A2DP);
            btConnected = (a2dpState == BluetoothProfile.STATE_CONNECTED);
            if (btConnected) {
                // Which paired device it is isn't told: take the first one that plays sound
                btDevice = "audio";
                Set<BluetoothDevice> bonded = ba.getBondedDevices();
                if (bonded == null) return;
                for (BluetoothDevice d : bonded) {
                    BluetoothClass k = d.getBluetoothClass();
                    String name = d.getName();
                    if (k == null || k.getMajorDeviceClass() != BluetoothClass.Device.Major.AUDIO_VIDEO
                            || name == null) continue;
                    name = name.toLowerCase(Locale.ROOT).replace("[av] ", "").trim();
                    if (name.isEmpty()) continue;
                    btDevice = name.length() > 14 ? name.substring(0, 14).trim() : name;
                    return;
                }
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {}
    }

    private static String readFirstLine(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            return br.readLine();
        } catch (Exception e) {
            return null;
        }
    }

    private static String readProp(String key) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Object val = c.getMethod("get", String.class, String.class).invoke(null, key, "");
            return val != null ? val.toString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    public static String fmtUptime(long sec) {
        long d = sec / 86400;
        long h = (sec % 86400) / 3600;
        long m = (sec % 3600) / 60;
        if (d > 0) return d + "d " + h + "h " + m + "m";
        if (h > 0) return h + "h " + m + "m";
        return m + "m";
    }

    public static String fmtBytes(long b) {
        if (b >= 1073741824L) {
            return String.format(Locale.US, "%.1fG", b / 1073741824.0);
        }
        return Math.round(b / 1048576.0) + "M";
    }
}
