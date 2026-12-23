package ru.oxi.xiboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Языки и пользовательские раскладки. */
public class LanguagesActivity extends Activity {

    private static final int REQUEST_IMPORT = 41;
    private static final int REQUEST_EXPORT = 42;
    private static final int REQUEST_HELIBOARD = 43;

    private Theme theme;
    private LayoutStore store;
    private String exportText;
    private String exportName;
    private String shownLang;
    private String shownEnabled;
    private int shownCustoms;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        theme = Prefs.uiTheme(this);
        store = new LayoutStore(this);
        store.load();
        remember();
        build();
        applyWindow();
    }

    @Override protected void onResume() {
        super.onResume();
        store.load();
        String lang = Prefs.activeLang(this);
        String enabled = Prefs.enabledLangs(this).toString();
        int customs = KeyboardLayout.customs().size();
        if (!lang.equals(shownLang) || !enabled.equals(shownEnabled)
                || customs != shownCustoms) {
            remember();
            build();
            applyWindow();
        }
    }

    private void remember() {
        shownLang = Prefs.activeLang(this);
        shownEnabled = Prefs.enabledLangs(this).toString();
        shownCustoms = KeyboardLayout.customs().size();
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

        page.addView(header());
        page.addView(intro());

        page.addView(enabledCard());
        page.addView(customCard());
        page.addView(availableCard());

        setContentView(scroll);
    }

    private View header() {
        LinearLayout row = Ui.row(this);
        TextView back = Ui.pill(this, "‹", theme, false);
        back.setTextSize(22);
        back.setPadding(Ui.dp(this, 14), Ui.dp(this, 4),
                Ui.dp(this, 14), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        });
        row.addView(back);

        TextView title = Ui.text(this, "Языки", 24, theme.text, true);
        title.setPadding(Ui.dp(this, 12), 0, 0, 0);
        row.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private View intro() {
        TextView note = Ui.text(this,
                "Раскладки входят в APK. Сеть не используется. Любую "
                        + "встроенную раскладку можно изменить: при сохранении "
                        + "появится ваша копия со всеми страницами. Свою раскладку "
                        + "можно импортировать из JSON, а настройки и раскладки "
                        + "HeliBoard — из его ZIP-бэкапа.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 6));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        return note;
    }

    private View enabledCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Включённые", theme));
        final List<String> ids = Prefs.enabledLangs(this);
        String current = Prefs.activeLang(this);
        for (final String id : ids) {
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.text(this, KeyboardLayout.name(id), 16,
                    id.equals(current) ? theme.accent : theme.text, false);
            texts.addView(name);
            String sub = KeyboardLayout.shortName(id)
                    + (KeyboardLayout.hasDictionary(id) ? " · словарь" : " · без словаря");
            TextView info = Ui.text(this, sub, 11, theme.muted, false);
            info.setPadding(0, Ui.dp(this, 2), 0, 0);
            texts.addView(info);
            texts.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Prefs.setLang(LanguagesActivity.this, id);
                    rebuild();
                }
            });
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView edit = Ui.pill(this, "Изменить", theme, false);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    editLayout(id);
                }
            });
            row.addView(edit);

            if (ids.size() > 1) {
                TextView remove = Ui.pill(this, "Убрать", theme, false);
                LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                gap.leftMargin = Ui.dp(this, 5);
                remove.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Prefs.disableLang(LanguagesActivity.this, id);
                        if (id.equals(Prefs.lang(LanguagesActivity.this))) {
                            Prefs.setLang(LanguagesActivity.this,
                                    Prefs.enabledLangs(LanguagesActivity.this).get(0));
                        }
                        rebuild();
                    }
                });
                row.addView(remove, gap);
            }
            card.addView(row);
        }

        TextView note = Ui.text(this,
                "Клавиша языка и свайп по пробелу переключают включённые раскладки.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 10), 0, 0);
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);
        return card;
    }

    private View customCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Мои раскладки", theme));

        List<KeyboardLayout.Custom> customs = KeyboardLayout.customs();
        if (customs.isEmpty()) {
            TextView empty = Ui.text(this, "нет раскладок", 14,
                    theme.muted, false);
            empty.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
            card.addView(empty);
        }
        for (final KeyboardLayout.Custom custom : customs) {
            LinearLayout block = new LinearLayout(this);
            block.setOrientation(LinearLayout.VERTICAL);
            block.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));

            TextView name = Ui.text(this, custom.name, 16, theme.text, false);
            block.addView(name);

            LinearLayout actions = Ui.row(this);
            actions.setPadding(0, Ui.dp(this, 6), 0, 0);

            final String customId = "custom:" + custom.id;
            boolean current = customId.equals(Prefs.activeLang(this));
            TextView select = Ui.pill(this, current ? "Текущая" : "Выбрать",
                    theme, current);
            select.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Prefs.enableLang(LanguagesActivity.this, customId);
                    Prefs.setLang(LanguagesActivity.this, customId);
                    rebuild();
                }
            });
            actions.addView(select);

            TextView edit = Ui.pill(this, "Изменить", theme, false);
            LinearLayout.LayoutParams editGap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            editGap.leftMargin = Ui.dp(this, 6);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent i = new Intent(LanguagesActivity.this,
                            LayoutEditorActivity.class);
                    i.putExtra("id", custom.id);
                    startActivity(i);
                }
            });
            actions.addView(edit, editGap);

            TextView export = Ui.pill(this, "Экспорт", theme, false);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = Ui.dp(this, 6);
            export.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    export(custom);
                }
            });
            actions.addView(export, gap);
            block.addView(actions);
            card.addView(block);
        }

        LinearLayout buttons = Ui.row(this);
        buttons.setPadding(0, Ui.dp(this, 10), 0, 0);

        TextView create = Ui.pill(this, "Создать", theme, true);
        create.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(LanguagesActivity.this,
                        LayoutEditorActivity.class));
            }
        });
        buttons.addView(create);

        TextView importJson = Ui.pill(this, "Импорт JSON", theme, false);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 8);
        importJson.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickImport();
            }
        });
        buttons.addView(importJson, gap);
        card.addView(buttons);

        LinearLayout heliRow = Ui.row(this);
        heliRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        TextView importHeli = Ui.pill(this, "Импорт HeliBoard", theme, false);
        importHeli.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickHeliBoard();
            }
        });
        heliRow.addView(importHeli);
        card.addView(heliRow);

        TextView note = Ui.text(this,
                "Файл: ZIP из HeliBoard → Настройки → Дополнительно → "
                        + "Резервная копия. Переносятся настройки, языки "
                        + "и свои раскладки.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 8), 0, 0);
        card.addView(note);
        return card;
    }

    private View availableCard() {
        LinearLayout card = Ui.card(this, theme);
        card.addView(Ui.sectionTitle(this, "Доступные", theme));

        List<String> enabled = Prefs.enabledLangs(this);
        List<String> all = KeyboardLayout.letterIds();
        int count = 0;
        for (final String id : all) {
            if (enabled.contains(id) || id.startsWith("custom:")) continue;
            count++;
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));

            TextView name = Ui.text(this, KeyboardLayout.name(id), 15,
                    theme.text, false);
            row.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView edit = Ui.pill(this, "Изменить", theme, false);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    editLayout(id);
                }
            });
            row.addView(edit);

            TextView add = Ui.pill(this, "Добавить", theme, false);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            gap.leftMargin = Ui.dp(this, 5);
            add.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Prefs.enableLang(LanguagesActivity.this, id);
                    Prefs.setLang(LanguagesActivity.this, id);
                    rebuild();
                }
            });
            row.addView(add, gap);
            card.addView(row);
        }
        if (count == 0) {
            TextView empty = Ui.text(this, "все раскладки включены", 14,
                    theme.muted, false);
            empty.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
            card.addView(empty);
        }
        return card;
    }

    /** Открыть свою раскладку или создать копию встроенной для правки. */
    private void editLayout(final String id) {
        KeyboardLayout.Custom custom = KeyboardLayout.custom(id);
        Intent editor = new Intent(this, LayoutEditorActivity.class);
        if (custom != null) {
            editor.putExtra("id", custom.id);
            startActivity(editor);
            return;
        }

        final String base = id;
        final String copyName = KeyboardLayout.name(id) + " (моя)";
        new AlertDialog.Builder(this)
                .setTitle("Изменить «" + KeyboardLayout.name(id) + "»?")
                .setMessage("Будет создана ваша копия со всеми четырьмя "
                        + "страницами: буквы, 123, #+= и эмодзи. Встроенная "
                        + "раскладка останется в списке, а копию можно менять "
                        + "как угодно. Подсказки и автозамена сохранятся, если "
                        + "у оригинала есть словарь.")
                .setPositiveButton("Создать копию",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                Intent i = new Intent(LanguagesActivity.this,
                                        LayoutEditorActivity.class);
                                i.putExtra("seedLang", base);
                                i.putExtra("seedName", copyName);
                                startActivity(i);
                            }
                        })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void pickImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQUEST_IMPORT);
        } catch (Exception e) {
            Ui.toast(this, "нет приложения для выбора файла");
        }
    }

    private void pickHeliBoard() {
        new AlertDialog.Builder(this)
                .setTitle("Перенос из HeliBoard")
                .setMessage("1. В HeliBoard откройте Настройки → Дополнительно → "
                        + "Резервная копия и создайте ZIP.\n"
                        + "2. Вернитесь сюда и выберите этот ZIP.\n\n"
                        + "Переносятся настройки, языки и свои раскладки. "
                        + "Выученные слова HeliBoard хранит в двоичном словаре, "
                        + "поэтому они не переносятся.")
                .setPositiveButton("Выбрать ZIP", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        chooseHeliBackup();
                    }
                })
                .setNeutralButton("Открыть HeliBoard", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        openHeliBoard();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void chooseHeliBackup() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQUEST_HELIBOARD);
        } catch (Exception e) {
            Ui.toast(this, "нет приложения для выбора файла");
        }
    }

    private void openHeliBoard() {
        Intent i = new Intent();
        i.setClassName("helium314.keyboard",
                "helium314.keyboard.settings.SettingsActivity");
        try {
            startActivity(i);
        } catch (Exception e) {
            Ui.toast(this, "HeliBoard не установлен");
        }
    }

    private void export(KeyboardLayout.Custom custom) {
        String text = store.export(custom);
        if (text == null || text.isEmpty()) {
            Ui.toast(this, "нечего экспортировать");
            return;
        }
        exportText = text;
        exportName = custom.name;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, safeFileName(custom.name) + ".json");
        try {
            startActivityForResult(i, REQUEST_EXPORT);
        } catch (Exception e) {
            Ui.toast(this, "нет приложения для сохранения файла");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == REQUEST_IMPORT) {
            importFile(uri);
        } else if (request == REQUEST_EXPORT) {
            writeFile(uri, exportText);
        } else if (request == REQUEST_HELIBOARD) {
            importHeliBoard(uri);
        }
    }

    private void importHeliBoard(final Uri uri) {
        Ui.toast(this, "читаю резервную копию HeliBoard…");
        new Thread(new Runnable() {
            @Override public void run() {
                final HeliBoardImport.Result result =
                        HeliBoardImport.importBackup(
                                LanguagesActivity.this, uri);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        result.apply(LanguagesActivity.this, store);
                        store.load();
                        rebuild();
                        Ui.toast(LanguagesActivity.this, result.summary());
                    }
                });
            }
        }, "heli-import").start();
    }

    private void importFile(Uri uri) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) {
                Ui.toast(this, "файл не открыт");
                return;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read, total = 0;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > 2 * 1024 * 1024) {
                    in.close();
                    Ui.toast(this, "файл слишком большой");
                    return;
                }
                out.write(buffer, 0, read);
            }
            in.close();
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            KeyboardLayout.Custom saved = store.importJson(text);
            if (saved == null) {
                Ui.toast(this, "это не раскладка xiboard");
                return;
            }
            Prefs.enableLang(this, "custom:" + saved.id);
            Prefs.setLang(this, "custom:" + saved.id);
            rebuild();
            Ui.toast(this, "импорт: " + saved.name);
        } catch (Exception e) {
            Ui.toast(this, "ошибка импорта");
        }
    }

    private void writeFile(Uri uri, String text) {
        if (text == null) return;
        try {
            OutputStream out = getContentResolver().openOutputStream(uri, "wt");
            if (out == null) {
                Ui.toast(this, "файл не открыт");
                return;
            }
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.close();
            Ui.toast(this, "экспорт: " + exportName);
        } catch (Exception e) {
            Ui.toast(this, "ошибка экспорта");
        }
    }

    private static String safeFileName(String name) {
        if (name == null) return "layout";
        String s = name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        return s.isEmpty() ? "layout" : s;
    }

    private void rebuild() {
        remember();
        build();
        applyWindow();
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
