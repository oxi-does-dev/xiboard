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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Визуальный редактор пользовательской раскладки. */
public class LayoutEditorActivity extends Activity {

    private Theme theme;
    private LayoutStore store;
    private String editId;
    private EditText nameInput;
    private LinearLayout rowsBox;
    private final List<List<KeyboardLayout.Key>> rows = new ArrayList<>();
    private boolean shift = true;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        theme = Theme.of(Prefs.theme(this), Prefs.accent(this));
        store = new LayoutStore(this);
        store.load();
        editId = getIntent().getStringExtra("id");

        KeyboardLayout.Custom source = editId == null
                ? null : KeyboardLayout.custom("custom:" + editId);
        if (source != null) {
            shift = source.shift;
            for (List<KeyboardLayout.Key> row : source.rows) {
                rows.add(new ArrayList<>(row));
            }
        } else {
            editId = null;
            for (List<KeyboardLayout.Key> row : KeyboardLayout.rows(
                    "ru", KeyboardLayout.PAGE_LETTERS, false, false, "\u2192")) {
                rows.add(new ArrayList<>(row));
            }
        }

        build();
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

        nameInput = field("название", editId == null ? "Новая раскладка" : KeyboardLayout.name(
                "custom:" + editId), InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 14);
        page.addView(nameInput, nlp);

