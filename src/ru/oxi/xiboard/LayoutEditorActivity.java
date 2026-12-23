package ru.oxi.xiboard;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Визуальный редактор пользовательской раскладки: все страницы и клавиши. */
public class LayoutEditorActivity extends Activity {

    private static final int[] PAGES = {
            KeyboardLayout.PAGE_LETTERS, KeyboardLayout.PAGE_SYMBOLS,
            KeyboardLayout.PAGE_SYMBOLS2, KeyboardLayout.PAGE_EMOJI
    };
    private static final String[] PAGE_NAMES = {"Буквы", "123", "#+=", "\uD83D\uDE00"};
    private static final String[] ACTION_NAMES = {
            "буква", "пробел", "enter", "backspace", "shift", "язык",
            "123", "АБВ", "эмодзи", "#+=", "123 (симв.)"
    };
    private static final int[] ACTION_VALUES = {
            KeyboardLayout.A_CHAR, KeyboardLayout.A_SPACE,
            KeyboardLayout.A_ENTER, KeyboardLayout.A_BACKSPACE,
            KeyboardLayout.A_SHIFT, KeyboardLayout.A_LANG,
            KeyboardLayout.A_SYMBOLS, KeyboardLayout.A_ABC,
            KeyboardLayout.A_EMOJI, KeyboardLayout.A_SYMBOLS2,
            KeyboardLayout.A_SYMBOLS1
    };

    private Theme theme;
    private LayoutStore store;
    private String editId;
    private String baseLang = "ru";
    private String dictLang = "ru";
    private String presetName;
    private EditText nameInput;
    private LinearLayout rowsBox;
    private LinearLayout pagesBar;
    private TextView warningView;
    private final Map<Integer, List<List<KeyboardLayout.Key>>> pages =
            new LinkedHashMap<>();
    private int page = KeyboardLayout.PAGE_LETTERS;
    private boolean shift = true;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        theme = Prefs.uiTheme(this);
        store = new LayoutStore(this);
        store.load();
        editId = getIntent().getStringExtra("id");
        String seedLang = getIntent().getStringExtra("seedLang");
        String seedName = getIntent().getStringExtra("seedName");

