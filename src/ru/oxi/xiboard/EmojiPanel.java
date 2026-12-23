package ru.oxi.xiboard;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Полноэкранная панель эмодзи с категориями и прокруткой. Открывается
 * из верхней полосы; встроенные страницы клавиатуры больше не содержат
 * кнопку эмодзи.
 */
final class EmojiPanel extends LinearLayout {

    interface Listener {
        void onPick(String emoji);
        void onBackspace();
        void onClose();
    }

    private final Listener listener;
    private final EmojiGridView grid;
    private final LinearLayout tabs;
    private ScrollView scroll;
    private Theme theme;
    private int category;

    EmojiPanel(Context context, Theme theme, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setPadding(Ui.dp(context, 8), Ui.dp(context, 6),
                Ui.dp(context, 8), Ui.dp(context, 6));
        setClickable(true);
        setFocusable(false);

        tabs = new LinearLayout(context);
        tabs.setOrientation(HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);

        grid = new EmojiGridView(context);
        grid.setListener(new EmojiGridView.Listener() {
            @Override public void onPick(String emoji) {
                if (EmojiPanel.this.listener != null) {
                    EmojiPanel.this.listener.onPick(emoji);
                }
            }
        });

        this.theme = theme;
        configure(theme);
    }

    void configure(Theme theme) {
        this.theme = theme;
        try {
            rebuild();
        } catch (Throwable error) {
            CrashLog.write(getContext(), error);
        }
    }

    private void rebuild() {
        removeAllViews();
        if (theme == null) return;
        setBackgroundColor(theme.bg);

        LinearLayout head = Ui.row(getContext());
        TextView title = Ui.text(getContext(), "Эмодзи", 16, theme.text, true);
        head.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView back = Ui.pill(getContext(), "\u232B", theme, false);
        back.setTextSize(17);
        back.setPadding(Ui.dp(getContext(), 14), Ui.dp(getContext(), 5),
                Ui.dp(getContext(), 14), Ui.dp(getContext(), 5));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (EmojiPanel.this.listener != null) {
                    EmojiPanel.this.listener.onBackspace();
                }
            }
        });
        head.addView(back);

        TextView close = Ui.pill(getContext(), "Готово", theme, true);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = Ui.dp(getContext(), 6);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (EmojiPanel.this.listener != null) {
                    EmojiPanel.this.listener.onClose();
                }
            }
        });
        head.addView(close, closeLp);
        addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        HorizontalScrollView tabScroll = new HorizontalScrollView(getContext());
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setFillViewport(false);
        tabScroll.setPadding(0, Ui.dp(getContext(), 6), 0, Ui.dp(getContext(), 4));
        detach(tabs);
        tabScroll.addView(tabs, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(tabScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(getContext());
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setFillViewport(false);
        detach(grid);
        scroll.addView(grid, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        this.scroll = scroll;
        addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        grid.setColors(theme.text, theme.muted, theme.keyPressed);
        refreshTabs();
        refreshGrid();
    }

    private String[] itemsFor(int index) {
        if (index == 0) {
            List<String> recent = EmojiStore.recent(getContext());
            return recent.toArray(new String[0]);
        }
        int group = index - 1;
        if (group < 0 || group >= EmojiData.GROUPS.length) return new String[0];
        return EmojiData.GROUPS[group];
    }

    private void refreshTabs() {
        if (tabs == null || theme == null) return;
        tabs.removeAllViews();
        TextView recent = tab("Недавние", 0);
        tabs.addView(recent);
        for (int i = 0; i < EmojiData.NAMES.length; i++) {
            TextView tab = tab(EmojiData.NAMES[i], i + 1);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Ui.dp(getContext(), 4);
            tabs.addView(tab, lp);
        }
    }

    private TextView tab(String label, final int index) {
        boolean active = index == category;
        TextView tv = Ui.text(getContext(), label, 13,
                active ? theme.onAccent : theme.muted, active);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(Ui.dp(getContext(), 10), Ui.dp(getContext(), 7),
                Ui.dp(getContext(), 10), Ui.dp(getContext(), 7));
        tv.setBackground(Ui.rounded(getContext(),
                active ? theme.accentFill() : theme.special,
                active ? theme.accent : theme.border, 12, 1));
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                select(index);
            }
        });
        return tv;
    }

    private void select(int index) {
        category = index;
        refreshTabs();
        refreshGrid();
    }

    private void refreshGrid() {
        if (grid == null) return;
        String[] items = itemsFor(category);
        grid.setItems(items);
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    private static void detach(View view) {
        ViewParent parent = view.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(view);
        }
    }
}