        TextView hint = Ui.text(this,
                "Клавиша открывает редактор. «+» добавляет клавишу в ряд.",
                12, theme.muted, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        page.addView(hint);

        page.addView(Ui.switchRow(this, "Shift", "заглавные буквы", shift, theme,
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            android.widget.CompoundButton button, boolean checked) {
                        shift = checked;
                    }
                }));

        rowsBox = new LinearLayout(this);
        rowsBox.setOrientation(LinearLayout.VERTICAL);
        page.addView(rowsBox);

        TextView addRow = Ui.pill(this, "Добавить ряд", theme, false);
        LinearLayout.LayoutParams arlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        arlp.topMargin = Ui.dp(this, 8);
        addRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<KeyboardLayout.Key> row = new ArrayList<>();
                row.add(new KeyboardLayout.Key(KeyboardLayout.A_CHAR,
                        "а", "а", 1f, null, null, KeyboardLayout.ICON_NONE));
                rows.add(row);
                renderRows();
            }
        });
        page.addView(addRow, arlp);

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
        renderRows();
    }

    private void renderRows() {
        if (rowsBox == null) return;
        rowsBox.removeAllViews();
        for (int r = 0; r < rows.size(); r++) {
            final int rowIndex = r;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));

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
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, Ui.dp(this, 50), Math.max(0.4f, key.weight));
                lp.leftMargin = Ui.dp(this, 2);
                lp.rightMargin = Ui.dp(this, 2);
                row.addView(view, lp);
            }

            TextView plus = Ui.text(this, "+", 18, theme.accent, true);
            plus.setGravity(Gravity.CENTER);
            plus.setBackground(Ui.rounded(this, Color.TRANSPARENT,
                    theme.border, 8, 1));
            plus.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    editKey(rowIndex, -1);
                }
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 34), Ui.dp(this, 50));
            plp.leftMargin = Ui.dp(this, 2);
            row.addView(plus, plp);
            rowsBox.addView(row);
        }
    }

    private TextView keyView(KeyboardLayout.Key key) {
        boolean special = key.action != KeyboardLayout.A_CHAR;
        TextView view = Ui.text(this, key.label, 15,
                key.action == KeyboardLayout.A_SPACE ? theme.muted : theme.text,
                special);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        view.setBackground(Ui.rounded(this,
                special ? theme.special : theme.key,
                theme.border, 8, 1));
        return view;
    }

    private void editKey(final int rowIndex, final int keyIndex) {
        if (rowIndex < 0 || rowIndex >= rows.size()) return;
        final KeyboardLayout.Key source = keyIndex < 0
                ? new KeyboardLayout.Key(KeyboardLayout.A_CHAR, "", "", 1f,
                        null, null, KeyboardLayout.ICON_NONE)
                : rows.get(rowIndex).get(keyIndex);

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18),
                Ui.dp(this, 18), Ui.dp(this, 14));
        box.setBackground(Ui.rounded(this, theme.key, theme.border, 16, 1));

        box.addView(Ui.text(this, keyIndex < 0 ? "Новая клавиша" : "Клавиша",
                20, theme.text, true));

        final EditText label = field("надпись", source.label, InputType.TYPE_CLASS_TEXT);
        final EditText output = field("ввод", source.output, InputType.TYPE_CLASS_TEXT);
        final EditText longOutput = field("долгое нажатие",
                source.longOutput == null ? "" : source.longOutput,
                InputType.TYPE_CLASS_TEXT);
        final EditText weight = field("вес", String.valueOf(source.weight),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        addField(box, "надпись", label);
        addField(box, "ввод", output);
        addField(box, "долгое нажатие", longOutput);
        addField(box, "вес", weight);

        final int[] action = {source.action};
        final LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        box.addView(Ui.text(this, "тип", 12, theme.muted, false));
        box.addView(actions);

        final Runnable renderActions = new Runnable() {
            @Override public void run() {
                actions.removeAllViews();
                String[] names = {"буква", "пробел", "enter", "backspace",
                        "shift", "язык", "123", "АБВ", "эмодзи"};
                int[] values = {KeyboardLayout.A_CHAR, KeyboardLayout.A_SPACE,
                        KeyboardLayout.A_ENTER, KeyboardLayout.A_BACKSPACE,
                        KeyboardLayout.A_SHIFT, KeyboardLayout.A_LANG,
                        KeyboardLayout.A_SYMBOLS, KeyboardLayout.A_ABC,
                        KeyboardLayout.A_EMOJI};
                LinearLayout line = null;
                for (int i = 0; i < names.length; i++) {
                    if (i % 3 == 0) {
                        line = Ui.row(LayoutEditorActivity.this);
                        line.setPadding(0, Ui.dp(LayoutEditorActivity.this, 3), 0, 0);
                        actions.addView(line);
                    }
                    final int value = values[i];
                    TextView pill = Ui.pill(LayoutEditorActivity.this, names[i], theme,
                            action[0] == value);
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

        LinearLayout buttons = Ui.row(this);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(0, Ui.dp(this, 14), 0, 0);
        if (keyIndex >= 0) {
            TextView del = Ui.pill(this, "Удалить", theme, false);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    rows.get(rowIndex).remove(keyIndex);
                    if (rows.get(rowIndex).isEmpty()) rows.remove(rowIndex);
                    renderRows();
                    d.dismiss();
                }
            });
            buttons.addView(del);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = Ui.dp(this, 6);
            TextView cancel = Ui.pill(this, "Отмена", theme, false);
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                }
            });
            buttons.addView(cancel, gap);
        } else {
            TextView cancel = Ui.pill(this, "Отмена", theme, false);
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                }
            });
            buttons.addView(cancel);
        }
        LinearLayout.LayoutParams okGap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        okGap.leftMargin = Ui.dp(this, 6);
        TextView ok = Ui.pill(this, "Сохранить", theme, true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String l = label.getText().toString();
                String o = output.getText().toString();
                String ll = longOutput.getText().toString();
                float w = parseWeight(weight.getText().toString());
                int a = action[0];
                if (a == KeyboardLayout.A_CHAR && l.isEmpty() && o.isEmpty()) {
                    Ui.toast(LayoutEditorActivity.this, "нужна надпись или ввод");
                    return;
                }
                if (l.isEmpty()) l = o;
                if (o.isEmpty()) {
                    o = a == KeyboardLayout.A_SPACE ? " " : l;
                }
                KeyboardLayout.Key key = new KeyboardLayout.Key(a,
                        l, o, w,
                        ll.isEmpty() ? null : ll,
                        ll.isEmpty() ? null : ll,
                        a == KeyboardLayout.A_EMOJI ? KeyboardLayout.ICON_EMOJI
                                : KeyboardLayout.ICON_NONE);
                if (keyIndex < 0) rows.get(rowIndex).add(key);
                else rows.get(rowIndex).set(keyIndex, key);
                renderRows();
                d.dismiss();
            }
        });
        buttons.addView(ok, okGap);
        box.addView(buttons);

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.6f);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (w != null) {
            int width = getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.round(width * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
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
        e.setBackground(Ui.rounded(this, theme.bg, theme.border, 10, 1));
        return e;
    }

    private float parseWeight(String raw) {
        try {
            float v = Float.parseFloat(raw.trim().replace(',', '.'));
            if (v < 0.4f) v = 0.4f;
            if (v > 6f) v = 6f;
            return v;
        } catch (Exception e) {
            return 1f;
        }
    }

    private void save() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            Ui.toast(this, "нужно название");
            return;
        }
        if (rows.isEmpty()) {
            Ui.toast(this, "нужен хотя бы один ряд");
            return;
        }
        KeyboardLayout.Custom source = new KeyboardLayout.Custom(
                editId, name, shift, rows);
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
