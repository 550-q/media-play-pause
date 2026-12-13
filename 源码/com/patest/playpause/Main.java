package com.patest.playpause;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * 媒体播停 · 主图标（无界面）
 *
 * 注意两点历史坑：
 * 1) 用 Theme.NoDisplay 且没有窗口，必须在 onCreate 里立刻 finish()，否则系统抛
 *    IllegalStateException（did not call finish() prior to onResume()），表现为点图标无反应。
 * 2) 设置页如果和主图标同任务，按 HOME 后它只是退到后台，再点主图标会被顶到前台，
 *    看起来像"点图标进了设置"。现在设置页独立 taskAffinity，并且主图标启动时会把残留的设置页关掉。
 *
 * 手势规则（同一次连击串内）：
 *   仅单击模式：1 击 = 单击通道；2 击以上不再动作；7 击 = 打开设置
 *   双模模式  ：1 击 = 单击通道；2 击 = 双击通道；3~6 击不再动作；7 击 = 打开设置
 */
public class Main extends Activity {

    /** 首次安装("install")/升级后首启("update")时传给设置页，用来显示一次性说明 */
    static final String EXTRA_ONBOARD = "onboard";

    private static final String K_ONBOARDED = "onboarded";
    private static final String K_LAST_VC = "lastVc";

