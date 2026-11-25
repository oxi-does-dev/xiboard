package ru.oxi.xiboard;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.List;

/** Настройки: тема, клавиши, ввод, словарь. */
public class SettingsActivity extends Activity {

    private SharedPreferences sp;
    private Theme theme;
    private int themeMode;
    private int accent;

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
        theme = Theme.of(themeMode, accent, Theme.night(SettingsActivity.this));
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
    }

    @Override protected void onResume() {
        super.onResume();
        new LayoutStore(this).load();
        Theme fresh = Theme.of(themeMode, accent, Theme.night(SettingsActivity.this));
        if (fresh.bg != theme.bg || fresh.accent != theme.accent) {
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
        addCard(keysCard());
        addCard(inputCard());
        addCard(dictionaryCard());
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
        final Theme p = Theme.of(index, accent, Theme.night(SettingsActivity.this));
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
                theme = Theme.of(themeMode, accent, Theme.night(SettingsActivity.this));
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
                theme = Theme.of(themeMode, accent, Theme.night(SettingsActivity.this));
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
        card.addView(toggle("Заглавные автоматически",
                "после точки, в начале поля и после Enter",
                Prefs.AUTOCAP, true));
        card.addView(toggle("Точка двойным пробелом", "два пробела → «. »",
                Prefs.DOUBLE_SPACE, true));
        card.addView(toggle("Свайп по пробелу", "переключение языка",
                Prefs.SWIPE_SPACE, true));
        card.addView(toggle("Учить новые слова", "добавлять слова не из словаря",
                Prefs.LEARN, true));
        return card;
    }

    // --------------------------------------------------------------- словарь

    private View dictionaryCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Словарь", theme));

        learnedView = Ui.text(this, "", 15, theme.text, true);
        card.addView(learnedView);

        TextView builtIn = Ui.text(this,
                "Встроенный словарь: 47 000 русских, 30 000 английских, 20 000 греческих слов.",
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

    // ----------------------------------------------------------- о программе

    private View aboutCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "О программе", theme));

        TextView version = Ui.text(this, "xiboard " + version(), 14,
                theme.text, false);
        card.addView(version);
        TextView font = Ui.text(this,
                "Source Serif 4 (OFL). Без AndroidX.\nСеть не используется. Разрешение: VIBRATE.",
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
                                theme = Theme.of(themeMode, accent, Theme.night(SettingsActivity.this));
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
            return "1.5";
        }
    }
}
