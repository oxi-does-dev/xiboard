package ru.oxi.xiboard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Настройки: тема, клавиши, ввод, словарь. */
public class SettingsActivity extends Activity {

    static final String EXTRA_ASK_MIC = "ask_mic";
    private static final int REQUEST_AUDIO = 72;
    private static final int REQUEST_IMPORT = 73;
    private static final int REQUEST_MODEL = 74;

    private SharedPreferences sp;
    private Theme theme;
    private int themeMode;
    private int accent;
    private boolean modelBusy;
    private volatile boolean destroyed;
    private TextView modelProgressView;

    private ScrollView scroll;
    private LinearLayout page;
    private TextView statusView;
    private TextView learnedView;
    private KeyboardPreview preview;
    private String shownLang;
    private String shownEnabled;
    private int shownCustoms;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        sp = Prefs.of(this);
        new LayoutStore(this).load();
        themeMode = Prefs.themeMode(this);
        accent = Prefs.accent(this);
        theme = Prefs.uiTheme(this);
        shownLang = Prefs.activeLang(this);
        shownEnabled = Prefs.enabledLangs(this).toString();
        shownCustoms = KeyboardLayout.customs().size();

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(theme.bg);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Ui.dp(this, 16), Ui.dp(this, 14),
                Ui.dp(this, 16), Ui.dp(this, 34));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(scroll);
        applyWindowColors();
        buildPage();

        if (getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_ASK_MIC, false)) {
            scroll.postDelayed(new Runnable() {
                @Override public void run() {
                    requestMic();
                }
            }, 350);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        new LayoutStore(this).load();
        Theme fresh = Prefs.uiTheme(this);
        if (fresh.signature() != theme.signature()) {
            theme = fresh;
            rebuild();
            return;
        }
        String lang = Prefs.activeLang(this);
        String enabled = Prefs.enabledLangs(this).toString();
        int customs = KeyboardLayout.customs().size();
        if (!lang.equals(shownLang) || !enabled.equals(shownEnabled)
                || customs != shownCustoms) {
            shownLang = lang;
            shownEnabled = enabled;
            shownCustoms = customs;
            rebuild();
            return;
        }
        updateStatus();
        updateLearned();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        super.onDestroy();
    }

    private void applyWindowColors() {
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

    private void rebuild() {
        int y = scroll.getScrollY();
        applyWindowColors();
        scroll.setBackgroundColor(theme.bg);
        page.removeAllViews();
        buildPage();
        final int keep = y;
        scroll.post(new Runnable() {
            @Override public void run() {
                scroll.scrollTo(0, keep);
            }
        });
    }

    private void buildPage() {
        page.removeAllViews();

        SpannableString logo = new SpannableString("xiboard");
        logo.setSpan(new ForegroundColorSpan(theme.accent), 0, 2,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView title = Ui.text(this, logo, 30, theme.text, true);
        page.addView(title);
        TextView sub = Ui.text(this, "НАСТРОЙКИ", 10,
                theme.muted, true);
        sub.setLetterSpacing(0.12f);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        page.addView(sub);

        View rule = new View(this);
        rule.setBackgroundColor(theme.border);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        rlp.topMargin = Ui.dp(this, 12);
        page.addView(rule, rlp);

        preview = new KeyboardPreview(this);
        preview.setTheme(theme);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 150));
        plp.topMargin = Ui.dp(this, 12);
        page.addView(preview, plp);

        addCard(connectionCard());
        addCard(layoutCard());
        addCard(themeCard());
        addCard(lookCard());
        addCard(colorsCard());
        addCard(keysCard());
        addCard(stripCard());
        addCard(voiceCard());
        addCard(handCard());
        addCard(floatingCard());
        addCard(inputCard());
        addCard(clipboardCard());
        addCard(dictionaryCard());
        addCard(toolsCard());
        addCard(aboutCard());
        updateStatus();
    }

    private void addCard(View card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 10);
        page.addView(card, lp);
    }

    // ------------------------------------------------------------ подключение

    private View connectionCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Подключение", theme));

        statusView = Ui.text(this, "", 15, theme.text, true);
        card.addView(statusView);

        TextView help = Ui.text(this,
                "Включить xiboard в настройках ввода и выбрать для поля ввода.",
                13, theme.muted, false);
        help.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        help.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(help);

        LinearLayout buttons = Ui.row(this);
        TextView open = Ui.pill(this, "Настройки ввода", theme, true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                } catch (Exception e) {
                    Ui.toast(SettingsActivity.this, "ошибка: " + e.getMessage());
                }
            }
        });
        TextView pick = Ui.pill(this, "Выбрать", theme, false);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                InputMethodManager imm = (InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 8);
        buttons.addView(open);
        buttons.addView(pick, gap);
        card.addView(buttons);
        return card;
    }

    private void updateStatus() {
        if (statusView == null) return;
        InputMethodManager imm = (InputMethodManager)
                getSystemService(INPUT_METHOD_SERVICE);
        boolean enabled = false;
        if (imm != null) {
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(info.getPackageName())) {
                    enabled = true;
                    break;
                }
            }
        }
        String selected = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        String id = getPackageName() + "/" + KeyboardService.class.getName();
        boolean active = selected != null && selected.equals(id);

        if (active) {
            statusView.setText("выбрана");
            statusView.setTextColor(theme.accent);
        } else if (enabled) {
            statusView.setText("включена, не выбрана");
            statusView.setTextColor(theme.amber);
        } else {
            statusView.setText("не включена");
            statusView.setTextColor(theme.red);
        }
    }

    private void updateLearned() {
        if (learnedView == null) return;
        int n = WordStore.count(this);
        learnedView.setText("Личных слов: " + n);
    }

    // ------------------------------------------------------------- раскладка

    private View layoutCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Раскладка", theme));

        final List<String> ids = Prefs.enabledLangs(this);
        String current = Prefs.activeLang(this);
        int selected = 0;
        for (int i = 0; i < ids.size(); i++) {
            if (ids.get(i).equals(current)) selected = i;
        }

        final Spinner spinner = new Spinner(this);
        spinner.setBackground(Ui.rounded(this, theme.bg, theme.border, 3, 1));
        spinner.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        spinner.setPopupBackgroundDrawable(
                Ui.rounded(this, theme.key, theme.border, 3, 1));
        spinner.setAdapter(new BaseAdapter() {
            @Override public int getCount() {
                return ids.size();
            }
            @Override public Object getItem(int position) {
                return ids.get(position);
            }
            @Override public long getItemId(int position) {
                return position;
            }
            @Override public View getView(int position, View old, ViewGroup parent) {
                return layoutName(ids.get(position), false);
            }
            @Override public View getDropDownView(int position, View old, ViewGroup parent) {
                return layoutName(ids.get(position), true);
            }
        });
        spinner.setSelection(selected, false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view,
                                                 int position, long id) {
                String value = ids.get(position);
                if (!value.equals(Prefs.lang(SettingsActivity.this))) {
                    Prefs.setLang(SettingsActivity.this, value);
                    shownLang = value;
                    rebuild();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        card.addView(spinner);

        TextView note = Ui.text(this,
                "Русский, английский и греческий: словарь и автозамена. Остальные: только ввод.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 12));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        LinearLayout buttons = Ui.row(this);
        TextView languages = Ui.pill(this, "Языки", theme, true);
        languages.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this,
                        LanguagesActivity.class));
            }
        });
        buttons.addView(languages);

        TextView create = Ui.pill(this, "Создать", theme, false);
        LinearLayout.LayoutParams createLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        createLp.leftMargin = Ui.dp(this, 8);
        create.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this,
                        LayoutEditorActivity.class));
            }
        });
        buttons.addView(create, createLp);
        card.addView(buttons);
        return card;
    }

    private TextView layoutName(String id, boolean dropDown) {
        String name = KeyboardLayout.name(id);
        if (!dropDown) name = name + "  \u25BE";
        TextView tv = Ui.text(this, name, 15, theme.text, false);
        tv.setPadding(Ui.dp(this, 10), Ui.dp(this, 10),
                Ui.dp(this, 10), Ui.dp(this, 10));
        if (dropDown) tv.setBackgroundColor(theme.key);
        return tv;
    }

    // ----------------------------------------------------------------- тема

    private View themeCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Тема", theme));

        card.addView(Ui.label(this, "Палитра", theme));
        LinearLayout palettes = new LinearLayout(this);
        palettes.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < Theme.NAMES.length; i += 2) {
            LinearLayout line = Ui.row(this);
            if (i > 0) line.setPadding(0, Ui.dp(this, 6), 0, 0);
            for (int j = i; j < Math.min(i + 2, Theme.NAMES.length); j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j > i) lp.leftMargin = Ui.dp(this, 6);
                line.addView(paletteChip(j), lp);
            }
            if (i + 1 >= Theme.NAMES.length) {
                // Нечётное число тем: пустая ячейка не даёт последней
                // карточке растянуться на всю ширину.
                line.addView(new View(this), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            palettes.addView(line);
        }
        card.addView(palettes);

        card.addView(Ui.label(this, "Акцент: " + Theme.ACCENT_NAMES[accent], theme));
        LinearLayout accents = new LinearLayout(this);
        accents.setOrientation(LinearLayout.VERTICAL);
        accents.addView(accentRow(0, 6));
        LinearLayout second = accentRow(6, Theme.ACCENT_NAMES.length);
        second.setPadding(0, Ui.dp(this, 4), 0, 0);
        accents.addView(second);
        card.addView(accents);

        final TextView heightLabel = Ui.text(this,
                "Высота клавиш: " + Prefs.height(this) + " dp", 14,
                theme.text, false);
        heightLabel.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(heightLabel);

        SeekBar height = new SeekBar(this);
        height.setMax(Prefs.HEIGHT_MAX - Prefs.HEIGHT_MIN);
        height.setProgress(Prefs.height(this) - Prefs.HEIGHT_MIN);
        tintSeek(height);
        height.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress,
                                                    boolean fromUser) {
                int value = Prefs.HEIGHT_MIN + progress;
                heightLabel.setText("Высота клавиш: " + value + " dp");
                if (fromUser) {
                    sp.edit().putInt(Prefs.HEIGHT, value).apply();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        card.addView(height);
        return card;
    }

    private View paletteChip(final int index) {
        final Theme p = Prefs.themeFor(SettingsActivity.this, index, accent);
        boolean selected = index == themeMode;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(this, 6), Ui.dp(this, 9),
                Ui.dp(this, 6), Ui.dp(this, 9));
        box.setBackground(Ui.rounded(this, selected ? p.bg : theme.strip,
                selected ? theme.accent : theme.border, 3, 1));

        // Текст выбранной палитры берём из неё же: иначе светлая «Бумага»
        // на тёмной теме даёт светлый текст на светлом фоне.
        TextView name = Ui.text(this, Theme.NAMES[index], 12,
                selected ? p.text : theme.muted, selected);
        name.setGravity(Gravity.CENTER);
        box.addView(name);

        LinearLayout dots = Ui.row(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, Ui.dp(this, 6), 0, 0);
        int[] colors = {p.bg, p.key, theme.accent};
        for (int i = 0; i < colors.length; i++) {
            View dot = new View(this);
            dot.setBackground(Ui.circle(this, colors[i], p.border, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 10), Ui.dp(this, 10));
            if (i > 0) lp.leftMargin = Ui.dp(this, 3);
            dots.addView(dot, lp);
        }
        box.addView(dots);

        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                themeMode = index;
                sp.edit().putInt(Prefs.THEME, index).apply();
                theme = Prefs.uiTheme(SettingsActivity.this);
                rebuild();
            }
        });
        return box;
    }

    private View accentDot(final int index) {
        FrameLayout holder = new FrameLayout(this);
        View dot = new View(this);
        int color = Theme.accentColor(index, theme.accent);
        boolean selected = index == accent;
        dot.setBackground(Ui.circle(this, color,
                selected ? theme.text : Color.TRANSPARENT, 2));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Ui.dp(this, 26), Ui.dp(this, 26));
        lp.gravity = Gravity.CENTER;
        holder.addView(dot, lp);
        holder.setClickable(true);
        holder.setFocusable(true);
        holder.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                accent = index;
                sp.edit().putInt(Prefs.ACCENT, index).apply();
                theme = Prefs.uiTheme(SettingsActivity.this);
                rebuild();
            }
        });
        return holder;
    }

    private LinearLayout accentRow(int from, int to) {
        LinearLayout row = Ui.row(this);
        int count = to - from;
        for (int i = from; i < to; i++) {
            row.addView(accentDot(i), new LinearLayout.LayoutParams(
                    0, Ui.dp(this, 36), 1f));
        }
        // Последний ряд короче — пустая ячейка держит размер точек.
        for (int i = count; i < 6; i++) {
            row.addView(new View(this), new LinearLayout.LayoutParams(
                    0, Ui.dp(this, 36), 1f));
        }
        return row;
    }

    private void tintSeek(SeekBar bar) {
        bar.setProgressTintList(ColorStateList.valueOf(theme.accent));
        bar.setThumbTintList(ColorStateList.valueOf(theme.accent));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(theme.border));
    }

    // ------------------------------------------------------------- форма

    private View lookCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Форма", theme));

        TextView note = Ui.text(this,
                "Зазоры, поля, скругление и размер текста применяются сразу.",
                12, theme.muted, false);
        note.setPadding(0, 0, 0, Ui.dp(this, 4));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        card.addView(slider("Зазор между клавишами", " dp",
                Prefs.GAP_X, Prefs.gapX(this), Prefs.GAP_MIN, Prefs.GAP_MAX));
        card.addView(slider("Зазор между рядами", " dp",
                Prefs.GAP_Y, Prefs.gapY(this), Prefs.GAP_MIN, Prefs.GAP_MAX + 4));
        card.addView(slider("Поле слева и справа", " dp",
                Prefs.PAD_X, Prefs.padX(this), Prefs.PAD_MIN, Prefs.PAD_MAX));
        card.addView(slider("Поле сверху и снизу", " dp",
                Prefs.PAD_Y, Prefs.padY(this), Prefs.PAD_MIN, Prefs.PAD_MAX));
        card.addView(slider("Скругление клавиш", " dp",
                Prefs.RADIUS, Prefs.radius(this), Prefs.RADIUS_MIN, Prefs.RADIUS_MAX));
        card.addView(slider("Размер текста", " %",
                Prefs.TEXT_SCALE, Prefs.textScale(this),
                Prefs.TEXT_MIN, Prefs.TEXT_MAX));

        card.addView(Ui.label(this, "Шрифт клавиш", theme));
        LinearLayout fonts = Ui.row(this);
        final String[] names = {"Serif", "Sans", "Mono", "Condensed"};
        final int current = Prefs.font(this);
        for (int i = 0; i < names.length; i++) {
            final int value = i;
            TextView chip = Ui.pill(this, names[i], theme, current == i);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt(Prefs.FONT, value).apply();
                    theme = Prefs.uiTheme(SettingsActivity.this);
                    rebuild();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(this, 5);
            fonts.addView(chip, lp);
        }
        card.addView(fonts);
        return card;
    }

    private View slider(final String title, final String suffix,
                        final String key, int value, final int min,
                        final int max) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView label = Ui.text(this,
                title + ": " + value + suffix, 14, theme.text, false);
        label.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(label);

        SeekBar bar = new SeekBar(this);
        bar.setMax(Math.max(1, max - min));
        bar.setProgress(Prefs.clamp(value, min, max) - min);
        tintSeek(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int progress,
                                                    boolean fromUser) {
                int v = min + progress;
                label.setText(title + ": " + v + suffix);
                if (fromUser) sp.edit().putInt(key, v).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seek) { }
            @Override public void onStopTrackingTouch(SeekBar seek) { }
        });
        box.addView(bar);
        return box;
    }

    // ------------------------------------------------------------- цвета

    private View colorsCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Свои цвета", theme));

        TextView note = Ui.text(this,
                "Любой цвет можно переопределить вручную: #RRGGBB или "
                        + "#AARRGGBB. Сброс возвращает цвет выбранной палитры.",
                12, theme.muted, false);
        note.setPadding(0, 0, 0, Ui.dp(this, 6));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        for (int i = 0; i < Prefs.COLOR_COUNT; i++) {
            card.addView(colorRow(i));
        }

        TextView reset = Ui.pill(this, "Сбросить все цвета", theme, false);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences.Editor e = sp.edit();
                for (String key : Prefs.COLOR_KEYS) e.remove(key);
                e.apply();
                theme = Prefs.uiTheme(SettingsActivity.this);
                rebuild();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 8);
        card.addView(reset, rlp);
        return card;
    }

    private View colorRow(final int index) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
        row.setClickable(true);
        row.setFocusable(true);

        TextView name = Ui.text(this, Prefs.COLOR_NAMES[index], 14,
                theme.text, false);
        row.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int color = themeColor(theme, index);
        View swatch = new View(this);
        swatch.setBackground(Ui.rounded(this, color, theme.border, 3, 1));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                Ui.dp(this, 26), Ui.dp(this, 26));
        row.addView(swatch, slp);

        TextView hex = Ui.text(this, colorText(color), 12,
                theme.muted, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                Ui.dp(this, 86), ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = Ui.dp(this, 8);
        hex.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.addView(hex, hlp);

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                editColor(index);
            }
        });
        return row;
    }

    private int themeColor(Theme t, int index) {
        switch (index) {
            case 0: return t.bg;
            case 1: return t.key;
            case 2: return t.keyPressed;
            case 3: return t.special;
            case 4: return t.specialPressed;
            case 5: return t.border;
            case 6: return t.text;
            case 7: return t.muted;
            case 8: return t.strip;
            case 9: return t.accent;
            case 10: return t.green;
            case 11: return t.amber;
            case 12: return t.red;
            default: return t.text;
        }
    }

    private static String colorText(int color) {
        int alpha = (color >>> 24) & 0xFF;
        if (alpha == 0xFF) return String.format("#%06X", color & 0xFFFFFF);
        return String.format("#%08X", color);
    }

    private void editColor(final int index) {
        final int current = themeColor(theme, index);
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18),
                Ui.dp(this, 18), Ui.dp(this, 14));
        box.setBackground(Ui.rounded(this, theme.key, theme.border, 3, 1));

        box.addView(Ui.text(this, "Цвет: " + Prefs.COLOR_NAMES[index],
                20, theme.text, true));

        final View preview = new View(this);
        preview.setBackground(Ui.rounded(this, current, theme.border, 4, 1));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        plp.topMargin = Ui.dp(this, 12);
        box.addView(preview, plp);

        final EditText hex = colorField(colorText(current));
        hex.setSingleLine(true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, 10);
        box.addView(hex, hlp);

        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a,
                                                    int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a,
                                                int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                Integer color = parseColor(s.toString());
                if (color != null) {
                    preview.setBackground(Ui.rounded(SettingsActivity.this,
                            color, theme.border, 4, 1));
                }
            }
        });

        LinearLayout buttons = Ui.row(this);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(0, Ui.dp(this, 14), 0, 0);

        TextView clear = Ui.pill(this, "Сбросить", theme, false);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit().remove(Prefs.COLOR_KEYS[index]).apply();
                theme = Prefs.uiTheme(SettingsActivity.this);
                rebuild();
                d.dismiss();
            }
        });
        buttons.addView(clear);

        TextView cancel = Ui.pill(this, "Отмена", theme, false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Ui.dp(this, 6);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
            }
        });
        buttons.addView(cancel, clp);

        TextView ok = Ui.pill(this, "Сохранить", theme, true);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.leftMargin = Ui.dp(this, 6);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Integer color = parseColor(hex.getText().toString());
                if (color == null) {
                    Ui.toast(SettingsActivity.this, "нужен цвет вида #RRGGBB");
                    return;
                }
                sp.edit().putInt(Prefs.COLOR_KEYS[index], color).apply();
                theme = Prefs.uiTheme(SettingsActivity.this);
                rebuild();
                d.dismiss();
            }
        });
        buttons.addView(ok, olp);
        box.addView(buttons);

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                    Color.TRANSPARENT));
            w.setDimAmount(0.6f);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (w != null) {
            int width = getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.round(width * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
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

    private EditText colorField(String text) {
        EditText e = new EditText(this);
        e.setText(text);
        e.setHint("#RRGGBB");
        e.setHintTextColor(theme.muted);
        e.setTextColor(theme.text);
        e.setTextSize(16);
        e.setTypeface(android.graphics.Typeface.MONOSPACE);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setSingleLine(true);
        e.setPadding(Ui.dp(this, 10), Ui.dp(this, 8),
                Ui.dp(this, 10), Ui.dp(this, 8));
        e.setBackground(Ui.rounded(this, theme.bg, theme.border, 3, 1));
        return e;
    }

    // ------------------------------------------------------------- полоса

    private View stripCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Полоса над клавиатурой", theme));

        TextView note = Ui.text(this,
                "Что показывать в верхней полосе. Подсказки включаются ниже, "
                        + "в разделе «Ввод».",
                12, theme.muted, false);
        note.setPadding(0, 0, 0, Ui.dp(this, 6));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        card.addView(toggle("Язык", "кнопка текущей раскладки",
                Prefs.STRIP_LANG, true));
        card.addView(toggle("Эмодзи", "значок эмодзи",
                Prefs.STRIP_EMOJI, true));
        card.addView(toggle("Буфер обмена", "значок истории",
                Prefs.STRIP_CLIP, true));
        card.addView(toggle("Микрофон", "голосовой ввод",
                Prefs.STRIP_MIC, true));
        card.addView(toggle("Слушать до нажатия",
                "фразы вставляются по паузам, запись не обрывается",
                Prefs.VOICE_CONTINUOUS, true));

        TextView voiceNote = Ui.text(this,
                "Голос работает без сети: тап по микрофону — слушать, "
                        + "долгое нажатие — большая кнопка, пробел, Enter и "
                        + "Backspace на своих местах. Лёгкая модель уже "
                        + "внутри; более точную можно добавить ниже.",
                12, theme.muted, false);
        voiceNote.setPadding(0, 0, 0, Ui.dp(this, 4));
        voiceNote.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(voiceNote);

        if (!hasMicPermission()) {
            TextView grant = Ui.pill(this, "Разрешить микрофон", theme, true);
            grant.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    requestMic();
                }
            });
            card.addView(grant);
            TextView why = Ui.text(this,
                    "Без разрешения голосовой ввод не запустится. "
                            + "Лёгкая модель уже лежит в приложении, интернет "
                            + "не нужен.",
                    11, theme.muted, false);
            why.setPadding(0, Ui.dp(this, 6), 0, 0);
            why.setLineSpacing(Ui.dp(this, 3), 1f);
            card.addView(why);
        }

        card.addView(toggle("Настройки", "шестерёнка",
                Prefs.STRIP_SETTINGS, true));

        card.addView(slider("Высота полосы", " dp",
                Prefs.STRIP_HEIGHT, Prefs.stripHeight(this),
                Prefs.STRIP_HEIGHT_MIN, Prefs.STRIP_HEIGHT_MAX));
        card.addView(slider("Размер подсказок", " sp",
                Prefs.SUGGESTION_SIZE, Prefs.suggestionSize(this),
                Prefs.SUGGESTION_SIZE_MIN, Prefs.SUGGESTION_SIZE_MAX));
        return card;
    }

    // ----------------------------------------------------------------- голос

    private View voiceCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Голос и модель", theme));

        final File custom = VoiceEngine.customModelDir(this);
        String active = VoiceEngine.activeModelName(this);
        TextView modelState = Ui.text(this,
                "Модель: " + active + (custom == null ? " (встроенная)" : " (своя)"),
                14, theme.text, true);
        modelState.setLineSpacing(Ui.dp(this, 2), 1f);
        card.addView(modelState);

        TextView note = Ui.text(this,
                "Встроенная модель tinyasr (en-ru-uk, Zipformer INT4) "
                        + "работает сразу и полностью офлайн: русский, английский "
                        + "и украинский, язык определяется автоматически по речи. "
                        + "Можно импортировать другую модель tinyasr в формате "
                        + ".tzf или .tzf.gz — просто выбери файл здесь. "
                        + "Модель хранится внутри приложения, сеть при "
                        + "распознавании не используется.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        LinearLayout buttons = Ui.row(this);
        TextView importBtn = Ui.pill(this,
                modelBusy ? "Импортирую…" : (custom == null ? "Импортировать модель" : "Заменить модель"),
                theme, true);
        if (!modelBusy) {
            importBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        pick.addCategory(Intent.CATEGORY_OPENABLE);
                        pick.setType("*/*");
                        startActivityForResult(pick, REQUEST_MODEL);
                    } catch (Exception e) {
                        Ui.toast(SettingsActivity.this, "нет файлового менеджера");
                    }
                }
            });
        }
        buttons.addView(importBtn);

        if (custom != null && !modelBusy) {
            TextView remove = Ui.pill(this, "Удалить свою", theme, false);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = Ui.dp(this, 8);
            remove.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.confirm(SettingsActivity.this, theme,
                            "Удалить свою модель?",
                            "Голос снова будет использовать встроенную модель tinyasr.",
                            "Удалить", new Runnable() {
                                @Override public void run() {
                                    VoiceEngine.removeCustomModel(SettingsActivity.this);
                                    rebuild();
                                    Ui.toast(SettingsActivity.this,
                                            "своя модель удалена");
                                }
                            });
                }
            });
            buttons.addView(remove, gap);
        }
        card.addView(buttons);

        modelProgressView = Ui.text(this,
                modelBusy ? "Распаковываю модель…" : "",
                12, theme.accent, false);
        modelProgressView.setPadding(0, Ui.dp(this, 8), 0, 0);
        modelProgressView.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(modelProgressView);
        return card;
    }

    private void importModel(final Uri uri) {
        if (modelBusy || uri == null) return;
        modelBusy = true;
        if (modelProgressView != null) {
            modelProgressView.setText("Открываю файл модели…");
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("не удалось открыть файл");
                    try {
                        VoiceEngine.installCustomModel(SettingsActivity.this, in,
                                new VoiceEngine.Progress() {
                                    @Override public void onStatus(final String text) {
                                        if (destroyed) return;
                                        runOnUiThread(new Runnable() {
                                            @Override public void run() {
                                                if (!destroyed && modelProgressView != null) {
                                                    modelProgressView.setText(text);
                                                }
                                            }
                                        });
                                    }

                                    @Override public boolean cancelled() {
                                        return destroyed || isFinishing() || isDestroyed();
                                    }
                                });
                    } finally {
                        try {
                            in.close();
                        } catch (Exception ignored) {
                        }
                    }
                    if (destroyed) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (destroyed) return;
                            modelBusy = false;
                            Ui.toast(SettingsActivity.this, "модель установлена");
                            rebuild();
                        }
                    });
                } catch (final Exception e) {
                    if (destroyed) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (destroyed) return;
                            modelBusy = false;
                            String msg = e.getMessage();
                            if (msg == null || msg.trim().isEmpty()) {
                                msg = e.getClass().getSimpleName();
                            }
                            Ui.toast(SettingsActivity.this,
                                    "не удалось: " + msg);
                            rebuild();
                        }
                    });
                }
            }
        }, "xiboard-model-import").start();
    }

    // --------------------------------------------------------------- клавиши

    private View keysCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Клавиши", theme));

        card.addView(toggle("Строка цифр", "ряд 1–0",
                Prefs.NUMBER_ROW, false));
        card.addView(toggle("Границы клавиш", "обводка клавиш",
                Prefs.BORDERS, true));
        card.addView(toggle("Подсказка при нажатии", "буква над клавишей",
                Prefs.POPUP, true));
        card.addView(toggle("Звук", "системный щелчок",
                Prefs.SOUND, false));
        card.addView(toggle("Вибрация", "отклик при нажатии",
                Prefs.VIBRATE, true));
        card.addView(toggle("Свайп-набор", "вести палец по буквам",
                Prefs.GESTURE, true));
        card.addView(toggle("Shift на долгом", "фиксация заглавных",
                Prefs.SHIFT_LOCK, true));

        card.addView(slider("Долгое нажатие", " мс",
                Prefs.LONG_PRESS, Prefs.longPressMs(this),
                Prefs.LONG_PRESS_MIN, Prefs.LONG_PRESS_MAX));
        card.addView(slider("Задержка повтора Backspace", " мс",
                Prefs.REPEAT_DELAY, Prefs.repeatDelayMs(this),
                Prefs.REPEAT_DELAY_MIN, Prefs.REPEAT_DELAY_MAX));
        card.addView(slider("Повтор Backspace", " мс",
                Prefs.REPEAT_EVERY, Prefs.repeatEveryMs(this),
                Prefs.REPEAT_EVERY_MIN, Prefs.REPEAT_EVERY_MAX));
        card.addView(slider("Порог свайпа", " dp",
                Prefs.SWIPE_THRESHOLD, Prefs.swipeThresholdDp(this),
                Prefs.SWIPE_MIN, Prefs.SWIPE_MAX));

        final TextView vibLabel = Ui.text(this,
                "Сила вибрации: " + Prefs.vibrateMs(this) + " мс", 14,
                theme.text, false);
        vibLabel.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(vibLabel);

        SeekBar vib = new SeekBar(this);
        vib.setMax(Prefs.VIBRATE_MAX - Prefs.VIBRATE_MIN);
        vib.setProgress(Prefs.vibrateMs(this) - Prefs.VIBRATE_MIN);
        tintSeek(vib);
        vib.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress,
                                                    boolean fromUser) {
                int value = Prefs.VIBRATE_MIN + progress;
                vibLabel.setText("Сила вибрации: " + value + " мс");
                if (fromUser) {
                    sp.edit().putInt(Prefs.VIBRATE_MS, value).apply();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        card.addView(vib);
        return card;
    }

    // ------------------------------------------------------------ одна рука

    private View handCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Одна рука", theme));

        TextView note = Ui.text(this,
                "Клавиатура прижимается к выбранной стороне и становится уже. "
                        + "Удобно на большом экране.",
                13, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        LinearLayout row = Ui.row(this);
        final String[] names = {"Обычная", "Левая", "Правая"};
        final int current = Prefs.hand(this);
        for (int i = 0; i < names.length; i++) {
            final int value = i;
            TextView chip = Ui.pill(this, names[i], theme, current == i);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt(Prefs.HAND, value).apply();
                    rebuild();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(this, 6);
            row.addView(chip, lp);
        }
        card.addView(row);

        final TextView widthLabel = Ui.text(this,
                "Ширина: " + Prefs.handWidth(this) + "%", 14, theme.text, false);
        widthLabel.setPadding(0, Ui.dp(this, 12), 0, 0);
        card.addView(widthLabel);

        SeekBar width = new SeekBar(this);
        width.setMax(35);
        width.setProgress(Prefs.handWidth(this) - 65);
        tintSeek(width);
        width.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress,
                                                    boolean fromUser) {
                int value = 65 + progress;
                widthLabel.setText("Ширина: " + value + "%");
                if (fromUser) {
                    sp.edit().putInt(Prefs.HAND_WIDTH, value).apply();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        card.addView(width);
        return card;
    }

    // -------------------------------------------------- плавающая клавиатура

    private View floatingCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Плавающая клавиатура", theme));

        TextView note = Ui.text(this,
                "Клавиатура отрывается от нижнего края и занимает часть экрана. "
                        + "Перетаскивай её за верхнюю плашку, а размер меняй "
                        + "ручкой ↘ на плашке или ползунками ниже. "
                        + "Кнопка «Закрепить» возвращает клавиатуру вниз.",
                13, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        card.addView(toggle("Плавающая клавиатура",
                "перетаскивается и меняет размер",
                Prefs.FLOAT, false));

        card.addView(slider("Ширина", " % экрана",
                Prefs.FLOAT_W, Prefs.floatWidth(this),
                Prefs.FLOAT_W_MIN, Prefs.FLOAT_W_MAX));
        card.addView(slider("Высота", " % от обычной",
                Prefs.FLOAT_H, Prefs.floatHeight(this),
                Prefs.FLOAT_H_MIN, Prefs.FLOAT_H_MAX));

        TextView reset = Ui.pill(this, "Сбросить положение и размер", theme, false);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 10);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit()
                        .putInt(Prefs.FLOAT_W, Prefs.FLOAT_W_DEFAULT)
                        .putInt(Prefs.FLOAT_H, Prefs.FLOAT_H_DEFAULT)
                        .putInt(Prefs.FLOAT_X, Prefs.FLOAT_X_DEFAULT)
                        .putInt(Prefs.FLOAT_Y, Prefs.FLOAT_Y_DEFAULT)
                        .apply();
                rebuild();
                Ui.toast(SettingsActivity.this, "положение и размер сброшены");
            }
        });
        card.addView(reset, rlp);
        return card;
    }

    // ----------------------------------------------------------- буфер обмена

    /**
     * Ряд «пределы истории»: готовые значения, «∞» и своё число.
     * {@code scale} переводит введённое число в хранимое значение
     * (килобайты → символы). 0 значит «без ограничения».
     */
    private View clipLimit(final String title, final String key,
                           int[] presets, String[] labels, final int current,
                           final int scale, final String hint, String ownLabel) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 9), 0, 0);

        TextView name = Ui.text(this, title, 13, theme.muted, false);
        box.addView(name);

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 4), 0, 0);
        boolean preset = false;
        for (int i = 0; i < presets.length; i++) {
            final int value = presets[i];
            if (current == value) preset = true;
            TextView chip = Ui.pill(this, labels[i], theme, current == value);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt(key, value).apply();
                    rebuild();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Ui.dp(this, 4);
            row.addView(chip, lp);
        }

        TextView inf = Ui.pill(this, "\u221e", theme, current == 0);
        inf.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit().putInt(key, 0).apply();
                rebuild();
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.leftMargin = Ui.dp(this, 4);
        row.addView(inf, ilp);

        TextView own = Ui.pill(this, ownLabel, theme, !preset && current != 0);
        own.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                askNumber(title, hint, scale, key);
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.leftMargin = Ui.dp(this, 4);
        row.addView(own, olp);

        box.addView(row);
        return box;
    }

    private void askNumber(String title, String hint, final int scale,
                           final String key) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0xFF9C9C9C);

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(hint)
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                int n;
                                try {
                                    n = Integer.parseInt(
                                            input.getText().toString().trim());
                                } catch (Exception e) {
                                    n = 0;
                                }
                                if (n < 0) n = 0;
                                sp.edit().putInt(key, n * scale).apply();
                                rebuild();
                            }
                        })
                .show();
    }

    private View clipboardCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Буфер обмена", theme));

        card.addView(toggle("История копий", "лимиты можно снять или задать свои",
                Prefs.CLIPBOARD, true));
        card.addView(toggle("Скриншоты", "сразу в истории и хранятся всегда",
                Prefs.SCREENSHOTS, true));

        card.addView(clipLimit("Копий в истории", Prefs.CLIP_ITEMS,
                new int[]{20, 60, 200},
                new String[]{"20", "60", "200"},
                Prefs.clipItems(this), 1,
                "Сколько текстовых копий держать. 0 — без ограничения.", "своё"));
        card.addView(clipLimit("Общий размер текста", Prefs.CLIP_CHARS,
                new int[]{200_000, 2_000_000, 20_000_000},
                new String[]{"200 КБ", "2 МБ", "20 МБ"},
                Prefs.clipChars(this), 1000,
                "Общий размер текстов в истории. Введи килобайты; 0 — без ограничения.",
                "своё"));
        card.addView(clipLimit("Срок хранения", Prefs.CLIP_DAYS,
                new int[]{1, 7, 30},
                new String[]{"1 день", "7 дней", "30 дней"},
                Prefs.clipDays(this), 1,
                "Сколько дней держать обычные копии. Введи дни; 0 — без ограничения.",
                "своё"));

        TextView note = Ui.text(this,
                "Скопированный текст или картинка сразу появляются кнопкой "
                        + "в полосе над клавиатурой: один тап — вставка. "
                        + "Долгое нажатие открывает историю. Закреплённые "
                        + "записи не стареют, скриншоты не удаляются никогда — "
                        + "даже если снимок убрать из галереи.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 10));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        if (canReadImages()) {
            TextView granted = Ui.text(this,
                    "Доступ к фото разрешён: новые скриншоты появляются сами.",
                    12, theme.muted, false);
            granted.setPadding(0, 0, 0, Ui.dp(this, 8));
            card.addView(granted);
        } else {
            TextView grant = Ui.pill(this, "Разрешить доступ к фото", theme, true);
            grant.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    requestImagePermission();
                }
            });
            card.addView(grant);
            TextView why = Ui.text(this,
                    "Нужно только чтобы заметить новый скриншот. Выбери «Разрешить "
                            + "все», иначе видны не все снимки. Без разрешения "
                            + "работает вставка картинок, скопированных вручную.",
                    11, theme.muted, false);
            why.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
            why.setLineSpacing(Ui.dp(this, 3), 1f);
            card.addView(why);
        }

        TextView clear = Ui.pill(this, "Очистить историю", theme, false);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final ClipboardStore store = new ClipboardStore(SettingsActivity.this);
                if (store.list().isEmpty()) {
                    Ui.toast(SettingsActivity.this, "история уже пуста");
                    return;
                }
                Ui.confirm(SettingsActivity.this, theme,
                        "Очистить историю буфера?",
                        "Все записи и сохранённые скриншоты будут удалены. "
                                + "Это действие нельзя отменить.",
                        "Очистить", new Runnable() {
                            @Override public void run() {
                                store.clear();
                                Ui.toast(SettingsActivity.this,
                                        "история буфера очищена");
                            }
                        });
            }
        });
        card.addView(clear);
        return card;
    }

    private boolean canReadImages() {
        String permission = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasMicPermission() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(
                Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestMic() {
        if (hasMicPermission()) {
            Ui.toast(this, "микрофон уже разрешён");
            rebuild();
            return;
        }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                REQUEST_AUDIO);
    }

    private void requestImagePermission() {
        String permission = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            rebuild();
            return;
        }
        requestPermissions(new String[]{permission}, 71);
    }

    @Override public void onRequestPermissionsResult(int requestCode,
                                                    String[] permissions,
                                                    int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO) {
            boolean ok = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Ui.toast(this, ok ? "микрофон разрешён"
                    : "без микрофона голосовой ввод не работает");
            rebuild();
            return;
        }
        if (requestCode != 71) return;
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            sp.edit().putBoolean(Prefs.SCREENSHOTS, true)
                    .putLong(Prefs.SCREENSHOTS_BOOT, System.currentTimeMillis())
                    .apply();
            Ui.toast(this, "доступ к фото разрешён");
        } else {
            Ui.toast(this, "без доступа скриншоты не подсказываются");
        }
        rebuild();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode,
                                              Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQUEST_MODEL) {
            if (data.getData() != null) importModel(data.getData());
            return;
        }
        if (requestCode != REQUEST_IMPORT || data.getData() == null) {
            return;
        }
        try {
            int applied = Backup.importFrom(this, data.getData());
            themeMode = Prefs.themeMode(this);
            accent = Prefs.accent(this);
            theme = Prefs.uiTheme(this);
            rebuild();
            Ui.toast(this, "импортировано настроек: " + applied);
        } catch (Exception e) {
            Ui.toast(this, "импорт не удался: " + e.getMessage());
        }
    }

    private View toggle(String title, String subtitle, final String key,
                         boolean def) {
        return Ui.switchRow(this, title, subtitle, Prefs.b(this, key, def),
                theme, new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            android.widget.CompoundButton button, boolean checked) {
                        sp.edit().putBoolean(key, checked).apply();
                    }
                });
    }

    // ----------------------------------------------------------------- ввод

    private View inputCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Ввод", theme));

        card.addView(toggle("Подсказки", "слова над клавиатурой",
                Prefs.SUGGESTIONS, true));

        LinearLayout countRow = Ui.row(this);
        TextView countLabel = Ui.text(this, "Количество подсказок", 13,
                theme.muted, false);
        countRow.addView(countLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final int count = Prefs.suggestionCount(this);
        for (int n = 3; n <= 5; n++) {
            final int value = n;
            TextView chip = Ui.pill(this, String.valueOf(n), theme, n == count);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt(Prefs.SUGGESTION_COUNT, value).apply();
                    rebuild();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 42), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Ui.dp(this, 6);
            countRow.addView(chip, lp);
        }
        card.addView(countRow);

        card.addView(toggle("Автозамена", "слова от 5 русских / 4 английских букв",
                Prefs.AUTOCORRECT, true));
        TextView undoNote = Ui.text(this,
                "Если автозамена ошиблась — нажми «↩» в полосе над клавиатурой "
                        + "или Backspace: вернётся слово, которое ты напечатал.",
                12, theme.muted, false);
        undoNote.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), Ui.dp(this, 10));
        undoNote.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(undoNote);
        card.addView(toggle("Заглавные автоматически",
                "после точки, в начале поля и после Enter",
                Prefs.AUTOCAP, true));
        card.addView(toggle("Умная раскладка",
                "если слово набрано не в той раскладке — исправить и переключить",
                Prefs.SMART_LANG, true));
        card.addView(toggle("Точка двойным пробелом", "два пробела → «. »",
                Prefs.DOUBLE_SPACE, true));
        card.addView(toggle("Свайп по пробелу", "двигать курсор влево-вправо",
                Prefs.SWIPE_SPACE, true));
        card.addView(toggle("Учить новые слова", "добавлять слова не из словаря",
                Prefs.LEARN, true));
        card.addView(toggle("Недавние эмодзи", "последние эмодзи в начале страницы",
                Prefs.EMOJI_RECENT, true));
        return card;
    }

    // --------------------------------------------------------------- словарь

    private View dictionaryCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Словарь", theme));

        learnedView = Ui.text(this, "", 15, theme.text, true);
        card.addView(learnedView);

        TextView builtIn = Ui.text(this,
                "Встроенный словарь: 160 000 русских, 100 000 английских, 50 000 греческих слов.",
                13, theme.muted, false);
        builtIn.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        builtIn.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(builtIn);

        LinearLayout buttons = Ui.row(this);
        TextView mine = Ui.pill(this, "Мои слова", theme, true);
        mine.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, WordsActivity.class));
            }
        });
        TextView clear = Ui.pill(this, "Очистить", theme, false);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(SettingsActivity.this, theme, "Очистить словарь?",
                        "Личные слова будут удалены. Встроенный словарь останется.",
                        "Очистить", new Runnable() {
                            @Override public void run() {
                                WordStore.clear(SettingsActivity.this);
                                updateLearned();
                                Ui.toast(SettingsActivity.this, "словарь очищен");
                            }
                        });
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 8);
        buttons.addView(mine);
        buttons.addView(clear, gap);
        card.addView(buttons);

        TextView note = Ui.text(this,
                "Слова добавляются после пробела или знака. Удаление — в «Моих словах».",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 12), 0, 0);
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);
        updateLearned();
        return card;
    }

    // ------------------------------------------------ резервная копия, ошибки

    private View toolsCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Настройки и диагностика", theme));

        TextView note = Ui.text(this,
                "Резервная копия — один JSON-файл: все настройки и личный "
                        + "словарь. Лежит в Download/xiboard. Импорт заменит "
                        + "текущие значения.",
                12, theme.muted, false);
        note.setPadding(0, 0, 0, Ui.dp(this, 8));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        LinearLayout buttons = Ui.row(this);
        TextView export = Ui.pill(this, "Экспорт", theme, true);
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Backup.Exported done = Backup.export(SettingsActivity.this);
                    Ui.toast(SettingsActivity.this,
                            "сохранено: " + done.where + "/" + done.name);
                } catch (Exception e) {
                    Ui.toast(SettingsActivity.this,
                            "не удалось сохранить: " + e.getMessage());
                }
            }
        });
        TextView importBtn = Ui.pill(this, "Импорт", theme, false);
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("*/*");
                    startActivityForResult(pick, REQUEST_IMPORT);
                } catch (Exception e) {
                    Ui.toast(SettingsActivity.this, "нет файлового менеджера");
                }
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 8);
        buttons.addView(export);
        buttons.addView(importBtn, gap);
        card.addView(buttons);

        TextView crashTitle = Ui.text(this, "Ошибки", 14, theme.text, true);
        crashTitle.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 2));
        card.addView(crashTitle);

        final String crash = CrashLog.lastText(this);
        TextView crashState = Ui.text(this,
                crash.isEmpty()
                        ? "Журнал пуст — падений не было."
                        : "Есть запись: " + firstLine(crash),
                12, theme.muted, false);
        crashState.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(crashState);

        if (!crash.isEmpty()) {
            LinearLayout crashButtons = Ui.row(this);
            crashButtons.setPadding(0, Ui.dp(this, 8), 0, 0);
            TextView look = Ui.pill(this, "Показать", theme, true);
            look.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    showCrash(crash);
                }
            });
            TextView clearLog = Ui.pill(this, "Стереть", theme, false);
            clearLog.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    new java.io.File(getFilesDir(), "crash-last.txt").delete();
                    rebuild();
                }
            });
            LinearLayout.LayoutParams g2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            g2.leftMargin = Ui.dp(this, 8);
            crashButtons.addView(look);
            crashButtons.addView(clearLog, g2);
            card.addView(crashButtons);
        }

        return card;
    }

    /** Самая полезная строка журнала: тип исключения, а не версия. */
    private static String firstLine(String text) {
        String pick = "";
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            if (t.contains("Exception") || t.contains("Error")
                    || t.startsWith("at ")) {
                pick = t;
                break;
            }
        }
        if (pick.isEmpty()) {
            int end = text.indexOf('\n');
            pick = end > 0 ? text.substring(0, end) : text;
        }
        return pick.length() > 100 ? pick.substring(0, 100) + "…" : pick;
    }

    private void showCrash(final String text) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 10),
                Ui.dp(this, 14), Ui.dp(this, 10));
        box.setBackgroundColor(theme.bg);
        ScrollView scroller = new ScrollView(this);
        TextView view = Ui.text(this, text, 11, theme.text, false);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        scroller.addView(view);
        box.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 320)));

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Последняя ошибка")
                .setView(box)
                .setPositiveButton("Скопировать", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager)
                                        getSystemService(CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                    "xiboard crash", text));
                            Ui.toast(SettingsActivity.this, "скопировано");
                        }
                    }
                })
                .setNegativeButton("Закрыть", null);
        b.show();
    }

    // ----------------------------------------------------------- о программе

    private View aboutCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "О программе", theme));

        TextView version = Ui.text(this, "xiboard " + version(), 14,
                theme.text, false);
        card.addView(version);
        TextView font = Ui.text(this,
                "Source Serif 4 (OFL). Без AndroidX.\nСеть не используется. Разрешение: VIBRATE; доступ к фото — только для подсказки скриншотов.",
                12, theme.muted, false);
        font.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        font.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(font);

        TextView reset = Ui.pill(this, "Сбросить настройки", theme, false);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(SettingsActivity.this, theme, "Сбросить настройки?",
                        "Настройки вернутся к значениям по умолчанию. Словарь останется.",
                        "Сбросить", new Runnable() {
                            @Override public void run() {
                                sp.edit().clear().apply();
                                themeMode = Prefs.themeMode(SettingsActivity.this);
                                accent = Prefs.accent(SettingsActivity.this);
                                theme = Prefs.uiTheme(SettingsActivity.this);
                                rebuild();
                                Ui.toast(SettingsActivity.this, "настройки сброшены");
                            }
                        });
            }
        });
        card.addView(reset);
        return card;
    }

    private String version() {
        try {
            PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            return p.versionName + " (" + p.versionCode + ")";
        } catch (Exception e) {
            return "2.3";
        }
    }
}
