package ru.oxi.xiboard;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;

import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.inputmethodservice.InputMethodService;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
    private RootFrame root;
    private FrameLayout keyboardPanel;
    private FrameLayout.LayoutParams panelLp;
    private LinearLayout column;
    private FrameLayout.LayoutParams columnLp;
    private LinearLayout floatBar;
    private TextView floatBarGrip;
    private TextView floatBarDock;
    private TextView resizeHandle;
    private boolean floatingNow;
    private int liveFloatW = Prefs.FLOAT_W_DEFAULT, liveFloatH = Prefs.FLOAT_H_DEFAULT;
    private int liveFloatX = Prefs.FLOAT_X_DEFAULT, liveFloatY = Prefs.FLOAT_Y_DEFAULT;
    private boolean draggingFloat;
    private boolean resizingFloat;
    private float dragDownRawX, dragDownRawY;
    private int dragStartLeft, dragStartTop;
    private int dragStartFloatW, dragStartFloatH;
    private int dragStartPanelH;
    private int floatAnchorLeft, floatAnchorTop;
    private LinearLayout strip;
    private LinearLayout clipPanel;
    private LinearLayout clipList;
    private EmojiPanel emojiPanel;
    private AltBarView altBar;
    private int altBarHeightPx;
    /** Нижний край попапа вариантов в координатах KeyboardView. */
    private float altAnchorBottom = -1f;
    private FrameLayout choicePanel;
    private boolean emojiPanelShown;
    private boolean choicePanelShown;
    private LinearLayout voicePanel;
    private TextView voiceStatusView;
    private TextView voicePartialView;
    private FrameLayout voiceMicWrap;
    private ImageView voiceMicIcon;
    private TextView voiceLangKey;
    private TextView voiceStripText;
    private boolean voicePanelShown;
    private boolean voiceListening;
    private boolean voiceInserted;
    private boolean voiceLamp;
    private String voiceStatus = "";
    private String voicePartial = "";
    private VoiceEngine voice;
    private int voiceGen;
    private ClipboardStore clips;
    private ClipboardManager clipboard;
    private boolean clipPanelShown;
    private String quickClipText;
    private Uri quickClipUri;
    private String quickClipMime;
    private boolean quickClipShot;
    private long quickClipAt;
    private String lastClipSig;
    private ContentObserver screenshotObserver;
    private long lastShotId = -1;
    private Theme theme;
    private Vibrator vibrator;
    private AudioManager audio;

    private String lang = "ru";
    private int page = KeyboardLayout.PAGE_LETTERS;
    private boolean shiftOnce;
    private boolean shiftAuto;
    private boolean shiftLocked;
    private boolean privateField;
    private boolean autoCapField = true;
    /** Поле отдаёт текст до курсора: только тогда верим пересчёту автокапса. */
    private boolean contextReliable;
    private boolean multiLineField;
    private String enterLabel = "\u2192";
    private final List<String> suggestions = new ArrayList<>();
    private NextWords nextWords;
    private String clipQuery = "";
    private boolean clipSearch;
    private TextView clipSearchBar;
    private String stripKey;
    private String pendingVoice;
    private String undoOld;
    private String undoNew;
    private String fixOld;
    private String fixNew;
    private String countryTailFull;
    private String[] countryTailWords;
    private int countryTailIndex;
    private volatile int suggestGen;
    private final ExecutorService suggestPool = Executors.newSingleThreadExecutor();

    private final Handler main = new Handler(Looper.getMainLooper());

    private final ClipboardManager.OnPrimaryClipChangedListener clipListener =
            new ClipboardManager.OnPrimaryClipChangedListener() {
                @Override public void onPrimaryClipChanged() {
                    syncClipboard(true);
                }
            };

    /** Корневой контейнер: в плавающем режиме занимает весь экран. */
    private static final class RootFrame extends FrameLayout {
        boolean fillHeight;

        RootFrame(Context context) {
            super(context);
        }

        void setFillHeight(boolean fill) {
            if (fillHeight != fill) {
                fillHeight = fill;
                requestLayout();
            }
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (fillHeight && MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
                int h = MeasureSpec.getSize(heightSpec);
                super.onMeasure(widthSpec,
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            } else {
                super.onMeasure(widthSpec, heightSpec);
            }
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        makeWindowTransparent();
        sp = Prefs.of(this);
        sp.registerOnSharedPreferenceChangeListener(this);
        VoiceBus.setListener(this);
        new LayoutStore(this).load();
        clips = new ClipboardStore(this);
        clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.addPrimaryClipChangedListener(clipListener);
        }
        theme = Prefs.uiTheme(this);
        lang = Prefs.activeLang(this);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        words = new Words(this);
        nextWords = new NextWords(getFilesDir());
        words.loadAsync(new Runnable() {
            @Override public void run() {
                updateSuggestions();
            }
        });
    }

    @Override public View onCreateInputView() {
        if (root == null) buildRoot();
        // На некоторых прошивках Android повторно отдаёт тот же root,
        // который ещё висит в старом InputFrame: addView падает с
        // «child already has a parent». Отцепляем перед возвратом.
        android.view.ViewParent parent = root.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(root);
        }
        return root;
    }

    /** В альбомной ориентации остаёмся обычной клавиатурой, без fullscreen-редактора. */
    @Override public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override public void onConfigureWindow(Window win, boolean isFullscreen,
                                            boolean isCandidatesOnly) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly);
        if (isCandidatesOnly) return;
        boolean floating = Prefs.b(this, Prefs.FLOAT, false);
        if (win != null) {
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    floating ? ViewGroup.LayoutParams.MATCH_PARENT
                            : ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /**
     * Плавающая клавиатура рисуется в полноэкранном прозрачном окне,
     * но касания принимает только внутри своей панели — остальное
     * проходит в приложение, а само приложение не сжимается.
     */
    @Override public void onComputeInsets(Insets outInsets) {
        super.onComputeInsets(outInsets);
        if (!floatingNow || root == null || keyboardPanel == null) return;
        int h = 0;
        try {
            if (getWindow() != null && getWindow().getWindow() != null) {
                h = getWindow().getWindow().getDecorView().getHeight();
            }
        } catch (Throwable ignored) {
        }
        if (h <= 0 && root != null) h = root.getHeight();
        if (h <= 0) h = getResources().getDisplayMetrics().heightPixels;
        outInsets.contentTopInsets = h;
        outInsets.visibleTopInsets = h;
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
        int pw = keyboardPanel.getWidth();
        int ph = keyboardPanel.getHeight();
        if (pw > 0 && ph > 0) {
            int[] loc = new int[2];
            keyboardPanel.getLocationInWindow(loc);
            outInsets.touchableRegion.set(loc[0], loc[1],
                    loc[0] + pw, loc[1] + ph);
        } else {
            outInsets.touchableRegion.setEmpty();
        }
    }

    /** Окно IME прозрачное: фон рисует только панель клавиатуры. */
    private void makeWindowTransparent() {
        try {
            if (getWindow() == null || getWindow().getWindow() == null) return;
            getWindow().getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            getWindow().getWindow().getDecorView()
                    .setBackgroundColor(Color.TRANSPARENT);
        } catch (Throwable ignored) {
        }
    }

    private void buildRoot() {
        root = new RootFrame(this);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                if (floatingNow) updateFloatingMargins();
            }
        });

        keyboardPanel = new FrameLayout(this);
        keyboardPanel.setBackgroundColor(theme.bg);
        panelLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        root.addView(keyboardPanel, panelLp);
        keyboardPanel.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                if (floatingNow) {
                    updateFloatingMargins();
                    if (root != null) root.requestLayout();
                }
            }
        });

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        columnLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        keyboardPanel.addView(column, columnLp);

        floatBar = buildFloatBar();
        column.addView(floatBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));
        floatBar.setVisibility(View.GONE);

        strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(4), 0, dp(4), 0);
        strip.setBackgroundColor(theme.strip);
        column.addView(strip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        keyboard = new KeyboardView(this);
        keyboard.setHost(this);
        column.addView(keyboard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        clipPanel = buildClipPanel();
        clipPanel.setVisibility(View.GONE);
        keyboardPanel.addView(clipPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        emojiPanel = new EmojiPanel(this, theme, new EmojiPanel.Listener() {
            @Override public void onPick(String emoji) {
                onText(emoji);
            }

            @Override public void onBackspace() {
                // Без outer-квалификатора это рекурсивный вызов самого
                // слушателя: Backspace в эмодзи падал со StackOverflowError.
                KeyboardService.this.onBackspace();
            }

            @Override public void onClose() {
                hideEmojiPanel();
            }
        });
        emojiPanel.setVisibility(View.GONE);
        keyboardPanel.addView(emojiPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        choicePanel = new FrameLayout(this);
        choicePanel.setBackgroundColor(0x99000000);
        choicePanel.setVisibility(View.GONE);
        choicePanel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideChoicePanel();
            }
        });
        keyboardPanel.addView(choicePanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        voicePanel = buildVoicePanel();
        voicePanel.setVisibility(View.GONE);
        keyboardPanel.addView(voicePanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        altBar = new AltBarView(this);
        altBar.setVisibility(View.GONE);
        keyboardPanel.addView(altBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44), Gravity.TOP));

        stripKey = null;
        applyConfig();
    }

    /** Верхняя плашка плавающей клавиатуры: перетаскивание и возврат вниз. */
    private LinearLayout buildFloatBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), 0, dp(4), 0);
        bar.setBackgroundColor(theme.special);
        bar.setClickable(true);

        floatBarGrip = Ui.text(this, "\u283F  \u041F\u0435\u0440\u0435\u0442\u0430\u0449\u0438\u0442\u044C",
                11, theme.muted, true);
        floatBarGrip.setSingleLine(true);
        floatBarGrip.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(floatBarGrip, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        resizeHandle = buildResizeHandle();
        bar.addView(resizeHandle, new LinearLayout.LayoutParams(
                dp(30), ViewGroup.LayoutParams.MATCH_PARENT));

        floatBarDock = Ui.pill(this, "\u0417\u0430\u043A\u0440\u0435\u043F\u0438\u0442\u044C",
                theme, false);
        floatBarDock.setTextSize(11);
        floatBarDock.setSingleLine(true);
        floatBarDock.setPadding(dp(8), dp(3), dp(8), dp(3));
        floatBarDock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                draggingFloat = false;
                resizingFloat = false;
                sp.edit().putBoolean(Prefs.FLOAT, false).apply();
            }
        });
        bar.addView(floatBarDock);

        bar.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                return onFloatBarTouch(v, e);
            }
        });
        return bar;
    }

    /** Ручка в верхней плашке: потянуть вправо/вниз — увеличить клавиатуру. */
    private TextView buildResizeHandle() {
        TextView handle = new TextView(this);
        handle.setText("\u2198");
        handle.setTextSize(17);
        handle.setGravity(Gravity.CENTER);
        handle.setClickable(true);
        handle.setTextColor(theme.accent);
        handle.setContentDescription("\u0418\u0437\u043C\u0435\u043D\u0438\u0442\u044C \u0440\u0430\u0437\u043C\u0435\u0440");
        handle.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                return onResizeTouch(v, e);
            }
        });
        return handle;
    }

    private boolean onFloatBarTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                draggingFloat = true;
                dragDownRawX = e.getRawX();
                dragDownRawY = e.getRawY();
                dragStartLeft = keyboardPanel.getLeft();
                dragStartTop = keyboardPanel.getTop();
                disallowIntercept(v, true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!draggingFloat) return true;
                int dx = Math.round(e.getRawX() - dragDownRawX);
                int dy = Math.round(e.getRawY() - dragDownRawY);
                moveFloatingPanel(dragStartLeft + dx, dragStartTop + dy);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (draggingFloat) {
                    draggingFloat = false;
                    disallowIntercept(v, false);
                    saveFloatPosition();
                }
                return true;
            default:
                return false;
        }
    }

    private boolean onResizeTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                resizingFloat = true;
                dragDownRawX = e.getRawX();
                dragDownRawY = e.getRawY();
                dragStartFloatW = liveFloatW;
                dragStartFloatH = liveFloatH;
                dragStartPanelH = Math.max(1, keyboardPanel.getHeight());
                floatAnchorLeft = keyboardPanel.getLeft();
                floatAnchorTop = keyboardPanel.getTop();
                disallowIntercept(v, true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!resizingFloat) return true;
                int rw = root != null && root.getWidth() > 0
                        ? root.getWidth()
                        : Math.max(1, getResources().getDisplayMetrics().widthPixels);
                int dx = Math.round(e.getRawX() - dragDownRawX);
                int dy = Math.round(e.getRawY() - dragDownRawY);
                int nw = Prefs.clamp(dragStartFloatW
                        + Math.round(dx * 100f / Math.max(1, rw)),
                        Prefs.FLOAT_W_MIN, Prefs.FLOAT_W_MAX);
                int nh = Prefs.clamp(dragStartFloatH
                        + Math.round(dy * 100f / Math.max(1, dragStartPanelH)),
                        Prefs.FLOAT_H_MIN, Prefs.FLOAT_H_MAX);
                if (nw != liveFloatW || nh != liveFloatH) {
                    liveFloatW = nw;
                    liveFloatH = nh;
                    applyFloatingGeometry();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (resizingFloat) {
                    resizingFloat = false;
                    disallowIntercept(v, false);
                    saveFloatSize();
                    saveFloatPosition();
                }
                return true;
            default:
                return false;
        }
    }

    private static void disallowIntercept(View v, boolean disallow) {
        if (v != null && v.getParent() != null) {
            v.getParent().requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private void moveFloatingPanel(int left, int top) {
        if (root == null || panelLp == null || keyboardPanel == null) return;
        int edge = dp(4);
        int rw = root.getWidth();
        int rh = root.getHeight();
        int pw = keyboardPanel.getWidth();
        int ph = keyboardPanel.getHeight();
        int maxX = Math.max(0, rw - pw - 2 * edge);
        int maxY = Math.max(0, rh - ph - 2 * edge);
        int x = Prefs.clamp(left, edge, edge + maxX);
        int y = Prefs.clamp(top, edge, edge + maxY);
        panelLp.leftMargin = x;
        panelLp.topMargin = y;
        liveFloatX = maxX > 0
                ? Prefs.clamp(Math.round((x - edge) * 1000f / maxX), 0, 1000)
                : 500;
        liveFloatY = maxY > 0
                ? Prefs.clamp(Math.round((y - edge) * 1000f / maxY), 0, 1000)
                : 500;
        keyboardPanel.setLayoutParams(panelLp);
        root.requestLayout();
    }

    private void saveFloatPosition() {
        if (sp == null) return;
        sp.edit()
                .putInt(Prefs.FLOAT_X, liveFloatX)
                .putInt(Prefs.FLOAT_Y, liveFloatY)
                .apply();
    }

    private void saveFloatSize() {
        if (sp == null) return;
        sp.edit()
                .putInt(Prefs.FLOAT_W, liveFloatW)
                .putInt(Prefs.FLOAT_H, liveFloatH)
                .apply();
    }

    /** Пересчитать отступы плавающей панели по сохранённым долям. */
    private void updateFloatingMargins() {
        if (!floatingNow || root == null || keyboardPanel == null || panelLp == null) {
            return;
        }
        int rw = root.getWidth();
        int rh = root.getHeight();
        int pw = keyboardPanel.getWidth();
        int ph = keyboardPanel.getHeight();
        if (rw <= 0 || rh <= 0 || pw <= 0 || ph <= 0) return;
        int edge = dp(4);
        int maxX = Math.max(0, rw - pw - 2 * edge);
        int maxY = Math.max(0, rh - ph - 2 * edge);
        int x, y;
        if (resizingFloat) {
            // При изменении размера держим левый верхний угол на месте,
            // а долю положения пересчитываем от фактических координат.
            x = Prefs.clamp(floatAnchorLeft, edge, edge + maxX);
            y = Prefs.clamp(floatAnchorTop, edge, edge + maxY);
            liveFloatX = maxX > 0
                    ? Prefs.clamp(Math.round((x - edge) * 1000f / maxX), 0, 1000)
                    : 500;
            liveFloatY = maxY > 0
                    ? Prefs.clamp(Math.round((y - edge) * 1000f / maxY), 0, 1000)
                    : 500;
        } else {
            x = edge + Math.round(maxX * liveFloatX / 1000f);
            y = edge + Math.round(maxY * liveFloatY / 1000f);
        }
        if (panelLp.leftMargin != x || panelLp.topMargin != y) {
            panelLp.leftMargin = x;
            panelLp.topMargin = y;
            keyboardPanel.setLayoutParams(panelLp);
        }
    }

    /** Применить ширину/высоту плавающей клавиатуры без пересборки рядов. */
    private void applyFloatingGeometry() {
        if (!floatingNow || keyboardPanel == null) return;
        Prefs.Look base = Prefs.look(this);
        Prefs.Look look = base.scaledHeight(liveFloatH);
        if (strip != null) {
            strip.setBackgroundColor(theme.strip);
            ViewGroup.LayoutParams lp = strip.getLayoutParams();
            if (lp != null) {
                lp.height = dp(look.stripHeight);
                strip.setLayoutParams(lp);
            }
        }
        if (altBar != null) {
            altBarHeightPx = dp(look.stripHeight);
            ViewGroup.LayoutParams lp = altBar.getLayoutParams();
            if (lp != null) {
                lp.height = altBarHeightPx;
                altBar.setLayoutParams(lp);
            }
            altBar.configure(theme, look.textScale);
        }
        if (keyboard != null) keyboard.configure(theme, look);
        applyPanelLayout();
        if (root != null) root.requestLayout();
        if (keyboardPanel != null) {
            keyboardPanel.post(new Runnable() {
                @Override public void run() {
                    updateFloatingMargins();
                }
            });
        }
    }

    private LinearLayout buildClipPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(theme.bg);
        panel.setPadding(dp(8), dp(6), dp(8), dp(6));
        panel.setClickable(true);

        LinearLayout head = Ui.row(this);
        TextView title = Ui.text(this, "Буфер обмена", 16, theme.text, true);
        head.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView clear = Ui.pill(this, "Очистить", theme, false);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirmClearClipboard();
            }
        });
        head.addView(clear);

        TextView close = Ui.pill(this, "Готово", theme, true);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = dp(6);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideClipPanel();
            }
        });
        head.addView(close, closeLp);
        panel.addView(head);

        LinearLayout tools = Ui.row(this);
        tools.setPadding(0, dp(6), 0, dp(2));
        addEditTool(tools, "Выделить", android.R.id.selectAll);
        addEditTool(tools, "Копировать", android.R.id.copy);
        addEditTool(tools, "Вставить", android.R.id.paste);
        TextView shrink = Ui.pill(this, "Сжать", theme, false);
        shrink.setTextSize(11);
        shrink.setPadding(dp(9), dp(6), dp(9), dp(6));
        shrink.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                long saved = clips.compressShots();
                refreshClipPanel();
                Ui.toast(KeyboardService.this, saved > 0
                        ? "освобождено " + sizeLabel(saved)
                        : "снимки уже сжаты");
            }
        });
        LinearLayout.LayoutParams shrinkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        shrinkLp.leftMargin = dp(6);
        tools.addView(shrink, shrinkLp);
        panel.addView(tools);

        LinearLayout searchRow = Ui.row(this);
        searchRow.setPadding(0, dp(6), 0, dp(2));
        final TextView searchToggle = Ui.pill(this, "Поиск", theme, false);
        searchToggle.setTextSize(11);
        searchToggle.setPadding(dp(9), dp(6), dp(9), dp(6));
        searchToggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                clipSearch = !clipSearch;
                if (!clipSearch) clipQuery = "";
                searchToggle.setText(clipSearch ? "Стоп" : "Поиск");
                updateClipSearchBar();
                refreshClipPanel();
            }
        });
        searchRow.addView(searchToggle);

        clipSearchBar = Ui.text(this, "", 12, theme.muted, false);
        clipSearchBar.setSingleLine(true);
        clipSearchBar.setEllipsize(TextUtils.TruncateAt.END);
        clipSearchBar.setPadding(dp(8), 0, 0, 0);
        searchRow.addView(clipSearchBar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(searchRow);
        updateClipSearchBar();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        clipList = new LinearLayout(this);
        clipList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(clipList, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return panel;
    }

    /** Очистка истории буфера — только после подтверждения. */
    private void confirmClearClipboard() {
        if (clips == null || choicePanel == null) return;
        final List<ClipboardStore.Clip> items = clips.list();
        if (items.isEmpty()) {
            Ui.toast(this, "история буфера уже пуста");
            return;
        }
        long bytes = clips.totalBytes();
        choicePanel.removeAllViews();
        choicePanel.setBackgroundColor(theme.light ? 0x66000000 : 0x99000000);

        LinearLayout card = Ui.card(this, theme);
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // клик по карточке не закрывает подтверждение
            }
        });

        TextView title = Ui.text(this, "Очистить буфер обмена?",
                18, theme.text, true);
        card.addView(title);
        TextView note = Ui.text(this,
                "Будут удалены все записи (" + items.size() + " шт., "
                        + sizeLabel(bytes) + ") и сохранённые скриншоты. "
                        + "Это действие нельзя отменить.",
                13, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 14));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        LinearLayout buttons = Ui.row(this);
        buttons.setGravity(Gravity.END);
        TextView cancel = Ui.pill(this, "Отмена", theme, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideChoicePanel();
            }
        });
        final TextView ok = Ui.pill(this, "Очистить", theme, true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                clips.clear();
                hideChoicePanel();
                refreshClipPanel();
                Ui.toast(KeyboardService.this, "история буфера очищена");
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 8);
        buttons.addView(cancel);
        buttons.addView(ok, gap);
        card.addView(buttons);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        int margin = Ui.dp(this, 12);
        ScrollView cardScroll = new ScrollView(this);
        cardScroll.setFillViewport(false);
        cardScroll.setClipToPadding(false);
        cardScroll.setPadding(margin, margin, margin, margin);
        cardScroll.addView(card, cardLp);
        choicePanel.addView(cardScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.BOTTOM));

        fitPanel(choicePanel);
        choicePanel.setVisibility(View.VISIBLE);
        choicePanel.bringToFront();
        choicePanelShown = true;
    }

    private void addEditTool(LinearLayout row, String label, final int action) {
        TextView tv = Ui.pill(this, label, theme, false);
        tv.setTextSize(11);
        tv.setPadding(dp(9), dp(6), dp(9), dp(6));
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                InputConnection c = ic();
                if (c != null) c.performContextMenuAction(action);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        if (row.getChildCount() > 0) lp.leftMargin = dp(4);
        row.addView(tv, lp);
    }

    /**
     * Голосовая панель: большая кнопка микрофона и привычные клавиши.
     * Это не отдельное окно, а та же клавиатура — высота не меняется.
     */
    private LinearLayout buildVoicePanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(theme.bg);
        panel.setPadding(dp(10), dp(6), dp(10), dp(6));
        panel.setClickable(true);

        LinearLayout head = Ui.row(this);
        TextView title = Ui.text(this, "Голосовой ввод", 16, theme.text, true);
        head.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = Ui.pill(this, "Отмена", theme, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                cancelVoice();
            }
        });
        head.addView(cancel);
        panel.addView(head);

        voiceStatusView = Ui.text(this, "Готов", 12, theme.muted, false);
        voiceStatusView.setPadding(0, dp(4), 0, dp(2));
        panel.addView(voiceStatusView);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        voicePartialView = Ui.text(this, "", 17, theme.text, false);
        voicePartialView.setMinHeight(dp(54));
        voicePartialView.setPadding(0, dp(4), 0, dp(6));
        voicePartialView.setLineSpacing(dp(3), 1f);
        scroll.addView(voicePartialView, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout micRow = Ui.row(this);
        micRow.setGravity(Gravity.CENTER);
        voiceMicWrap = new FrameLayout(this);
        voiceMicWrap.setBackground(Ui.circle(this, theme.key, theme.border, 1));
        voiceMicIcon = iconView(R.drawable.ic_mic, theme.text);
        voiceMicWrap.addView(voiceMicIcon, new FrameLayout.LayoutParams(
                dp(30), dp(30), Gravity.CENTER));
        voiceMicWrap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleVoice();
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                dp(78), dp(78));
        mlp.topMargin = dp(4);
        mlp.bottomMargin = dp(2);
        micRow.addView(voiceMicWrap, mlp);
        panel.addView(micRow);

        TextView hint = Ui.text(this,
                "Тап — слушать, ещё тап — вставить", 11, theme.muted, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, dp(5));
        panel.addView(hint);

        LinearLayout keys = Ui.row(this);
        keys.setPadding(0, 0, 0, 0);

        voiceLangKey = voiceKey(KeyboardLayout.shortName(lang));
        voiceLangKey.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onLang();
                if (voiceLangKey != null) {
                    voiceLangKey.setText(KeyboardLayout.shortName(lang));
                }
            }
        });
        addVoiceKey(keys, voiceLangKey, 0, 52);

        TextView del = voiceKey("\u232B");
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onBackspace();
            }
        });
        addVoiceKey(keys, del, 6, 52);

        TextView space = voiceKey("Пробел");
        space.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onSpace();
            }
        });
        addVoiceKey(keys, space, 6, 0);

        TextView enter = voiceKey(enterLabel);
        enter.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onEnter();
            }
        });
        addVoiceKey(keys, enter, 6, 48);

        TextView done = voiceKey("\u2713");
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (voice != null) stopVoiceEngine();
                hideVoicePanel();
            }
        });
        addVoiceKey(keys, done, 6, 48);

        panel.addView(keys);
        return panel;
    }

    private TextView voiceKey(String label) {
        TextView key = Ui.text(this, label, 14, theme.text, false);
        key.setGravity(Gravity.CENTER);
        key.setSingleLine(true);
        key.setPadding(dp(8), dp(10), dp(8), dp(10));
        key.setBackground(Ui.rounded(this, theme.key, theme.border, 4, 1));
        return key;
    }

    private void addVoiceKey(LinearLayout row, TextView key, int gap, int width) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                width > 0 ? dp(width) : 0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                width > 0 ? 0f : 1f);
        if (gap > 0) lp.leftMargin = dp(gap);
        row.addView(key, lp);
    }

    private void showVoicePanel() {
        if (voicePanel == null) return;
        hideClipPanel();
        hideEmojiPanel();
        hideChoicePanel();
        hideAltRow();
        fitPanel(voicePanel);
        voicePanel.setVisibility(View.VISIBLE);
        voicePanel.bringToFront();
        voicePanelShown = true;
        voiceInserted = false;
        if (voice == null) {
            if (canRecord()) {
                startVoiceEngine(true);
            } else {
                voiceStatus = "Разреши микрофон — кнопка в настройках";
                updateVoiceViews();
            }
        }
        updateVoiceViews();
    }

    private void hideVoicePanel() {
        if (voicePanel != null) voicePanel.setVisibility(View.GONE);
        voicePanelShown = false;
        if (voice == null) {
            voiceStatus = "";
            voicePartial = "";
        }
        refreshStrip();
    }

    /** Отмена: распознанное не вставляем. */
    private void cancelVoice() {
        voiceGen++;
        if (voice != null) {
            VoiceEngine current = voice;
            voice = null;
            current.stop();
        }
        voiceListening = false;
        voiceStatus = "";
        voicePartial = "";
        hideVoicePanel();
        updateVoiceViews();
    }

    /** Закрыть клавиатуру или сменить поле — запись прекращаем. */
    private void endVoiceSession() {
        if (voice != null || voicePanelShown) cancelVoice();
    }

    /** Тап по микрофону в полосе: слушать здесь же, без окна. */
    private void onMicTap() {
        if (voice != null) {
            if (voiceListening) stopVoiceEngine();
            else cancelVoice();
            return;
        }
        if (!canRecord()) {
            askMicPermission();
            return;
        }
        startVoiceEngine(false);
    }

    /** Тап по большой кнопке в голосовой панели. */
    private void toggleVoice() {
        if (voiceListening) {
            stopVoiceEngine();
            return;
        }
        if (voice != null) return;
        if (!canRecord()) {
            askMicPermission();
            return;
        }
        startVoiceEngine(true);
    }

    private void startVoiceEngine(final boolean bigMode) {
        voiceGen++;
        final int gen = voiceGen;
        voiceListening = false;
        voiceInserted = false;
        voiceStatus = "Готовлю модель\u2026";
        voicePartial = "";
        updateVoiceViews();
        voice = new VoiceEngine(this, new VoiceEngine.Listener() {
            @Override public void onStatus(final String text) {
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != voiceGen) return;
                        voiceStatus = text == null ? "" : text;
                        if (voiceStatus.startsWith("Говори")) voiceListening = true;
                        updateVoiceViews();
                    }
                });
            }

            @Override public void onPartial(final String text) {
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != voiceGen) return;
                        voiceListening = true;
                        voicePartial = text == null ? "" : text;
                        updateVoiceViews();
                    }
                });
            }

            @Override public void onSegment(final String text) {
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != voiceGen) return;
                        String value = text == null ? "" : text.trim();
                        if (value.isEmpty()) return;
                        voicePartial = "";
                        voiceInserted = true;
                        insertVoice(value);
                        // В режиме большой кнопки показываем, что уже вставлено.
                        if (voicePanelShown) {
                            voiceStatus = "Вставлено. Слушаю дальше\u2026";
                        }
                        updateVoiceViews();
                        refreshStrip();
                    }
                });
            }

            @Override public void onResult(final String text) {
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != voiceGen) return;
                        finishVoice(text);
                    }
                });
            }

            @Override public void onError(final String text) {
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != voiceGen) return;
                        voice = null;
                        voiceListening = false;
                        voiceInserted = false;
                        voiceStatus = text == null ? "Ошибка" : text;
                        voicePartial = "";
                        updateVoiceViews();
                        Ui.toast(KeyboardService.this, voiceStatus);
                    }
                });
            }
        }, Prefs.b(this, Prefs.VOICE_CONTINUOUS, true), lang);
        voice.start();
    }

    private void stopVoiceEngine() {
        if (voice == null) return;
        voiceStatus = "Останавливаю\u2026";
        voiceListening = false;
        updateVoiceViews();
        voice.stop();
    }

    private void finishVoice(String text) {
        voice = null;
        voiceListening = false;
        boolean inserted = voiceInserted;
        voiceInserted = false;
        voiceStatus = "";
        voicePartial = "";
        String value = text == null ? "" : text.trim();
        if (!value.isEmpty()) {
            insertVoice(value);
            inserted = true;
        }
        if (inserted) {
            if (voicePanelShown) voiceStatus = "Вставлено. Можно ещё раз.";
        } else {
            Ui.toast(this, "Ничего не расслышал");
        }
        updateVoiceViews();
        refreshStrip();
    }

    private boolean canRecord() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(
                Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void askMicPermission() {
        Ui.toast(this, "Разреши микрофон в настройках xiboard");
        try {
            Intent i = new Intent(this, SettingsActivity.class);
            i.putExtra(SettingsActivity.EXTRA_ASK_MIC, true);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private String voiceStripLabel() {
        String status = voiceStatus == null ? "" : voiceStatus;
        String part = voicePartial == null ? "" : voicePartial;
        if (!part.isEmpty()) return part;
        if (!status.isEmpty()) return status;
        return "Слушаю\u2026";
    }

    private void updateVoiceViews() {
        if (voiceStatusView != null) {
            voiceStatusView.setText(voiceStatus.isEmpty() ? "Готов" : voiceStatus);
        }
        if (voicePartialView != null) voicePartialView.setText(voicePartial);
        if (voiceMicWrap != null) {
            voiceMicWrap.setBackground(Ui.circle(this,
                    voiceListening ? theme.accentFill() : theme.key,
                    voiceListening ? theme.accent : theme.border, 1));
        }
        if (voiceMicIcon != null) {
            voiceMicIcon.setImageTintList(ColorStateList.valueOf(
                    voiceListening ? theme.accentText() : theme.text));
        }
        if (voiceLangKey != null) {
            voiceLangKey.setText(KeyboardLayout.shortName(lang));
        }
        if (voiceLamp != voiceListening || voiceStripText == null) {
            voiceLamp = voiceListening;
            refreshStrip();
        } else if (voiceStripText != null) {
            voiceStripText.setText(voiceStripLabel());
        }
    }

    private void showClipPanel() {
        if (clipPanel == null) return;
        fitPanel(clipPanel);
        refreshClipPanel();
        clipPanel.setVisibility(View.VISIBLE);
        clipPanel.bringToFront();
        clipPanelShown = true;
    }

    /**
     * Высота любой панели — ровно высота клавиатуры: полоса и клавиши.
     * Поэтому окно ввода не разворачивается на весь экран, когда открыты
     * эмодзи или буфер, и высота не зависит от того, сколько в панели
     * содержимого: длинный список прокручивается внутри.
     */
    private int panelHeight() {
        int h = column == null ? 0 : column.getHeight();
        if (h <= 0 && column != null) h = column.getMeasuredHeight();
        if (h <= 0 && keyboard != null) {
            int kh = keyboard.getMeasuredHeight();
            if (kh > 0) h = kh + dp(Prefs.stripHeight(this));
        }
        if (h <= 0) h = dp(280);
        return h;
    }

    /** Поставить панель на место клавиатуры, не меняя общую высоту окна. */
    private void fitPanel(View panel) {
        if (panel == null) return;
        ViewGroup.LayoutParams raw = panel.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            lp.height = panelHeight();
            lp.gravity = Gravity.BOTTOM;
            panel.setLayoutParams(lp);
        } else if (raw != null) {
            raw.height = panelHeight();
            panel.setLayoutParams(raw);
        }
    }

    private void hideClipPanel() {
        if (clipPanel != null) clipPanel.setVisibility(View.GONE);
        clipPanelShown = false;
        clipSearch = false;
        clipQuery = "";
        updateClipSearchBar();
    }

    /** Строка поиска в панели буфера: текст набирается клавиатурой. */
    private void updateClipSearchBar() {
        if (clipSearchBar == null) return;
        if (clipSearch) {
            clipSearchBar.setText(clipQuery.isEmpty()
                    ? "Печатай на клавиатуре: поиск по истории"
                    : clipQuery + "\u258F");
            clipSearchBar.setTextColor(theme.accent);
        } else {
            clipSearchBar.setText("Поиск по текстовой истории");
            clipSearchBar.setTextColor(theme.muted);
        }
    }

    private void showEmojiPanel() {
        if (emojiPanel == null) return;
        try {
            hideAltRow();
            hideClipPanel();
            hideChoicePanel();
            fitPanel(emojiPanel);
            // Панель уже собрана в buildRoot/applyConfig. Пересобирать её
            // при каждом открытии не нужно: именно лишний removeAllViews
            // в момент показа мог ронять процесс.
            emojiPanel.setVisibility(View.VISIBLE);
            emojiPanel.bringToFront();
            emojiPanelShown = true;
        } catch (Throwable error) {
            CrashLog.write(this, error);
            emojiPanel.setVisibility(View.GONE);
            emojiPanelShown = false;
            Ui.toast(this, "Не удалось открыть эмодзи");
        }
    }

    private void hideEmojiPanel() {
        if (emojiPanel != null) emojiPanel.setVisibility(View.GONE);
        emojiPanelShown = false;
    }

    @Override public int altBarHeight() {
        if (altBarHeightPx > 0) return altBarHeightPx;
        return dp(44);
    }

    @Override public void onAltShow(String[] labels, int selected,
                                    float centerX, float anchorBottom) {
        if (altBar == null) return;
        altAnchorBottom = anchorBottom;
        placeAltBar();
        altBar.show(labels, selected, centerX);
        altBar.bringToFront();
        // Если окно клавиатуры в этот момент ещё пересчитывает высоту,
        // поправим позицию после раскладки.
        altBar.post(new Runnable() {
            @Override public void run() {
                if (altBar != null && altBar.getVisibility() == View.VISIBLE) {
                    placeAltBar();
                }
            }
        });
    }

    @Override public void onAltSelect(int selected) {
        if (altBar != null) altBar.select(selected);
    }

    @Override public void onAltHide() {
        altAnchorBottom = -1f;
        if (altBar != null) altBar.clear();
    }

    private void hideAltRow() {
        if (altBar != null) altBar.clear();
    }

    /** Долгое нажатие на язык: все раскладки и эмодзи в одном месте. */
    private void showLangPanel() {
        if (choicePanel == null) return;
        hideClipPanel();
        hideEmojiPanel();
        choicePanel.removeAllViews();
        choicePanel.setBackgroundColor(theme.light ? 0x66000000 : 0x99000000);

        LinearLayout card = Ui.card(this, theme);
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // клик по карточке не закрывает панель
            }
        });

        LinearLayout head = Ui.row(this);
        TextView title = Ui.text(this, "Раскладка и эмодзи", 16, theme.text, true);
        head.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = Ui.pill(this, "Готово", theme, true);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideChoicePanel();
            }
        });
        head.addView(close);
        card.addView(head);

        TextView note = Ui.text(this,
                "Выбери язык или открой эмодзи. Этот список появляется "
                        + "долгим нажатием на клавишу языка.",
                12, theme.muted, false);
        note.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(note);

        for (final String id : Prefs.enabledLangs(this)) {
            boolean active = id.equals(lang);
            String name = KeyboardLayout.name(id);
            TextView row = Ui.text(this,
                    (active ? "\u2713  " : "") + name + "   "
                            + KeyboardLayout.shortName(id),
                    15, active ? theme.accentText() : theme.text, active);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11),
                    Ui.dp(this, 12), Ui.dp(this, 11));
            row.setBackground(Ui.rounded(this,
                    active ? theme.accentFill() : theme.key,
                    active ? theme.accent : theme.border, 3, 1));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    useLang(id);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 4);
            card.addView(row, lp);
        }

        TextView emoji = Ui.text(this, "Эмодзи", 15,
                theme.text, false);
        Ui.iconLeft(this, emoji, R.drawable.ic_smiley, theme.accent, 17, 8);
        emoji.setPadding(Ui.dp(this, 12), Ui.dp(this, 11),
                Ui.dp(this, 12), Ui.dp(this, 11));
        emoji.setBackground(Ui.rounded(this, theme.key, theme.border, 3, 1));
        emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideChoicePanel();
                showEmojiPanel();
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Ui.dp(this, 8);
        card.addView(emoji, elp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        int margin = Ui.dp(this, 12);
        ScrollView cardScroll = new ScrollView(this);
        cardScroll.setFillViewport(false);
        cardScroll.setClipToPadding(false);
        cardScroll.setPadding(margin, margin, margin, margin);
        cardScroll.addView(card, cardLp);
        choicePanel.addView(cardScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.BOTTOM));

        fitPanel(choicePanel);
        choicePanel.setVisibility(View.VISIBLE);
        choicePanel.bringToFront();
        choicePanelShown = true;
    }

    private void hideChoicePanel() {
        if (choicePanel != null) choicePanel.setVisibility(View.GONE);
        choicePanelShown = false;
    }

    private void useLang(String id) {
        hideChoicePanel();
        if (id == null || id.equals(lang)) return;
        finishWord(false);
        clearCountryTail();
        finishSigma();
        Prefs.setLang(this, id);
        lang = id;
        page = KeyboardLayout.PAGE_LETTERS;
        shiftOnce = false;
        shiftAuto = false;
        shiftLocked = false;
        rebuildRowsNow();
        updateSuggestions();
        refreshStrip();
    }

    private void refreshClipPanel() {
        if (clipList == null || clips == null) return;
        clipList.removeAllViews();
        List<ClipboardStore.Clip> items = clips.list();
        List<ClipboardStore.Clip> shown = new ArrayList<>();
        String query = clipQuery == null ? ""
                : clipQuery.toLowerCase(Locale.ROOT).trim();
        for (ClipboardStore.Clip c : items) {
            if (query.isEmpty()) {
                shown.add(c);
            } else if (!c.hasImage()
                    && c.text.toLowerCase(Locale.ROOT).contains(query)) {
                shown.add(c);
            }
        }

        long bytes = clips.totalBytes();
        TextView summary = Ui.text(this,
                items.size() + " записей \u00b7 картинки "
                        + sizeLabel(bytes), 11, theme.muted, false);
        summary.setPadding(dp(4), 0, dp(4), dp(4));
        clipList.addView(summary);

        if (shown.isEmpty()) {
            TextView empty = Ui.text(this,
                    query.isEmpty()
                            ? "Пусто. Скопируй текст в любом приложении — он появится здесь."
                            : "По запросу «" + query + "» ничего нет.",
                    13, theme.muted, false);
            empty.setPadding(dp(8), dp(12), dp(8), dp(12));
            clipList.addView(empty);
            return;
        }
        for (final ClipboardStore.Clip clip : shown) {
            LinearLayout row = Ui.row(this);
            row.setPadding(0, dp(3), 0, dp(3));

            if (clip.hasImage()) {
                ImageView thumb = new ImageView(this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setBackground(Ui.rounded(this, theme.special,
                        theme.border, 3, 1));
                Uri uri = clip.uri(this);
                if (uri != null) {
                    try {
                        thumb.setImageURI(uri);
                    } catch (Throwable ignored) {
                    }
                }
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        dp(52), dp(52));
                tlp.rightMargin = dp(6);
                row.addView(thumb, tlp);
            }

            TextView text = Ui.text(this, clipLabel(clip),
                    14, theme.text, false);
            text.setMaxLines(2);
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setPadding(dp(10), dp(8), dp(10), dp(8));
            text.setBackground(Ui.rounded(this, theme.key, theme.border, 3, 1));
            if (clip.hasImage()) {
                Ui.iconLeft(this, text,
                        clip.shot ? R.drawable.ic_camera : R.drawable.ic_image,
                        theme.accent, 14, 5);
            }
            text.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (clip.hasImage()) {
                        Uri uri = clip.uri(KeyboardService.this);
                        if (uri != null) pasteImage(uri, clip.mime);
                    } else {
                        pasteClip(clip.text);
                    }
                }
            });
            row.addView(text, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView pin = Ui.text(this, clip.shot ? "\u221e"
                            : (clip.pinned ? "\u2605" : "\u2606"),
                    20, theme.accent, false);
            pin.setGravity(Gravity.CENTER);
            pin.setPadding(dp(10), dp(4), dp(10), dp(4));
            pin.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (clip.shot) {
                        Ui.toast(KeyboardService.this,
                                "скриншоты хранятся всегда");
                        return;
                    }
                    clips.togglePin(clip.text);
                    refreshClipPanel();
                }
            });
            row.addView(pin);

            TextView del = Ui.text(this, "\u00d7", 22, theme.muted, false);
            del.setGravity(Gravity.CENTER);
            del.setPadding(dp(8), dp(2), dp(8), dp(2));
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    clips.remove(clip);
                    refreshClipPanel();
                }
            });
            row.addView(del);
            clipList.addView(row);
        }
    }

    /** Подпись записи: текст с превью или дата картинки и её размер. */
    private String clipLabel(ClipboardStore.Clip clip) {
        if (!clip.hasImage()) return ClipboardStore.preview(clip.text, 240);
        String kind = clip.shot ? "Скриншот" : "Картинка";
        String when = new SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
                .format(new Date(clip.time));
        long size = clips.sizeOf(clip);
        return kind + " \u00b7 " + when
                + (size > 0 ? " \u00b7 " + sizeLabel(size) : "");
    }

    private static String sizeLabel(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f МБ", bytes / (1024.0 * 1024.0));
        }
        if (bytes >= 1024L) {
            return String.format(Locale.ROOT, "%d КБ", bytes / 1024L);
        }
        return bytes + " Б";
    }

    private void pasteClip(String text) {
        commitPaste(text);
        quickClipText = null;
        quickClipUri = null;
        quickClipMime = null;
        quickClipShot = false;
        hideClipPanel();
        refreshStrip();
    }

    /** Быстрая вставка последней копии из полосы над клавиатурой. */
    private void pasteQuickClip() {
        if (quickClipUri != null) {
            pasteImage(quickClipUri, quickClipMime);
        } else if (quickClipText != null) {
            commitPaste(quickClipText);
        }
        quickClipText = null;
        quickClipUri = null;
        quickClipMime = null;
        quickClipShot = false;
        refreshStrip();
    }

    /**
     * Вставка текста без сюрпризов: переводы строк не должны нажимать
     * Enter и отправлять сообщение. В однострочном поле они становятся
     * пробелами, в многострочном остаются. Хвостовые переводы строк
     * убираются всегда.
     */
    private void commitPaste(String raw) {
        InputConnection c = ic();
        if (c == null) return;
        String text = preparePaste(raw);
        if (text.isEmpty()) return;
        c.commitText(text, 1);
        updateSuggestions();
    }

    private String preparePaste(String raw) {
        String text = raw == null ? "" : raw;
        text = text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace('\u2028', '\n')
                .replace('\u2029', '\n');
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '\n') end--;
        text = text.substring(0, end);
        if (!multiLineField) {
            text = text.replace('\n', ' ').replace('\t', ' ');
        }
        return text;
    }

    /** Скриншот или картинка из буфера — через commitContent. */
    private void pasteImage(Uri uri, String mime) {
        InputConnection c = ic();
        if (c == null) return;
        if (!"content".equals(uri.getScheme())) {
            Ui.toast(this, "не удалось вставить изображение");
            return;
        }
        try {
            String type = mime == null ? "image/*" : mime;
            ClipDescription desc = new ClipDescription("screenshot",
                    new String[]{type});
            InputContentInfo info = new InputContentInfo(uri, desc);
            try {
                info.requestPermission();
            } catch (Exception ignored) {
            }
            boolean ok = c.commitContent(info,
                    InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
            if (!ok) Ui.toast(this, "поле не принимает изображение");
        } catch (Exception e) {
            Ui.toast(this, "не удалось вставить изображение");
        }
    }

    /**
     * Новый буфер: текст или картинка сразу появляются кнопкой в полосе
     * над клавиатурой. История копий ведётся отдельно.
     */
    private void syncClipboard(boolean fresh) {
        if (clipboard == null || clips == null) return;
        if (!fresh && quickClipShot) {
            if (System.currentTimeMillis() - quickClipAt < 10 * 60_000L) return;
            quickClipUri = null;
            quickClipMime = null;
            quickClipShot = false;
            refreshStrip();
        }
        try {
            if (!clipboard.hasPrimaryClip()) return;
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            ClipData.Item item = clip.getItemAt(0);
            if (item == null) return;
            ClipDescription desc = clip.getDescription();
            if (desc != null && desc.getExtras() != null
                    && desc.getExtras().getBoolean(
                    "android.content.extra.IS_SENSITIVE", false)) {
                return;
            }

            Uri uri = item.getUri();
            String mime = null;
            if (uri != null) {
                try {
                    mime = getContentResolver().getType(uri);
                } catch (Exception ignored) {
                }
            }
            if (mime == null && desc != null && desc.getMimeTypeCount() > 0) {
                mime = desc.getMimeType(0);
            }

            String sig = (desc == null ? 0 : desc.getTimestamp())
                    + "|" + (uri == null ? "" : uri.toString());
            if (!fresh && sig.equals(lastClipSig)) return;
            lastClipSig = sig;

            long ts = desc == null ? 0 : desc.getTimestamp();
            if (!fresh && ts > 1_000_000_000_000L
                    && System.currentTimeMillis() - ts > 120_000L) {
                quickClipText = null;
                quickClipUri = null;
                quickClipMime = null;
                quickClipShot = false;
                refreshStrip();
                return;
            }

            if (uri != null && mime != null && mime.startsWith("image/")) {
                quickClipUri = uri;
                quickClipMime = mime;
                quickClipText = null;
                quickClipShot = false;
                quickClipAt = System.currentTimeMillis();
                refreshStrip();
                return;
            }

            CharSequence text = item.coerceToText(this);
            String value = text == null ? "" : text.toString();
            String stored = ClipboardStore.clip(value);
            if (stored.isEmpty()) {
                quickClipText = null;
                quickClipUri = null;
                quickClipMime = null;
                quickClipShot = false;
                refreshStrip();
                return;
            }

            quickClipText = value;
            quickClipUri = null;
            quickClipMime = null;
            quickClipShot = false;
            quickClipAt = System.currentTimeMillis();
            if (Prefs.b(this, Prefs.CLIPBOARD, true)) clips.add(stored);
            if (clipPanelShown) refreshClipPanel();
            refreshStrip();
        } catch (Exception ignored) {
            // другое приложение может закрыть доступ к буферу
        }
    }

    /** Доступ к фото нужен только чтобы заметить новый скриншот. */
    private boolean canReadImages() {
        String permission = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void registerScreenshotObserver() {
        if (!Prefs.b(this, Prefs.SCREENSHOTS, true) || !canReadImages()) {
            unregisterScreenshotObserver();
            return;
        }
        if (screenshotObserver != null) return;
        screenshotObserver = new ContentObserver(main) {
            @Override public void onChange(boolean self) {
                checkLatestScreenshot();
            }
        };
        try {
            getContentResolver().registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true,
                    screenshotObserver);
        } catch (Exception e) {
            screenshotObserver = null;
        }
    }

    private void unregisterScreenshotObserver() {
        if (screenshotObserver == null) return;
        try {
            getContentResolver().unregisterContentObserver(screenshotObserver);
        } catch (Exception ignored) {
        }
        screenshotObserver = null;
        if (quickClipShot) {
            quickClipUri = null;
            quickClipMime = null;
            quickClipShot = false;
            refreshStrip();
        }
    }

    /** Последний файл в MediaStore, если это свежий скриншот. */
    private void checkLatestScreenshot() {
        if (!Prefs.b(this, Prefs.SCREENSHOTS, true) || !canReadImages()) return;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{
                            MediaStore.Images.Media._ID,
                            MediaStore.Images.Media.DISPLAY_NAME,
                            MediaStore.Images.Media.DATE_ADDED,
                            MediaStore.Images.Media.MIME_TYPE
                    },
                    null, null,
                    MediaStore.Images.Media.DATE_ADDED + " DESC");
            if (cursor == null || !cursor.moveToFirst()) return;
            long id = cursor.getLong(0);
            if (id == lastShotId) return;
            String name = cursor.getString(1);
            long added = cursor.getLong(2);
            long now = System.currentTimeMillis() / 1000L;
            if (now - added > 30L) return;
            String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
            if (!lower.contains("screenshot") && !lower.contains("screen")
                    && !lower.contains("скрин") && !lower.contains("снимок")) {
                return;
            }
            lastShotId = id;
            quickClipUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
            quickClipMime = cursor.getString(3);
            if (quickClipMime == null) quickClipMime = "image/*";
            quickClipText = null;
            quickClipShot = true;
            quickClipAt = System.currentTimeMillis();
            // Скриншот сразу попадает в историю и остаётся там навсегда:
            // файл копируется в приватную папку, лимиты его не вытесняют.
            if (clips != null) {
                ClipboardStore.Clip saved = clips.addImage(
                        quickClipUri, quickClipMime, true);
                if (saved != null && clipPanelShown) refreshClipPanel();
            }
            refreshStrip();
        } catch (Exception ignored) {
            // нет доступа к MediaStore
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private void applyConfig() {
        theme = Prefs.uiTheme(this);
        Prefs.Look base = Prefs.look(this);
        lang = normalizeLang(Prefs.lang(this));
        floatingNow = Prefs.b(this, Prefs.FLOAT, false) && keyboardPanel != null;
        if (floatingNow) {
            if (!resizingFloat) {
                liveFloatW = Prefs.floatWidth(this);
                liveFloatH = Prefs.floatHeight(this);
            }
            if (!draggingFloat && !resizingFloat) {
                liveFloatX = Prefs.floatX(this);
                liveFloatY = Prefs.floatY(this);
            }
        } else {
            liveFloatW = Prefs.floatWidth(this);
            liveFloatH = Prefs.floatHeight(this);
            liveFloatX = Prefs.floatX(this);
            liveFloatY = Prefs.floatY(this);
        }
        Prefs.Look look = floatingNow ? base.scaledHeight(liveFloatH) : base;
        if (root != null) {
            root.setBackgroundColor(floatingNow ? Color.TRANSPARENT : theme.bg);
            root.setFillHeight(floatingNow);
        }
        if (keyboardPanel != null) {
            if (floatingNow) {
                keyboardPanel.setBackground(Ui.rounded(this, theme.bg,
                        theme.border, 2, 1));
            } else {
                keyboardPanel.setBackgroundColor(theme.bg);
            }
            keyboardPanel.setElevation(floatingNow ? dp(8) : 0f);
        }
        if (floatBar != null) {
            floatBar.setVisibility(floatingNow ? View.VISIBLE : View.GONE);
            floatBar.setBackgroundColor(theme.special);
            if (floatBarGrip != null) floatBarGrip.setTextColor(theme.muted);
            if (floatBarDock != null) {
                floatBarDock.setTextColor(theme.text);
                floatBarDock.setBackground(Ui.rounded(this, theme.key,
                        theme.border, 2, 1));
            }
        }
        if (resizeHandle != null) {
            resizeHandle.setVisibility(floatingNow ? View.VISIBLE : View.GONE);
            resizeHandle.setTextColor(theme.accent);
        }
        if (strip != null) {
            strip.setBackgroundColor(theme.strip);
            ViewGroup.LayoutParams lp = strip.getLayoutParams();
            if (lp != null) {
                lp.height = dp(look.stripHeight);
                strip.setLayoutParams(lp);
            }
        }
        if (clipPanel != null) clipPanel.setBackgroundColor(theme.bg);
        if (emojiPanel != null) emojiPanel.configure(theme);
        if (voicePanel != null) {
            voicePanel.setBackgroundColor(theme.bg);
            updateVoiceViews();
        }
        if (altBar != null) {
            altBarHeightPx = dp(look.stripHeight);
            ViewGroup.LayoutParams lp = altBar.getLayoutParams();
            if (lp != null) {
                lp.height = altBarHeightPx;
                altBar.setLayoutParams(lp);
            }
            altBar.configure(theme, look.textScale);
        }
        if (keyboard != null) keyboard.configure(theme, look);
        applyPanelLayout();
        updateWindowLayout();
        registerScreenshotObserver();
        stripKey = null;
        rebuildRows();
        refreshStrip();
        if (clipPanelShown) refreshClipPanel();
    }

    /** Ширина и положение панели: внизу, у одной руки или плавающая. */
    private void applyPanelLayout() {
        if (keyboardPanel == null || panelLp == null) return;
        int width = getResources().getDisplayMetrics().widthPixels;
        if (floatingNow) {
            int rw = root != null && root.getWidth() > 0 ? root.getWidth() : width;
            if (rw <= 0) rw = width;
            int edge = dp(4);
            int pw = Math.round(rw * liveFloatW / 100f);
            int maxW = Math.max(dp(160), rw - 2 * edge);
            pw = Math.max(dp(160), Math.min(pw, maxW));
            panelLp.width = pw;
            panelLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            panelLp.gravity = Gravity.TOP | Gravity.LEFT;
            keyboardPanel.setLayoutParams(panelLp);
            if (root != null) root.requestLayout();
            keyboardPanel.post(new Runnable() {
                @Override public void run() {
                    updateFloatingMargins();
                }
            });
            return;
        }
        int hand = Prefs.hand(this);
        if (hand == 0) {
            panelLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            panelLp.gravity = Gravity.BOTTOM;
        } else {
            int w = Math.max(dp(240), width * Prefs.handWidth(this) / 100);
            panelLp.width = Math.min(width, w);
            panelLp.gravity = Gravity.BOTTOM
                    | (hand == 1 ? Gravity.LEFT : Gravity.RIGHT);
        }
        panelLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        panelLp.leftMargin = 0;
        panelLp.rightMargin = 0;
        panelLp.topMargin = 0;
        panelLp.bottomMargin = 0;
        keyboardPanel.setLayoutParams(panelLp);
        placeAltBar();
    }

    private void updateWindowLayout() {
        try {
            if (getWindow() == null || getWindow().getWindow() == null) return;
            makeWindowTransparent();
            getWindow().getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    floatingNow ? ViewGroup.LayoutParams.MATCH_PARENT
                            : ViewGroup.LayoutParams.WRAP_CONTENT);
        } catch (Throwable ignored) {
        }
    }

    /** Одна рука: клавиатура прижимается влево или вправо и становится уже. */
    private void applyHand() {
        applyPanelLayout();
    }

    /**
     * Поставить попап вариантов прямо над нажатой клавишей: по вертикали
     * его низ на {@link #altAnchorBottom} клавиатуры, по горизонтали он
     * сам центрируется по клавише. Если якоря ещё нет — над клавиатурой.
     */
    private void placeAltBar() {
        if (altBar == null || column == null || keyboard == null) return;
        int h = altBarHeightPx > 0 ? altBarHeightPx : dp(44);
        float bottom = altAnchorBottom >= 0f
                ? altAnchorBottom : 0f;
        float y = column.getTop() + keyboard.getTop() + bottom - h;
        if (y < 0f) y = 0f;
        altBar.setTranslationX(0f);
        altBar.setTranslationY(y);
    }

    private boolean shiftActive() {
        return shiftOnce || shiftAuto || shiftLocked;
    }

    private void rebuildRows() {
        if (keyboard == null) return;
        keyboard.setRows(KeyboardLayout.rows(lang, page, shiftActive(),
                Prefs.b(this, Prefs.NUMBER_ROW, false), enterLabel,
                Prefs.b(this, Prefs.EMOJI_RECENT, true)
                        ? EmojiStore.recent(this) : null),
                shiftActive(), shiftLocked);
    }

    private void rebuildRowsNow() {
        if (keyboard == null) return;
        keyboard.setRowsNow(KeyboardLayout.rows(lang, page, shiftActive(),
                Prefs.b(this, Prefs.NUMBER_ROW, false), enterLabel,
                Prefs.b(this, Prefs.EMOJI_RECENT, true)
                        ? EmojiStore.recent(this) : null),
                shiftActive(), shiftLocked);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (root != null) applyConfig();
    }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        lang = normalizeLang(Prefs.lang(this));
        page = KeyboardLayout.PAGE_LETTERS;
        privateField = isPrivateField(info);
        autoCapField = allowsAutoCap(info);
        contextReliable = before(1).length() == 1;
        multiLineField = info != null
                && (info.inputType & EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        shiftLocked = false;
        shiftOnce = false;
        shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        enterLabel = enterLabelFor(info);
        words.reloadUser();
        clearUndo();
        clearCountryTail();
        hideAltRow();
        hideClipPanel();
        hideEmojiPanel();
        hideChoicePanel();
        endVoiceSession();
        if (nextWords != null) nextWords.flush();
        syncClipboard(false);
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
        if (root != null && newSelStart != oldSelStart) {
            refreshAutoShift();
            updateSuggestions();
        }
    }

    @Override public void onFinishInputView(boolean finishingInput) {
        draggingFloat = false;
        resizingFloat = false;
        privateField = false;
        autoCapField = true;
        clearCountryTail();
        hideAltRow();
        hideClipPanel();
        hideEmojiPanel();
        hideChoicePanel();
        endVoiceSession();
        if (nextWords != null) nextWords.flush();
        super.onFinishInputView(finishingInput);
    }

    /** Пароли и PIN: без подсказок, автозамены и обучения. */
    private static boolean isPrivateField(EditorInfo info) {
        if (info == null) return false;
        int cls = info.inputType & EditorInfo.TYPE_MASK_CLASS;
        int variation = info.inputType & EditorInfo.TYPE_MASK_VARIATION;
        if (cls == EditorInfo.TYPE_CLASS_TEXT) {
            return variation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD
                    || variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        if (cls == EditorInfo.TYPE_CLASS_NUMBER) {
            return variation == EditorInfo.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return false;
    }

    /** Поля, где заглавная в начале строки только мешает: почта, ссылки, числа. */
    private static boolean allowsAutoCap(EditorInfo info) {
        if (info == null) return true;
        int cls = info.inputType & EditorInfo.TYPE_MASK_CLASS;
        if (cls == EditorInfo.TYPE_CLASS_NUMBER
                || cls == EditorInfo.TYPE_CLASS_PHONE
                || cls == EditorInfo.TYPE_CLASS_DATETIME) {
            return false;
        }
        if (cls == EditorInfo.TYPE_CLASS_TEXT) {
            int variation = info.inputType & EditorInfo.TYPE_MASK_VARIATION;
            if (variation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                    || variation == EditorInfo.TYPE_TEXT_VARIATION_URI
                    || variation == EditorInfo.TYPE_TEXT_VARIATION_FILTER) {
                return false;
            }
            if ((info.inputType & EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) {
                return false;
            }
        }
        return true;
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Prefs.LANG.equals(key) || Prefs.LANGS.equals(key)
                || Prefs.LAYOUTS_REV.equals(key)) {
            main.post(new Runnable() {
                @Override public void run() {
                    if (root == null) return;
                    new LayoutStore(KeyboardService.this).load();
                    String wanted = normalizeLang(Prefs.lang(KeyboardService.this));
                    if (!wanted.equals(lang)) {
                        lang = wanted;
                        page = KeyboardLayout.PAGE_LETTERS;
                        shiftOnce = false;
                        shiftAuto = false;
                        shiftLocked = false;
                    }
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
        if (clipboard != null) {
            clipboard.removePrimaryClipChangedListener(clipListener);
        }
        if (voice != null) {
            voiceGen++;
            VoiceEngine current = voice;
            voice = null;
            current.stop();
        }
        unregisterScreenshotObserver();
        if (nextWords != null) nextWords.flush();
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
        return autoCapField && WordUtil.sentenceStart(before(16));
    }

    /**
     * Умный автокапс: после удаления текста, возврата курсора или отмены
     * заглавная снова включается там, где снова начало предложения.
     * Ручной Shift и Caps Lock не трогаем.
     */
    private void refreshAutoShift() {
        if (privateField || shiftLocked || shiftOnce) return;
        if (!contextReliable) return;
        boolean auto = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        if (shiftAuto == auto) return;
        shiftAuto = auto;
        if (page == KeyboardLayout.PAGE_LETTERS) rebuildRows();
    }

    @Override public void onText(String text) {
        if (text == null || text.isEmpty()) return;
        if (clipSearch && clipPanelShown) {
            if (text.length() == 1) {
                char ch = text.charAt(0);
                if (WordUtil.isWordChar(ch) || Character.isDigit(ch)
                        || ch == ' ' || ch == '-') {
                    if (clipQuery.length() < 60) clipQuery += ch;
                }
            }
            updateClipSearchBar();
            refreshClipPanel();
            return;
        }
        InputConnection c = ic();
        if (c == null) return;

        boolean wordChar = text.length() == 1 && WordUtil.isWordChar(text.charAt(0));
        boolean letter = text.length() == 1 && Character.isLetter(text.charAt(0));
        boolean sentence = text.length() == 1
                && ".!?\u2026:;".indexOf(text.charAt(0)) >= 0;
        boolean punct = text.length() == 1 && ".,;:!?\u2026".indexOf(text.charAt(0)) >= 0;

        if (wordChar && (quickClipText != null || quickClipUri != null)) {
            quickClipText = null;
            quickClipUri = null;
            quickClipMime = null;
            quickClipShot = false;
            refreshStrip();
        }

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
        CharSequence justTyped = c.getTextBeforeCursor(text.length(), 0);
        contextReliable = justTyped != null
                && justTyped.length() == text.length()
                && text.contentEquals(justTyped);
        if (wordChar) {
            fixOld = null;
            fixNew = null;
        } else {
            noteSeparator(text);
        }
        if (letter) clearUndo();
        if (EmojiStore.isEmoji(text)) EmojiStore.add(this, text);

        if (letter) {
            if (!shiftLocked && (shiftOnce || shiftAuto)) {
                shiftOnce = false;
                shiftAuto = false;
                rebuildRows();
            }
        } else if (sentence) {
            boolean auto = Prefs.b(this, Prefs.AUTOCAP, true);
            if (!shiftLocked && shiftAuto != auto) {
                shiftAuto = auto;
                rebuildRows();
            }
        }
        updateSuggestions();
        refreshStrip();
    }

    @Override public void onSwipe(String letters, float[] xs, float[] ys,
                                  Map<Character, float[]> centers, float keySize) {
        if (letters == null || letters.length() < 2) return;
        InputConnection c = ic();
        if (c == null || page != KeyboardLayout.PAGE_LETTERS) return;
        // Без словаря свайп не может угадать слово, а вставлять сырой
        // путь пальца (набор случайных букв) нельзя.
        if (!KeyboardLayout.hasDictionary(lang) || !words.isReady()) return;

        clearCountryTail();
        finishWord(true);
        finishSigma();
        clearUndo();

        List<String> found = words.swipe(letters, 3, xs, ys, centers, keySize);
        if (found.isEmpty()) {
            // Не распознали — лучше не вставлять ничего, чем мусор.
            updateSuggestions();
            return;
        }
        String chosen = found.get(0);
        // Путь свайпа набран заглавными, если включён Shift, поэтому
        // регистр берём из состояния Shift, а не из букв пути.
        if (shiftLocked) {
            chosen = chosen.toUpperCase(java.util.Locale.ROOT);
        } else if (shiftOnce || shiftAuto) {
            chosen = WordUtil.applyCase("A", chosen);
        }
        chosen = WordUtil.finalSigma(chosen);
        c.commitText(chosen + " ", 1);

        if (!shiftLocked && (shiftOnce || shiftAuto)) {
            shiftOnce = false;
            shiftAuto = false;
            rebuildRows();
        }
        updateSuggestions();
    }

    @Override public void onSpace() {
        if (clipSearch && clipPanelShown) {
            if (clipQuery.length() < 60) clipQuery += ' ';
            updateClipSearchBar();
            refreshClipPanel();
            return;
        }
        InputConnection c = ic();
        if (c == null) return;
        finishWord(true);
        learnNextWord();
        finishSigma();
        String b = before(16);
        boolean doubled = Prefs.b(this, Prefs.DOUBLE_SPACE, true)
                && b.endsWith(" ") && b.length() >= 2
                && !b.endsWith("  ")
                && isWordEnd(b.charAt(b.length() - 2));

        if (doubled) {
            c.deleteSurroundingText(1, 0);
            c.commitText(". ", 1);
            noteSeparator(". ");
        } else {
            c.commitText(" ", 1);
            noteSeparator(" ");
        }

        // Решение о заглавной — по тексту ДО пробела, см. WordUtil.
        boolean auto = Prefs.b(this, Prefs.AUTOCAP, true)
                && WordUtil.capAfterSpace(b, doubled, shiftActive());
        if (!shiftLocked && (shiftAuto != auto || shiftOnce)) {
            shiftAuto = auto;
            shiftOnce = false;
            rebuildRows();
        }
        updateSuggestions();
        refreshStrip();
    }

    private boolean isWordEnd(char c) {
        return Character.isLetterOrDigit(c) || c == ')' || c == ']'
                || c == '"' || c == '\u00BB' || c == '\u2019';
    }

    @Override public void onEnter() {
        if (clipSearch && clipPanelShown) {
            clipSearch = false;
            updateClipSearchBar();
            refreshClipPanel();
            return;
        }
        InputConnection c = ic();
        if (c == null) return;
        finishWord(true);
        learnNextWord();
        finishSigma();
        boolean handled = sendDefaultEditorAction(true);
        if (!handled) {
            c.commitText("\n", 1);
            noteSeparator("\n");
        } else {
            noteSeparator("");
        }
        shiftLocked = false;
        shiftOnce = false;
        shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true);
        rebuildRowsNow();
        updateSuggestions();
        refreshStrip();
    }

    @Override public void onBackspace() {
        if (clipSearch && clipPanelShown) {
            if (!clipQuery.isEmpty()) {
                clipQuery = clipQuery.substring(0, clipQuery.length() - 1);
            }
            updateClipSearchBar();
            refreshClipPanel();
            return;
        }
        InputConnection c = ic();
        if (c == null) return;
        clearCountryTail();
        CharSequence sel = c.getSelectedText(0);
        if ((sel == null || sel.length() == 0) && canUndo()) {
            performUndo();
            return;
        }
        clearUndo();
        if (sel != null && sel.length() > 0) {
            c.commitText("", 1);
        } else {
            c.deleteSurroundingText(1, 0);
        }
        refreshAutoShift();
        refreshStrip();
        updateSuggestions();
    }

    @Override public void onShift() {
        // Никаких таймеров: состояния переключаются предсказуемо.
        // Выкл → одна заглавная → Caps Lock → выкл. Автоматическая
        // заглавная в начале предложения снимается одним нажатием.
        if (shiftLocked) {
            shiftLocked = false;
            shiftOnce = false;
            shiftAuto = false;
        } else if (shiftOnce) {
            shiftLocked = true;
            shiftOnce = false;
            shiftAuto = false;
        } else if (shiftAuto) {
            shiftAuto = false;
        } else {
            shiftOnce = true;
        }
        rebuildRows();
    }

    @Override public void onShiftLong() {
        shiftLocked = true;
        shiftOnce = false;
        shiftAuto = false;
        rebuildRows();
    }

    @Override public void onLang() {
        finishWord(false);
        clearCountryTail();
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
        shiftAuto = false;
        shiftLocked = false;
        rebuildRowsNow();
        updateSuggestions();
    }

    @Override public void onLangLong() {
        showLangPanel();
    }

    /**
     * Свайп по пробелу двигает курсор. InputConnection не умеет
     * «сдвинуть на N», поэтому отправляем стрелки — их понимает
     * почти любое поле ввода.
     */
    @Override public void onMoveCursor(int chars) {
        if (chars == 0) return;
        InputConnection c = ic();
        if (c == null) return;
        int code = chars > 0
                ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        int count = Math.min(12, Math.abs(chars));
        feedback(false);
        for (int i = 0; i < count; i++) {
            c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
            c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        }
    }

    @Override public void onPage(int page) {
        this.page = page;
        if (page != KeyboardLayout.PAGE_LETTERS) {
            shiftOnce = false;
            shiftAuto = false;
            shiftLocked = false;
        } else {
            shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true)
                    && atSentenceStart();
        }
        rebuildRowsNow();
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
        if (privateField) return;
        fixOld = null;
        fixNew = null;
        String beforeText = before(80);
        String word = WordUtil.wordBefore(beforeText);
        if (word.isEmpty()) {
            clearCountryTail();
            return;
        }

        // После «Bosnia» → «Bosnia and Herzegovina» не даём дописать
        // «and Herzegovina» второй раз.
        if (countryTailWords != null) {
            if (correct && consumeCountryTail(word)) return;
            clearCountryTail();
        }

        // Умная раскладка: слово вроде «ghbdtn» или «руддщ» переводим по
        // тем же клавишам в другую включённую раскладку и переключаемся.
        if (correct && Prefs.b(this, Prefs.SMART_LANG, true)
                && words.isReady()) {
            LayoutSwitch.Result fixed = LayoutSwitch.fix(word, lang,
                    Prefs.enabledLangs(this), new LayoutSwitch.Known() {
                        @Override public boolean known(String text) {
                            return words.known(text);
                        }
                    });
            if (fixed != null) {
                InputConnection c = ic();
                if (c != null) {
                    String cased = WordUtil.applyCase(word, fixed.text);
                    c.beginBatchEdit();
                    c.deleteSurroundingText(word.length(), 0);
                    c.commitText(cased, 1);
                    c.endBatchEdit();
                    fixOld = word;
                    fixNew = cased;
                    lang = fixed.lang;
                    Prefs.setLang(this, lang);
                    page = KeyboardLayout.PAGE_LETTERS;
                    shiftOnce = false;
                    shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true)
                            && atSentenceStart();
                    if (Prefs.b(this, Prefs.LEARN, true)) words.learn(cased);
                    rebuildRowsNow();
                    return;
                }
            }
        }

        boolean dict = KeyboardLayout.hasDictionary(lang);
        String dictLang = KeyboardLayout.dictionaryLang(lang);
        String norm = WordUtil.normalize(word);
        String sentenceBefore = beforeText.length() >= word.length()
                ? beforeText.substring(0, beforeText.length() - word.length())
                : "";
        boolean keep = WordUtil.keepAsTyped(word,
                WordUtil.sentenceStart(sentenceBefore));
        if (correct && dict && Prefs.b(this, Prefs.AUTOCORRECT, true)
                && words.isReady()) {
            CountryNames.Fix country = words.countryFix(beforeText, word, dictLang);
            if (country != null) {
                if (country.changed()) {
                    InputConnection c = ic();
                    if (c != null) {
                        c.beginBatchEdit();
                        c.deleteSurroundingText(country.oldText.length(), 0);
                        c.commitText(country.newText, 1);
                        c.endBatchEdit();
                    }
                    fixOld = country.oldText;
                    fixNew = country.newText;
                    if (Prefs.b(this, Prefs.LEARN, true)) words.learn(country.newText);
                    armCountryTail(country.oldText, country.newText);
                }
                return;
            }
            if (!keep) {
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
                    fixOld = word;
                    fixNew = cased;
                    if (dict && Prefs.b(this, Prefs.LEARN, true)) words.learn(cased);
                    return;
                }
            }
        }
        if (dict && Prefs.b(this, Prefs.LEARN, true)) words.learn(word);
    }

    private void clearCountryTail() {
        countryTailFull = null;
        countryTailWords = null;
        countryTailIndex = 0;
    }

    /** Запомнить остаток официального названия, если набрали короткое. */
    private void armCountryTail(String oldText, String newText) {
        clearCountryTail();
        String[] tail = CountryNames.expandedTail(oldText, newText);
        if (tail == null) return;
        countryTailFull = newText;
        countryTailWords = tail;
        countryTailIndex = 0;
    }

    /**
     * Человек уже набрал полное название после автозамены — убираем
     * повтор, вместо того чтобы получить «…and Herzegovina and Herzegovina».
     */
    private boolean consumeCountryTail(String word) {
        if (countryTailWords == null || countryTailIndex >= countryTailWords.length) {
            return false;
        }
        String expected = countryTailWords[countryTailIndex];
        if (!word.equalsIgnoreCase(expected)) return false;
        String want = countryTailFull + " " + word;
        String have = before(want.length());
        if (!have.equalsIgnoreCase(want)) return false;
        InputConnection c = ic();
        if (c == null) return false;
        c.beginBatchEdit();
        c.deleteSurroundingText(word.length() + 1, 0);
        c.endBatchEdit();
        countryTailIndex++;
        if (countryTailIndex >= countryTailWords.length) clearCountryTail();
        return true;
    }

    /**
     * Запомнить исправление вместе с разделителем, чтобы кнопка «↩»
     * и Backspace могли вернуть ровно то, что было напечатано.
     */
    private void noteSeparator(String sep) {
        if (fixNew == null) return;
        undoOld = fixOld + sep;
        undoNew = fixNew + sep;
        fixOld = null;
        fixNew = null;
    }

    private void clearUndo() {
        undoOld = null;
        undoNew = null;
    }

    private boolean canUndo() {
        if (undoNew == null || undoNew.isEmpty()) return false;
        return before(undoNew.length()).equals(undoNew);
    }

    private void performUndo() {
        InputConnection c = ic();
        if (c == null || !canUndo()) {
            clearUndo();
            refreshStrip();
            return;
        }
        String old = undoOld;
        int length = undoNew.length();
        clearUndo();
        c.beginBatchEdit();
        c.deleteSurroundingText(length, 0);
        c.commitText(old, 1);
        c.endBatchEdit();
        refreshAutoShift();
        refreshStrip();
        updateSuggestions();
    }

    /** Греческое слово перед пробелом или знаком кончается на ς. */
    private void finishSigma() {
        if (!"el".equals(KeyboardLayout.dictionaryLang(lang))) return;
        InputConnection c = ic();
        if (c == null) return;
        CharSequence s = c.getTextBeforeCursor(1, 0);
        if (s != null && s.length() == 1 && s.charAt(0) == '\u03C3') {
            c.deleteSurroundingText(1, 0);
            c.commitText("\u03C2", 1);
        }
    }

    /**
     * Отбросить пробелы и знаки в конце, чтобы найти последнее слово
     * даже после запятой или точки: «привет, » → «привет».
     */
    private static String trimToWord(String text) {
        if (text == null) return "";
        int end = text.length();
        while (end > 0 && !WordUtil.isWordChar(text.charAt(end - 1))) end--;
        return text.substring(0, end);
    }

    /**
     * Два слова перед курсором. Если typed не пусто, это набираемое
     * слово, и контекст берётся перед ним.
     */
    private static String[] previousTwo(String textBefore, String typed) {
        String rest = textBefore == null ? "" : textBefore;
        if (typed != null && !typed.isEmpty() && rest.endsWith(typed)) {
            rest = rest.substring(0, rest.length() - typed.length());
        }
        rest = trimToWord(rest);
        String prev = WordUtil.wordBefore(rest);
        if (prev.isEmpty()) return new String[]{"", ""};
        String beforePrev = trimToWord(
                rest.substring(0, rest.length() - prev.length()));
        return new String[]{WordUtil.wordBefore(beforePrev), prev};
    }

    /** Запомнить пару и тройку «контекст → только что набранное». */
    private void learnNextWord() {
        if (privateField || nextWords == null) return;
        if (!Prefs.b(this, Prefs.SUGGESTIONS, true)) return;
        String b = trimToWord(before(200));
        String last = WordUtil.wordBefore(b);
        if (last.isEmpty()) return;
        String rest = trimToWord(b.substring(0, b.length() - last.length()));
        String prev = WordUtil.wordBefore(rest);
        if (prev.isEmpty()) return;
        String rest2 = trimToWord(rest.substring(0, rest.length() - prev.length()));
        String prev2 = WordUtil.wordBefore(rest2);
        nextWords.learn(prev2, prev, last);
    }

    private void updateSuggestions() {
        final int gen = ++suggestGen;
        boolean enabled = Prefs.b(this, Prefs.SUGGESTIONS, true);
        if (privateField || !enabled || page != KeyboardLayout.PAGE_LETTERS
                || !KeyboardLayout.hasDictionary(lang) || !words.isReady()) {
            if (!suggestions.isEmpty()) {
                suggestions.clear();
                refreshStrip();
            }
            return;
        }

        final String textBefore = before(160);
        final String typed = WordUtil.wordBefore(textBefore);
        final String[] context = previousTwo(textBefore, typed);
        if (typed.isEmpty()) {
            // Курсор после пробела: подсказываем, какое слово обычно
            // идёт следующим. Пары и тройки запоминаются по ходу печати.
            List<String> next = nextWords == null
                    ? Collections.emptyList()
                    : nextWords.suggest(context[0], context[1],
                            Prefs.suggestionCount(this));
            if (!next.equals(suggestions)) {
                suggestions.clear();
                suggestions.addAll(next);
                refreshStrip();
            }
            return;
        }

        final int limit = Prefs.suggestionCount(this);
        final String prev2 = context[0], prev = context[1];
        try {
            suggestPool.execute(new Runnable() {
                @Override public void run() {
                    if (gen != suggestGen) return;
                    List<String> found = words.suggest(typed, limit + 1);
                    if (nextWords != null) {
                        found = nextWords.rank(prev2, prev, found);
                    }
                    String normTyped = WordUtil.normalize(typed);
                    // Если набранное слово похоже на опечатку, показываем
                    // исправление прямо в полосе — его можно выбрать тапом,
                    // даже когда автозамена выключена.
                    String fix = null;
                    if (typed.length() >= 4) {
                        try {
                            fix = words.correct(normTyped);
                        } catch (Throwable ignored) {
                        }
                    }
                    final List<String> out = new ArrayList<>(limit);
                    final Set<String> seen = new HashSet<>();
                    seen.add(WordUtil.fold(typed));
                    if (fix != null && !fix.equals(normTyped)) {
                        addSuggestion(out, seen, typed, fix);
                    }
                    for (String w : found) {
                        addSuggestion(out, seen, typed, w);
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

    /** Добавить подсказку с нужным регистром и без повторов (ё = е). */
    private static void addSuggestion(List<String> out, Set<String> seen,
                                      String typed, String word) {
        if (word == null || word.isEmpty()) return;
        String shown = WordUtil.applyCase(typed, word);
        String key = WordUtil.fold(shown);
        if (key.isEmpty() || !seen.add(key)) return;
        out.add(shown);
    }

    private void refreshStrip() {
        if (strip == null || theme == null) return;
        String clipKey = quickClipUri != null ? quickClipUri.toString() + "|" + quickClipShot
                : (quickClipText != null ? String.valueOf(quickClipText.hashCode()) : "");
        String key = lang + "|" + System.identityHashCode(theme) + "|" + suggestions
                + "|" + undoOld + "|" + clipKey + "|" + privateField
                + "|" + voiceListening + "|" + voiceStatus + "|" + voicePartial;
        if (key.equals(stripKey)) return;
        stripKey = key;
        strip.removeAllViews();
        voiceStripText = null;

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
        langChip.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                showLangPanel();
                return true;
            }
        });
        if (Prefs.b(this, Prefs.STRIP_LANG, true)) {
            strip.addView(langChip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }

        boolean hasQuickClip = quickClipText != null || quickClipUri != null;
        if (undoOld != null && !hasQuickClip) {
            String shown = undoOld;
            int end = shown.length();
            while (end > 0 && (Character.isWhitespace(shown.charAt(end - 1))
                    || ".,;:!?\u2026".indexOf(shown.charAt(end - 1)) >= 0)) {
                end--;
            }
            shown = shown.substring(0, end);
            if (shown.length() > 12) shown = shown.substring(0, 12) + "\u2026";
            TextView undo = Ui.pill(this, "\u21A9 " + shown, theme, false);
            undo.setTextSize(11);
            undo.setSingleLine(true);
            undo.setEllipsize(TextUtils.TruncateAt.END);
            undo.setPadding(dp(8), dp(4), dp(8), dp(4));
            undo.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    performUndo();
                }
            });
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.leftMargin = dp(6);
            strip.addView(undo, ulp);
        }

        if (quickClipText != null || quickClipUri != null) {
            String label;
            int icon;
            if (quickClipUri != null) {
                label = quickClipShot ? "Скриншот" : "Картинка";
                icon = quickClipShot ? R.drawable.ic_camera : R.drawable.ic_image;
            } else if (privateField) {
                label = "Вставить";
                icon = R.drawable.ic_clipboard;
            } else {
                label = ClipboardStore.preview(quickClipText, 14);
                icon = R.drawable.ic_clipboard;
            }
            TextView clipChip = Ui.pill(this, label, theme, false);
            Ui.iconLeft(this, clipChip, icon, theme.accent, 12, 4);
            clipChip.setTextSize(11);
            clipChip.setSingleLine(true);
            clipChip.setEllipsize(TextUtils.TruncateAt.END);
            clipChip.setMaxWidth(dp(150));
            clipChip.setPadding(dp(8), dp(4), dp(8), dp(4));
            clipChip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pasteQuickClip();
                }
            });
            clipChip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    showClipPanel();
                    return true;
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(6);
            strip.addView(clipChip, clp);
        }

        boolean voiceOn = voiceListening || (voice != null && !voiceStatus.isEmpty());
        if (voiceOn) {
            TextView voiceChip = Ui.text(this, voiceStripLabel(), 12,
                    voiceListening ? theme.accent : theme.muted, true);
            Ui.iconLeft(this, voiceChip, R.drawable.ic_mic,
                    voiceListening ? theme.accent : theme.muted, 12, 4);
            voiceChip.setSingleLine(true);
            voiceChip.setEllipsize(TextUtils.TruncateAt.END);
            voiceChip.setPadding(dp(6), 0, dp(6), 0);
            voiceStripText = voiceChip;
            strip.addView(voiceChip, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }

        if (!voiceOn && !hasQuickClip && !suggestions.isEmpty()) {
            for (int i = 0; i < suggestions.size(); i++) {
                final String word = suggestions.get(i);
                TextView tv = new TextView(this);
                tv.setText(word);
                tv.setTextSize(Prefs.suggestionSize(this));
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

        ImageView emoji = iconView(R.drawable.ic_smiley, theme.muted);
        emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showEmojiPanel();
            }
        });
        if (Prefs.b(this, Prefs.STRIP_EMOJI, true)) {
            strip.addView(emoji, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }

        ImageView clip = iconView(R.drawable.ic_clipboard, theme.muted);
        clip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showClipPanel();
            }
        });
        if (Prefs.b(this, Prefs.STRIP_CLIP, true)) {
            strip.addView(clip, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }

        ImageView mic = iconView(R.drawable.ic_mic,
                voiceListening ? theme.accent : theme.muted);
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onMicTap();
            }
        });
        mic.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                showVoicePanel();
                return true;
            }
        });
        if (Prefs.b(this, Prefs.STRIP_MIC, true)) {
            strip.addView(mic, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }

        ImageView gear = iconView(R.drawable.ic_settings, theme.muted);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openSettings();
            }
        });
        if (Prefs.b(this, Prefs.STRIP_SETTINGS, true)) {
            strip.addView(gear, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }
    }

    /** Векторная иконка полосы: 24dp внутри 36dp области нажатия. */
    private ImageView iconView(int resId, int color) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(resId);
        iv.setImageTintList(ColorStateList.valueOf(color));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        return iv;
    }

    private void pickSuggestion(String word) {
        InputConnection c = ic();
        if (c == null) return;
        clearCountryTail();
        clearUndo();
        String typed = WordUtil.wordBefore(before(40));
        String out = "el".equals(lang) ? WordUtil.finalSigma(word) : word;
        // Выбранное продолжение тоже должно учить пары и тройки слов.
        learnPickedNext(out);
        c.beginBatchEdit();
        if (!typed.isEmpty()) c.deleteSurroundingText(typed.length(), 0);
        c.commitText(out + " ", 1);
        c.endBatchEdit();
        words.learn(out);
        shiftOnce = false;
        shiftLocked = false;
        shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        rebuildRows();
        updateSuggestions();
    }

    /** Запомнить выбранное слово как продолжение предыдущих двух слов. */
    private void learnPickedNext(String chosen) {
        if (privateField || nextWords == null || chosen == null || chosen.isEmpty()) return;
        if (!Prefs.b(this, Prefs.SUGGESTIONS, true)) return;
        String textBefore = before(160);
        String typed = WordUtil.wordBefore(textBefore);
        String[] context = previousTwo(textBefore, typed);
        if (context[1].isEmpty()) return;
        nextWords.learn(context[0], context[1], chosen);
    }

    @Override public void onVoiceText(String text) {
        final String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return;
        pendingVoice = value;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                requestShowSelf(0);
            } catch (Throwable ignored) {
            }
        }
        // Сначала пробуем сразу, потом ещё раз — на случай, если поле
        // ввода только что вернуло фокус.
        main.post(new Runnable() {
            @Override public void run() {
                insertPendingVoice();
            }
        });
        main.postDelayed(new Runnable() {
            @Override public void run() {
                insertPendingVoice();
            }
        }, 500);
        main.postDelayed(new Runnable() {
            @Override public void run() {
                insertPendingVoice();
            }
        }, 1500);
    }

    private void insertPendingVoice() {
        if (pendingVoice == null) return;
        if (ic() == null) return;
        String value = pendingVoice;
        pendingVoice = null;
        insertVoice(value);
    }

    /** Вставляет распознанный текст как готовую фразу, с пробелами по краям. */
    private void insertVoice(String text) {
        if (VoiceText.isDeleteWordCommand(text)) {
            deleteLastWordByVoice();
            return;
        }
        String value = VoiceText.tidy(text);
        if (value.isEmpty()) return;
        InputConnection c = ic();
        if (c == null) {
            pendingVoice = value;
            return;
        }
        finishWord(true);
        finishSigma();
        clearUndo();
        if (atSentenceStart()) {
            value = WordUtil.applyCase("A", value);
        }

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
        shiftOnce = false;
        shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        rebuildRows();
        updateSuggestions();
    }

    private static boolean voiceWordChar(char c) {
        return WordUtil.isWordChar(c) || Character.isDigit(c);
    }

    /** Голосом: стереть последнее слово и пробелы/знаки после него. */
    private void deleteLastWordByVoice() {
        InputConnection c = ic();
        if (c == null) return;
        CharSequence seq = c.getTextBeforeCursor(80, 0);
        String beforeText = seq == null ? "" : seq.toString();
        int end = beforeText.length();
        int i = end;
        while (i > 0 && !voiceWordChar(beforeText.charAt(i - 1))) i--;
        int wordEnd = i;
        while (i > 0 && voiceWordChar(beforeText.charAt(i - 1))) i--;
        if (wordEnd == i) return;
        clearUndo();
        clearCountryTail();
        c.beginBatchEdit();
        c.deleteSurroundingText(end - i, 0);
        c.endBatchEdit();
        shiftLocked = false;
        shiftOnce = false;
        shiftAuto = Prefs.b(this, Prefs.AUTOCAP, true) && atSentenceStart();
        rebuildRows();
        updateSuggestions();
        refreshStrip();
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
