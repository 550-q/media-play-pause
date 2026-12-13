package com.patest.playpause;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 桌面把快捷方式真正加成功后，系统会回一条广播到这里，用来确认结果。
 */
public class PinResult extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            Logg.w(ctx, "桌面回执：快捷方式已添加成功");
        } catch (Throwable ignored) {
        }
        try {
            android.widget.Toast.makeText(ctx, "「媒体播停设置」已添加到桌面",
                    android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }
}