    static final long GAP_MS = 500L;
    static final long T_SINGLE_ONLY = 250L;
    static final long T_SINGLE_DUAL = 400L;
    static final long T_DOUBLE_CONFIRM = 200L;
    static final int NEED_CLICKS = 7;
    /** 小于这个间隔的两次启动当同一次点击的重复投递，直接忽略 */
    static final long DUPLICATE_MS = 120L;

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static Runnable pending;
    private static int burst = 0;
    private static long lastTap = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleTap("onCreate");
        finishQuiet();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleTap("onNewIntent");
        finishQuiet();
    }

    private void handleTap(String from) {
        final Context ctx = getApplicationContext();
        long now = SystemClock.elapsedRealtime();
        long gap = (lastTap > 0L) ? (now - lastTap) : -1L;

        Intent it = getIntent();
        String comp = (it != null && it.getComponent() != null)
                ? it.getComponent().flattenToShortString() : "?";
        int flags = (it != null) ? it.getFlags() : 0;
        Logg.w(ctx, "Main(" + from + ") comp=" + comp + " flags=0x" + Integer.toHexString(flags)
                + " task=" + getTaskId() + " gap=" + (gap < 0 ? "-" : gap + "ms")
                + " burst=" + burst);

        // 同一次点击被投递两次时忽略第二次
        if (gap >= 0 && gap < DUPLICATE_MS) {
            Logg.w(ctx, "  → 判定为重复投递，忽略");
            return;
        }

        // 首次安装 / 升级后第一次运行：这一次只打开设置页，不执行播停
        SharedPreferences onboardSp = getSharedPreferences(Cfg.SP, MODE_PRIVATE);
        int curVc = versionCode(ctx);
        int lastVc = onboardSp.getInt(K_LAST_VC, 0);
        // 老用户（配置里已有 mode）不算首次安装，只享受"升级首启打开设置"
        boolean firstEver = !onboardSp.getBoolean(K_ONBOARDED, false)
                && !onboardSp.contains("mode");
        if (firstEver || curVc != lastVc) {
            onboardSp.edit()
                    .putBoolean(K_ONBOARDED, true)
                    .putInt(K_LAST_VC, curVc)
                    .apply();
            String kind = firstEver ? "install" : "update";
            Logg.w(ctx, "  → " + (firstEver ? "首次安装" : "升级后首次运行(vc=" + curVc + ")")
                    + "，打开设置页");
            Cfg.log(ctx, (firstEver ? "首次使用" : "升级首启") + " → 打开设置");
            reset();
            openSettings(ctx, kind);
            return;
        }

        // 把可能残留在后台的设置页/说明页关掉，避免它们被顶到前台
        Settings.dismissIfAlive();
        Help.dismissIfAlive();

        if (gap >= 0 && gap <= GAP_MS) {
            burst++;
        } else {
            burst = 1;
        }
        lastTap = now;

        cancelPending();

        final SharedPreferences sp = getSharedPreferences(Cfg.SP, MODE_PRIVATE);
        Cfg.log(ctx, "第 " + burst + " 击");

        if (burst >= NEED_CLICKS) {
            Logg.w(ctx, "  → 7 击：打开设置");
            Cfg.log(ctx, "→ 打开设置");
            reset();
            openSettings(ctx);
            return;
        }

        final boolean dual = Cfg.isDual(sp);

        if (burst >= 3) {
            Logg.w(ctx, "  → 第 " + burst + " 击，静默");
            return;
        }

        if (burst == 1) {
            final int ch = Cfg.getSingleChannel(sp);
            long delay = dual ? T_SINGLE_DUAL : T_SINGLE_ONLY;
            Logg.w(ctx, "  → 计划单击 mode=" + (dual ? "dual" : "single")
                    + " ch=" + Cfg.channelName(ctx, ch, pkgOf(sp, ch, false))
                    + " delay=" + delay + "ms");
            schedule(new Runnable() {
                @Override
                public void run() {
                    fire(ctx, "单击", ch);
                }
            }, delay);
            return;
        }

        // burst == 2
        if (dual) {
            final int ch = Cfg.getDoubleChannel(sp);
            Logg.w(ctx, "  → 计划双击 ch=" + Cfg.channelName(ctx, ch, pkgOf(sp, ch, true))
                    + " 确认 " + T_DOUBLE_CONFIRM + "ms");
            schedule(new Runnable() {
                @Override
                public void run() {
                    fire(ctx, "双击", ch);
                }
            }, T_DOUBLE_CONFIRM);
        } else {
            Logg.w(ctx, "  → 第 2 击，仅单击模式不动作");
        }
    }

    private void schedule(Runnable r, long delay) {
        pending = r;
        H.postDelayed(r, delay);
    }

    private void fire(Context ctx, String how, int ch) {
        pending = null;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(Cfg.SP, MODE_PRIVATE);
            String pkg = pkgOf(sp, ch, "双击".equals(how));
            String name = Cfg.channelName(ctx, ch, pkg);
            String result = Act.run(ctx, ch, pkg);
            Cfg.log(ctx, how + "·" + name + "：" + result);
            Logg.w(ctx, "  ✅ 执行 " + how + " ch=" + name + " → " + result);
            if (result.startsWith("失败")) {
                showTip(ctx, how, result);
            }
        } catch (Throwable t) {
            Logg.e(ctx, "  ❌ 执行失败 " + how, t);
        }
        finishQuiet();
    }

    /** 失败时弹半透明提示；系统拦掉后台弹窗时退回 Toast */
    private void showTip(Context ctx, String how, String msg) {
        try {
            Intent i = new Intent(ctx, Tip.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            i.putExtra(Tip.EXTRA_TITLE, "媒体播停失败 · " + how);
            i.putExtra(Tip.EXTRA_MSG, msg);
            ctx.startActivity(i);
            Logg.w(ctx, "  → 已弹出失败提示");
        } catch (Throwable t) {
            Logg.e(ctx, "  → 弹提示失败，改发 Toast", t);
            try {
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
            }
        }
    }

    private static int versionCode(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 指定应用通道要带上目标包名 */
    private static String pkgOf(SharedPreferences sp, int ch, boolean dbl) {
        if (ch != Act.CH_APP) return null;
        return dbl ? Cfg.getDoublePkg(sp) : Cfg.getSinglePkg(sp);
    }

    private void cancelPending() {
        if (pending != null) {
            H.removeCallbacks(pending);
            pending = null;
        }
    }

    private static void reset() {
        burst = 0;
        lastTap = 0L;
    }

    private void finishQuiet() {
        try {
            finish();
            overridePendingTransition(0, 0);
        } catch (Throwable ignored) {
        }
    }

    private void openSettings(Context ctx) {
        openSettings(ctx, null);
    }

    private void openSettings(Context ctx, String onboard) {
        try {
            Intent i = new Intent(ctx, Settings.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (onboard != null) i.putExtra(EXTRA_ONBOARD, onboard);
            ctx.startActivity(i);
        } catch (Throwable t) {
            Logg.e(ctx, "打开设置失败", t);
        }
    }

    @Override
    protected void onDestroy() {
        // 故意不取消 pending：Activity 已销毁，待执行的动作仍要靠静态 Handler 跑完
        super.onDestroy();
    }
}
