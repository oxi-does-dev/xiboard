package ru.oxi.xiboard;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.inputmethodservice.InputMethodService;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** InputMethodService: ввод, подсказки, автозамена, личный словарь. */
public class KeyboardService extends InputMethodService
        implements KeyboardView.Host,
        SharedPreferences.OnSharedPreferenceChangeListener,
        VoiceBus.Listener {

    private SharedPreferences sp;
    private Words words;
    private KeyboardView keyboard;
    private LinearLayout root;
    private LinearLayout strip;
    private Theme theme;
    private Vibrator vibrator;
    private AudioManager audio;

    private String lang = "ru";
    private int page = KeyboardLayout.PAGE_LETTERS;
    private boolean shiftOnce;
    private boolean shiftLocked;
    private long lastShiftTap;
    private String enterLabel = "\u2192";
    private final List<String> suggestions = new ArrayList<>();
    private String stripKey;
    private String pendingVoice;
    private volatile int suggestGen;
    private final ExecutorService suggestPool = Executors.newSingleThreadExecutor();

    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public void onCreate() {
        super.onCreate();
        sp = Prefs.of(this);
        sp.registerOnSharedPreferenceChangeListener(this);
        VoiceBus.setListener(this);
        new LayoutStore(this).load();
        theme = Theme.of(Prefs.theme(this), Prefs.accent(this));
        lang = Prefs.activeLang(this);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        words = new Words(this);
        words.loadAsync(new Runnable() {
            @Override public void run() {
                updateSuggestions();
            }
        });
    }

    @Override public View onCreateInputView() {
        if (root == null) buildRoot();
        return root;
    }

    /** В альбомной ориентации остаёмся обычной клавиатурой, без fullscreen-редактора. */
    @Override public boolean onEvaluateFullscreenMode() {
        return false;
    }

    private void buildRoot() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.bg);

        strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(4), 0, dp(4), 0);
        strip.setBackgroundColor(theme.strip);
        root.addView(strip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        keyboard = new KeyboardView(this);
        keyboard.setHost(this);
        root.addView(keyboard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        stripKey = null;
        applyConfig();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private void applyConfig() {
        theme = Theme.of(Prefs.theme(this), Prefs.accent(this));
        lang = normalizeLang(Prefs.lang(this));
        if (root != null) root.setBackgroundColor(theme.bg);
        if (strip != null) strip.setBackgroundColor(theme.strip);
        if (keyboard != null) {
            keyboard.configure(theme, Prefs.height(this),
                    Prefs.b(this, Prefs.BORDERS, true),
                    Prefs.b(this, Prefs.POPUP, true),
                    Prefs.b(this, Prefs.SWIPE_SPACE, true));
        }
        rebuildRows();
        refreshStrip();
    }

    private boolean shiftActive() {
        return shiftOnce || shiftLocked;
    }

    private void rebuildRows() {
        if (keyboard == null) return;
        keyboard.setRows(KeyboardLayout.rows(lang, page, shiftActive(),
                Prefs.b(this, Prefs.NUMBER_ROW, false), enterLabel), shiftActive());
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (root != null) applyConfig();
    }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        lang = normalizeLang(Prefs.lang(this));
        page = KeyboardLayout.PAGE_LETTERS;
        shiftLocked = false;
        shiftOnce = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        enterLabel = enterLabelFor(info);
        words.reloadUser();
        applyConfig();
        updateSuggestions();
        if (pendingVoice != null) {
            final String text = pendingVoice;
            pendingVoice = null;
            main.post(new Runnable() {
                @Override public void run() {
                    insertVoice(text);
                }
            });
        }
    }

    @Override public void onUpdateSelection(int oldSelStart, int oldSelEnd,
                                           int newSelStart, int newSelEnd,
                                           int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);
        if (root != null && newSelStart != oldSelStart) updateSuggestions();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Prefs.LANG.equals(key) || Prefs.LANGS.equals(key)) {
            main.post(new Runnable() {
                @Override public void run() {
                    if (root == null) return;
                    new LayoutStore(KeyboardService.this).load();
                    String wanted = normalizeLang(Prefs.lang(KeyboardService.this));
                    if (wanted.equals(lang)) return;
                    lang = wanted;
                    page = KeyboardLayout.PAGE_LETTERS;
                    shiftOnce = false;
                    shiftLocked = false;
                    applyConfig();
                    updateSuggestions();
                }
            });
            return;
        }
        main.post(new Runnable() {
            @Override public void run() {
                if (root == null) return;
                applyConfig();
                updateSuggestions();
            }
        });
    }

    private String normalizeLang(String id) {
        java.util.List<String> enabled = Prefs.enabledLangs(this);
        return id != null && enabled.contains(id) ? id : enabled.get(0);
    }

    @Override public void onDestroy() {
        if (sp != null) sp.unregisterOnSharedPreferenceChangeListener(this);
        VoiceBus.clearListener(this);
        suggestGen++;
        suggestPool.shutdownNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---------------------------------------------------------------- ввод

    private InputConnection ic() {
        return getCurrentInputConnection();
    }

    private String before(int count) {
        InputConnection c = ic();
        if (c == null) return "";
        CharSequence s = c.getTextBeforeCursor(count, 0);
        return s == null ? "" : s.toString();
    }

    private boolean atSentenceStart() {
        return WordUtil.sentenceStart(before(4));
    }

    @Override public void onText(String text) {
        if (text == null || text.isEmpty()) return;
        InputConnection c = ic();
        if (c == null) return;

        boolean wordChar = text.length() == 1 && WordUtil.isWordChar(text.charAt(0));
        boolean letter = text.length() == 1 && Character.isLetter(text.charAt(0));
        boolean sentence = text.length() == 1
                && ".!?\u2026:;".indexOf(text.charAt(0)) >= 0;
        boolean punct = text.length() == 1 && ".,;:!?\u2026".indexOf(text.charAt(0)) >= 0;

        // Если ς нажали в середине слова, следующая буква делает её σ.
        if (letter && "el".equals(lang)) {
            CharSequence prev = c.getTextBeforeCursor(1, 0);
            if (prev != null && prev.length() == 1
                    && prev.charAt(0) == '\u03C2') {
                c.deleteSurroundingText(1, 0);
                c.commitText("\u03C3", 1);
            }
        }
        if (!wordChar) {
            finishWord(punct);
            finishSigma();
        }

        c.commitText(text, 1);

        if (letter) {
            if (shiftOnce && !shiftLocked) {
                shiftOnce = false;
                rebuildRows();
            }
        } else if (sentence) {
            boolean once = Prefs.b(this, Prefs.AUTOCAP, true);
            if (shiftOnce != once) {
                shiftOnce = once;
                rebuildRows();
            }
        }
        updateSuggestions();
    }

    @Override public void onSpace() {
        InputConnection c = ic();
        if (c == null) return;
        finishWord(true);
        finishSigma();

        String b = before(4);
        boolean doubled = Prefs.b(this, Prefs.DOUBLE_SPACE, true)
                && b.endsWith(" ") && b.length() >= 2
                && !b.endsWith("  ")
                && isWordEnd(b.charAt(b.length() - 2));

        if (doubled) {
            c.deleteSurroundingText(1, 0);
            c.commitText(". ", 1);
        } else {
            c.commitText(" ", 1);
        }

        // Решение о заглавной — по тексту ДО пробела, см. WordUtil.
        boolean once = Prefs.b(this, Prefs.AUTOCAP, true)
                && WordUtil.capAfterSpace(b, doubled, shiftOnce);
        if (shiftOnce != once) {
            shiftOnce = once;
            rebuildRows();
        }
        updateSuggestions();
    }

    private boolean isWordEnd(char c) {
        return Character.isLetterOrDigit(c) || c == ')' || c == ']'
                || c == '"' || c == '\u00BB' || c == '\u2019';
    }

    @Override public void onEnter() {
        InputConnection c = ic();
        if (c == null) return;
        finishWord(true);
        finishSigma();
        boolean handled = sendDefaultEditorAction(true);
        if (!handled) c.commitText("\n", 1);
        shiftLocked = false;
        shiftOnce = Prefs.b(this, Prefs.AUTOCAP, true);
        rebuildRows();
        updateSuggestions();
    }

    @Override public void onBackspace() {
        InputConnection c = ic();
        if (c == null) return;
        CharSequence sel = c.getSelectedText(0);
        if (sel != null && sel.length() > 0) {
            c.commitText("", 1);
        } else {
            c.deleteSurroundingText(1, 0);
        }
        updateSuggestions();
    }

    @Override public void onShift() {
        long now = SystemClock.uptimeMillis();
        if (shiftLocked) {
            shiftLocked = false;
            shiftOnce = false;
        } else if (shiftOnce) {
            if (now - lastShiftTap < 420) {
                shiftLocked = true;
                shiftOnce = false;
            } else {
                shiftOnce = false;
            }
        } else {
            shiftOnce = true;
        }
        lastShiftTap = now;
        rebuildRows();
    }

    @Override public void onShiftLong() {
        shiftLocked = true;
        shiftOnce = false;
        rebuildRows();
    }

    @Override public void onLang() {
        finishWord(false);
        finishSigma();
        java.util.List<String> enabled = Prefs.enabledLangs(this);
        String next = lang;
        if (enabled.size() > 1) {
            int index = enabled.indexOf(lang);
            next = enabled.get((index + 1) % enabled.size());
        }
        Prefs.setLang(this, next);
        lang = next;
        page = KeyboardLayout.PAGE_LETTERS;
        shiftOnce = false;
        shiftLocked = false;
        rebuildRows();
        updateSuggestions();
    }

    @Override public void onPage(int page) {
        this.page = page;
        if (page != KeyboardLayout.PAGE_LETTERS) {
            shiftOnce = false;
            shiftLocked = false;
        }
        rebuildRows();
        updateSuggestions();
    }

    @Override public void feedback(boolean longPress) {
        if (Prefs.b(this, Prefs.SOUND, false) && audio != null) {
            audio.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD);
        }
        if (Prefs.b(this, Prefs.VIBRATE, true) && vibrator != null
                && vibrator.hasVibrator()) {
            int ms = Prefs.vibrateMs(this);
            if (longPress) ms *= 2;
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms,
                        VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        }
    }

    // ----------------------------------------------------- слова и подсказки

    /** Закончить слово: выучить, а перед знаком — ещё и исправить опечатку. */
    private void finishWord(boolean correct) {
        String word = WordUtil.wordBefore(before(60));
        if (word.isEmpty()) return;

        boolean dict = KeyboardLayout.hasDictionary(lang);
        String norm = WordUtil.normalize(word);
        if (correct && dict && Prefs.b(this, Prefs.AUTOCORRECT, true)
                && words.isReady()) {
            String fix = words.correct(norm);
            if (fix != null && !fix.equals(norm)) {
                String cased = WordUtil.applyCase(word, fix);
                InputConnection c = ic();
                if (c != null) {
                    c.beginBatchEdit();
                    c.deleteSurroundingText(word.length(), 0);
                    c.commitText(cased, 1);
                    c.endBatchEdit();
                }
                if (dict && Prefs.b(this, Prefs.LEARN, true)) words.learn(cased);
                return;
            }
        }
        if (dict && Prefs.b(this, Prefs.LEARN, true)) words.learn(word);
    }

    /** Греческое слово перед пробелом или знаком кончается на ς. */
    private void finishSigma() {
        if (!"el".equals(lang)) return;
        InputConnection c = ic();
        if (c == null) return;
        CharSequence s = c.getTextBeforeCursor(1, 0);
        if (s != null && s.length() == 1 && s.charAt(0) == '\u03C3') {
            c.deleteSurroundingText(1, 0);
            c.commitText("\u03C2", 1);
        }
    }

    private void updateSuggestions() {
        final int gen = ++suggestGen;
        boolean enabled = Prefs.b(this, Prefs.SUGGESTIONS, true);
        if (!enabled || page != KeyboardLayout.PAGE_LETTERS
                || !KeyboardLayout.hasDictionary(lang) || !words.isReady()) {
            if (!suggestions.isEmpty()) {
                suggestions.clear();
                refreshStrip();
            }
            return;
        }

        final String typed = WordUtil.wordBefore(before(40));
        if (typed.isEmpty()) {
            if (!suggestions.isEmpty()) {
                suggestions.clear();
                refreshStrip();
            }
            return;
        }

        final int limit = Prefs.suggestionCount(this);
        try {
            suggestPool.execute(new Runnable() {
                @Override public void run() {
                    if (gen != suggestGen) return;
                    List<String> found = words.suggest(typed, limit + 1);
                    String normTyped = WordUtil.normalize(typed);
                    final List<String> out = new ArrayList<>(limit);
                    for (String w : found) {
                        if (w.equals(normTyped)) continue;
                        out.add(WordUtil.applyCase(typed, w));
                        if (out.size() >= limit) break;
                    }
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (gen != suggestGen) return;
                            suggestions.clear();
                            suggestions.addAll(out);
                            refreshStrip();
                        }
                    });
                }
            });
        } catch (RejectedExecutionException ignored) {
            // сервис уже закрывается
        }
    }

    private void refreshStrip() {
        if (strip == null || theme == null) return;
        String key = lang + "|" + System.identityHashCode(theme) + "|" + suggestions;
        if (key.equals(stripKey)) return;
        stripKey = key;
        strip.removeAllViews();

        TextView langChip = new TextView(this);
        langChip.setText(KeyboardLayout.shortName(lang));
        langChip.setTextSize(12);
        langChip.setTextColor(theme.accent);
        langChip.setTypeface(Typeface.create(
                getResources().getFont(R.font.serif_regular), Typeface.BOLD));
        langChip.setGravity(Gravity.CENTER);
        langChip.setPadding(dp(8), 0, dp(8), 0);
        langChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onLang();
            }
        });
        strip.addView(langChip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (!suggestions.isEmpty()) {
            for (int i = 0; i < suggestions.size(); i++) {
                final String word = suggestions.get(i);
                TextView tv = new TextView(this);
                tv.setText(word);
                tv.setTextSize(15);
                tv.setTextColor(theme.text);
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(dp(4), 0, dp(4), 0);
                if (i == 0) {
                    tv.setTypeface(Typeface.create(
                            getResources().getFont(R.font.serif_semibold),
                            Typeface.NORMAL));
                } else {
                    tv.setTypeface(getResources().getFont(R.font.serif_regular));
                }
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pickSuggestion(word);
                    }
                });
                strip.addView(tv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
        } else {
            View space = new View(this);
            strip.addView(space, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }

        GlyphView mic = new GlyphView(this);
        mic.setKind(GlyphView.MIC);
        mic.setColor(theme.muted);
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startVoice();
            }
        });
        strip.addView(mic, new LinearLayout.LayoutParams(dp(38), dp(38)));

        GlyphView gear = new GlyphView(this);
        gear.setColor(theme.muted);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openSettings();
            }
        });
        strip.addView(gear, new LinearLayout.LayoutParams(dp(38), dp(38)));
    }

    private void pickSuggestion(String word) {
        InputConnection c = ic();
        if (c == null) return;
        String typed = WordUtil.wordBefore(before(40));
        String out = "el".equals(lang) ? WordUtil.finalSigma(word) : word;
        c.beginBatchEdit();
        if (!typed.isEmpty()) c.deleteSurroundingText(typed.length(), 0);
        c.commitText(out + " ", 1);
        c.endBatchEdit();
        words.learn(out);
        shiftOnce = false;
        shiftLocked = false;
        rebuildRows();
        updateSuggestions();
    }

    private void startVoice() {
        Intent i = new Intent(this, VoiceActivity.class);
        i.putExtra(VoiceActivity.EXTRA_LANG, KeyboardLayout.locale(lang));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_NO_ANIMATION
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        try {
            startActivity(i);
        } catch (Exception e) {
            Ui.toast(this, "распознавание речи недоступно");
        }
    }

    @Override public void onVoiceText(String text) {
        final String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return;
        main.post(new Runnable() {
            @Override public void run() {
                insertVoice(value);
            }
        });
    }

    /** Вставляет распознанный текст как готовую фразу, с пробелами по краям. */
    private void insertVoice(String text) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return;
        InputConnection c = ic();
        if (c == null) {
            pendingVoice = value;
            return;
        }
        finishWord(true);
        finishSigma();

        boolean space = false;
        CharSequence prev = c.getTextBeforeCursor(1, 0);
        if (prev != null && prev.length() == 1) {
            space = !Character.isWhitespace(prev.charAt(0));
        }
        c.beginBatchEdit();
        if (space) c.commitText(" ", 1);
        c.commitText(value, 1);
        if (!Character.isWhitespace(value.charAt(value.length() - 1))) {
            c.commitText(" ", 1);
        }
        c.endBatchEdit();

        shiftLocked = false;
        shiftOnce = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        rebuildRows();
        updateSuggestions();
    }

    private void openSettings() {
        Intent i = new Intent(this, SettingsActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    private String enterLabelFor(EditorInfo info) {
        if (info == null) return "\u2192";
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return "\u2192";
        }
        switch (info.imeOptions & EditorInfo.IME_MASK_ACTION) {
            case EditorInfo.IME_ACTION_GO:
                return "перейти";
            case EditorInfo.IME_ACTION_SEARCH:
                return "найти";
            case EditorInfo.IME_ACTION_SEND:
                return "отправить";
            case EditorInfo.IME_ACTION_NEXT:
                return "далее";
            case EditorInfo.IME_ACTION_DONE:
                return "готово";
            default:
                return "\u2192";
        }
    }
}
