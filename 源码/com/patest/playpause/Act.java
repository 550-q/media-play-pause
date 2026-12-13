package com.patest.playpause;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;

import java.util.List;

/**
 * 三条通道的唯一实现，主图标和设置页都调这里，保证行为一致。
 *
 * CH_SESSION  通用：读活跃媒体会话，正在播的暂停，否则播最近活跃的；拿不到就退回媒体键
 * CH_MEDIAKEY 媒体键：发标准 KEYCODE_MEDIA_PLAY_PAUSE（系统全局，会被车机 MCU 掐）
 * CH_POWERAMP Poweramp：发 API_COMMAND + cmd=1
 * CH_APP      指定应用：在活跃会话里按包名找到那个播放器，用 MediaController 控制
 *             （走应用内 binder，不经过 MCU，也不受全局焦点影响）
 */
public class Act {

    public static final int CH_SESSION = 0;
    public static final int CH_MEDIAKEY = 1;
    public static final int CH_POWERAMP = 2;
    public static final int CH_APP = 3;

    /** 执行一条动作，返回结果描述（设置页测试按钮用来显示，主图标忽略） */
    public static String run(Context ctx, int ch) {
        return run(ctx, ch, null);
    }

    public static String run(Context ctx, int ch, String pkg) {
        switch (ch) {
            case CH_SESSION:
                return session(ctx);
            case CH_POWERAMP:
                poweramp(ctx);
                return "已发送 Poweramp cmd=1";
            case CH_APP:
                return appChannel(ctx, pkg);
            case CH_MEDIAKEY:
            default:
                mediaKey(ctx);
                return "已发送媒体键";
        }
    }

    // ===================== 会话读取 =====================

    /** 取活跃会话；没有权限或出错返回 null（鉴权失败要能区分出来） */
    public static List<MediaController> sessionsOrNull(Context ctx) {
        MediaSessionManager msm =
                (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (msm == null) return null;
        ComponentName cn = new ComponentName(ctx.getPackageName(),
                ctx.getPackageName() + ".NL");
        try {
            return msm.getActiveSessions(cn);
        } catch (Throwable t) {
            return null;
        }
    }

    // ===================== 通用：媒体会话 =====================

    static String session(Context ctx) {
        MediaSessionManager msm =
                (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (msm == null) {
            mediaKey(ctx);
            return "无会话服务，已退回媒体键";
        }

        ComponentName cn = new ComponentName(ctx.getPackageName(),
                ctx.getPackageName() + ".NL");

        List<MediaController> list;
        try {
            list = msm.getActiveSessions(cn);
        } catch (SecurityException se) {
            mediaKey(ctx);
            return "通知使用权未生效，已退回媒体键";
        } catch (Throwable t) {
            mediaKey(ctx);
            return "取会话失败，已退回媒体键";
        }

        // 顺手把见过的播放器记下来，设置页选应用时就能少列一堆无关 APP
        try {
            java.util.List<String> pk = new java.util.ArrayList<String>();
            for (int i = 0; i < list.size(); i++) {
                MediaController mc = list.get(i);
                if (mc != null && mc.getPackageName() != null) pk.add(mc.getPackageName());
            }
            Cfg.rememberApps(ctx.getSharedPreferences(Cfg.SP, Context.MODE_PRIVATE), pk);
        } catch (Throwable ignored) {
        }

        MediaController playing = null;
        MediaController recent = null;
        long recentTime = -1L;

        if (list != null) {
            for (int i = 0; i < list.size(); i++) {
                MediaController mc = list.get(i);
                if (mc == null) continue;
                PlaybackState ps = mc.getPlaybackState();
                int st = (ps == null) ? PlaybackState.STATE_NONE : ps.getState();
                if (st == PlaybackState.STATE_PLAYING) {
                    playing = mc;
                } else {
                    long t = (ps == null) ? 0L : ps.getLastPositionUpdateTime();
                    if (recent == null || t >= recentTime) {
                        recentTime = t;
                        recent = mc;
                    }
                }
            }
        }

        MediaController target = (playing != null) ? playing : recent;
        if (target == null) {
            mediaKey(ctx);
            return "没有活跃会话（" + ((list == null) ? 0 : list.size()) + " 个），已退回媒体键";
        }

        MediaController.TransportControls tc = target.getTransportControls();
        if (tc == null) {
            mediaKey(ctx);
            return "会话不可控，已退回媒体键";
        }

        String pkg = (target.getPackageName() == null) ? "?" : target.getPackageName();
        try {
            if (playing != null) {
                tc.pause();
                return "已暂停 " + pkg;
            } else {
                tc.play();
                return "已播放 " + pkg;
            }
        } catch (Throwable t) {
            mediaKey(ctx);
            return "会话命令失败，已退回媒体键";
        }
    }

    // ===================== 媒体键 =====================

    static void mediaKey(Context ctx) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
        } catch (Throwable ignored) {
        }
    }

