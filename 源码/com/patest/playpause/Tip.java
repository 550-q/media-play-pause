package com.patest.playpause;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 失败提示层。
 *
 * 主图标是无界面 Activity，Toast 在这类 ROM / Android 12+ 上经常被后台限制拦掉，
 * 所以失败时改用这个半透明 Activity 弹一条横幅：贴底、圆角、红边，点任意位置即关，5 秒自动消失。
 * 只有失败才弹，正常播停不打扰。
 */
public class Tip extends Activity {

    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_MSG = "msg";

    private static final long AUTO_MS = 5000L;

    private final Handler H = new Handler(Looper.getMainLooper());
    private final Runnable autoFinish = new Runnable() {
        @Override
        public void run() {
            finishQuiet();
        }
    };

    private TextView titleView;
    private TextView msgView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            getWindow().setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        } catch (Throwable ignored) {
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), 0, dp(20), dp(96));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F01A2028"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(2), Color.parseColor("#FF6B6B"));
        box.setBackground(bg);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        root.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView mark = new TextView(this);
        mark.setText("⚠");
        mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        mark.setTextColor(Color.parseColor("#FF6B6B"));
        mark.setPadding(0, 0, dp(8), 0);
        headRow.addView(mark);

        titleView = new TextView(this);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTextColor(Color.parseColor("#FF8A3D"));
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        headRow.addView(titleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(headRow);

        msgView = new TextView(this);
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        msgView.setTextColor(Color.parseColor("#FFFFFF"));
        msgView.setPadding(0, dp(6), 0, dp(2));
        msgView.setLineSpacing(dp(3), 1f);
        box.addView(msgView);

        TextView hint = new TextView(this);
        hint.setText("点任意位置关闭，约 5 秒后自动消失");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setTextColor(Color.parseColor("#8C96A2"));
        hint.setPadding(0, dp(6), 0, 0);
        box.addView(hint);

        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishQuiet();
            }
        });

        setContentView(root);
        bind(getIntent());
        H.postDelayed(autoFinish, AUTO_MS);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        bind(intent);
        H.removeCallbacks(autoFinish);
        H.postDelayed(autoFinish, AUTO_MS);
    }

    private void bind(Intent it) {
        String t = (it == null) ? null : it.getStringExtra(EXTRA_TITLE);
        String m = (it == null) ? null : it.getStringExtra(EXTRA_MSG);
        if (titleView != null) titleView.setText(t == null ? "媒体播停：执行失败" : t);
        if (msgView != null) msgView.setText(m == null ? "" : m);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            finishQuiet();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDestroy() {
        H.removeCallbacks(autoFinish);
        super.onDestroy();
    }

    private void finishQuiet() {
        try {
            finish();
            overridePendingTransition(0, 0);
        } catch (Throwable ignored) {
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }
}
