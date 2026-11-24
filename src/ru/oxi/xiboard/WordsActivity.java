package ru.oxi.xiboard;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Личный словарь: поиск, добавление, удаление. */
public class WordsActivity extends Activity {

    private Theme theme;
    private ListView list;
    private TextView emptyView;
    private TextView countView;
    private EditText search;
    private EditText addInput;
    private final List<Entry> items = new ArrayList<>();
    private Adapter adapter;

    private static final class Entry {
        final String word;
        final int count;
        Entry(String word, int count) {
            this.word = word;
            this.count = count;
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        theme = Theme.of(Prefs.theme(this), Prefs.accent(this));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.bg);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 14),
                Ui.dp(this, 16), Ui.dp(this, 14));

        LinearLayout header = Ui.row(this);
        TextView back = Ui.pill(this, "\u2039", theme, false);
        back.setTextSize(22);
        back.setPadding(Ui.dp(this, 14), Ui.dp(this, 4),
                Ui.dp(this, 14), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        });
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(Ui.dp(this, 12), 0, 0, 0);
        TextView title = Ui.text(this, "Мои слова", 26, theme.text, true);
        titles.addView(title);
        countView = Ui.text(this, "", 12, theme.muted, false);
        titles.addView(countView);
        header.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        search = input("поиск", InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 14);
        root.addView(search, slp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                refresh();
            }
            @Override public void afterTextChanged(Editable s) { }
        });

        LinearLayout addRow = Ui.row(this);
        addInput = input("новое слово", InputType.TYPE_CLASS_TEXT);
        addInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        final EditText add = addInput;
        addRow.addView(add, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView plus = Ui.pill(this, "+", theme, true);
        plus.setTextSize(20);
        plus.setPadding(Ui.dp(this, 18), Ui.dp(this, 6),
                Ui.dp(this, 18), Ui.dp(this, 8));
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                addWord(add.getText().toString());
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 8);
        addRow.addView(plus, gap);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(this, 8);
        root.addView(addRow, alp);
        add.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId,
                                                    android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    addWord(add.getText().toString());
                    return true;
                }
                return false;
            }
        });

        FrameLayout wrap = new FrameLayout(this);
        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setBackgroundColor(Color.TRANSPARENT);
        list.setPadding(0, Ui.dp(this, 8), 0, 0);
        list.setClipToPadding(false);
        adapter = new Adapter();
        list.setAdapter(adapter);
        wrap.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        emptyView = Ui.text(this, "", 14, theme.muted, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLineSpacing(Ui.dp(this, 4), 1f);
        emptyView.setPadding(Ui.dp(this, 20), Ui.dp(this, 30),
                Ui.dp(this, 20), Ui.dp(this, 30));
        wrap.addView(emptyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        wlp.topMargin = Ui.dp(this, 8);
        root.addView(wrap, wlp);

        setContentView(root);
        applyWindow();
        refresh();
    }

    private EditText input(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(theme.muted);
        e.setTextColor(theme.text);
        e.setTextSize(15);
        e.setTypeface(Ui.regular(this));
        e.setInputType(type);
        e.setSingleLine(true);
        e.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 10));
        e.setBackground(Ui.rounded(this, theme.key, theme.border, 12, 1));
        return e;
    }

    private void applyWindow() {
        Window w = getWindow();
        w.setStatusBarColor(theme.bg);
        w.setNavigationBarColor(theme.bg);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (theme.light) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    private void addWord(String raw) {
        String w = raw == null ? "" : raw.trim();
        if (w.length() < 2) {
            Ui.toast(this, "слово слишком короткое");
            return;
        }
        if (!WordStore.add(this, w)) {
            Ui.toast(this, "только буквы, 2–32 символа");
            return;
        }
        Ui.toast(this, "добавлено: " + WordUtil.normalize(w));
        addInput.setText("");
        refresh();
    }

    private void refresh() {
        Map<String, Integer> all = WordStore.all(this);
        String q = WordUtil.normalize(search.getText().toString().trim());
        items.clear();
        for (Map.Entry<String, Integer> e : all.entrySet()) {
            if (!q.isEmpty() && !e.getKey().contains(q)) continue;
            items.add(new Entry(e.getKey(), e.getValue()));
        }
        Collections.sort(items, new Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) {
                int c = Integer.compare(b.count, a.count);
                return c != 0 ? c : a.word.compareTo(b.word);
            }
        });
        adapter.notifyDataSetChanged();

        int total = all.size();
        countView.setText(total + " " + plural(total, "слово", "слова", "слов"));
        boolean empty = items.isEmpty();
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            if (!q.isEmpty()) {
                emptyView.setText("ничего не найдено");
            } else {
                emptyView.setText("нет слов\n\nСлова добавляются после ввода или вручную.");
            }
        }
    }

    private static String plural(int n, String one, String few, String many) {
        int m10 = n % 10, m100 = n % 100;
        if (m10 == 1 && m100 != 11) return one;
        if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few;
        return many;
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() {
            return items.size();
        }
        @Override public Object getItem(int position) {
            return items.get(position);
        }
        @Override public long getItemId(int position) {
            return position;
        }
        @Override public View getView(int position, View old, ViewGroup parent) {
            final Entry e = items.get(position);

            LinearLayout box = new LinearLayout(WordsActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);

            LinearLayout row = Ui.row(WordsActivity.this);
            row.setPadding(0, Ui.dp(WordsActivity.this, 9),
                    0, Ui.dp(WordsActivity.this, 9));

            TextView word = Ui.text(WordsActivity.this, e.word, 17,
                    theme.text, false);
            row.addView(word, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView count = Ui.text(WordsActivity.this, "×" + e.count, 12,
                    theme.muted, false);
            count.setPadding(0, 0, Ui.dp(WordsActivity.this, 8), 0);
            row.addView(count);

            TextView del = Ui.text(WordsActivity.this, "×", 18, theme.accent, false);
            del.setGravity(Gravity.CENTER);
            del.setPadding(Ui.dp(WordsActivity.this, 8), 0,
                    Ui.dp(WordsActivity.this, 8), 0);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    WordStore.remove(WordsActivity.this, e.word);
                    refresh();
                }
            });
            row.addView(del);
            box.addView(row);

            View line = new View(WordsActivity.this);
            line.setBackgroundColor(theme.border);
            box.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1,
                    Ui.dp(WordsActivity.this, 0.7f))));
            return box;
        }
    }
}
