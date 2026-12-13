package com.patest.playpause;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 媒体播停设置（有界面）
 *
 * 模式：仅单击 / 单击+双击；两处通道：通用 / 媒体键 / Poweramp；
 * 通知使用权状态与跳转；三条通道测试；桌面快捷方式；
 * 手势记录（开关 + 40 行 + 可滚动）与诊断日志（开关 + 文件），两块均默认折叠。
 *
 * 几个历史坑：
 * 1) 控件 id 必须全局唯一。早先三个 RadioGroup 的按钮都用 1/2/3，
 *    横竖屏重建时 Activity 按 id 恢复视图状态会串组，把错误值写回配置，
 *    表现就是"转屏后被切回默认"。现在每个控件唯一 id，且关闭自动保存/恢复。
 * 2) 内层 ScrollView 套在外层 ScrollView 里会被外层抢走手势，
 *    必须用 requestDisallowInterceptTouchEvent 把滑动留给内层。
 */
public class Settings extends Activity {

    /** 当前活着的设置页实例，供主图标启动时把它关掉（防止 HOME 后残留在后台被顶到前台） */
    private static java.lang.ref.WeakReference<Settings> INSTANCE;

    public static void dismissIfAlive() {
        try {
            Settings s = (INSTANCE == null) ? null : INSTANCE.get();
            if (s != null && !s.isFinishing()) s.finish();
        } catch (Throwable ignored) {
        }
    }

    // 唯一控件 id（避免跨组串状态）
    private static final int ID_MODE_GROUP = 0x1000;
    private static final int ID_MODE_SINGLE = 0x1001;
    private static final int ID_MODE_DUAL = 0x1002;

    private static final int ID_CH1_GROUP = 0x2000;
    private static final int ID_CH1_SESSION = 0x2001;
    private static final int ID_CH1_MEDIAKEY = 0x2002;
    private static final int ID_CH1_POWERAMP = 0x2003;
    private static final int ID_CH1_APP = 0x2004;
    private static final int ID_CH1_PICK = 0x2005;

    private static final int ID_CH2_GROUP = 0x3000;
    private static final int ID_CH2_SESSION = 0x3001;
    private static final int ID_CH2_MEDIAKEY = 0x3002;
    private static final int ID_CH2_POWERAMP = 0x3003;
    private static final int ID_CH2_APP = 0x3004;
    private static final int ID_CH2_PICK = 0x3005;

    private static final int ID_DIAG_SWITCH = 0x4000;
    private static final int ID_DIAG_INFO = 0x4001;
    private static final int ID_DIAG_TEXT = 0x4002;

    private static final int ID_GEST_SWITCH = 0x5000;
    private static final int ID_GEST_SCROLL = 0x5001;
    private static final int ID_GEST_TEXT = 0x5002;
    private static final int ID_GEST_INFO = 0x5003;
    private static final int ID_GEST_CLEAR = 0x5004;

    private SharedPreferences sp;
    private boolean loading = false;

