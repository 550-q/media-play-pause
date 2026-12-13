package com.patest.playpause;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 使用说明（有界面）。
 *
 * 设置页右上角的「?」和首启横幅里的「查看完整使用说明」都跳到这里。
 * 内容分章节：手势、四条通道、通知使用权、选择器、测试、桌面入口、记录与日志、失败提示、FAQ。
 */
public class Help extends Activity {

    private static java.lang.ref.WeakReference<Help> INSTANCE;

    public static void dismissIfAlive() {
        try {
            Help h = (INSTANCE == null) ? null : INSTANCE.get();
            if (h != null && !h.isFinishing()) h.finish();
        } catch (Throwable ignored) {
        }
    }

    private LinearLayout root;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#111417"));

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, dp(28));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addTitle("媒体播停 · 使用说明");
        addNote("点桌面「媒体播停」图标即可播停，不需要打开界面；下面所有设置都在设置页里。");

        addSection("一、手势规则");
        addBullet("仅单击（最快）：点 1 下 = 单击通道；连点 2 下以上不动作；连点 7 下打开设置页");
        addBullet("单击 + 双击：点 1 下 = 单击通道（延后约 400ms 执行，等你看是否双击）；点 2 下 = 双击通道；3~6 下静默；7 下打开设置页");
        addBullet("连击间隔超过 0.5 秒就重新计数，所以中途停顿会当成新的一次点击");
        addBullet("首次安装后第一次点图标、以及每次升级后第一次点图标，都只打开设置页、不执行播停（只发生一次）");

        addSection("二、四条通道（单击、双击可以各选一条）");
        addBullet("通用：读系统活跃媒体会话，正在播的暂停、否则播最近活跃那路；拿不到会话会退回媒体键。汽水、网易云、车机自带播放器都能控。需要通知使用权");
        addBullet("媒体键：只发标准 KEYCODE_MEDIA_PLAY_PAUSE，不需要权限；但部分车机把媒体键截在 MCU 层，会出现“发了没反应”");
        addBullet("Poweramp：发 com.maxmpz.audioplayer.API_COMMAND、cmd=1，专供 Poweramp，绕开 MCU");
        addBullet("指定应用：只控制你选的那一个播放器，在活跃会话里按包名匹配后用 MediaController 发指令；走应用内 binder，不经过 MCU。需要通知使用权，且该应用当前要有活跃会话");

        addSection("三、通知使用权");
        addBullet("「通用」和「指定应用」都要用；授权状态在设置页实时显示（已授权 ✓ / 未授权）");
        addBullet("点「去开启通知使用权」直接跳系统列表，勾选「媒体播停」即可；覆盖安装不会丢授权，不用重开");
        addBullet("取消授权后这两条通道会报“取不到媒体会话”，媒体键和 Poweramp 不受影响");

        addSection("四、选择指定应用时的列表");
        addBullet("默认只列真正的播放器：正在播放的、历史用过的、声明了 MediaBrowserService 的；正在播放的标绿");
        addBullet("搜索框支持应用名、包名片段，或直接输首字母（如 q 列出所有 Q 开头）");
        addBullet("右侧首字母索引 A–Z / #，点字母直接跳到该组；中文按拼音首字母分组");
        addBullet("左下角「显示全部应用」可切到全量列表兜底，再点一次变回「只看播放器」");

        addSection("五、测试按钮");
        addBullet("「测通用 / 测媒体键 / 测 Poweramp」当场执行一次并显示结果（如“已暂停 com.qingmusic.changqing”），用来现场判断哪条通道在你这台机器上有效");
        addBullet("测试结果同时会记进「最近手势记录」和诊断日志，方便事后核对");

        addSection("六、桌面入口");
        addBullet("「添加「媒体播停设置」桌面快捷方式」走系统固定快捷方式；能否成功取决于桌面是否支持，小米/澎湃等系统还可能要求「桌面快捷方式」权限");
        addBullet("按钮下面那行状态会显示权限是否正常、桌面是否支持；缺权限时点按钮会先跳到本应用权限页");
        addBullet("无论如何，连点 7 下主图标始终可以进入设置页，这是兜底入口");

        addSection("七、记录与日志");
        addBullet("最近手势记录：默认开启、最多 40 行、展开自动跳到最新一条；可关闭、可清空");
        addBullet("诊断日志：默认关闭；开启后写应用私有目录 diag.log，跨重启保留，超过 300KB 只留末尾；设置页可查看末尾、刷新、分享纯文本、清空");

        addSection("八、失败提示");
        addBullet("只有执行失败才弹：屏幕上方红边横幅，写明原因（未选应用 / 取不到会话 / 该应用没有活动会话等）");
        addBullet("点横幅任意位置立即关闭，不点约 5 秒自动消失；成功时不打扰");
        addBullet("失败时不会自动帮你打开目标应用，避免“点播停却打开了应用”");

        addSection("九、常见问题");
        addBullet("点了图标没反应：先看手势记录里有没有「第 N 击」。没有说明点击没进到应用（图标可能是指向别处的快捷方式）；有「第 N 击」但没有执行结果，说明通道执行失败，看诊断日志");
        addBullet("提示「该应用没有活动会话」：先去把那个应用播一次，让它发布媒体会话，再回来点");
        addBullet("媒体键无效：这是车机 MCU 拦截，改用「通用」「指定应用」或「Poweramp」");
        addBullet("按 HOME 回桌面后点图标弹设置页：2.4 起已修（设置页独立任务 + 主图标启动时关掉残留设置页）");
        addBullet("出现“多切了一次”：同一次点击被桌面重复投递，代码里有 120ms 去重；仍复现请开诊断日志抓一次");

        addFoot("版本 " + versionName() + " · 包名 " + getPackageName());

        setContentView(scroll);
        INSTANCE = new java.lang.ref.WeakReference<Help>(this);
    }

    @Override
    protected void onDestroy() {
        if (INSTANCE != null && INSTANCE.get() == this) INSTANCE = null;
        super.onDestroy();
    }

    // ===================== 排版 =====================

    private void addTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        tv.setTextColor(Color.parseColor("#FF8A3D"));
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(8));
        root.addView(tv);
    }

    private void addNote(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(Color.parseColor("#9AA4B0"));
        tv.setPadding(0, 0, 0, dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1B2027"));
        bg.setCornerRadius(dp(8));
        tv.setBackground(bg);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(4));
        root.addView(tv, lp);
    }

    private void addSection(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tv.setTextColor(Color.parseColor("#FFFFFF"));
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(18), 0, dp(4));
        root.addView(tv);
    }

    private void addBullet(String text) {
        TextView tv = new TextView(this);
        tv.setText("· " + text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(Color.parseColor("#C8D2DC"));
        tv.setLineSpacing(dp(4), 1f);
        tv.setPadding(dp(4), dp(3), dp(4), dp(3));
        root.addView(tv);
    }

    private void addFoot(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(Color.parseColor("#6B7683"));
        tv.setPadding(0, dp(20), 0, 0);
        root.addView(tv);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }
}
