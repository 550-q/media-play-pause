package com.patest.playpause;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 开关式诊断日志（默认关闭）。
 * 打开后写入应用私有目录 diag.log，单文件上限约 300KB，超出后自动只保留末尾 150KB。
 * 设置页可以开启/关闭、查看末尾若干行、分享、清空。
 */
public class Logg {

    public static final String FILE = "diag.log";
    private static final String K_ON = "logOn";
    private static final long MAX_BYTES = 300L * 1024L;
    private static final long KEEP_BYTES = 150L * 1024L;

    private static final SimpleDateFormat FMT =
            new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);

    public static boolean enabled(Context c) {
        try {
            return c.getSharedPreferences(Cfg.SP, Context.MODE_PRIVATE)
                    .getBoolean(K_ON, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setEnabled(Context c, boolean on) {
        try {
            c.getSharedPreferences(Cfg.SP, Context.MODE_PRIVATE)
                    .edit().putBoolean(K_ON, on).apply();
        } catch (Throwable ignored) {
        }
        if (on) {
            w(c, "======== 日志开启 ========");
            w(c, "app=" + c.getPackageName()
                    + " sdk=" + android.os.Build.VERSION.SDK_INT
                    + " model=" + android.os.Build.MODEL);
        } else {
            w(c, "======== 日志关闭 ========");
        }
    }

    public static void w(Context c, String msg) {
        if (!enabled(c)) return;
        try {
            File f = new File(c.getFilesDir(), FILE);
            if (f.length() > MAX_BYTES) trim(f);
            String line = FMT.format(new Date()) + "  " + msg + "\n";
            FileOutputStream out = new FileOutputStream(f, true);
            try {
                out.write(line.getBytes("UTF-8"));
                out.flush();
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 异常也记一条，带堆栈 */
    public static void e(Context c, String msg, Throwable t) {
        if (!enabled(c)) return;
        w(c, msg + " : " + (t == null ? "?" : t.getClass().getName()) + " " + t.getMessage());
        if (t != null) {
            String st = android.util.Log.getStackTraceString(t);
            w(c, st);
        }
    }

    private static void trim(File f) throws Throwable {
        RandomAccessFile raf = new RandomAccessFile(f, "rw");
        try {
            long len = raf.length();
            long keep = Math.min(KEEP_BYTES, len);
            byte[] buf = new byte[(int) keep];
            raf.seek(len - keep);
            raf.readFully(buf);
            raf.setLength(0);
            raf.seek(0);
            raf.write(buf);
        } finally {
            raf.close();
        }
    }

    /** 读取全部日志 */
    public static String read(Context c) {
        try {
            File f = new File(c.getFilesDir(), FILE);
            if (!f.exists()) return "";
            byte[] buf = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            try {
                int off = 0;
                while (off < buf.length) {
                    int n = in.read(buf, off, buf.length - off);
                    if (n <= 0) break;
                    off += n;
                }
            } finally {
                in.close();
            }
            return new String(buf, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    /** 只取末尾 maxLines 行，用于界面显示 */
    public static String tail(Context c, int maxLines) {
        String all = read(c);
        if (all.length() == 0) return "";
        String[] lines = all.split("\n");
        if (lines.length <= maxLines) return all;
        StringBuilder sb = new StringBuilder();
        for (int i = lines.length - maxLines; i < lines.length; i++) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.toString();
    }

    public static long size(Context c) {
        try {
            return new File(c.getFilesDir(), FILE).length();
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static void clear(Context c) {
        try {
            new File(c.getFilesDir(), FILE).delete();
        } catch (Throwable ignored) {
        }
        w(c, "日志已清空");
    }
}