    private RadioGroup modeGroup;
    private RadioGroup ch1Group;
    private RadioGroup ch2Group;
    private LinearLayout ch2Block;
    private TextView ch1Pick;
    private TextView ch2Pick;
    private TextView shortcutStatus;
    private LinearLayout onboardBox;
    private TextView permText;
    private TextView summary;
    private TextView gestText;
    private TextView gestInfo;
    private CheckBox gestSwitch;
    private CheckBox logSwitch;
    private TextView diagInfo;
    private TextView diagText;
    private ScrollView gestScroll;
    private ScrollView diagScroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences(Cfg.SP, MODE_PRIVATE);
        buildUi();
        INSTANCE = new java.lang.ref.WeakReference<Settings>(this);
        applyOnboard(getIntent());
        load();
        wire();
    }

    // ===================== 界面 =====================

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#111417"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, dp(28));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 标题行：左边标题，右上角一个圆形「?」打开使用说明
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(0, 0, 0, dp(10));

        TextView title = new TextView(this);
        title.setText("媒体播停 · 设置");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTextColor(Color.parseColor("#FF8A3D"));
        titleRow.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView helpBtn = new TextView(this);
        helpBtn.setText("?");
        helpBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        helpBtn.setTypeface(Typeface.DEFAULT_BOLD);
        helpBtn.setTextColor(Color.parseColor("#FF8A3D"));
        helpBtn.setGravity(Gravity.CENTER);
        GradientDrawable hbg = new GradientDrawable();
        hbg.setShape(GradientDrawable.OVAL);
        hbg.setColor(Color.parseColor("#1B2027"));
        hbg.setStroke(dp(2), Color.parseColor("#FF8A3D"));
        helpBtn.setBackground(hbg);
        helpBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openHelp();
            }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(40), dp(40));
        hlp.setMargins(dp(8), 0, 0, 0);
        titleRow.addView(helpBtn, hlp);

        root.addView(titleRow);

        // 首装/升级首启的一次性说明（横幅，只有带 onboard 附加信息时才显示）
        onboardBox = new LinearLayout(this);
        onboardBox.setOrientation(LinearLayout.VERTICAL);
        onboardBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams oblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oblp.setMargins(0, 0, 0, dp(10));
        onboardBox.setLayoutParams(oblp);
        root.addView(onboardBox);

        // 顶部醒目提示条（原先在页面最底部的小字，移到标题下方并加了样式）
        root.addView(buildHintBar());

        // 模式
        root.addView(section("模式"));
        modeGroup = new RadioGroup(this);
        modeGroup.setId(ID_MODE_GROUP);
        modeGroup.setSaveEnabled(false);
        modeGroup.setOrientation(RadioGroup.HORIZONTAL);
        addRadio(modeGroup, "仅单击（最快）", ID_MODE_SINGLE);
        addRadio(modeGroup, "单击 + 双击", ID_MODE_DUAL);
        root.addView(modeGroup);

        // 单击通道（四项竖排，窄屏也能一行一项）
        root.addView(section("单击通道"));
        ch1Group = new RadioGroup(this);
        ch1Group.setId(ID_CH1_GROUP);
        ch1Group.setSaveEnabled(false);
        ch1Group.setOrientation(RadioGroup.VERTICAL);
        addRadio(ch1Group, "通用（自动找正在播的）", ID_CH1_SESSION);
        addRadio(ch1Group, "媒体键（系统全局）", ID_CH1_MEDIAKEY);
        addRadio(ch1Group, "Poweramp（专用广播）", ID_CH1_POWERAMP);
        addRadio(ch1Group, "指定应用（自选一个播放器）", ID_CH1_APP);
        root.addView(ch1Group);

        ch1Pick = pickRow();
        bindPick(ch1Pick, true);
        root.addView(ch1Pick);

        // 双击通道
        ch2Block = new LinearLayout(this);
        ch2Block.setOrientation(LinearLayout.VERTICAL);
        ch2Block.addView(section("双击通道（仅双模模式生效）"));
        ch2Group = new RadioGroup(this);
        ch2Group.setId(ID_CH2_GROUP);
        ch2Group.setSaveEnabled(false);
        ch2Group.setOrientation(RadioGroup.VERTICAL);
        addRadio(ch2Group, "通用（自动找正在播的）", ID_CH2_SESSION);
        addRadio(ch2Group, "媒体键（系统全局）", ID_CH2_MEDIAKEY);
        addRadio(ch2Group, "Poweramp（专用广播）", ID_CH2_POWERAMP);
        addRadio(ch2Group, "指定应用（自选一个播放器）", ID_CH2_APP);
        ch2Block.addView(ch2Group);

        ch2Pick = pickRow();
        bindPick(ch2Pick, false);
        ch2Block.addView(ch2Pick);
        root.addView(ch2Block);

        // 通知使用权
        root.addView(section("通知使用权（通用通道需要）"));
        permText = text(17, "#FFFFFF");
        root.addView(permText);

        Button goPerm = btn("去开启通知使用权", 17);
        goPerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Act.openListenerSettings(Settings.this);
            }
        });
        root.addView(goPerm, fullWidth());

        // 测试
        root.addView(section("测试（当场验证哪条通道能用）"));
        root.addView(buildTestRow());

        // 当前配置
        summary = text(16, "#9AA4B0");
        summary.setPadding(0, dp(16), 0, dp(4));
        root.addView(summary);

        // 桌面入口
        root.addView(section("桌面入口"));
        root.addView(paragraph("把「媒体播停设置」放到桌面当第二个图标，走系统快捷方式，"
                + "不会影响「媒体播停」主图标的功能。"));

        Button pin = btn("添加「媒体播停设置」桌面快捷方式", 16);
        pin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pinShortcut();
            }
        });
        root.addView(pin, fullWidth());

        shortcutStatus = text(13, "#8C96A2");
        shortcutStatus.setPadding(dp(2), dp(6), 0, dp(4));
        root.addView(shortcutStatus);

        // ---- 最近手势记录（标题常驻，内容可折叠，默认收起）----
        LinearLayout gestHeader = foldHeader("最近手势记录");
        root.addView(gestHeader);

        final LinearLayout gestBody = new LinearLayout(this);
        gestBody.setOrientation(LinearLayout.VERTICAL);
        gestBody.setVisibility(View.GONE);
        root.addView(gestBody);

        gestSwitch = new CheckBox(this);
        gestSwitch.setId(ID_GEST_SWITCH);
        gestSwitch.setSaveEnabled(false);
        gestSwitch.setText("记录手势（默认开启，最多保留 40 行）");
        gestSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        gestSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (loading) return;
                Cfg.setGestureEnabled(Settings.this, isChecked);
                Logg.w(Settings.this, "设置：手势记录=" + (isChecked ? "开" : "关"));
                refreshGest();
            }
        });
        gestBody.addView(gestSwitch);

        gestInfo = text(14, "#9AA4B0");
        gestInfo.setId(ID_GEST_INFO);
        gestInfo.setPadding(0, dp(2), 0, dp(6));
        gestBody.addView(gestInfo);

        gestText = new TextView(this);
        gestText.setId(ID_GEST_TEXT);
        gestText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        gestText.setTextColor(Color.parseColor("#B9C3CF"));
        gestText.setPadding(dp(10), dp(8), dp(10), dp(8));

        gestScroll = makeScroll(200, gestText);
        gestScroll.setId(ID_GEST_SCROLL);
        gestBody.addView(gestScroll);
        bindFold(gestHeader, gestBody, gestScroll);

        Button clearGesture = btn("清空记录", 15);
        clearGesture.setId(ID_GEST_CLEAR);
        clearGesture.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Cfg.clearLog(Settings.this);
                refreshGest();
            }
        });
        gestBody.addView(clearGesture, fullWidth());

        // ---- 诊断日志（标题常驻，内容可折叠，默认收起）----
        LinearLayout diagHeader = foldHeader("诊断日志（默认关闭）");
        root.addView(diagHeader);

        final LinearLayout diagBody = new LinearLayout(this);
        diagBody.setOrientation(LinearLayout.VERTICAL);
        diagBody.setVisibility(View.GONE);
        root.addView(diagBody);

        diagBody.addView(paragraph("开启后会把每次点击、判定过程、执行结果和异常写进应用私有目录的 diag.log，"
                + "跨重启保留，超过 300KB 只留末尾部分。"));

        logSwitch = new CheckBox(this);
        logSwitch.setId(ID_DIAG_SWITCH);
        logSwitch.setSaveEnabled(false);
        logSwitch.setText("记录诊断日志");
        logSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        logSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (loading) return;
                Logg.setEnabled(Settings.this, isChecked);
                refreshDiag();
            }
        });
        diagBody.addView(logSwitch);

        diagInfo = text(14, "#9AA4B0");
        diagInfo.setId(ID_DIAG_INFO);
        diagInfo.setPadding(0, dp(2), 0, dp(6));
        diagBody.addView(diagInfo);

        diagText = new TextView(this);
        diagText.setId(ID_DIAG_TEXT);
        diagText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        diagText.setTextColor(Color.parseColor("#C8D2DC"));
        diagText.setTypeface(Typeface.MONOSPACE);
        diagText.setPadding(dp(10), dp(8), dp(10), dp(8));

        diagScroll = makeScroll(240, diagText);
        diagBody.addView(diagScroll);
        bindFold(diagHeader, diagBody, diagScroll);

        LinearLayout diagBtns = new LinearLayout(this);
        diagBtns.setOrientation(LinearLayout.HORIZONTAL);
        diagBtns.addView(diagBtn("刷新", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshDiag();
            }
        }));
        diagBtns.addView(diagBtn("分享日志", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareLog();
            }
        }));
        diagBtns.addView(diagBtn("清空日志", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logg.clear(Settings.this);
                refreshDiag();
            }
        }));
        diagBody.addView(diagBtns);

        setContentView(scroll);
    }

    /** 「指定应用」那一行，点了弹选择器 */
    private TextView pickRow() {
        TextView tv = new TextView(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1B2027"));
        bg.setCornerRadius(dp(8));
        bg.setStroke(dp(1), Color.parseColor("#3A434D"));
        tv.setBackground(bg);
        tv.setPadding(dp(14), dp(12), dp(14), dp(12));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(Color.parseColor("#9AA4B0"));
        tv.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(24), dp(4), 0, dp(4));
        tv.setLayoutParams(lp);
        return tv;
    }

    private void bindPick(final TextView tv, final boolean single) {
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker(single);
            }
        });
    }

    private void refreshPicks() {
        refreshPick(ch1Pick, true);
        refreshPick(ch2Pick, false);
    }

    private void refreshPick(TextView tv, boolean single) {
        if (tv == null) return;
        int ch = single ? Cfg.getSingleChannel(sp) : Cfg.getDoubleChannel(sp);
        if (ch != Act.CH_APP) {
            tv.setVisibility(View.GONE);
            return;
        }
        tv.setVisibility(View.VISIBLE);
        String pkg = single ? Cfg.getSinglePkg(sp) : Cfg.getDoublePkg(sp);
        String label = Cfg.appLabel(this, pkg);
        if (label.length() == 0) {
            tv.setTextColor(Color.parseColor("#FF8A3D"));
            tv.setText("目标应用：未选择　点这里挑一个播放器 ▸");
        } else {
            tv.setTextColor(Color.parseColor("#FFD9B8"));
            tv.setText("目标应用：" + label + " ▸");
        }
    }

    /** 打开应用选择器（内部带搜索框和首字母索引） */
    private void openPicker(final boolean single) {
        try {
            AppPicker.show(this, single, new AppPicker.Callback() {
                @Override
                public void onPicked(Players.Item it) {
                    if (single) {
                        Cfg.setSinglePkg(sp, it.pkg);
                    } else {
                        Cfg.setDoublePkg(sp, it.pkg);
                    }
                    Logg.w(Settings.this, "设置：" + (single ? "单击" : "双击")
                            + "目标应用=" + it.pkg + "（" + it.label + "）");
                    refreshPicks();
                    refreshSummary();
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "打开应用列表失败：" + t.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyOnboard(intent);
    }

    /** 只有首装/升级首启那次会带 EXTRA_ONBOARD，其它入口一律不显示 */
    private void applyOnboard(Intent it) {
        if (onboardBox == null) return;
        String kind = (it == null) ? null : it.getStringExtra(Main.EXTRA_ONBOARD);
        if (kind == null || kind.length() == 0) {
            onboardBox.setVisibility(View.GONE);
            return;
        }
        renderOnboard(kind);
    }

    private void renderOnboard(String kind) {
        boolean install = "install".equals(kind);
        onboardBox.removeAllViews();

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(install ? "#14231A" : "#2A1E14"));
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(2), Color.parseColor(install ? "#5FD08A" : "#FF8A3D"));
        onboardBox.setBackground(bg);
        onboardBox.setPadding(dp(14), dp(14), dp(14), dp(12));

        TextView head = new TextView(this);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextColor(Color.parseColor(install ? "#7FE3A6" : "#FFB56B"));
        head.setText(install
                ? "首次使用 · 先在这里把这几个设置做完"
                : "已更新到 " + versionName() + " · 建议确认一下设置");
        onboardBox.addView(head);

        TextView body = new TextView(this);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        body.setTextColor(Color.parseColor("#E6EDF4"));
        body.setLineSpacing(dp(5), 1f);
        body.setPadding(0, dp(8), 0, dp(6));
        body.setText(install
                ? "① 模式：仅单击（最快）/ 单击 + 双击\n"
                + "② 单击通道、双击通道：通用 / 媒体键 / Poweramp / 指定应用（可再选具体播放器）\n"
                + "③ 用「通用」「指定应用」要去开启通知使用权，下面有直达按钮\n"
                + "④ 点「测通用 / 测媒体键 / 测 Poweramp」当场验证哪条通道在你这台机器上能用\n"
                + "⑤ 需要第二个入口就把「媒体播停设置」添加到桌面\n"
                + "⑥ 设好后回桌面点「媒体播停」图标即可播停；连点 7 下也能随时回到本页"
                : "① 原来的模式、通道、目标应用和通知授权都会保留，不用重配\n"
                + "② 若之前用的是「指定应用」，点一下测试确认目标应用仍能取到会话\n"
                + "③ 若换了车机/桌面，重新测一遍三条通道再决定用哪条\n"
                + "④ 一切正常就忽略这条说明，它只出现这一次");
        onboardBox.addView(body);

        TextView more = new TextView(this);
        more.setText("查看完整使用说明 ▸");
        more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        more.setTypeface(Typeface.DEFAULT_BOLD);
        more.setTextColor(Color.parseColor(install ? "#7FE3A6" : "#FFB56B"));
        more.setPadding(0, dp(4), 0, dp(4));
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openHelp();
            }
        });
        onboardBox.addView(more);

        TextView close = new TextView(this);
        close.setText("知道了，收起 ▴");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        close.setTypeface(Typeface.DEFAULT_BOLD);
        close.setTextColor(Color.parseColor(install ? "#5FD08A" : "#FF8A3D"));
        close.setPadding(0, dp(4), 0, dp(2));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onboardBox.setVisibility(View.GONE);
            }
        });
        onboardBox.addView(close);

        onboardBox.setVisibility(View.VISIBLE);
        Logg.w(this, "首启提示：" + kind + " 版本=" + versionName());
    }

    private void openHelp() {
        try {
            Intent i = new Intent(this, Help.class);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开使用说明：" + t.getClass().getSimpleName(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 顶部提示：圆角卡片 + 橙色描边，比原先底部的小字显眼得多 */
    private View buildHintBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#2A1E14"));
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(2), Color.parseColor("#FF8A3D"));
        bar.setBackground(bg);
        // 上下留足内边距，避免文字贴到描边上、被裁掉半行
        bar.setPadding(dp(14), dp(16), dp(14), dp(16));
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(0, 0, 0, dp(4));
        bar.setLayoutParams(blp);

        TextView mark = new TextView(this);
        mark.setText("ⓘ");
        mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        mark.setTextColor(Color.parseColor("#FFB56B"));
        mark.setPadding(0, 0, dp(10), 0);
        bar.addView(mark);

        TextView t = new TextView(this);
        t.setText("主图标连点 7 下进入本页（每下间隔不超过 0.5 秒）");
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(Color.parseColor("#FFD9B8"));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(4), 1f);
        t.setIncludeFontPadding(true);
        bar.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    /** 可折叠区块标题条：整条可点，右侧箭头显示 展开/收起 */
    private LinearLayout foldHeader(String title) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, dp(20), 0, dp(8));

        TextView t = text(18, "#FFFFFF");
        t.setText(title);
        bar.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(this);
        arrow.setText("展开 ▾");
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        arrow.setTextColor(Color.parseColor("#FF8A3D"));
        arrow.setTypeface(Typeface.DEFAULT_BOLD);
        arrow.setPadding(dp(8), 0, dp(4), 0);
        arrow.setTag("arrow");
        bar.addView(arrow);
        bar.setTag(arrow);
        return bar;
    }

    private void bindFold(final LinearLayout header, final View body, final ScrollView scrollToBottom) {
        View.OnClickListener toggle = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = body.getVisibility() != View.VISIBLE;
                body.setVisibility(show ? View.VISIBLE : View.GONE);
                Object tag = header.getTag();
                if (tag instanceof TextView) {
                    ((TextView) tag).setText(show ? "收起 ▴" : "展开 ▾");
                }
                if (show) scrollBottom(scrollToBottom);
            }
        };
        header.setOnClickListener(toggle);
    }

    /** 滚到最底部（最新一行） */
    private void scrollBottom(final ScrollView sv) {
        if (sv == null) return;
        sv.post(new Runnable() {
            @Override
            public void run() {
                View child = sv.getChildAt(0);
                if (child == null) return;
                sv.smoothScrollTo(0, Math.max(0, child.getHeight() - sv.getHeight()));
            }
        });
        // 首次展开时布局刚完成，post 一次可能还量不到内容高度，再补一次
        sv.postDelayed(new Runnable() {
            @Override
            public void run() {
                View child = sv.getChildAt(0);
                if (child == null) return;
                sv.scrollTo(0, Math.max(0, child.getHeight() - sv.getHeight()));
            }
        }, 120);
    }

    private boolean isAtBottom(ScrollView sv) {
        if (sv == null) return true;
        View child = sv.getChildAt(0);
        if (child == null) return true;
        return child.getBottom() - sv.getScrollY() - sv.getHeight() <= dp(12);
    }

    /** 刷新文字：原来停在底部（看最新）就继续停在底部，用户手动上翻看过往记录时不打扰 */
    private void setTextKeepBottom(ScrollView sv, TextView tv, String text) {
        boolean stick = isAtBottom(sv);
        tv.setText(text);
        if (stick) scrollBottom(sv);
    }

    /** 固定高度、可独立滑动的文本区（从外层 ScrollView 抢回触摸） */
    private ScrollView makeScroll(int heightDp, TextView content) {
        ScrollView sv = new ScrollView(this);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1B2027"));
        bg.setCornerRadius(dp(8));
        sv.setBackground(bg);
        sv.setVerticalScrollBarEnabled(true);
        sv.setFillViewport(false);
        sv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                    case MotionEvent.ACTION_MOVE:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                }
                return false;
            }
        });
        return sv;
    }

    /** 窄屏（手机竖屏）竖排、宽屏（车机横屏）横排，避免三个测试键被挤成三行 */
    private LinearLayout buildTestRow() {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        float wdp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        boolean narrow = wdp < 560f;
        row.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);

        row.addView(testBtn(narrow, "测通用", Act.CH_SESSION));
        row.addView(testBtn(narrow, "测媒体键", Act.CH_MEDIAKEY));
        row.addView(testBtn(narrow, "测 Poweramp", Act.CH_POWERAMP));
        return row;
    }

    private Button testBtn(boolean fullWidth, String text, final int ch) {
        Button b = btn(text, 16);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String r = Act.run(getApplicationContext(), ch);
                Logg.w(Settings.this, "测试 " + Cfg.channelName(ch) + " → " + r);
                Toast.makeText(Settings.this, r, Toast.LENGTH_LONG).show();
            }
        });
        if (fullWidth) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(3), 0, dp(3));
            b.setLayoutParams(lp);
        } else {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            b.setLayoutParams(lp);
        }
        return b;
    }

    // ===================== 读写配置 =====================

    private void load() {
        loading = true;
        boolean dual = Cfg.isDual(sp);
        modeGroup.check(dual ? ID_MODE_DUAL : ID_MODE_SINGLE);
        ch1Group.check(idOfChannel(Cfg.getSingleChannel(sp), true));
        ch2Group.check(idOfChannel(Cfg.getDoubleChannel(sp), false));
        ch2Block.setVisibility(dual ? View.VISIBLE : View.GONE);
        gestSwitch.setChecked(Cfg.gestureEnabled(this));
        logSwitch.setChecked(Logg.enabled(this));
        loading = false;
        refreshPicks();
        refreshSummary();
        refreshGest();
        refreshDiag();
    }

    private void wire() {
        modeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (loading) return;
                boolean dual = (checkedId == ID_MODE_DUAL);
                Cfg.setMode(sp, dual ? Cfg.MODE_DUAL : Cfg.MODE_SINGLE);
                ch2Block.setVisibility(dual ? View.VISIBLE : View.GONE);
                Logg.w(Settings.this, "设置：模式=" + (dual ? "单击+双击" : "仅单击"));
                refreshSummary();
            }
        });

        ch1Group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (loading) return;
                Cfg.setSingleChannel(sp, channelOfId(checkedId, true));
                Logg.w(Settings.this, "设置：单击通道=" + Cfg.channelName(Settings.this,
                        Cfg.getSingleChannel(sp), Cfg.getSinglePkg(sp)));
                if (Cfg.getSingleChannel(sp) == Act.CH_APP && Cfg.getSinglePkg(sp).length() == 0) {
                    openPicker(true);
                }
                refreshPicks();
                refreshSummary();
            }
        });

        ch2Group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (loading) return;
                Cfg.setDoubleChannel(sp, channelOfId(checkedId, false));
                Logg.w(Settings.this, "设置：双击通道=" + Cfg.channelName(Settings.this,
                        Cfg.getDoubleChannel(sp), Cfg.getDoublePkg(sp)));
                if (Cfg.getDoubleChannel(sp) == Act.CH_APP && Cfg.getDoublePkg(sp).length() == 0) {
                    openPicker(false);
                }
                refreshPicks();
                refreshSummary();
            }
        });
    }

    private static int idOfChannel(int ch, boolean single) {
        if (single) {
            switch (ch) {
                case Act.CH_MEDIAKEY: return ID_CH1_MEDIAKEY;
                case Act.CH_POWERAMP: return ID_CH1_POWERAMP;
                case Act.CH_APP: return ID_CH1_APP;
                default: return ID_CH1_SESSION;
            }
        } else {
            switch (ch) {
                case Act.CH_MEDIAKEY: return ID_CH2_MEDIAKEY;
                case Act.CH_POWERAMP: return ID_CH2_POWERAMP;
                case Act.CH_APP: return ID_CH2_APP;
                default: return ID_CH2_SESSION;
            }
        }
    }

    private static int channelOfId(int id, boolean single) {
        if (single) {
            if (id == ID_CH1_MEDIAKEY) return Act.CH_MEDIAKEY;
            if (id == ID_CH1_POWERAMP) return Act.CH_POWERAMP;
            if (id == ID_CH1_APP) return Act.CH_APP;
            return Act.CH_SESSION;
        } else {
            if (id == ID_CH2_MEDIAKEY) return Act.CH_MEDIAKEY;
            if (id == ID_CH2_POWERAMP) return Act.CH_POWERAMP;
            if (id == ID_CH2_APP) return Act.CH_APP;
            return Act.CH_SESSION;
        }
    }

    // ===================== 状态刷新 =====================

    @Override
    protected void onResume() {
        super.onResume();
        boolean ok = Act.hasSessionPerm(this);
        permText.setText(ok ? "状态：已授权 ✓" : "状态：未授权（通用通道会自动退回媒体键）");
        permText.setTextColor(Color.parseColor(ok ? "#5FD08A" : "#FF6B6B"));
        refreshPicks();
        refreshSummary();
        refreshShortcutStatus();
        refreshGest();
        refreshDiag();
        Logg.w(this, "Settings 打开，通知使用权=" + (ok ? "已授权" : "未授权")
                + " 模式=" + (Cfg.isDual(sp) ? "dual" : "single")
                + " 单击=" + Cfg.channelName(Cfg.getSingleChannel(sp))
                + " 双击=" + Cfg.channelName(Cfg.getDoubleChannel(sp)));
    }

    @Override
    protected void onDestroy() {
        if (INSTANCE != null && INSTANCE.get() == this) INSTANCE = null;
        super.onDestroy();
    }

    private void refreshSummary() {
        if (summary == null) return;
        String mode = Cfg.isDual(sp) ? "单击 + 双击" : "仅单击";
        String s = "当前：" + mode + " ｜ 单击="
                + Cfg.channelName(this, Cfg.getSingleChannel(sp), Cfg.getSinglePkg(sp));
        if (Cfg.isDual(sp)) {
            s += " ｜ 双击="
                    + Cfg.channelName(this, Cfg.getDoubleChannel(sp), Cfg.getDoublePkg(sp));
        }
        summary.setText(s);
    }

    /** 桌面入口一行下面的状态：权限是否齐、桌面是否支持固定快捷方式 */
    private void refreshShortcutStatus() {
        if (shortcutStatus == null) return;
        boolean missing = shortcutPermissionMissing();

        String support;
        if (Build.VERSION.SDK_INT < 26) {
            support = "系统版本低，走老式广播添加";
        } else {
            boolean ok = false;
            try {
                ShortcutManager sm = (ShortcutManager) getSystemService(SHORTCUT_SERVICE);
                ok = sm != null && sm.isRequestPinShortcutSupported();
            } catch (Throwable ignored) {
            }
            support = ok ? "桌面支持固定快捷方式" : "桌面不支持固定快捷方式（可用连点 7 下）";
        }

        shortcutStatus.setText("快捷方式：" + (missing
                ? "权限缺失，点上面的按钮会先跳到权限页"
                : "权限正常") + "　｜　" + support);
        shortcutStatus.setTextColor(Color.parseColor(missing ? "#FF6B6B" : "#8C96A2"));
    }

    private void refreshGest() {
        if (gestText == null) return;
        String s = Cfg.getLog(this);
        int lines = (s == null || s.length() == 0) ? 0 : s.split("\n").length;
        boolean on = Cfg.gestureEnabled(this);
        gestInfo.setText(on
                ? "记录手势：已开启　当前 " + lines + " / 40 行　（此区域可上下滑动）"
                : "记录手势：已关闭（停止写入，已有内容保留）");
        if (lines == 0) {
            gestText.setText(on ? "（暂无记录，点一下桌面主图标再回来看看）" : "（暂无记录）");
        } else {
            setTextKeepBottom(gestScroll, gestText, s);
        }
    }

    private void refreshDiag() {
        if (diagInfo == null) return;
        long kb = Logg.size(this) / 1024;
        diagInfo.setText("日志：" + (Logg.enabled(this) ? "已开启" : "已关闭")
                + "　文件大小：" + kb + " KB　（此区域可上下滑动）");
        if (!Logg.enabled(this)) {
            diagText.setText("（日志未开启）");
            return;
        }
        String t = Logg.tail(this, 300);
        if (t.length() == 0) {
            diagText.setText("（暂无内容，点一下桌面主图标再回来刷新）");
        } else {
            setTextKeepBottom(diagScroll, diagText, t);
        }
    }

    private void shareLog() {
        try {
            String all = Logg.read(this);
            if (all == null || all.length() == 0) {
                Toast.makeText(this, "当前没有日志内容", Toast.LENGTH_SHORT).show();
                return;
            }
            if (all.length() > 60000) {
                all = "（仅发送末尾部分）\n" + all.substring(all.length() - 60000);
            }
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "媒体播停诊断日志");
            send.putExtra(Intent.EXTRA_TEXT, all);
            startActivity(Intent.createChooser(send, "分享日志"));
        } catch (Throwable t) {
            Toast.makeText(this, "这个系统没有可用的分享方式，直接截图本页即可",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ===================== 桌面快捷方式 =====================

    private void pinShortcut() {
        // ① 老系统（<26）走 INSTALL_SHORTCUT 广播，这时才存在真正的"权限"
        if (shortcutPermissionMissing()) {
            Logg.w(this, "添加桌面快捷方式：缺少创建快捷方式权限，跳权限设置");
            Toast.makeText(this, "缺少「创建桌面快捷方式」权限，先开启再回来点一次",
                    Toast.LENGTH_LONG).show();
            Act.openAppPermissions(this);
            return;
        }

        if (Build.VERSION.SDK_INT < 26) {
            legacyPin();
            return;
        }

        // ② 新系统没有运行时权限，能不能加取决于桌面是否实现了"固定快捷方式"
        try {
            ShortcutManager sm = (ShortcutManager) getSystemService(SHORTCUT_SERVICE);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                Logg.w(this, "添加桌面快捷方式：桌面不支持 requestPinShortcut");
                Toast.makeText(this, "这个桌面不支持固定快捷方式；可以用连点 7 下进设置",
                        Toast.LENGTH_LONG).show();
                return;
            }
            int iconRes = getResources().getIdentifier("ic_settings", "mipmap", getPackageName());
            Intent target = new Intent(this, Settings.class);
            target.setAction(Intent.ACTION_VIEW);

            ShortcutInfo.Builder b = new ShortcutInfo.Builder(this, "combo_settings")
                    .setShortLabel("媒体播停设置")
                    .setLongLabel("媒体播停设置")
                    .setIntent(target);
            if (iconRes != 0) b.setIcon(Icon.createWithResource(this, iconRes));

            // 带上回调，桌面真加上之后会回给我们一条广播（记日志用）
            android.content.IntentSender sender = null;
            try {
                Intent cb = new Intent(this, PinResult.class);
                android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(
                        this, 0, cb, android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                | android.app.PendingIntent.FLAG_IMMUTABLE);
                sender = pi.getIntentSender();
            } catch (Throwable ignored) {
            }

            boolean ok = sm.requestPinShortcut(b.build(), sender);
            Logg.w(this, "添加桌面快捷方式请求 → " + ok);
            if (ok) {
                Toast.makeText(this, "已请求添加，请在桌面弹出的确认框里点「添加」",
                        Toast.LENGTH_LONG).show();
            } else {
                // 被拒绝多半是缺权限（部分 ROM 把快捷方式做成了独立权限）
                Toast.makeText(this, "请求被拒绝，去权限页看看有没有「桌面快捷方式」开关",
                        Toast.LENGTH_LONG).show();
                Act.openAppPermissions(this);
            }
        } catch (Throwable t) {
            Log.d("combo", "pin failed", t);
            Logg.e(this, "添加桌面快捷方式异常", t);
            Toast.makeText(this, "添加失败：" + t.getClass().getSimpleName()
                    + "，去权限页确认后再试", Toast.LENGTH_LONG).show();
            Act.openAppPermissions(this);
        }
    }

    /** API<26 的老式广播，顺便算一次是否成功送出去 */
    private void legacyPin() {
        try {
            Intent target = new Intent(this, Settings.class);
            target.setAction(Intent.ACTION_VIEW);
            int iconRes = getResources().getIdentifier("ic_settings", "mipmap", getPackageName());

            Intent i = new Intent("com.android.launcher.action.INSTALL_SHORTCUT");
            i.putExtra(Intent.EXTRA_SHORTCUT_INTENT, target);
            i.putExtra(Intent.EXTRA_SHORTCUT_NAME, "媒体播停设置");
            i.putExtra("duplicate", false);
            if (iconRes != 0) {
                i.putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                        Intent.ShortcutIconResource.fromContext(this, iconRes));
            }
            sendBroadcast(i);
            Logg.w(this, "已发送老式 INSTALL_SHORTCUT 广播");
            Toast.makeText(this, "已发送添加请求（老系统没有确认框，回桌面看看）",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Logg.e(this, "老式快捷方式失败", t);
            Toast.makeText(this, "添加失败：" + t.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    /**
     * 只在"确实有这么一个权限、而且它是运行时权限、且当前被拒"时才认为缺失。
     * 大多数桌面根本没声明 INSTALL_SHORTCUT，这种情况不能误判成缺权限去乱跳。
     */
    private boolean shortcutPermissionMissing() {
        try {
            String perm = "com.android.launcher.permission.INSTALL_SHORTCUT";
            android.content.pm.PackageManager pm = getPackageManager();
            android.content.pm.PermissionInfo pi;
            try {
                pi = pm.getPermissionInfo(perm, 0);
            } catch (Throwable t) {
                return false; // 没有任何应用声明它，无从谈权限
            }
            if (pi == null) return false;
            int base = pi.protectionLevel
                    & android.content.pm.PermissionInfo.PROTECTION_MASK_BASE;
            if (base != android.content.pm.PermissionInfo.PROTECTION_DANGEROUS) {
                return false; // 普通权限随安装授予
            }
            if (Build.VERSION.SDK_INT >= 23) {
                return checkSelfPermission(perm)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED;
            }
            return pm.checkPermission(perm, getPackageName())
                    != android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    // ===================== 控件构造 =====================

    private void addRadio(RadioGroup group, String text, int id) {
        RadioButton rb = new RadioButton(this);
        rb.setId(id);
        rb.setSaveEnabled(false);
        rb.setText(text);
        rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        rb.setPadding(0, dp(8), dp(20), dp(8));
        group.addView(rb);
    }

    private TextView section(String text) {
        TextView tv = text(18, "#FFFFFF");
        tv.setText(text);
        tv.setPadding(0, dp(18), 0, dp(6));
        return tv;
    }

    private TextView paragraph(String s) {
        TextView tv = text(15, "#9AA4B0");
        tv.setText(s);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private TextView text(int spSize, String color) {
        TextView tv = new TextView(this);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        tv.setTextColor(Color.parseColor(color));
        return tv;
    }

    private Button btn(String text, int spSize) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return b;
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private Button diagBtn(String text, View.OnClickListener l) {
        Button b = btn(text, 15);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }
}
