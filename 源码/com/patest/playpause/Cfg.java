package com.patest.playpause;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 配置读写。主图标和设置页共用同一个 SharedPreferences，改完立即生效。
 */
public class Cfg {

    public static final String SP = "combo_cfg";

    /** 模式：仅单击 */
    public static final String MODE_SINGLE = "single";
    /** 模式：单击 + 双击 */
    public static final String MODE_DUAL = "dual";

    private static final String K_MODE = "mode";
    private static final String K_CH1 = "ch1";
    private static final String K_CH2 = "ch2";
    private static final String K_CH1_PKG = "ch1pkg";
    private static final String K_CH2_PKG = "ch2pkg";
    /** 见过的媒体会话包名（最近在前），用于设置页只列真正的播放器 */
    private static final String K_SEEN = "seenApps";
    private static final int SEEN_MAX = 24;

    public static String getMode(SharedPreferences sp) {
        return sp.getString(K_MODE, MODE_SINGLE);
    }

    public static boolean isDual(SharedPreferences sp) {
        return MODE_DUAL.equals(getMode(sp));
    }

    public static int getSingleChannel(SharedPreferences sp) {
        return sp.getInt(K_CH1, Act.CH_SESSION);
    }

    public static int getDoubleChannel(SharedPreferences sp) {
        return sp.getInt(K_CH2, Act.CH_POWERAMP);
    }

    public static void setMode(SharedPreferences sp, String mode) {
        sp.edit().putString(K_MODE, mode).apply();
    }

    public static void setSingleChannel(SharedPreferences sp, int ch) {
        sp.edit().putInt(K_CH1, ch).apply();
    }

    public static void setDoubleChannel(SharedPreferences sp, int ch) {
        sp.edit().putInt(K_CH2, ch).apply();
    }

    /** 指定应用通道的目标包名 */
    public static String getSinglePkg(SharedPreferences sp) {
        return sp.getString(K_CH1_PKG, "");
    }

    public static String getDoublePkg(SharedPreferences sp) {
        return sp.getString(K_CH2_PKG, "");
    }

    public static void setSinglePkg(SharedPreferences sp, String pkg) {
        sp.edit().putString(K_CH1_PKG, pkg == null ? "" : pkg).apply();
    }

    public static void setDoublePkg(SharedPreferences sp, String pkg) {
        sp.edit().putString(K_CH2_PKG, pkg == null ? "" : pkg).apply();
    }

    // ===================== 见过的播放器 =====================

    public static java.util.List<String> seenApps(SharedPreferences sp) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        try {
            String raw = sp.getString(K_SEEN, "");
            if (raw == null || raw.length() == 0) return out;
            for (String p : raw.split("\\|")) {
                if (p != null && p.length() > 0 && !out.contains(p)) out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 把新出现的会话包名插到最前，最多留 24 个；没变化就不写盘 */
    public static void rememberApps(SharedPreferences sp, java.util.Collection<String> pkgs) {
        if (pkgs == null || pkgs.isEmpty()) return;
        try {
            java.util.List<String> cur = seenApps(sp);
            boolean changed = false;
            for (String p : pkgs) {
                if (p == null || p.length() == 0 || cur.contains(p)) continue;
                cur.add(0, p);
                changed = true;
            }
            while (cur.size() > SEEN_MAX) cur.remove(cur.size() - 1);
            if (!changed) return;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < cur.size(); i++) {
                if (i > 0) sb.append('|');
                sb.append(cur.get(i));
            }
            sp.edit().putString(K_SEEN, sb.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    // ===================== 手势日志（诊断用） =====================

    private static final String K_LOG = "gestureLog";
    private static final String K_GEST_ON = "gestureOn";
    /** 最多保留最近 40 行 */
    private static final int LOG_MAX_LINES = 40;
    private static final java.text.SimpleDateFormat FMT =
            new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US);

    /** 手势记录开关，默认开启（关了就不写，已有内容保留） */
    public static boolean gestureEnabled(Context ctx) {
        try {
            return ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
                    .getBoolean(K_GEST_ON, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setGestureEnabled(Context ctx, boolean on) {
        try {
            ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
                    .edit().putBoolean(K_GEST_ON, on).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 记录一次手势事件，最多保留最近 40 行，设置页里可滚动查看 */
    public static void log(Context ctx, String msg) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE);
            if (!sp.getBoolean(K_GEST_ON, true)) return;
            String old = sp.getString(K_LOG, "");
            String line = FMT.format(new java.util.Date()) + "  " + msg;
            String all = (old == null || old.length() == 0) ? line : old + "\n" + line;
            String[] lines = all.split("\n");
            if (lines.length > LOG_MAX_LINES) {
                StringBuilder sb = new StringBuilder();
                for (int i = lines.length - LOG_MAX_LINES; i < lines.length; i++) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(lines[i]);
                }
                all = sb.toString();
            }
            sp.edit().putString(K_LOG, all).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String getLog(Context ctx) {
        try {
            String s = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
                    .getString(K_LOG, "");
            return (s == null) ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    public static void clearLog(Context ctx) {
        try {
            ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
                    .edit().remove(K_LOG).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String channelName(int ch) {
        switch (ch) {
            case Act.CH_SESSION: return "通用";
            case Act.CH_MEDIAKEY: return "媒体键";
            case Act.CH_POWERAMP: return "Poweramp";
            case Act.CH_APP: return "指定应用";
            default: return "未知";
        }
    }

    /** 带目标应用的通道名，日志和「当前」栏用这个，能一眼看出是哪个 APP */
    public static String channelName(Context ctx, int ch, String pkg) {
        if (ch != Act.CH_APP) return channelName(ch);
        String label = appLabel(ctx, pkg);
        return (label.length() == 0) ? "指定应用(未选择)" : "指定应用(" + label + ")";
    }

    public static String appLabel(Context ctx, String pkg) {
        if (pkg == null || pkg.length() == 0) return "";
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return (l == null) ? pkg : l.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