        KeyboardLayout.Custom source = editId == null
                ? null : KeyboardLayout.custom("custom:" + editId);
        if (source != null) {
            shift = source.shift;
            baseLang = source.dict == null ? "ru" : source.dict;
            dictLang = source.dict;
            copyInto(source.rows, KeyboardLayout.PAGE_LETTERS);
            for (int p : PAGES) {
                if (p == KeyboardLayout.PAGE_LETTERS) continue;
                List<List<KeyboardLayout.Key>> own = source.page(p);
                if (own != null && !own.isEmpty()) copyInto(own, p);
            }
        } else if (seedLang != null) {
            // Копия встроенной раскладки: все четыре страницы как в оригинале,
            // чтобы клавиатура сразу выглядела и вела себя так же.
            editId = null;
            baseLang = seedLang;
            dictLang = seedLang;
            shift = KeyboardLayout.shift(seedLang);
            presetName = seedName == null || seedName.trim().isEmpty()
                    ? KeyboardLayout.name(seedLang) + " (моя)"
                    : seedName;
            boolean numberRow = Prefs.b(this, Prefs.NUMBER_ROW, false);
            for (int p : PAGES) {
                copyInto(KeyboardLayout.rows(seedLang, p, false, numberRow,
                        "\u2192", EmojiStore.recent(this)), p);
            }
        } else {
            editId = null;
            List<List<KeyboardLayout.Key>> defaults = KeyboardLayout.rows(
                    "ru", KeyboardLayout.PAGE_LETTERS, false,
                    Prefs.b(this, Prefs.NUMBER_ROW, false), "\u2192");
            copyInto(defaults, KeyboardLayout.PAGE_LETTERS);
        }
        ensurePages();
        build();
    }

    private void copyInto(List<List<KeyboardLayout.Key>> source, int p) {
        pages.put(p, copyRows(source));
    }

    private List<List<KeyboardLayout.Key>> copyRows(
            List<List<KeyboardLayout.Key>> source) {
        List<List<KeyboardLayout.Key>> out = new ArrayList<>();
        if (source == null) return out;
        for (List<KeyboardLayout.Key> row : source) {
            out.add(new ArrayList<>(row));
        }
        return out;
    }

    private void ensurePages() {
        for (int p : PAGES) {
            List<List<KeyboardLayout.Key>> rows = pages.get(p);
            if (rows != null && !rows.isEmpty()) continue;
            int total = pages.get(KeyboardLayout.PAGE_LETTERS) == null
                    ? 4 : pages.get(KeyboardLayout.PAGE_LETTERS).size();
            pages.put(p, copyRows(KeyboardLayout.defaultPage(
                    p, total, "РУ", "\u2192", EmojiStore.recent(this))));
        }
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(theme.bg);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Ui.dp(this, 16), Ui.dp(this, 14),
                Ui.dp(this, 16), Ui.dp(this, 30));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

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

        TextView title = Ui.text(this, "Раскладка", 24, theme.text, true);
        title.setPadding(Ui.dp(this, 12), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView save = Ui.pill(this, "Сохранить", theme, true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
            }
        });
        header.addView(save);
        page.addView(header);

        nameInput = field("название", editId == null
                ? (presetName == null ? "Новая раскладка" : presetName)
                : KeyboardLayout.name("custom:" + editId), InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 14);
        page.addView(nameInput, nlp);

        TextView hint = Ui.text(this,
                "Меняй всё: страницы, ряды, порядок клавиш, вес, фиксированную "
                        + "ширину, надписи, долгое нажатие и действие. Нижний ряд — "
                        + "такой же ряд, как остальные.",
                12, theme.muted, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        hint.setLineSpacing(Ui.dp(this, 3), 1f);
        page.addView(hint);

        page.addView(Ui.switchRow(this, "Shift", "заглавные буквы", shift, theme,
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            android.widget.CompoundButton button, boolean checked) {
                        shift = checked;
                    }
                }));

        page.addView(Ui.label(this, "Страница", theme));
        pagesBar = new LinearLayout(this);
        pagesBar.setOrientation(LinearLayout.VERTICAL);
        page.addView(pagesBar);

        warningView = Ui.text(this, "", 12, theme.amber, false);
        warningView.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
        warningView.setLineSpacing(Ui.dp(this, 3), 1f);
        page.addView(warningView);

        rowsBox = new LinearLayout(this);
        rowsBox.setOrientation(LinearLayout.VERTICAL);
        page.addView(rowsBox);

        LinearLayout tools = Ui.row(this);
        tools.setPadding(0, Ui.dp(this, 8), 0, 0);

        TextView addRow = Ui.pill(this, "Добавить ряд", theme, false);
        addRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                addRow();
            }
        });
        tools.addView(addRow);

        TextView resetPage = Ui.pill(this, "Сбросить страницу", theme, false);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = Ui.dp(this, 6);
        resetPage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirmResetPage();
            }
        });
        tools.addView(resetPage, rlp);
        page.addView(tools);

        if (editId != null) {
            TextView delete = Ui.pill(this, "Удалить раскладку", theme, false);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Ui.dp(this, 18);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    confirmDelete();
                }
            });
            page.addView(delete, dlp);
        }

        setContentView(scroll);
        applyWindow();
        renderPage();
    }

    private void renderPagesBar() {
        if (pagesBar == null) return;
        pagesBar.removeAllViews();
        LinearLayout line = null;
        for (int i = 0; i < PAGES.length; i++) {
            if (i % 2 == 0) {
                line = Ui.row(this);
                if (i > 0) line.setPadding(0, Ui.dp(this, 5), 0, 0);
                pagesBar.addView(line);
            }
            final int value = PAGES[i];
            TextView chip = Ui.pill(this, PAGE_NAMES[i], theme, value == page);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    page = value;
                    renderPage();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 != 0) lp.leftMargin = Ui.dp(this, 6);
            line.addView(chip, lp);
        }
    }

    private void renderPage() {
        renderPagesBar();
        if (rowsBox == null) return;
        rowsBox.removeAllViews();
        List<List<KeyboardLayout.Key>> rows = pages.get(page);
        if (rows == null) {
            rows = new ArrayList<>();
            pages.put(page, rows);
        }

        for (int r = 0; r < rows.size(); r++) {
            final int rowIndex = r;
            LinearLayout header = Ui.row(this);
            header.setPadding(0, Ui.dp(this, 8), 0, 0);

            TextView title = Ui.text(this, "Ряд " + (r + 1), 12,
                    theme.muted, true);
            header.addView(title, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (r > 0) header.addView(mini("\u2191", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Collections.swap(pages.get(page), rowIndex, rowIndex - 1);
                    renderPage();
                }
            }));
            if (r < rows.size() - 1) {
                LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                gap.leftMargin = Ui.dp(this, 4);
                TextView down = mini("\u2193", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Collections.swap(pages.get(page), rowIndex, rowIndex + 1);
                        renderPage();
                    }
                });
                header.addView(down, gap);
            }
            LinearLayout.LayoutParams delGap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            delGap.leftMargin = Ui.dp(this, 4);
            TextView del = mini("\u2715", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    List<List<KeyboardLayout.Key>> rowsNow = pages.get(page);
                    if (rowsNow.size() <= 1) {
                        Ui.toast(LayoutEditorActivity.this,
                                "в странице должен остаться ряд");
                        return;
                    }
                    rowsNow.remove(rowIndex);
                    renderPage();
                }
            });
            header.addView(del, delGap);
            rowsBox.addView(header);

            HorizontalScrollView scroller = new HorizontalScrollView(this);
            scroller.setHorizontalScrollBarEnabled(false);
            LinearLayout keyLine = new LinearLayout(this);
            keyLine.setOrientation(LinearLayout.HORIZONTAL);
            keyLine.setPadding(0, Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 2));

            List<KeyboardLayout.Key> keys = rows.get(r);
            for (int i = 0; i < keys.size(); i++) {
                final int keyIndex = i;
                KeyboardLayout.Key key = keys.get(i);
                TextView view = keyView(key);
                view.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        editKey(rowIndex, keyIndex);
                    }
                });
                float widthDp = key.fixed > 0
                        ? key.fixed : Math.max(1f, key.weight) * 30f;
                int width = Ui.dp(this, Math.max(38f, Math.min(220f, widthDp)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        width, Ui.dp(this, 48));
                lp.leftMargin = Ui.dp(this, 2);
                lp.rightMargin = Ui.dp(this, 2);
                keyLine.addView(view, lp);
            }

            TextView plus = Ui.text(this, "+", 18, theme.accent, true);
            plus.setGravity(Gravity.CENTER);
            plus.setBackground(Ui.rounded(this, Color.TRANSPARENT,
                    theme.border, 3, 1));
            plus.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    editKey(rowIndex, -1);
                }
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 38), Ui.dp(this, 48));
            plp.leftMargin = Ui.dp(this, 2);
            keyLine.addView(plus, plp);

            scroller.addView(keyLine, new HorizontalScrollView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            rowsBox.addView(scroller);
        }

        updateWarning(rows);
    }

    private TextView mini(String text, View.OnClickListener click) {
        TextView view = Ui.text(this, text, 14, theme.text, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(Ui.dp(this, 9), Ui.dp(this, 3),
                Ui.dp(this, 9), Ui.dp(this, 3));
        view.setBackground(Ui.rounded(this, theme.key, theme.border, 3, 1));
        view.setOnClickListener(click);
        return view;
    }

    private TextView keyView(KeyboardLayout.Key key) {
        boolean special = key.action != KeyboardLayout.A_CHAR;
        String label = key.label;
        if (label.isEmpty()) label = actionDefaultLabel(key.action);
        if (label.isEmpty()) label = "\u2205";
        TextView view = Ui.text(this, label, special ? 11 : 15,
                key.action == KeyboardLayout.A_SPACE ? theme.muted : theme.text,
                special);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        view.setBackground(Ui.rounded(this,
                special ? theme.special : theme.key,
                theme.border, 3, 1));
        return view;
    }

    private void updateWarning(List<List<KeyboardLayout.Key>> currentPageRows) {
        if (warningView == null) return;
        StringBuilder b = new StringBuilder();
        List<List<KeyboardLayout.Key>> letters = pages.get(KeyboardLayout.PAGE_LETTERS);
        boolean space = hasAction(letters, KeyboardLayout.A_SPACE);
        boolean enter = hasAction(letters, KeyboardLayout.A_ENTER);
        boolean backspace = hasAction(letters, KeyboardLayout.A_BACKSPACE);
        if (!space) b.append("В буквах нет пробела. ");
        if (!enter) b.append("В буквах нет Enter. ");
        if (!backspace) b.append("В буквах нет Backspace. ");
        int base = letters == null ? 0 : letters.size();
        for (int p : PAGES) {
            List<List<KeyboardLayout.Key>> rows = pages.get(p);
            int n = rows == null ? 0 : rows.size();
            if (n != base) {
                b.append("Страница «").append(pageName(p))
                        .append("»: ").append(n)
                        .append(" ряд(ов), а буквы: ").append(base)
                        .append(". Высота страниц будет разной. ");
                break;
            }
        }
        warningView.setText(b.toString().trim());
        warningView.setVisibility(b.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private boolean hasAction(List<List<KeyboardLayout.Key>> rows, int action) {
        if (rows == null) return false;
        for (List<KeyboardLayout.Key> row : rows) {
            for (KeyboardLayout.Key key : row) {
                if (key.action == action) return true;
            }
        }
        return false;
    }

    private String pageName(int p) {
        for (int i = 0; i < PAGES.length; i++) {
            if (PAGES[i] == p) return PAGE_NAMES[i];
        }
        return "?";
    }

    private void addRow() {
        List<List<KeyboardLayout.Key>> rows = pages.get(page);
        if (rows == null) return;
        String label = page == KeyboardLayout.PAGE_EMOJI ? "\uD83D\uDE42"
                : page == KeyboardLayout.PAGE_LETTERS ? "а" : "+";
        List<KeyboardLayout.Key> row = new ArrayList<>();
        row.add(new KeyboardLayout.Key(KeyboardLayout.A_CHAR,
                label, label, 1f, null, null, KeyboardLayout.ICON_NONE));
        rows.add(row);
        renderPage();
    }

    private void editKey(final int rowIndex, final int keyIndex) {
        if (rowIndex < 0 || rowIndex >= pages.get(page).size()) return;
        final KeyboardLayout.Key source = keyIndex < 0
                ? new KeyboardLayout.Key(KeyboardLayout.A_CHAR, "", "", 1f,
                        null, null, KeyboardLayout.ICON_NONE)
                : pages.get(page).get(rowIndex).get(keyIndex);

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroller = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18),
                Ui.dp(this, 18), Ui.dp(this, 14));
        box.setBackground(Ui.rounded(this, theme.key, theme.border, 3, 1));
        scroller.addView(box, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        box.addView(Ui.text(this, keyIndex < 0 ? "Новая клавиша" : "Клавиша",
                20, theme.text, true));

        final EditText label = field("надпись", source.label,
                InputType.TYPE_CLASS_TEXT);
        final EditText output = field("ввод", source.output,
                InputType.TYPE_CLASS_TEXT);
        final EditText longLabel = field("надпись долгого нажатия",
                source.longLabel == null ? "" : source.longLabel,
                InputType.TYPE_CLASS_TEXT);
        final EditText longOutput = field("ввод долгого нажатия",
                source.longOutput == null ? "" : source.longOutput,
                InputType.TYPE_CLASS_TEXT);
        final EditText weight = field("вес", String.valueOf(source.weight),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText fixed = field("фиксированная ширина, dp (0 — гибкая)",
                source.fixed > 0 ? String.valueOf(source.fixed) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText fillColor = field("цвет фона, #RRGGBB (пусто — тема)",
                source.fillColor == 0 ? "" : colorText(source.fillColor),
                InputType.TYPE_CLASS_TEXT);
        final EditText textColor = field("цвет текста, #RRGGBB (пусто — тема)",
                source.textColor == 0 ? "" : colorText(source.textColor),
                InputType.TYPE_CLASS_TEXT);
        final EditText textSize = field("размер текста, % (пусто — общий)",
                source.textSize > 0 ? String.valueOf(source.textSize) : "",
                InputType.TYPE_CLASS_NUMBER);

        addField(box, "надпись", label);
        addField(box, "что вводит", output);
        addField(box, "надпись при долгом нажатии", longLabel);
        addField(box, "что вводит долгое нажатие", longOutput);
        addField(box, "вес (ширина в гибком ряду)", weight);
        addField(box, "фиксированная ширина", fixed);
        addField(box, "цвет фона", fillColor);
        addField(box, "цвет текста", textColor);
        addField(box, "размер текста", textSize);

        final int[] action = {source.action};
        final boolean[] emojiIcon = {source.icon == KeyboardLayout.ICON_EMOJI};
        final LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        box.addView(Ui.text(this, "действие", 12, theme.muted, false));
        box.addView(actions);

        final Runnable renderActions = new Runnable() {
            @Override public void run() {
                actions.removeAllViews();
                LinearLayout line = null;
                for (int i = 0; i < ACTION_NAMES.length; i++) {
                    if (i % 3 == 0) {
                        line = Ui.row(LayoutEditorActivity.this);
                        line.setPadding(0, Ui.dp(LayoutEditorActivity.this, 3), 0, 0);
                        actions.addView(line);
                    }
                    final int value = ACTION_VALUES[i];
                    TextView pill = Ui.pill(LayoutEditorActivity.this,
                            ACTION_NAMES[i], theme, action[0] == value);
                    pill.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            action[0] = value;
                            run();
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.rightMargin = Ui.dp(LayoutEditorActivity.this, 4);
                    line.addView(pill, lp);
                }
            }
        };
        renderActions.run();

        final TextView iconToggle = Ui.pill(this,
                emojiIcon[0] ? "иконка: смайлик" : "иконка: нет", theme, emojiIcon[0]);
        iconToggle.setGravity(Gravity.CENTER);
        iconToggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                emojiIcon[0] = !emojiIcon[0];
                iconToggle.setText(emojiIcon[0]
                        ? "иконка: смайлик" : "иконка: нет");
                iconToggle.setBackground(Ui.rounded(LayoutEditorActivity.this,
                        emojiIcon[0] ? theme.accentFill() : Color.TRANSPARENT,
                        emojiIcon[0] ? theme.accentStroke() : theme.accent, 3, 1));
                iconToggle.setTextColor(emojiIcon[0]
                        ? theme.accentText() : theme.accent);
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = Ui.dp(this, 8);
        box.addView(iconToggle, ilp);

        LinearLayout editTools = Ui.row(this);
        editTools.setPadding(0, Ui.dp(this, 12), 0, 0);
        if (keyIndex >= 0) {
            if (keyIndex > 0) {
                TextView left = mini("\u25C0", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Collections.swap(pages.get(page).get(rowIndex),
                                keyIndex, keyIndex - 1);
                        renderPage();
                        d.dismiss();
                    }
                });
                editTools.addView(left);
            }
            if (keyIndex < pages.get(page).get(rowIndex).size() - 1) {
                LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                gap.leftMargin = Ui.dp(this, 5);
                TextView right = mini("\u25B6", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Collections.swap(pages.get(page).get(rowIndex),
                                keyIndex, keyIndex + 1);
                        renderPage();
                        d.dismiss();
                    }
                });
                editTools.addView(right, gap);
            }
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = Ui.dp(this, 5);
            TextView del = Ui.pill(this, "Удалить", theme, false);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pages.get(page).get(rowIndex).remove(keyIndex);
                    if (pages.get(page).get(rowIndex).isEmpty()) {
                        pages.get(page).remove(rowIndex);
                    }
                    if (pages.get(page).isEmpty()) {
                        List<List<KeyboardLayout.Key>> def =
                                KeyboardLayout.defaultPage(page, 4, "РУ", "\u2192",
                                        EmojiStore.recent(LayoutEditorActivity.this));
                        pages.put(page, copyRows(def));
                    }
                    renderPage();
                    d.dismiss();
                }
            });
            editTools.addView(del, gap);
        }
        box.addView(editTools);

        LinearLayout buttons = Ui.row(this);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(0, Ui.dp(this, 12), 0, 0);
        TextView cancel = Ui.pill(this, "Отмена", theme, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
            }
        });
        buttons.addView(cancel);

        TextView ok = Ui.pill(this, "Сохранить", theme, true);
        LinearLayout.LayoutParams okGap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        okGap.leftMargin = Ui.dp(this, 6);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String l = label.getText().toString();
                String o = output.getText().toString();
                String ll = longLabel.getText().toString();
                String lo = longOutput.getText().toString();
                float w = parseWeight(weight.getText().toString());
                float f = parseFixed(fixed.getText().toString());
                Integer fc = parseColor(fillColor.getText().toString());
                Integer tc = parseColor(textColor.getText().toString());
                int ts = parseInt(textSize.getText().toString(), 0, 200);
                if (!fillColor.getText().toString().trim().isEmpty() && fc == null) {
                    Ui.toast(LayoutEditorActivity.this, "цвет фона: #RRGGBB");
                    return;
                }
                if (!textColor.getText().toString().trim().isEmpty() && tc == null) {
                    Ui.toast(LayoutEditorActivity.this, "цвет текста: #RRGGBB");
                    return;
                }
                int a = action[0];
                if (a == KeyboardLayout.A_CHAR && l.isEmpty() && o.isEmpty()) {
                    Ui.toast(LayoutEditorActivity.this,
                            "нужна надпись или ввод");
                    return;
                }
                if (l.isEmpty()) l = actionDefaultLabel(a);
                if (l.isEmpty()) l = o;
                if (o.isEmpty()) {
                    o = a == KeyboardLayout.A_SPACE ? " " : l;
                }
                String oldLabel = ll.isEmpty() ? null : ll;
                String oldOutput = lo.isEmpty() ? null : lo;
                // Если поля долгого нажатия не меняли, сохраняем все
                // варианты (например, полный набор знаков HeliBoard).
                String[] keepAlts = null;
                String[] keepAltLabels = null;
                if (source.alts != null && source.alts.length > 0
                        && Objects.equals(oldLabel, source.longLabel)
                        && Objects.equals(oldOutput, source.longOutput)) {
                    keepAlts = source.alts;
                    keepAltLabels = source.altLabels;
                }
                KeyboardLayout.Key key = keepAlts != null
                        ? new KeyboardLayout.Key(a, l, o, w,
                                source.longLabel, source.longOutput,
                                (emojiIcon[0] || a == KeyboardLayout.A_EMOJI)
                                        ? KeyboardLayout.ICON_EMOJI
                                        : KeyboardLayout.ICON_NONE,
                                f, fc == null ? 0 : fc, tc == null ? 0 : tc, ts,
                                keepAltLabels, keepAlts)
                        : new KeyboardLayout.Key(a, l, o, w,
                                oldLabel, oldOutput,
                                (emojiIcon[0] || a == KeyboardLayout.A_EMOJI)
                                        ? KeyboardLayout.ICON_EMOJI
                                        : KeyboardLayout.ICON_NONE,
                                f, fc == null ? 0 : fc, tc == null ? 0 : tc, ts);
                List<KeyboardLayout.Key> row = pages.get(page).get(rowIndex);
                if (keyIndex < 0) row.add(key);
                else row.set(keyIndex, key);
                renderPage();
                d.dismiss();
            }
        });
        buttons.addView(ok, okGap);
        box.addView(buttons);

        d.setContentView(scroller);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.6f);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (w != null) {
            int width = getResources().getDisplayMetrics().widthPixels;
            int height = getResources().getDisplayMetrics().heightPixels;
            w.setLayout(Math.round(width * 0.94f), Math.round(height * 0.88f));
        }
    }

    private void addField(LinearLayout box, String hint, EditText input) {
        TextView label = Ui.text(this, hint, 12, theme.muted, false);
        label.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(label);
        box.addView(input);
    }

    private EditText field(String hint, String text, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(theme.muted);
        e.setTextColor(theme.text);
        e.setTextSize(15);
        e.setTypeface(Ui.regular(this));
        e.setInputType(type);
        e.setSingleLine(true);
        e.setText(text);
        e.setPadding(Ui.dp(this, 10), Ui.dp(this, 8),
                Ui.dp(this, 10), Ui.dp(this, 8));
        e.setBackground(Ui.rounded(this, theme.bg, theme.border, 3, 1));
        return e;
    }

    private float parseWeight(String raw) {
        try {
            float v = Float.parseFloat(raw.trim().replace(',', '.'));
            if (v < 0.4f) v = 0.4f;
            if (v > 8f) v = 8f;
            return v;
        } catch (Exception e) {
            return 1f;
        }
    }

    private float parseFixed(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0f;
        try {
            float v = Float.parseFloat(raw.trim().replace(',', '.'));
            if (v < 0) v = 0;
            if (v > 200) v = 200;
            return v;
        } catch (Exception e) {
            return 0f;
        }
    }

    private int parseInt(String raw, int min, int max) {
        if (raw == null || raw.trim().isEmpty()) return 0;
        try {
            int v = Integer.parseInt(raw.trim());
            if (v < min) v = min;
            if (v > max) v = max;
            return v;
        } catch (Exception e) {
            return 0;
        }
    }

    private Integer parseColor(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;
        if (!s.startsWith("#")) s = "#" + s;
        try {
            return Color.parseColor(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String colorText(int color) {
        int alpha = (color >>> 24) & 0xFF;
        if (alpha == 0xFF) return String.format("#%06X", color & 0xFFFFFF);
        return String.format("#%08X", color);
    }

    private String actionDefaultLabel(int action) {
        switch (action) {
            case KeyboardLayout.A_SPACE: return "\u043F\u0440\u043E\u0431\u0435\u043B";
            case KeyboardLayout.A_ENTER: return "\u2192";
            case KeyboardLayout.A_BACKSPACE: return "\u2190";
            case KeyboardLayout.A_SHIFT: return "\u2191";
            case KeyboardLayout.A_LANG: return "\u042F\u0417";
            case KeyboardLayout.A_SYMBOLS: return "123";
            case KeyboardLayout.A_ABC: return "\u0410\u0411\u0412";
            case KeyboardLayout.A_EMOJI: return "";
            case KeyboardLayout.A_SYMBOLS2: return "#+=";
            case KeyboardLayout.A_SYMBOLS1: return "123";
            default: return "";
        }
    }

    private void confirmResetPage() {
        Ui.confirm(this, theme, "Сбросить страницу?",
                "Все ряды и клавиши этой страницы вернутся к стандартным.",
                "Сбросить", new Runnable() {
                    @Override public void run() {
                        pages.put(page, copyRows(KeyboardLayout.rows(
                                baseLang, page, false,
                                Prefs.b(LayoutEditorActivity.this,
                                        Prefs.NUMBER_ROW, false), "\u2192",
                                EmojiStore.recent(LayoutEditorActivity.this))));
                        renderPage();
                    }
                });
    }

    private void save() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            Ui.toast(this, "нужно название");
            return;
        }
        for (int p : PAGES) {
            List<List<KeyboardLayout.Key>> rows = pages.get(p);
            if (rows == null || rows.isEmpty()) {
                page = p;
                renderPage();
                Ui.toast(this, "на странице «" + pageName(p) + "» нужен ряд");
                return;
            }
        }
        KeyboardLayout.Custom source = new KeyboardLayout.Custom(
                editId, name, shift, pages.get(KeyboardLayout.PAGE_LETTERS),
                pages, false, dictLang);
        KeyboardLayout.Custom saved = store.save(source);
        if (saved == null) {
            Ui.toast(this, "не сохранилось");
            return;
        }
        Prefs.setLang(this, "custom:" + saved.id);
        Ui.toast(this, "сохранено");
        finish();
    }

    private void confirmDelete() {
        Ui.confirm(this, theme, "Удалить раскладку?",
                "Раскладка будет удалена. Если она выбрана, клавиатура вернётся к русской.",
                "Удалить", new Runnable() {
                    @Override public void run() {
                        store.delete(editId);
                        if (Prefs.lang(LayoutEditorActivity.this)
                                .equals("custom:" + editId)) {
                            Prefs.setLang(LayoutEditorActivity.this, "ru");
                        }
                        finish();
                    }
                });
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
}