    // ===================== 指定应用 =====================

    /**
     * 只控制指定的那个播放器：在活跃会话里按包名匹配，用 MediaController 发指令。
     * 会话没声明 PLAY_PAUSE 能力时，把媒体键直接塞给这个会话（KeyMapper 同款兜底）。
     */
    static String appChannel(Context ctx, String pkg) {
        if (pkg == null || pkg.length() == 0) return "失败：还没选择目标应用";

        List<MediaController> list = sessionsOrNull(ctx);
        if (list == null) return "失败：取不到媒体会话（检查通知使用权是否被取消）";

        MediaController target = null;
        for (int i = 0; i < list.size(); i++) {
            MediaController mc = list.get(i);
            if (mc != null && pkg.equals(mc.getPackageName())) {
                target = mc;
                break;
            }
        }
        if (target == null) {
            return "失败：该应用没有活动会话（先打开它播一次再试）";
        }

        PlaybackState ps = target.getPlaybackState();
        int st = (ps == null) ? PlaybackState.STATE_NONE : ps.getState();
        long actions = (ps == null) ? 0L : ps.getActions();
        MediaController.TransportControls tc = target.getTransportControls();

        if (tc != null && (actions & PlaybackState.ACTION_PLAY_PAUSE) != 0L) {
            try {
                if (st == PlaybackState.STATE_PLAYING) {
                    tc.pause();
                    return "已暂停 " + pkg;
                } else {
                    tc.play();
                    return "已播放 " + pkg;
                }
            } catch (Throwable ignored) {
                // 落到下面的兜底
            }
        }

        try {
            long now = SystemClock.uptimeMillis();
            target.dispatchMediaButtonEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
            target.dispatchMediaButtonEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
            return "已向该会话发送媒体键 " + pkg;
        } catch (Throwable t) {
            return "失败：" + t.getClass().getSimpleName();
        }
    }

    // ===================== Poweramp =====================

    static void poweramp(Context ctx) {
        try {
            Intent i = new Intent("com.maxmpz.audioplayer.API_COMMAND");
            i.setClassName("com.maxmpz.audioplayer",
                    "com.maxmpz.audioplayer.player.PowerampAPIReceiver");
            i.putExtra("cmd", 1); // 1 = 切换播放暂停
            ctx.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    // ===================== 授权 =====================

    /** 系统「通知使用权」列表里是否有本应用 */
    public static boolean hasSessionPerm(Context ctx) {
        try {
            String s = Settings.Secure.getString(ctx.getContentResolver(),
                    "enabled_notification_listeners");
            return s != null && s.contains(ctx.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 跳到本应用的详情/权限页（缺「桌面快捷方式」这类权限时用） */
    public static void openAppPermissions(Context ctx) {
        try {
            Intent i = new Intent("android.settings.APPLICATION_DETAILS_SETTINGS");
            i.setData(android.net.Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent("android.settings.MANAGE_APPLICATIONS_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /** 跳到「通知使用权」列表 */
    public static void openListenerSettings(Context ctx) {
        try {
            Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }
}
