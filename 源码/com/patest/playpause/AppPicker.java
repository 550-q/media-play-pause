package com.patest.playpause;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * 应用选择器：搜索框 + 首字母索引 + 列表。
 *
 * 中文的首字母用 android.icu 的 Han-Latin 音译取（API 24+ 才有；更低版本一律归到 #），
 * 排序用中文 Collator，保证同首字母的条目是连续的，点索引才能准确定位。
 */
public class AppPicker {

    public interface Callback {
        void onPicked(Players.Item item);
    }

    private static final String LETTERS = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private final Activity act;
    private final boolean single;
    private final Callback cb;

    private AlertDialog dialog;
    private EditText search;
    private ListView list;
    private LinearLayout indexBar;
    private TextView countText;

    private boolean includeAll = false;

    private List<Entry> all = new ArrayList<Entry>();
    private List<Entry> shown = new ArrayList<Entry>();
    private final HashMap<String, String> initialCache = new HashMap<String, String>();
    private RowAdapter adapter;

    private AppPicker(Activity act, boolean single, Callback cb) {
        this.act = act;
        this.single = single;
        this.cb = cb;
    }

    public static void show(Activity act, boolean single, Callback cb) {
        new AppPicker(act, single, cb).open();
    }

    // ===================== 结构 =====================

    private static class Entry {
        final Players.Item item;
        final String initial;

        Entry(Players.Item item, String initial) {
            this.item = item;
            this.initial = initial;
        }
    }

    private void open() {
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(4), dp(8), dp(4), dp(4));

        // 搜索框
        search = new EditText(act);
        search.setSingleLine(true);
        search.setHint("搜索应用名 / 包名，或首字母");
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        search.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(Color.parseColor("#1B2027"));
        sbg.setCornerRadius(dp(8));
        sbg.setStroke(dp(1), Color.parseColor("#3A434D"));
        search.setBackground(sbg);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(dp(10), dp(6), dp(10), dp(8));
        root.addView(search, slp);

        // 只留计数，范围切换放到对话框左下角按钮上
        LinearLayout headRow = new LinearLayout(act);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(dp(16), 0, dp(14), dp(4));

