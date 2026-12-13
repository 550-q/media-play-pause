package com.patest.playpause;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.media.session.MediaController;
import android.media.session.PlaybackState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 播放器名单。
 *
 * Android 没有"我是播放器"的官方标记，这里用三个信号拼出来：
 * 1) 正在发布会话的包（最准，顺手记进 SharedPreferences 作为历史）
 * 2) 声明了 MediaBrowserService 的包（正经播放器基本都有）
 * 3) 需要兜底时，再退化成全部有启动图标的应用
 *
 * 排序：正在播放 > 最近用过的 > 其余（按名称）。
 */
public class Players {

    public static class Item {
        public final String pkg;
        public final String label;
        public final boolean playing;

        Item(String pkg, String label, boolean playing) {
            this.pkg = pkg;
            this.label = label;
            this.playing = playing;
        }
    }

    /** @param includeAll true 时连普通应用一起列出来 */
    public static List<Item> list(Context ctx, boolean includeAll) {
        PackageManager pm = ctx.getPackageManager();
        SharedPreferences sp = ctx.getSharedPreferences(Cfg.SP, Context.MODE_PRIVATE);

        LinkedHashSet<String> playing = new LinkedHashSet<String>();
        LinkedHashSet<String> sessionsPkgs = new LinkedHashSet<String>();

        List<MediaController> sessions = Act.sessionsOrNull(ctx);
        if (sessions != null) {
            for (int i = 0; i < sessions.size(); i++) {
                MediaController mc = sessions.get(i);
                if (mc == null || mc.getPackageName() == null) continue;
                String p = mc.getPackageName();
                sessionsPkgs.add(p);
                PlaybackState ps = mc.getPlaybackState();
                if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) playing.add(p);
            }
        }
        // 记历史：下次就算它没在播、会话也销毁了，仍然在名单里
        Cfg.rememberApps(sp, sessionsPkgs);

        LinkedHashSet<String> ordered = new LinkedHashSet<String>();
        ordered.addAll(playing);
        ordered.addAll(Cfg.seenApps(sp));
        for (String p : mediaBrowserPkgs(pm)) ordered.add(p);
        if (includeAll) {
            for (String p : launcherPkgs(pm)) ordered.add(p);
        }

        List<Item> out = new ArrayList<Item>();
        String self = ctx.getPackageName();
        for (String p : ordered) {
            if (p == null || p.length() == 0 || p.equals(self)) continue;
            if (!installed(pm, p)) continue;
            out.add(new Item(p, labelOf(pm, p), playing.contains(p)));
        }
        return out;
    }

    public static Drawable icon(Context ctx, String pkg) {
        try {
            return ctx.getPackageManager().getApplicationIcon(pkg);
        } catch (Throwable t) {
            return null;
        }
    }

    // ===================== 信号 =====================

    private static boolean installed(PackageManager pm, String pkg) {
        try {
            pm.getApplicationInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String labelOf(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return (l == null) ? pkg : l.toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    /** 声明了 MediaBrowserService 的应用，基本就是音乐/播客类 */
    private static Collection<String> mediaBrowserPkgs(PackageManager pm) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        try {
            Intent i = new Intent("android.media.browse.MediaBrowserService");
            List<ResolveInfo> rs = pm.queryIntentServices(i, 0);
            if (rs != null) {
                for (int k = 0; k < rs.size(); k++) {
                    ResolveInfo ri = rs.get(k);
                    if (ri != null && ri.serviceInfo != null
                            && ri.serviceInfo.packageName != null) {
                        out.add(ri.serviceInfo.packageName);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** 有桌面图标的应用，作为"显示全部"时的兜底名单 */
    private static Collection<String> launcherPkgs(PackageManager pm) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> rs = pm.queryIntentActivities(i, 0);
            if (rs != null) {
                for (int k = 0; k < rs.size(); k++) {
                    ResolveInfo ri = rs.get(k);
                    if (ri != null && ri.activityInfo != null
                            && ri.activityInfo.packageName != null) {
                        out.add(ri.activityInfo.packageName);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }
}