        countText = new TextView(act);
        countText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        countText.setTextColor(Color.parseColor("#8C96A2"));
        headRow.addView(countText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(headRow);

        // 列表 + 右侧首字母索引
        LinearLayout bodyRow = new LinearLayout(act);
        bodyRow.setOrientation(LinearLayout.HORIZONTAL);
        int listHeight = dp(340);

        list = new ListView(act);
        list.setDividerHeight(0);
        list.setLayoutParams(new LinearLayout.LayoutParams(
                0, listHeight, 1f));
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                if (pos < 0 || pos >= shown.size()) return;
                Players.Item it = shown.get(pos).item;
                if (dialog != null) dialog.dismiss();
                cb.onPicked(it);
            }
        });
        bodyRow.addView(list);

        ScrollView idxScroll = new ScrollView(act);
        idxScroll.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), listHeight);
        idxScroll.setLayoutParams(ilp);

        indexBar = new LinearLayout(act);
        indexBar.setOrientation(LinearLayout.VERTICAL);
        indexBar.setPadding(0, dp(2), 0, dp(2));
        idxScroll.addView(indexBar, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bodyRow.addView(idxScroll);
        root.addView(bodyRow);

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter(s == null ? "" : s.toString());
            }
        });

        AlertDialog.Builder b = new AlertDialog.Builder(act);
        b.setTitle(single ? "选择「单击」要控制的应用" : "选择「双击」要控制的应用");
        b.setView(root);
        b.setNegativeButton("取消", null);
        b.setNeutralButton("显示全部应用", null);
        dialog = b.create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                try {
                    dialog.getWindow().setSoftInputMode(
                            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                } catch (Throwable ignored) {
                }
            }
        });
        dialog.show();

        try {
            // 左下角按钮（AlertDialog 的 neutral 位）+ 颜色跟「取消」明显分开
            Button nb = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (nb != null) {
                nb.setAllCaps(false);
                nb.setTextColor(Color.parseColor("#FF8A3D"));
                nb.setTypeface(Typeface.DEFAULT_BOLD);
                nb.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        includeAll = !includeAll;
                        reload(true);
                    }
                });
            }
        } catch (Throwable ignored) {
        }

        reload(false);
    }

    // ===================== 数据 =====================

    private void reload(boolean keepQuery) {
        String q = (search != null && search.getText() != null) ? search.getText().toString() : "";
        try {
            List<Players.Item> raw = Players.list(act, includeAll);
            all = new ArrayList<Entry>(raw.size());
            for (int i = 0; i < raw.size(); i++) {
                Players.Item it = raw.get(i);
                all.add(new Entry(it, initialOf(it.label, it.pkg)));
            }
            final Collator coll = Collator.getInstance(Locale.CHINA);
            Collections.sort(all, new Comparator<Entry>() {
                @Override
                public int compare(Entry a, Entry b) {
                    int c = a.initial.compareTo(b.initial);
                    if (c != 0) return c;
                    return coll.compare(a.item.label, b.item.label);
                }
            });
        } catch (Throwable t) {
            all = new ArrayList<Entry>();
        }
        updateScopeButton();
        applyFilter(keepQuery ? q : "");
        if (all.isEmpty() && search != null) {
            countText.setText("没有可用应用");
        }
    }

    /** 左下角按钮：显示当前范围与下一步动作，橙色加粗，和「取消」的默认灰白区分开 */
    private void updateScopeButton() {
        if (dialog == null) return;
        try {
            Button nb = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (nb == null) return;
            nb.setAllCaps(false);
            nb.setText(includeAll ? "只看播放器" : "显示全部应用");
            nb.setTextColor(Color.parseColor("#FF8A3D"));
            nb.setTypeface(Typeface.DEFAULT_BOLD);
        } catch (Throwable ignored) {
        }
    }

    private void applyFilter(String q) {
        String query = (q == null) ? "" : q.trim().toLowerCase(Locale.US);
        shown.clear();
        for (int i = 0; i < all.size(); i++) {
            Entry e = all.get(i);
            if (query.length() == 0) {
                shown.add(e);
                continue;
            }
            String label = e.item.label == null ? "" : e.item.label.toLowerCase(Locale.US);
            if (label.contains(query) || e.item.pkg.toLowerCase(Locale.US).contains(query)
                    || e.initial.toLowerCase(Locale.US).equals(query)) {
                shown.add(e);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        rebuildIndex();
        if (countText != null) {
            countText.setText("共 " + shown.size() + " 个");
        }
        if (list != null) list.setSelection(0);
    }

    private void rebuildIndex() {
        if (indexBar == null) return;
        indexBar.removeAllViews();

        LinkedHashSet<String> present = new LinkedHashSet<String>();
        for (int i = 0; i < shown.size(); i++) present.add(shown.get(i).initial);

        int total = 0;
        for (int k = 0; k < LETTERS.length(); k++) {
            final String letter = String.valueOf(LETTERS.charAt(k));
            if (!present.contains(letter)) continue;
            total++;

            TextView tv = new TextView(act);
            tv.setText(letter);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(Color.parseColor("#FF8A3D"));
            tv.setPadding(0, dp(5), 0, dp(5));
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    jumpTo(letter);
                }
            });
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#1B2027"));
            bg.setCornerRadius(dp(6));
            tv.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            indexBar.addView(tv, lp);
        }
        if (total == 0 && countText != null) countText.setText("没有可用应用");
    }

    private void jumpTo(String letter) {
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).initial.equals(letter)) {
                if (list != null) list.setSelection(i);
                return;
            }
        }
    }

    // ===================== 首字母 =====================

    private String initialOf(String label, String pkg) {
        String name = (label == null || label.length() == 0) ? pkg : label;
        if (name == null || name.length() == 0) return "#";

        String cached = initialCache.get(name);
        if (cached != null) return cached;

        String out = "#";
        char c = name.charAt(0);
        if (c < 128) {
            char u = Character.toUpperCase(c);
            out = (u >= 'A' && u <= 'Z') ? String.valueOf(u) : "#";
        } else {
            if (Build.VERSION.SDK_INT >= 24) out = pinyinInitial(String.valueOf(c));
            // ICU 某些精简系统上取不到汉字音译，退回 GB2312 一级字表按拼音排的边界表
            if ("#".equals(out)) out = gbInitial(c);
            if ("#".equals(out)) out = anchorInitial(c);
        }
        initialCache.put(name, out);
        return out;
    }

    /**
     * 最后一道兜底：拿中文 Collator 跟 23 个首字母锚点字比较，
     * 定位出它落在哪个字母区间（生僻字也能分出来，只是边界略粗）。
     */
    private String anchorInitial(char c) {
        final String[] anchors = {
                "阿", "八", "擦", "搭", "蛾", "发", "噶", "哈", "击", "喀", "垃",
                "妈", "拿", "哦", "啪", "期", "然", "撒", "塌", "挖", "昔", "压", "匝"
        };
        final String letters = "ABCDEFGHJKLMNOPQRSTWXYZ";
        try {
            java.text.Collator coll = java.text.Collator.getInstance(Locale.CHINA);
            coll.setStrength(java.text.Collator.PRIMARY);
            String s = String.valueOf(c);
            int idx = -1;
            for (int i = 0; i < anchors.length; i++) {
                if (coll.compare(s, anchors[i]) >= 0) idx = i;
                else break;
            }
            if (idx >= 0) return String.valueOf(letters.charAt(idx));
        } catch (Throwable ignored) {
        }
        return "#";
    }

    /** GB2312 一级汉字按拼音排序，用首字节边界定位首字母；生僻字归 # */
    private String gbInitial(char c) {
        // 各字母在 GB2312 一级字表里的起始编码（A 起，无 I/U/V）
        final int[] start = {
                0xB0A1, 0xB0C5, 0xB2C1, 0xB4EE, 0xB6EA, 0xB7A2, 0xB8C1, 0xB9FE,
                0xBBF7, 0xBFA6, 0xC0AC, 0xC2E8, 0xC4C3, 0xC5B6, 0xC5BE, 0xC6DA,
                0xC8BB, 0xC8F6, 0xCBFA, 0xCDDA, 0xCEF4, 0xD1B9, 0xD4D1
        };
        final String letters = "ABCDEFGHJKLMNOPQRSTWXYZ";
        try {
            byte[] bs = String.valueOf(c).getBytes("GB2312");
            if (bs == null || bs.length < 2) return "#";
            int code = (bs[0] & 0xFF) * 256 + (bs[1] & 0xFF);
            for (int i = 0; i < start.length; i++) {
                int end = (i == start.length - 1) ? 0xD7FA : start[i + 1];
                if (code >= start[i] && code < end) {
                    return String.valueOf(letters.charAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return "#";
    }

    /** 用 ICU 的汉字转拉丁音译拿首字母；失败就归 # */
    private String pinyinInitial(String ch) {
        try {
            android.icu.text.Transliterator t =
                    android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII");
            String latin = t.transliterate(ch);
            if (latin != null) {
                for (int i = 0; i < latin.length(); i++) {
                    char x = latin.charAt(i);
                    if (x >= 'a' && x <= 'z') return String.valueOf(Character.toUpperCase(x));
                    if (x >= 'A' && x <= 'Z') return String.valueOf(x);
                }
            }
        } catch (Throwable ignored) {
        }
        return "#";
    }

    // ===================== 行视图 =====================

    private class RowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Entry e = shown.get(position);
            Players.Item it = e.item;

            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(9), dp(14), dp(9));

            ImageView iv = new ImageView(act);
            Drawable d = Players.icon(act, it.pkg);
            if (d != null) iv.setImageDrawable(d);
            row.addView(iv, new LinearLayout.LayoutParams(dp(32), dp(32)));

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(dp(12), 0, dp(8), 0);
            row.addView(col, clp);

            TextView name = new TextView(act);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            name.setTextColor(Color.parseColor("#FFFFFF"));
            name.setText(it.label);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(name);

            TextView sub = new TextView(act);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            sub.setTextColor(Color.parseColor(it.playing ? "#5FD08A" : "#8C96A2"));
            sub.setText(it.playing ? "正在播放" : it.pkg);
            sub.setSingleLine(true);
            col.addView(sub);

            TextView letter = new TextView(act);
            letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            letter.setTextColor(Color.parseColor("#6B7683"));
            letter.setText(e.initial);
            row.addView(letter);
            return row;
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                act.getResources().getDisplayMetrics());
    }
}
