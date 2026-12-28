package com.clockmods.ultimate.settings;

import com.clockmods.ui.StatusIconStyle;
import com.clockmods.ultimate.themes.StoreThemes;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.StaticLayout;
import android.text.TextWatcher;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.annotation.OptIn;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.widget.NestedScrollView;
import androidx.core.util.Consumer;
import androidx.window.WindowSdkExtensions;
import androidx.window.core.ExperimentalWindowApi;
import androidx.window.embedding.ActivityEmbeddingController;
import androidx.window.embedding.EmbeddedActivityWindowInfo;
import androidx.window.embedding.SplitController;
import androidx.window.embedding.SplitInfo;
import androidx.window.java.embedding.ActivityEmbeddingControllerCallbackAdapter;
import androidx.window.java.embedding.SplitControllerCallbackAdapter;
import androidx.window.layout.WindowMetricsCalculator;
import com.clockmods.LocaleManager;
import com.clockmods.R;
import com.clockmods.background.BackgroundRepository;
import com.clockmods.background.AutoStartManager;
import com.clockmods.background.ClockPreferences;
import com.clockmods.background.FontCatalog;
import com.clockmods.pro.CalendarTheme;
import com.clockmods.pro.style.CalendarPreviewPainter;
import com.clockmods.pro.style.CalendarStyle;
import com.clockmods.pro.style.CalendarStyleMetadata;
import com.clockmods.pro.style.UltimateCalendarStyles;
import com.clockmods.sdk.clock.ClockRenderContext;
import com.clockmods.sdk.clock.ClockBackground;
import com.clockmods.sdk.clock.ClockState;
import com.clockmods.sdk.clock.ClockStyle;
import com.clockmods.sdk.clock.ClockStyleCapabilities;
import com.clockmods.sdk.clock.ClockStyleMetadata;
import com.clockmods.sdk.clock.ClockStyleRegistry;
import com.clockmods.sdk.clock.WorldClockEntry;
import com.clockmods.time.RegionTimeZones;
import com.clockmods.ui.ClockTimeText;
import com.clockmods.ui.ColorPickerView;
import com.clockmods.ui.DateFormatter;
import com.clockmods.ui.WeatherLocationChooser;
import com.clockmods.ultimate.clock.UltimateClockPreferences;
import com.clockmods.ultimate.clock.UltimateClockStyles;
import com.clockmods.ultimate.clock.ClockTypography;
import com.clockmods.ultimate.clock.ClockPalette;
import com.clockmods.ultimate.clock.GaussianGlass;
import com.clockmods.sdk.clock.ClockThemeTokens;
import com.clockmods.ultimate.clock.WorldClockCatalog;
import com.clockmods.ultimate.clock.WorldClockRepository;
import com.clockmods.ultimate.AntiBurnPreferences;
import com.clockmods.weather.WeatherLocationCatalog;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.RangeSlider;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The Ultimate settings shell.  Pages are deliberately kept as plain views so a third-party
 * style provider can add a page or a control without depending on the clock renderer.  The
 * durable contract for the style picker is the shared-preferences file and keys below.
 */
@OptIn(markerClass = ExperimentalWindowApi.class)
public class UltimateSettingsActivity extends AppCompatActivity {
    public static final String ACTION_OPEN = "com.clockmods.ultimate.action.OPEN_SETTINGS";
    public static final String ACTION_OPEN_SUBPAGE =
            "com.clockmods.ultimate.action.OPEN_SETTINGS_SUBPAGE";
    public static final String EXTRA_SETTINGS_CHANGED =
            "com.clockmods.ultimate.settings.extra.CHANGED";
    public static final String EXTRA_STYLE_ID =
            "com.clockmods.ultimate.settings.extra.STYLE_ID";
    public static final String EXTRA_CHANGE_SOURCE =
            "com.clockmods.ultimate.settings.extra.CHANGE_SOURCE";

    public static final String STYLE_PREFERENCES = UltimateClockPreferences.PREFERENCES_NAME;
    public static final String KEY_STYLE_ID = UltimateClockPreferences.KEY_STYLE_ID;
    public static final String KEY_SECOND_MOTION = UltimateClockPreferences.KEY_SECOND_MOTION;

    // Keep the settings contract tied to the SDK's stable IDs. These aliases preserve a small
    // public surface for integrations while preventing the UI and registry from drifting apart.
    public static final String STYLE_GLASS_ATELIER = UltimateClockStyles.STYLE_GLASS_ATELIER;
    public static final String STYLE_PRO_CLASSIC = UltimateClockStyles.STYLE_PRO_CLASSIC;
    public static final String STYLE_NOIR_INSTRUMENT = UltimateClockStyles.STYLE_NOIR_INSTRUMENT;
    public static final String STYLE_PAPER_STATION = UltimateClockStyles.STYLE_PAPER_STATION;
    public static final String STYLE_ORBIT_NEON = UltimateClockStyles.STYLE_ORBIT_NEON;
    public static final String STYLE_DIGITAL_GRID = UltimateClockStyles.STYLE_DIGITAL_GRID;
    public static final String STYLE_TYPOGRAPHIC = UltimateClockStyles.STYLE_TYPOGRAPHIC;

    public static final String MOTION_SMOOTH = "smooth";
    public static final String MOTION_TICK = "tick";
    public static final String MOTION_OFF = "off";

    private static final String STATE_CHANGED = "ultimate_settings_changed";
    private static final String STATE_CHANGE_SOURCE = "ultimate_settings_change_source";
    private static final String STATE_SELECTED_PAGE = "ultimate_settings_selected_page";
    private static final String STATE_REVISION_AT_OPEN = "ultimate_settings_revision_at_open";
    private static final String STATE_EMBEDDING_RESOLVED =
            "ultimate_settings_embedding_resolved";
    private static final String STATE_HAS_EMBEDDING_SNAPSHOT =
            "ultimate_settings_has_embedding_snapshot";
    private static final String STATE_LAST_KNOWN_EMBEDDED =
            "ultimate_settings_last_known_embedded";
    private static final String CHANGE_SOURCE_CLOCK_LANGUAGE = "clock_language";
    private static final String EXTRA_PAGE_ID =
            "com.clockmods.ultimate.settings.extra.PAGE_ID";
    private static final String EXTRA_EXPECT_EMBEDDED =
            "com.clockmods.ultimate.settings.extra.EXPECT_EMBEDDED";
    /**
     * startActivityForResult and onActivityResult are both retired; each flow gets a launcher
     * registered before the activity is STARTED, which is why these are field initialisers.
     */
    private final ActivityResultLauncher<Intent> subpageLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), this::onSubpageClosed);

    private final ActivityResultLauncher<Intent> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (result.getResultCode() != RESULT_OK || data == null
                        || data.getData() == null) {
                    return;
                }
                importBackground(data.getData());
            });

    private enum Page {
        HOME("home"),
        STYLE("style"),
        CALENDAR_STYLE("calendar_style"),
        BACKGROUND("background"),
        TIME_DATE("time_date"),
        WEATHER("weather"),
        CALENDAR("calendar"),
        CHIME("chime"),
        SYSTEM("system");

        final String id;

        Page(String id) {
            this.id = id;
        }

        static Page fromId(String id) {
            if (id != null) {
                for (Page page : values()) {
                    if (page.id.equals(id)) return page;
                }
            }
            return HOME;
        }
    }

    private interface BooleanChange {
        void apply(boolean value);
    }

    private interface IntChange {
        void apply(int value);
    }

    private interface FloatChange {
        void apply(float value);
    }

    private BackgroundRepository repository;
    private UltimateClockPreferences ultimatePreferences;
    private CoordinatorLayout rootLayout;
    private AppBarLayout appBarLayout;
    private CollapsingToolbarLayout collapsingToolbar;
    private MaterialToolbar toolbar;
    private FrameLayout pageHost;
    private LinearLayout mainSwitchHost;
    private LinearLayout currentPageBody;
    private NestedScrollView currentScrollView;
    private HorizontalScrollView currentStyleGalleryScroll;
    private SplitControllerCallbackAdapter splitCallbackAdapter;
    private ActivityEmbeddingControllerCallbackAdapter embeddingWindowInfoCallbackAdapter;
    private Consumer<List<SplitInfo>> splitInfoListener;
    private Consumer<EmbeddedActivityWindowInfo> embeddingWindowInfoListener;
    private boolean splitListenerRegistered;
    private boolean embeddingWindowInfoListenerRegistered;
    private int embeddingListenerGeneration;
    private Page currentPage = Page.HOME;
    private Page selectedSubPage = Page.STYLE;
    private com.clockmods.ultimate.navigation.PageCardBack pageCardBack;
    private boolean settingsChanged;
    private String lastChangeSource = "";
    private long settingsRevisionAtOpen;
    private long observedSettingsRevision;
    private SharedPreferences settingsChangePreferences;
    private final List<MaterialCardView> styleCards = new ArrayList<>();
    private final List<StyleSpec> styleSpecs = new ArrayList<>();
    private final List<MaterialCardView> calendarThemeCards = new ArrayList<>();
    private final EnumMap<Page, NavigationItem> navigationItems = new EnumMap<>(Page.class);
    private boolean expectedEmbedded;
    private boolean embeddingStateResolved;
    private boolean hasEmbeddingSnapshot;
    private boolean lastKnownEmbedded;
    private boolean hasObservedEmbeddingInThisInstance;
    private int systemBarTopInset;
    private CharSequence shellTitle;
    private final ClockStyleRegistry styleRegistry = UltimateClockStyles.sharedRegistry();
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();

    private void handleSplitInfo(List<SplitInfo> splitInfoList) {
        boolean embedded = false;
        if (splitInfoList != null) {
            for (SplitInfo info : splitInfoList) {
                if (info != null && info.contains(this)) {
                    embedded = true;
                    break;
                }
            }
        }
        if (embedded) hasObservedEmbeddingInThisInstance = true;
        boolean authoritativeUnembedded = !embedded && hasObservedEmbeddingInThisInstance;
        boolean definitelyCompact = !embedded && expectedEmbedded
                && isCurrentWindowDefinitelyTooNarrowForSplit();
        // The first empty callback can be provisional while the same wide-window rule that
        // launched this detail can still match. Once this Activity has observed a real split,
        // a later empty callback is authoritative and means that embedding was removed.
        hasEmbeddingSnapshot = embedded || authoritativeUnembedded
                || !expectedEmbedded || definitelyCompact;
        lastKnownEmbedded = embedded;
        embeddingStateResolved = embedded || authoritativeUnembedded
                || definitelyCompact || !expectedEmbedded;
        updateEmbeddingChrome();
    }

    private void handleEmbeddingWindowInfo(EmbeddedActivityWindowInfo info) {
        if (info == null) return;
        hasEmbeddingSnapshot = true;
        lastKnownEmbedded = info.isEmbedded();
        embeddingStateResolved = true;
        updateEmbeddingChrome();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsChangeListener =
            (preferences, key) -> {
                if (!UltimateSettingsChangeTracker.isRevisionKey(key)) return;
                long revision = UltimateSettingsChangeTracker.revision(this);
                if (revision == observedSettingsRevision) return;
                observedSettingsRevision = revision;
                syncExternalChanges();
                if (settingsChanged) publishResult();
                if (CHANGE_SOURCE_CLOCK_LANGUAGE.equals(lastChangeSource) && toolbar != null) {
                    toolbar.post(() -> {
                        if (!isFinishing() && !isDestroyed()) recreate();
                    });
                }
            };

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleManager.wrap(base));
    }

    @Override
    public void applyOverrideConfiguration(Configuration overrideConfiguration) {
        if (overrideConfiguration != null) {
            overrideConfiguration.setLocale(LocaleManager.resolveLocale(this));
        }
        super.applyOverrideConfiguration(overrideConfiguration);
    }

    public static Intent createIntent(Context context) {
        return new Intent(context, UltimateSettingsActivity.class).setAction(ACTION_OPEN);
    }

    public static Intent createSubpageIntent(Context context, String pageId) {
        return createSubpageIntent(context, pageId, false);
    }

    private static Intent createSubpageIntent(Context context, String pageId,
            boolean expectEmbedded) {
        return new Intent(context, UltimateSubSettingsActivity.class)
                .setAction(ACTION_OPEN_SUBPAGE)
                .putExtra(EXTRA_PAGE_ID, pageId)
                .putExtra(EXTRA_EXPECT_EMBEDDED, expectEmbedded);
    }

    static Intent createDefaultSubpageIntent(Context context) {
        return createSubpageIntent(context, Page.STYLE.id, true);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DynamicColors.applyToActivityIfAvailable(this);
        super.onCreate(savedInstanceState);
        repository = new BackgroundRepository(this);
        ultimatePreferences = new UltimateClockPreferences(this);
        ActivityEmbeddingController activityEmbeddingController =
                ActivityEmbeddingController.getInstance(this);
        SplitController splitController = SplitController.getInstance(this);
        if (splitController.getSplitSupportStatus()
                == SplitController.SplitSupportStatus.SPLIT_AVAILABLE) {
            splitCallbackAdapter = new SplitControllerCallbackAdapter(splitController);
            if (WindowSdkExtensions.getInstance().getExtensionVersion() >= 6) {
                embeddingWindowInfoCallbackAdapter =
                        new ActivityEmbeddingControllerCallbackAdapter(
                                activityEmbeddingController);
            }
        }
        settingsChangePreferences = UltimateSettingsChangeTracker.preferences(this);
        observedSettingsRevision = UltimateSettingsChangeTracker.revision(this);
        settingsRevisionAtOpen = savedInstanceState == null
                ? observedSettingsRevision
                : savedInstanceState.getLong(STATE_REVISION_AT_OPEN, observedSettingsRevision);
        settingsChangePreferences.registerOnSharedPreferenceChangeListener(
                settingsChangeListener);
        settingsChanged = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_CHANGED, false);
        if (savedInstanceState != null) {
            lastChangeSource = savedInstanceState.getString(STATE_CHANGE_SOURCE, "");
            selectedSubPage = Page.fromId(savedInstanceState.getString(
                    STATE_SELECTED_PAGE, Page.STYLE.id));
            embeddingStateResolved = savedInstanceState.getBoolean(
                    STATE_EMBEDDING_RESOLVED, false);
            hasEmbeddingSnapshot = savedInstanceState.getBoolean(
                    STATE_HAS_EMBEDDING_SNAPSHOT, false);
            lastKnownEmbedded = savedInstanceState.getBoolean(
                    STATE_LAST_KNOWN_EMBEDDED, false);
        }
        currentPage = Page.fromId(getIntent().getStringExtra(EXTRA_PAGE_ID));
        expectedEmbedded = currentPage != Page.HOME
                && getIntent().getBooleanExtra(EXTRA_EXPECT_EMBEDDED, false);
        if (expectedEmbedded && splitCallbackAdapter == null) {
            embeddingStateResolved = true;
            hasEmbeddingSnapshot = true;
            lastKnownEmbedded = false;
        }
        detailPreviewsReady = currentPage == Page.HOME || expectedEmbedded || savedInstanceState != null;
        com.clockmods.platform.ExperienceBridge.enableThemedEdgeToEdge(this);
        buildShell();
        showPage(currentPage);
        if (currentPage != Page.HOME) {
            pageCardBack = com.clockmods.ultimate.navigation.PageCardBack.install(this);
            if (pageCardBack != null && savedInstanceState == null && !expectedEmbedded) {
                pageCardBack.playEnterAnimation();
            }
        }
        if (savedInstanceState != null && savedInstanceState.getBoolean("theme_store_open")) {
            showThemeStore(savedInstanceState.getBoolean("theme_store_calendar"), savedInstanceState.getInt("theme_store_tab"));
        }
        syncExternalChanges();
        if (!settingsChanged) {
            setResult(RESULT_CANCELED);
        } else {
            publishResult();
        }
    }

    private void buildShell() {
        setContentView(R.layout.ultimate_settings_shell);
        rootLayout = findViewById(R.id.ultimate_settings_root);
        appBarLayout = findViewById(R.id.ultimate_settings_app_bar);
        collapsingToolbar = findViewById(R.id.ultimate_settings_collapsing_toolbar);
        toolbar = findViewById(R.id.ultimate_settings_toolbar);
        pageHost = findViewById(R.id.ultimate_settings_page_host);
        mainSwitchHost = findViewById(R.id.ultimate_settings_main_switch_host);

        rootLayout.setBackgroundColor(surfaceColor());
        rootLayout.setFitsSystemWindows(true);
        rootLayout.setOnApplyWindowInsetsListener((view, insets) -> {
            int type = WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout();
            android.graphics.Insets bars = insets.getInsets(type);
            android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
            systemBarTopInset = bars.top;
            view.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            if (pageHost != null) {
                pageHost.setPadding(0,
                        appBarLayout != null && appBarLayout.getVisibility() == View.GONE
                                ? systemBarTopInset : 0,
                        0, 0);
            }
            return insets;
        });

        navigationItems.clear();
        appBarLayout.setBackgroundColor(Color.TRANSPARENT);
        appBarLayout.setElevation(0f);
        appBarLayout.setLiftOnScroll(false);
        appBarLayout.setOutlineAmbientShadowColor(Color.TRANSPARENT);
        appBarLayout.setOutlineSpotShadowColor(Color.TRANSPARENT);

        collapsingToolbar.setExpandedTitleTextAppearance(
                R.style.UltimateSettings_CollapsingTitle_Expanded);
        collapsingToolbar.setCollapsedTitleTextAppearance(
                R.style.UltimateSettings_CollapsingTitle_Collapsed);
        collapsingToolbar.setExpandedTitleColor(onSurfaceColor());
        collapsingToolbar.setCollapsedTitleTextColor(onSurfaceColor());
        collapsingToolbar.setExpandedTitleGravity(Gravity.START | Gravity.BOTTOM);
        collapsingToolbar.setCollapsedTitleGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        collapsingToolbar.setExpandedTitleMargin(dp(24), 0, dp(24), dp(32));
        collapsingToolbar.setScrimVisibleHeightTrigger(dp(137));
        collapsingToolbar.setScrimAnimationDuration(50L);
        collapsingToolbar.setContentScrimColor(surfaceContainerColor());
        collapsingToolbar.setStatusBarScrimColor(surfaceContainerColor());

        toolbar.setTitleTextColor(onSurfaceColor());
        toolbar.setMinimumHeight(dp(64));
        toolbar.setTitle((CharSequence) null);
        pageHost.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        rootLayout.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                updateCollapsingToolbarHeight(shellTitle);
            }
        });
        rootLayout.requestApplyInsets();
        rootLayout.post(this::updateEmbeddingChrome);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        syncExternalChanges();
        outState.putBoolean(STATE_CHANGED, settingsChanged);
        outState.putString(STATE_CHANGE_SOURCE, lastChangeSource);
        outState.putString(STATE_SELECTED_PAGE, selectedSubPage.id);
        outState.putLong(STATE_REVISION_AT_OPEN, settingsRevisionAtOpen);
        outState.putBoolean(STATE_EMBEDDING_RESOLVED, embeddingStateResolved);
        outState.putBoolean(STATE_HAS_EMBEDDING_SNAPSHOT, hasEmbeddingSnapshot);
        outState.putBoolean(STATE_LAST_KNOWN_EMBEDDED, lastKnownEmbedded);
        outState.putBoolean("theme_store_open", themeStoreDialog != null && themeStoreDialog.isShowing());
        outState.putBoolean("theme_store_calendar", themeStoreCalendar);
        outState.putInt("theme_store_tab", themeStoreTab);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void finish() {
        syncExternalChanges();
        if (settingsChanged) {
            publishResult();
        }
        super.finish();
    }

    @Override
    protected void onDestroy() {
        if (themeStoreDialog != null) themeStoreDialog.dismiss();
        unregisterEmbeddingListeners();
        if (settingsChangePreferences != null) {
            settingsChangePreferences.unregisterOnSharedPreferenceChangeListener(
                    settingsChangeListener);
        }
        imageExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    @SuppressLint("RequiresWindowSdk")
    protected void onStart() {
        super.onStart();
        int listenerGeneration = ++embeddingListenerGeneration;
        boolean hadResolvedSnapshot = hasEmbeddingSnapshot && embeddingStateResolved;

        boolean useEmbeddingWindowInfo = embeddingWindowInfoCallbackAdapter != null
                && WindowSdkExtensions.getInstance().getExtensionVersion() >= 6;
        if (useEmbeddingWindowInfo && !embeddingWindowInfoListenerRegistered) {
            embeddingWindowInfoListener = info -> {
                if (listenerGeneration != embeddingListenerGeneration
                        || !embeddingWindowInfoListenerRegistered) {
                    return;
                }
                handleEmbeddingWindowInfo(info);
            };
            embeddingWindowInfoListenerRegistered = true;
            embeddingWindowInfoCallbackAdapter.addEmbeddedActivityWindowInfoListener(
                    this, getMainExecutor(), embeddingWindowInfoListener);
        } else if (!useEmbeddingWindowInfo && splitCallbackAdapter != null
                && !splitListenerRegistered) {
            splitInfoListener = splitInfoList -> {
                if (listenerGeneration != embeddingListenerGeneration
                        || !splitListenerRegistered) {
                    return;
                }
                handleSplitInfo(splitInfoList);
            };
            splitListenerRegistered = true;
            splitCallbackAdapter.addSplitListener(this, getMainExecutor(), splitInfoListener);
        }

        if (hadResolvedSnapshot) {
            hasEmbeddingSnapshot = true;
            lastKnownEmbedded = isActivityEmbedded();
            embeddingStateResolved = true;
            updateEmbeddingChrome();
        } else if (!expectedEmbedded) {
            resolveEmbeddingStateFromCurrentWindow();
        } else if (splitCallbackAdapter == null) {
            hasEmbeddingSnapshot = true;
            lastKnownEmbedded = false;
            embeddingStateResolved = true;
            updateEmbeddingChrome();
        } else {
            // Keep the icon masked through the first layout. The embedding callback gets the
            // first chance to provide authoritative host bounds; the posted check only covers
            // the API's intentionally suppressed initial-unembedded callback.
            updateEmbeddingChrome();
            if (rootLayout != null) {
                rootLayout.post(() -> {
                    if (listenerGeneration == embeddingListenerGeneration) {
                        resolveEmbeddingStateFromCurrentWindow();
                    }
                });
            }
        }
    }

    @Override
    protected void onStop() {
        unregisterEmbeddingListeners();
        super.onStop();
    }

    @SuppressLint("RequiresWindowSdk")
    private void unregisterEmbeddingListeners() {
        ++embeddingListenerGeneration;
        if (splitCallbackAdapter != null && splitListenerRegistered
                && splitInfoListener != null) {
            splitCallbackAdapter.removeSplitListener(splitInfoListener);
        }
        splitListenerRegistered = false;
        splitInfoListener = null;
        if (WindowSdkExtensions.getInstance().getExtensionVersion() >= 6) {
            if (embeddingWindowInfoCallbackAdapter != null
                    && embeddingWindowInfoListenerRegistered
                    && embeddingWindowInfoListener != null) {
                embeddingWindowInfoCallbackAdapter.removeEmbeddedActivityWindowInfoListener(
                        embeddingWindowInfoListener);
            }
        }
        embeddingWindowInfoListenerRegistered = false;
        embeddingWindowInfoListener = null;
    }

    private long fontRevision = -1;
    private boolean detailPreviewsReady;
    private final java.util.List<View> detailPreviews = new java.util.ArrayList<>();

    @Override public void onEnterAnimationComplete() {
        super.onEnterAnimationComplete();
        detailPreviewsReady = true;
        for (View preview : detailPreviews) if (preview.isAttachedToWindow()) preview.invalidate();
    }


    @Override
    protected void onResume() {
        super.onResume();
        long currentFontRevision = com.clockmods.background.UserFontStore.revision();
        if (fontRevision >= 0 && fontRevision != currentFontRevision) {
            showPage(currentPage);
            markChanged("imported_fonts");
        }
        fontRevision = currentFontRevision;
        syncExternalChanges();
        if (settingsChanged) publishResult();
        updateEmbeddingChrome();
    }

    private void showPage(Page page) {
        Page targetPage = page == null ? Page.HOME : page;
        boolean replacingSamePage = currentPage == targetPage && pageHost != null
                && pageHost.getChildCount() > 0;
        int previousScrollY = replacingSamePage && currentScrollView != null
                ? currentScrollView.getScrollY() : 0;
        int previousStyleGalleryScrollX = replacingSamePage
                && targetPage == Page.STYLE && currentStyleGalleryScroll != null
                ? currentStyleGalleryScroll.getScrollX() : -1;
        currentStyleGalleryScroll = null;
        styleCards.clear();
        calendarThemeCards.clear();
        detailPreviews.clear();
        hideMainSwitch();
        View incoming;
        int titleRes;
        switch (targetPage) {
            case STYLE:
                titleRes = R.string.ultimate_style_title;
                incoming = stylePage(previousStyleGalleryScrollX);
                break;
            case CALENDAR_STYLE:
                titleRes = R.string.ultimate_calendar_style_title;
                incoming = calendarStylePage();
                break;
            case BACKGROUND:
                titleRes = R.string.ultimate_background_title;
                incoming = backgroundPage();
                break;
            case TIME_DATE:
                titleRes = R.string.ultimate_time_date_title;
                incoming = timeDatePage();
                break;
            case WEATHER:
                titleRes = R.string.ultimate_weather_title;
                incoming = weatherPage();
                break;
            case CALENDAR:
                titleRes = R.string.ultimate_calendar_title;
                incoming = calendarPage();
                break;
            case CHIME:
                titleRes = R.string.ultimate_chime_title;
                incoming = chimePage();
                break;
            case SYSTEM:
                titleRes = R.string.ultimate_system_title;
                incoming = systemPage();
                break;
            case HOME:
            default:
                titleRes = R.string.ultimate_settings_title;
                incoming = homePage();
                break;
        }

        setShellTitle(titleRes);

        pageHost.removeAllViews();
        pageHost.addView(incoming);

        currentPage = targetPage;
        updateEmbeddingChrome();
        if (replacingSamePage && currentScrollView != null) {
            NestedScrollView restoredScroll = currentScrollView;
            restoredScroll.post(() -> restoredScroll.scrollTo(0, previousScrollY));
        } else if (appBarLayout != null) {
            appBarLayout.post(() -> {
                if (appBarLayout != null) appBarLayout.setExpanded(true, false);
                if (currentScrollView != null) currentScrollView.scrollTo(0, 0);
            });
        }
        pageHost.setContentDescription(getString(R.string.ultimate_page_accessibility));
    }

    private View homePage() {
        navigationItems.clear();
        LinearLayout body = pageBody(0);

        NavigationGroup appearanceGroup = addNavigationGroup(body,
                R.dimen.ultimate_settings_home_group_gap);
        addCategory(appearanceGroup, Page.STYLE, R.string.ultimate_category_clock_style,
                R.string.ultimate_category_clock_style_summary, R.drawable.palette_24,
                () -> openPage(Page.STYLE));
        addCategory(appearanceGroup, Page.CALENDAR_STYLE,
                R.string.ultimate_category_calendar_style,
                R.string.ultimate_category_calendar_style_summary, R.drawable.calendar_month_24,
                () -> openPage(Page.CALENDAR_STYLE));
        addCategory(appearanceGroup, Page.BACKGROUND, R.string.ultimate_category_background,
                R.string.ultimate_category_background_summary, R.drawable.image_24,
                () -> openPage(Page.BACKGROUND));

        NavigationGroup settingsGroup = addNavigationGroup(body,
                R.dimen.ultimate_settings_home_group_gap);
        addCategory(settingsGroup, Page.TIME_DATE, R.string.ultimate_category_time_date,
                R.string.ultimate_category_time_date_summary, R.drawable.schedule_24,
                () -> openPage(Page.TIME_DATE));
        addCategory(settingsGroup, Page.WEATHER, R.string.ultimate_category_weather,
                R.string.ultimate_category_weather_summary, R.drawable.cloud_24,
                () -> openPage(Page.WEATHER));
        addCategory(settingsGroup, Page.CALENDAR, R.string.ultimate_category_calendar,
                R.string.ultimate_category_calendar_summary, R.drawable.today_24,
                () -> openPage(Page.CALENDAR));
        addCategory(settingsGroup, Page.CHIME, R.string.ultimate_category_chime,
                R.string.ultimate_category_chime_summary, R.drawable.alarm_24,
                () -> openPage(Page.CHIME));
        addCategory(settingsGroup, Page.SYSTEM, R.string.ultimate_category_system,
                R.string.ultimate_category_system_summary, R.drawable.tune_24,
                () -> openPage(Page.SYSTEM));

        return scrollable(body);
    }

    private void openPage(Page page) {
        if (currentPage != Page.HOME || page == null || page == Page.HOME) return;
        boolean embedded = hasEmbeddingSnapshot
                ? lastKnownEmbedded : isActivityEmbedded();
        if (embedded && page == selectedSubPage) return;
        selectedSubPage = page;
        updateNavigationSelection(embedded ? selectedSubPage : null);
        // The page animates itself in; the window opens without an animation so the motion is
        // identical on every ROM, including ones that drop platform activity animations.
        subpageLauncher.launch(createSubpageIntent(this, page.id, embedded),
                androidx.core.app.ActivityOptionsCompat.makeCustomAnimation(this, 0, 0));
    }

    private boolean isActivityEmbedded() {
        return ActivityEmbeddingController.getInstance(this).isActivityEmbedded(this);
    }

    private void resolveEmbeddingStateFromCurrentWindow() {
        if (toolbar == null) return;
        if (hasEmbeddingSnapshot) {
            updateEmbeddingChrome();
            return;
        }
        boolean embedded = isActivityEmbedded();
        boolean definitelyCompact = false;
        if (!embedded && expectedEmbedded) {
            definitelyCompact = embeddingWindowInfoCallbackAdapter == null
                    ? isCurrentWindowDefinitelyTooNarrowForSplit()
                    : isMaximumWindowDefinitelyTooNarrowForSplit();
        }
        hasEmbeddingSnapshot = embedded || !expectedEmbedded || definitelyCompact;
        lastKnownEmbedded = embedded;
        embeddingStateResolved = embedded || !expectedEmbedded || definitelyCompact;
        updateEmbeddingChrome();
    }

    private boolean isCurrentWindowDefinitelyTooNarrowForSplit() {
        Rect bounds = WindowMetricsCalculator.getOrCreate()
                .computeCurrentWindowMetrics(this).getBounds();
        return areBoundsDefinitelyTooNarrow(bounds);
    }

    private boolean isMaximumWindowDefinitelyTooNarrowForSplit() {
        Rect bounds = WindowMetricsCalculator.getOrCreate()
                .computeMaximumWindowMetrics(this).getBounds();
        return areBoundsDefinitelyTooNarrow(bounds);
    }

    private boolean areBoundsDefinitelyTooNarrow(Rect bounds) {
        int minimumWidth = getResources().getInteger(
                R.integer.ultimate_settings_split_min_width_dp);
        int minimumSmallestWidth = getResources().getInteger(
                R.integer.ultimate_settings_split_min_smallest_width_dp);
        if (bounds != null && !bounds.isEmpty()) {
            float density = getResources().getDisplayMetrics().density;
            float widthDp = bounds.width() / density;
            float smallestWidthDp = Math.min(bounds.width(), bounds.height())
                    / density;
            return widthDp < minimumWidth || smallestWidthDp < minimumSmallestWidth;
        }
        Configuration configuration = getResources().getConfiguration();
        return (configuration.screenWidthDp > 0
                        && configuration.screenWidthDp < minimumWidth)
                || (configuration.smallestScreenWidthDp > 0
                        && configuration.smallestScreenWidthDp < minimumSmallestWidth);
    }

    private void updateEmbeddingChrome() {
        if (toolbar == null) return;
        boolean embedded = hasEmbeddingSnapshot
                ? lastKnownEmbedded : isActivityEmbedded();
        if (embedded) {
            lastKnownEmbedded = true;
            embeddingStateResolved = true;
        }
        // A detail Intent is marked expected only when it comes from an already embedded
        // primary pane, or from a placeholder rule whose constraints have matched. The first
        // split callback may still be an empty snapshot while AndroidX replaces the detail
        // Activity, so keep the navigation icon masked until a real split is observed. A fixed
        // timeout here can recreate the exact arrow flash this state is intended to prevent.
        if (!embedded && expectedEmbedded
                && (!hasEmbeddingSnapshot || !embeddingStateResolved)) {
            embedded = true;
        }
        boolean detailPage = currentPage != Page.HOME;
        // An embedded sub page sits beside its neighbours rather than over them, so Android owns its Back.
        if (pageCardBack != null) {
            pageCardBack.setEnabled(!embedded);
            if (embedded) pageCardBack.reset();
        }
        updatePaneAppearance(embedded, detailPage);
        if (!detailPage) {
            setShellTitle(embedded ? R.string.ultimate_settings_pane_title
                    : R.string.ultimate_settings_title);
        }
        if (embedded && detailPage) {
            toolbar.setNavigationIcon((android.graphics.drawable.Drawable) null);
            toolbar.setNavigationOnClickListener(null);
            toolbar.setNavigationContentDescription((CharSequence) null);
        } else {
            toolbar.setNavigationIcon(R.drawable.ultimate_ic_arrow_back);
            toolbar.setNavigationIconTint(onSurfaceColor());
            toolbar.setNavigationOnClickListener(view -> {
                if (detailPage) getOnBackPressedDispatcher().onBackPressed();
                else finishAfterTransition();
            });
            toolbar.setNavigationContentDescription(detailPage
                    ? R.string.ultimate_back_to_settings
                    : R.string.ultimate_close_settings);
        }
        updateNavigationSelection(embedded && !detailPage ? selectedSubPage : null);
    }

    private void updatePaneAppearance(boolean embedded, boolean detailPage) {
        if (rootLayout != null) {
            int background = detailPage ? surfaceColor() : settingsHomeCanvasColor();
            rootLayout.setBackgroundColor(background);
            com.clockmods.platform.ExperienceBridge.setSystemBarAppearance(getWindow(), background, background);
        }
        if (toolbar != null && pageHost != null) {
            boolean hideAppBar = embedded && !detailPage;
            int previousVisibility = appBarLayout.getVisibility();
            appBarLayout.setVisibility(hideAppBar ? View.GONE : View.VISIBLE);
            CoordinatorLayout.LayoutParams pageParams =
                    (CoordinatorLayout.LayoutParams) pageHost.getLayoutParams();
            CoordinatorLayout.Behavior currentBehavior = pageParams.getBehavior();
            if (hideAppBar && currentBehavior != null) {
                pageParams.setBehavior(null);
                pageHost.setLayoutParams(pageParams);
            } else if (!hideAppBar
                    && !(currentBehavior instanceof AppBarLayout.ScrollingViewBehavior)) {
                pageParams.setBehavior(new AppBarLayout.ScrollingViewBehavior());
                pageHost.setLayoutParams(pageParams);
            }
            if (!hideAppBar && previousVisibility != View.VISIBLE) {
                appBarLayout.setExpanded(true, false);
            }
            pageHost.setPadding(0, hideAppBar ? systemBarTopInset : 0, 0, 0);
        }
        if (currentPageBody != null || mainSwitchHost != null) {
            int horizontalPadding;
            int topPadding;
            if (!detailPage) {
                horizontalPadding = getResources().getDimensionPixelSize(
                        R.dimen.ultimate_settings_home_padding_horizontal);
                topPadding = getResources().getDimensionPixelSize(
                        R.dimen.ultimate_settings_home_padding_top);
            } else {
                horizontalPadding = getResources().getDimensionPixelSize(embedded
                        ? R.dimen.ultimate_settings_page_padding_horizontal_two_pane
                        : R.dimen.ultimate_settings_page_padding_horizontal);
                topPadding = dp(12);
            }
            if (currentPageBody != null) {
                currentPageBody.setPadding(horizontalPadding, topPadding,
                        horizontalPadding, dp(32));
            }
            if (mainSwitchHost != null) {
                mainSwitchHost.setPaddingRelative(horizontalPadding, dp(12),
                        horizontalPadding, dp(12));
                mainSwitchHost.setBackgroundColor(detailPage
                        ? surfaceColor() : settingsHomeCanvasColor());
            }
        }
    }

    private com.clockmods.background.ThemeLibrary themeLibrary(boolean calendar) {
        List<String> ids = new ArrayList<>();
        if (calendar) {
            for (CalendarStyle style : UltimateCalendarStyles.sharedRegistry().getStyles())
                ids.add(style.getMetadata().getId());
        } else {
            for (ClockStyle style : styleRegistry.getStyles())
                if (style.getMetadata().supportsApi(android.os.Build.VERSION.SDK_INT))
                    ids.add(style.getMetadata().getId());
        }
        return new com.clockmods.background.ThemeLibrary(this, calendar, ids);
    }

    private String themeName(boolean calendar, String id) {
        StoreThemes.Variant variant = StoreThemes.find(id);
        if (variant != null) return variant.title;
        return getString(calendar ? UltimateCalendarStyles.resolve(id).getMetadata().getNameRes()
                : styleNameResource(id));
    }

    private View themePreview(boolean calendar, String id) {
        return calendar ? new CalendarThemePreviewView(this, UltimateCalendarStyles.resolve(id))
                : new UltimateThemePreviewView(this, StoreThemes.clock(styleRegistry, id, android.os.Build.VERSION.SDK_INT));
    }

    private void themeLibraryChanged(boolean calendar) {
        styleSpecs.clear();
        markChanged(calendar ? "calendar_theme" : "style_id");
        showPage(currentPage);
    }

    private void confirmThemeDelete(boolean calendar, String id, Runnable afterDelete) {
        com.clockmods.background.ThemeLibrary library = themeLibrary(calendar);
        MaterialAlertDialogBuilder builder = new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(getString(R.string.theme_delete_title, themeName(calendar, id)));
        if (library.installed().size() <= 1) {
            builder.setMessage(R.string.theme_keep_one).setPositiveButton(R.string.theme_done, null).show();
        } else {
            builder.setMessage(R.string.theme_delete_message)
                    .setNegativeButton(R.string.ultimate_cancel, null)
                    .setPositiveButton(R.string.theme_delete, (dialog, which) -> {
                        if (library.remove(id)) {
                            themeLibraryChanged(calendar);
                            if (afterDelete != null) afterDelete.run();
                        }
                    }).show();
        }
    }

    private void attachThemeDelete(MaterialCardView card, boolean calendar, String id) {
        FrameLayout target = new FrameLayout(this);
        target.setContentDescription(getString(R.string.theme_delete_title, themeName(calendar, id)));
        target.setFocusable(true);
        target.setClickable(true);
        ImageView minus = new ImageView(this);
        minus.setImageResource(R.drawable.theme_delete_badge);
        target.addView(minus, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
        card.addView(target, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END));
        target.setVisibility(View.GONE);
        target.setElevation(dp(8));
        androidx.activity.OnBackPressedCallback closeBadge = new androidx.activity.OnBackPressedCallback(false) {
            @Override public void handleOnBackProgressed(androidx.activity.BackEventCompat event) {
                target.setAlpha(1f - event.getProgress());
                target.setScaleX(1f - event.getProgress()); target.setScaleY(1f - event.getProgress());
            }
            @Override public void handleOnBackCancelled() {
                target.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start();
            }
            @Override public void handleOnBackStarted(androidx.activity.BackEventCompat event) {
                target.animate().cancel();
            }
            @Override public void handleOnBackPressed() {
                target.setVisibility(View.GONE); setEnabled(false);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, closeBadge);
        target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) { closeBadge.remove(); }
        });
        card.setOnLongClickListener(view -> {
            target.setAlpha(1f); target.setScaleX(1f); target.setScaleY(1f);
            target.setVisibility(View.VISIBLE); closeBadge.setEnabled(true); return true;
        });
        target.setOnClickListener(view -> confirmThemeDelete(calendar, id, null));
    }

    private View themeStoreEntry(boolean calendar, int width, int height) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(8));
        card.setCardElevation(0);
        card.setCardBackgroundColor(surfaceContainerColor());
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        TextView plus = label("+", 36, false);
        plus.setGravity(Gravity.CENTER);
        content.addView(plus, wrapParams());
        TextView title = label(R.string.theme_store, 15, true);
        title.setGravity(Gravity.CENTER);
        content.addView(title, wrapParams());
        card.addView(content, new ViewGroup.LayoutParams(-1, -1));
        card.setContentDescription(getString(R.string.theme_store));
        card.setOnClickListener(view -> showThemeStore(calendar, 0));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMarginStart(dp(10));
        card.setLayoutParams(params);
        return card;
    }

    private android.app.Dialog themeStoreDialog;
    private boolean themeStoreCalendar;
    private int themeStoreTab;

    private boolean syncingThemes;

    private void syncThemes(LinearLayout root, boolean calendar, boolean manual) {
        if (syncingThemes) return;
        syncingThemes = true;
        populateThemeStore(root, calendar, themeStoreTab, 0);
        imageExecutor.execute(() -> {
            int message;
            try {
                message = StoreThemes.refresh() ? R.string.theme_sync_updated : R.string.theme_sync_current;
            } catch (Exception failure) {
                message = R.string.theme_sync_failed;
            }
            final int result = message;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                syncingThemes = false;
                if (result == R.string.theme_sync_updated) themeLibraryChanged(calendar);
                if (themeStoreDialog == null || !themeStoreDialog.isShowing()) return;
                if (manual || result == R.string.theme_sync_failed)
                    android.widget.Toast.makeText(this, result, android.widget.Toast.LENGTH_SHORT).show();
                if (root.isAttachedToWindow()) populateThemeStore(root, calendar, themeStoreTab, 0);
                else showThemeStore(themeStoreCalendar, themeStoreTab);
            });
        });
    }

    private void showThemeStore(boolean calendar, int tab) {
        themeStoreCalendar = calendar;
        themeStoreTab = tab;
        if (themeStoreDialog != null) themeStoreDialog.dismiss();
        themeStoreDialog = new android.app.Dialog(this);
        themeStoreDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surfaceColor());
        themeStoreDialog.setContentView(root);
        com.clockmods.ultimate.navigation.DialogBackAnimation.install(
                themeStoreDialog.getWindow().getDecorView(), themeStoreDialog::cancel);
        themeStoreDialog.show();
        Window window = themeStoreDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            int surface = surfaceColor();
            com.clockmods.platform.ExperienceBridge.setSystemBarAppearance(window, surface, surface);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
                androidx.core.graphics.Insets bars = insets.getInsets(
                        androidx.core.view.WindowInsetsCompat.Type.systemBars()
                                | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        if (!com.clockmods.BuildConfig.THEME_ORIGIN.isEmpty() && !syncingThemes)
            syncThemes(root, calendar, false);
        else populateThemeStore(root, calendar, tab, 0);
    }

    private void populateThemeStore(LinearLayout root, boolean calendar, int tab, int firstPosition) {
        themeStoreTab = tab;
        root.removeAllViews();
        com.clockmods.background.ThemeLibrary library = themeLibrary(calendar);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageButton back = new android.widget.ImageButton(this);
        back.setImageResource(R.drawable.ultimate_ic_arrow_back);
        back.setImageTintList(ColorStateList.valueOf(onSurfaceColor()));
        back.setBackgroundColor(Color.TRANSPARENT);
        back.setContentDescription(getString(R.string.ultimate_back_to_settings));
        back.setOnClickListener(v -> themeStoreDialog.dismiss());
        header.addView(back, new LinearLayout.LayoutParams(dp(56), dp(56)));
        header.addView(label(R.string.theme_store, 22, false), new LinearLayout.LayoutParams(0, -2, 1f));
        MaterialButton preview = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        if (!com.clockmods.BuildConfig.THEME_ORIGIN.isEmpty()) {
            MaterialButton shelf = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            shelf.setText(R.string.studio_fonts);
            shelf.setOnClickListener(view -> org.mods.themes.StudioUi.shelf(this,
                    com.clockmods.BuildConfig.THEME_ORIGIN, "clockmods", () -> themeLibraryChanged(calendar)));
            header.addView(shelf);
        }
        preview.setText(R.string.studio_preview);
        preview.setOnClickListener(view -> org.mods.themes.StudioPreviewActivity.open(this, calendar ? "calendar" : "clock"));
        header.addView(preview);
        if (!com.clockmods.BuildConfig.THEME_ORIGIN.isEmpty()) {
            MaterialButton sync = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            sync.setText(syncingThemes ? R.string.theme_sync_busy : R.string.theme_sync);
            sync.setEnabled(!syncingThemes);
            sync.setOnClickListener(view -> syncThemes(root, calendar, true));
            header.addView(sync);
        }
        root.addView(header);
        com.google.android.material.tabs.TabLayout tabs = new com.google.android.material.tabs.TabLayout(this);
        tabs.setTabMode(com.google.android.material.tabs.TabLayout.MODE_FIXED);
        tabs.setTabGravity(com.google.android.material.tabs.TabLayout.GRAVITY_FILL);
        tabs.setTabTextColors(onSurfaceVariantColor(), primaryColor());
        tabs.setSelectedTabIndicatorColor(primaryColor());
        int[] names = {R.string.theme_recommended, R.string.theme_favorites, R.string.theme_installed};
        for (int name : names) tabs.addTab(tabs.newTab().setText(name));
        tabs.selectTab(tabs.getTabAt(tab));
        tabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab selected) {
                populateThemeStore(root, calendar, selected.getPosition(), 0);
            }
            @Override public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab ignored) { }
            @Override public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab ignored) { }
        });
        root.addView(tabs);
        List<String> installed = library.installed();
        List<String> ids = new ArrayList<>(tab == 2 ? installed : library.catalog());
        if (tab == 1) ids.removeIf(id -> !library.isFavorite(id));
        if (ids.isEmpty()) {
            root.addView(label(R.string.theme_no_favorites, 16, false));
            return;
        }
        androidx.recyclerview.widget.RecyclerView grid = new androidx.recyclerview.widget.RecyclerView(this);
        androidx.recyclerview.widget.GridLayoutManager manager =
                new androidx.recyclerview.widget.GridLayoutManager(this, 3);
        grid.setLayoutManager(manager);
        grid.setPadding(dp(10), dp(16), dp(10), dp(16));
        grid.setClipToPadding(false);
        Runnable refresh = () -> populateThemeStore(root, calendar, tab,
                Math.max(0, manager.findFirstVisibleItemPosition()));
        grid.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<ThemeHolder>() {
            @Override public int getItemCount() { return ids.size(); }
            @Override public ThemeHolder onCreateViewHolder(ViewGroup parent, int type) {
                LinearLayout card = new LinearLayout(parent.getContext());
                card.setLayoutParams(new androidx.recyclerview.widget.RecyclerView.LayoutParams(-1, -2));
                card.setPadding(dp(6), 0, dp(6), dp(20));
                return new ThemeHolder(card);
            }
            @Override public void onBindViewHolder(ThemeHolder holder, int index) {
                bindThemeCard((LinearLayout) holder.itemView, ids.get(index), calendar, tab, library, installed, refresh);
            }
        });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));
        manager.scrollToPositionWithOffset(Math.min(firstPosition, ids.size() - 1), 0);
    }

    private static final class ThemeHolder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
        ThemeHolder(View view) { super(view); }
    }

    private void bindThemeCard(LinearLayout content, String id, boolean calendar, int tab,
            com.clockmods.background.ThemeLibrary library, List<String> installed, Runnable refresh) {
        content.removeAllViews();
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        float previewRatio = (float) getResources().getDisplayMetrics().widthPixels
                / Math.max(1, getResources().getDisplayMetrics().heightPixels);
        FrameLayout preview = new FrameLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int height = Math.round(View.MeasureSpec.getSize(widthSpec) / previewRatio);
                super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            }
        };
        preview.setBackground(roundedRectangle(surfaceContainerColor(), dp(14)));
        preview.setClipToOutline(true);
        preview.addView(themePreview(calendar, id), new FrameLayout.LayoutParams(-1, -1));
        StoreThemes.Variant artwork = StoreThemes.find(id);
        if (artwork != null && !artwork.entry.details.optString("design").isEmpty()) {
            preview.addView(new org.mods.themes.StudioThumbnail(this,id,artwork.entry.version,artwork.entry.details),
                    new FrameLayout.LayoutParams(-1,-1));
        }
        preview.setContentDescription(themeName(calendar,id));
        preview.setOnClickListener(ignored -> {
            StoreThemes.Variant item = StoreThemes.find(id);
            int version = StoreThemes.version(id);
            View hero = org.mods.themes.StudioFiles.installed(this,id,version)
                    ? new org.mods.themes.StudioSurface(this,id,version) : themePreview(calendar,id);
            org.mods.themes.ThemeDetails.show(this,hero,id,themeName(calendar,id),
                    item == null ? "ClockMods" : item.author,version,
                    item == null ? null : item.entry.details,item == null,0);
        });
        boolean favoriteSelected = library.isFavorite(id);
        android.widget.ImageButton favorite = new android.widget.ImageButton(this);
        favorite.setImageResource(favoriteSelected ? R.drawable.theme_favorite_filled : R.drawable.theme_favorite_outline);
        favorite.setImageTintList(ColorStateList.valueOf(favoriteSelected ? primaryColor() : onSurfaceColor()));
        favorite.setBackground(new android.graphics.drawable.InsetDrawable(
                roundedRectangle(favoriteSelected ? primaryContainerColor() : surfaceColor(), dp(24)), dp(7)));
        favorite.setPadding(dp(13), dp(13), dp(13), dp(13));
        favorite.setContentDescription(getString(favoriteSelected ? R.string.theme_unfavorite : R.string.theme_favorite));
        favorite.setOnClickListener(v -> { library.favorite(id); refresh.run(); });
        preview.addView(favorite, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END));
        content.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        TextView title = label(themeName(calendar, id), 14, true);
        title.setMaxLines(1);
        title.setGravity(Gravity.CENTER);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        content.addView(title, topMargin(wrapParams(), dp(10)));
        boolean present = installed.contains(id);
        MaterialButton action = present
                ? new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
                : new MaterialButton(this);
        action.setText(!present ? R.string.theme_install : tab != 2 ? R.string.theme_installed
                : library.selected().equals(id) ? R.string.theme_in_use : R.string.theme_use);
        action.setTextSize(12);
        action.setMaxLines(1);
        action.setMinWidth(0);
        action.setMinimumWidth(0);
        action.setPadding(dp(6), 0, dp(6), 0);
        action.setCornerRadius(dp(24));
        action.setEnabled(tab != 2 || !library.selected().equals(id));
        action.setOnClickListener(v -> {
            if (tab != 2 && present) { confirmThemeDelete(calendar, id, refresh); return; }
            if (!present) {
                StoreThemes.install(this,library,id,()->{
                    if (!isFinishing() && !isDestroyed()) { themeLibraryChanged(calendar); refresh.run(); }
                });
                return;
            }
            library.select(id);
            themeLibraryChanged(calendar);
            refresh.run();
        });
        content.addView(action, topMargin(new LinearLayout.LayoutParams(-1, dp(48)), dp(4)));
    }

    private void addStatusSettings(LinearLayout body, String scope, Page page) {
        addSectionLabel(body, R.string.ultimate_status_icon_style, 22);
        View[] statusRows = new View[2];
        addSwitch(body, R.string.ultimate_show_status_icons,
                R.string.ultimate_show_status_icons_summary, StatusIconStyle.visible(this, scope), value -> {
                    StatusIconStyle.visible(this, scope, value);
                    markChanged("show_status_icons");
                    for (View row : statusRows) setViewTreeEnabled(row, value);
                });
        View statusScale = addScaleSlider(body, R.string.ultimate_status_icon_size,
                StatusIconStyle.scale(this, scope), ClockPreferences.MIN_STATUS_ICON_SCALE,
                ClockPreferences.MAX_STATUS_ICON_SCALE,
                value -> StatusIconStyle.scale(this, scope, value), "status_icon_scale", page);
        setViewTreeEnabled(statusScale, StatusIconStyle.visible(this, scope));
        View statusStyle = addActionRow(body, R.string.ultimate_status_icon_style,
                getString(R.string.ultimate_status_icon_style_summary),
                R.drawable.ultimate_ic_chevron_right,
                () -> StatusIconStyleDialog.show(this, scope, () -> {
                    markChanged("status_symbol_style");
                    showPage(page);
                }));
        setViewTreeEnabled(statusStyle, StatusIconStyle.visible(this, scope));
        statusRows[0] = statusScale;
        statusRows[1] = statusStyle;
    }

    private boolean addThemeDefaults(LinearLayout body, boolean calendar, String id) {
        boolean studio = StoreThemes.studio(id);
        if (studio) {
            body.addView(org.mods.themes.StudioStyles.panel(this, id, StoreThemes.version(id),
                    () -> themeLibraryChanged(calendar)));
            MaterialButton fonts = new MaterialButton(this);
            fonts.setText(R.string.studio_theme_fonts);
            fonts.setOnClickListener(v -> org.mods.themes.StudioUi.fonts(this,id,
                    com.clockmods.BuildConfig.THEME_ORIGIN,"clockmods",()->themeLibraryChanged(calendar)));
            body.addView(fonts);
        }
        MaterialButton reset = new MaterialButton(this,null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        reset.setText(R.string.studio_defaults);
        reset.setOnClickListener(v -> org.mods.themes.StudioUi.confirmReset(this,()-> {
            themeLibrary(calendar).resetStyle(id);
            themeLibraryChanged(calendar);
        }));
        body.addView(reset);
        return studio;
    }

    private View stylePage(int previousGalleryScrollX) {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.ultimate_style_gallery);
        HorizontalScrollView galleryScroll = new HorizontalScrollView(this);
        currentStyleGalleryScroll = galleryScroll;
        galleryScroll.setHorizontalScrollBarEnabled(false);
        galleryScroll.setClipToPadding(false);
        LinearLayout gallery = new LinearLayout(this);
        gallery.setOrientation(LinearLayout.HORIZONTAL);
        gallery.setPaddingRelative(0, dp(4), dp(20), dp(8));
        buildStyleSpecs();
        final String selectedId = selectedStyleId();
        final ClockStyle selectedStyle = StoreThemes.clock(styleRegistry,
                selectedId, android.os.Build.VERSION.SDK_INT);
        final ClockStyleCapabilities capabilities =
                selectedStyle.getMetadata().getCapabilities();
        final boolean proClassic = STYLE_PRO_CLASSIC.equals(selectedId);
        int cardWidth = dp(182);
        int cardPadding = dp(8);
        int previewHeight = Math.round((cardWidth - cardPadding * 2) * 9f / 16f);
        int cardHeight = dp(188) - dp(118) + previewHeight;
        int galleryHeight = dp(202) - dp(118) + previewHeight;
        int cardSpacing = getResources().getDimensionPixelSize(
                R.dimen.ultimate_style_gallery_item_spacing);
        View selectedCard = null;
        for (int styleIndex = 0; styleIndex < styleSpecs.size(); styleIndex++) {
            StyleSpec spec = styleSpecs.get(styleIndex);
            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dp(8));
            card.setCardElevation(0f);
            card.setUseCompatPadding(false);
            // Selection is communicated by the card stroke. Disable MaterialCardView's
            // built-in checked icon so the gallery does not add a redundant corner checkmark.
            card.setCheckable(false);
            card.setCheckedIcon(null);
            card.setClickable(true);
            card.setFocusable(true);
            card.setContentDescription(getString(R.string.ultimate_style_choose,
                    spec.name));
            LinearLayout cardContent = new LinearLayout(this);
            cardContent.setOrientation(LinearLayout.VERTICAL);
            cardContent.setPadding(cardPadding, cardPadding, cardPadding, cardPadding);
            UltimateThemePreviewView preview = new UltimateThemePreviewView(this, spec.style);
            preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cardContent.addView(preview, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, previewHeight));
            TextView name = label(spec.name, 15, true);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cardContent.addView(name, topMargin(wrapParams(), dp(8)));
            TextView summary = label(spec.summary, 12, false);
            summary.setTextColor(onSurfaceVariantColor());
            summary.setMaxLines(1);
            summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cardContent.addView(summary, topMargin(wrapParams(), dp(2)));
            card.addView(cardContent, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.setOnClickListener(view -> {
                ultimatePreferences.setStyleId(spec.id);
                updateStyleCards(spec.id);
                markChanged("style_id");
                showPage(Page.STYLE);
            });
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    cardWidth, cardHeight);
            if (styleIndex < styleSpecs.size() - 1) {
                cardParams.setMarginEnd(cardSpacing);
            }
            attachThemeDelete(card, false, spec.id);
            gallery.addView(card, cardParams);
            styleCards.add(card);
            if (spec.id.equals(selectedId)) selectedCard = card;
        }
        gallery.addView(themeStoreEntry(false, cardWidth, cardHeight));
        galleryScroll.addView(gallery, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(galleryScroll, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, galleryHeight), dp(4)));
        body.addView(label(R.string.theme_library_hint, 12, false), topMargin(wrapParams(), dp(16)));
        updateStyleCards(selectedId);
        View cardToReveal = selectedCard;
        if (addThemeDefaults(body,false,selectedId)) return scrollable(body);
        addStatusSettings(body, selectedId, Page.STYLE);
        galleryScroll.post(() -> {
            if (galleryScroll != currentStyleGalleryScroll) return;
            if (previousGalleryScrollX < 0 && cardToReveal == null) return;
            int cardLeft = cardToReveal == null ? 0 : cardToReveal.getLeft();
            int selectedCardWidth = cardToReveal == null ? 0 : cardToReveal.getWidth();
            galleryScroll.scrollTo(styleGalleryTargetScrollX(previousGalleryScrollX,
                    cardLeft, selectedCardWidth, galleryScroll.getWidth()), 0);
        });

        if (shouldShowSecondMotionControls(selectedStyle)) {
            addSectionLabel(body, R.string.ultimate_style_second_motion, 22);
            TextView motionSummary = label(
                    R.string.ultimate_style_second_motion_summary, 13, false);
            motionSummary.setTextColor(onSurfaceVariantColor());
            body.addView(motionSummary, topMargin(wrapParams(), dp(2)));
            ClockState.SecondHandMotion motion = ultimatePreferences.getSecondHandMotion();
            if (capabilities.supports(ClockStyleCapabilities.Capability.SMOOTH_SECONDS)) {
                int motionPosition = motion == ClockState.SecondHandMotion.TICK ? 1
                        : motion == ClockState.SecondHandMotion.OFF ? 2 : 0;
                addSegmented(body, new int[] {R.string.ultimate_motion_smooth,
                                R.string.ultimate_motion_tick, R.string.ultimate_motion_off},
                        motionPosition, value -> {
                            ClockState.SecondHandMotion selected = value == 0
                                    ? ClockState.SecondHandMotion.SWEEP
                                    : value == 1 ? ClockState.SecondHandMotion.TICK
                                    : ClockState.SecondHandMotion.OFF;
                            ultimatePreferences.setSecondHandMotion(selected);
                            markChanged("second_motion");
                        });
            } else {
                int motionPosition = motion == ClockState.SecondHandMotion.OFF ? 1 : 0;
                addSegmented(body, new int[] {R.string.ultimate_motion_tick,
                                R.string.ultimate_motion_off}, motionPosition, value -> {
                            ultimatePreferences.setSecondHandMotion(value == 0
                                    ? ClockState.SecondHandMotion.TICK
                                    : ClockState.SecondHandMotion.OFF);
                            markChanged("second_motion");
                        });
            }
        }

        if (ClockPalette.supports(selectedId)) {
            addActionRow(body, R.string.ultimate_style_palette,
                    R.string.ultimate_style_palette_summary, R.drawable.ultimate_ic_palette,
                    () -> showStylePaletteDialog(selectedStyle));
        }
        addTypographySettings(body, selectedId, Page.STYLE);
        if (capabilities.supports(ClockStyleCapabilities.Capability.WORLD_CLOCK)) {
            addWorldClockSettings(body);
        }

        if (proClassic) {
            addProClassicTimeAppearanceSettings(body);
            addProClassicDateAppearanceSettings(body);
            addProClassicWeatherAppearanceSettings(body);
        } else {
            if (capabilities.supports(
                    ClockStyleCapabilities.Capability.DIGIT_TRANSITION)) {
                addSectionLabel(body, R.string.ultimate_time_appearance_section, 22);
                addDigitTransitionControls(body, selectedId);
            }
            addUltimateWeatherAppearanceSettings(body, selectedId);
        }
        return scrollable(body);
    }

    private String worldClockCount(int count) {
        return getResources().getQuantityString(R.plurals.ultimate_world_clock_count, count, count);
    }

    private void addWorldClockSettings(LinearLayout body) {
        addSectionLabel(body, R.string.ultimate_world_clock_section, 22);
        WorldClockRepository worldRepository = new WorldClockRepository(this);
        TextView[] count = new TextView[1];
        addSwitch(body, R.string.ultimate_world_clock_enabled,
                R.string.ultimate_world_clock_summary, worldRepository.isEnabled(), enabled -> {
                    worldRepository.setEnabled(enabled);
                    if (enabled && worldRepository.getSelected().isEmpty()) {
                        worldRepository.save(WorldClockCatalog.defaults());
                        CharSequence summary = worldClockCount(worldRepository.getSelected().size());
                        count[0].setText(summary);
                        View row = (View) count[0].getParent().getParent();
                        row.setContentDescription(getString(R.string.ultimate_world_clock_manage) + ", " + summary);
                    }
                    markChanged("world_clock_enabled");
                });
        addActionRow(body, getString(R.string.ultimate_world_clock_manage),
                worldClockCount(worldRepository.getSelected().size()),
                R.drawable.ultimate_ic_chevron_right, this::showWorldClockDialog, count);
    }

    private void showWorldClockDialog() {
        WorldClockRepository worldRepository = new WorldClockRepository(this);
        final List<WorldClockEntry> draft = new ArrayList<>(worldRepository.getSelected());
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(18), dp(16), dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView globe = new ImageView(this);
        globe.setImageResource(R.drawable.globe_clock_24);
        globe.setImageTintList(ColorStateList.valueOf(onPrimaryContainerColor()));
        globe.setPadding(dp(8), dp(8), dp(8), dp(8));
        globe.setBackground(roundedRectangle(primaryContainerColor(), dp(20)));
        globe.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        titleRow.addView(globe, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView title = label(R.string.ultimate_world_clock_title, 22, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginStart(dp(12));
        titleRow.addView(title, titleParams);

        TextView counter = label(getString(R.string.ultimate_world_clock_counter, draft.size()),
                14, true);
        counter.setGravity(Gravity.CENTER);
        counter.setTextColor(onPrimaryContainerColor());
        counter.setPadding(dp(12), 0, dp(12), 0);
        counter.setBackground(roundedRectangle(primaryContainerColor(), dp(20)));
        LinearLayout.LayoutParams counterParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        counterParams.setMarginStart(dp(8));
        titleRow.addView(counter, counterParams);

        final AlertDialog[] dialogRef = new AlertDialog[1];
        MaterialButton close = worldClockIconButton(R.drawable.ultimate_ic_remove,
                R.string.ultimate_world_clock_close);
        close.setOnClickListener(view -> {
            if (dialogRef[0] != null) dialogRef[0].dismiss();
        });
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        closeParams.setMarginStart(dp(4));
        titleRow.addView(close, closeParams);
        header.addView(titleRow, wrapParams());

        TextView summary = label(R.string.ultimate_world_clock_dialog_summary, 14, false);
        summary.setTextColor(onSurfaceVariantColor());
        summary.setMaxLines(2);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(summary, topMargin(wrapParams(), dp(4)));
        content.addView(header, wrapParams());

        TextInputLayout searchLayout = new TextInputLayout(this, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        searchLayout.setHint(R.string.ultimate_world_clock_search_hint);
        searchLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        searchLayout.setStartIconDrawable(R.drawable.ultimate_ic_search);
        searchLayout.setStartIconTintList(ColorStateList.valueOf(onSurfaceVariantColor()));
        searchLayout.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        searchLayout.setBoxCornerRadii(dp(28), dp(28), dp(28), dp(28));
        TextInputEditText search = new TextInputEditText(searchLayout.getContext());
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        searchLayout.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(searchLayout, topMargin(wrapParams(), dp(16)));

        ScrollView listScroll = new ScrollView(this);
        listScroll.setFillViewport(true);
        listScroll.setClipToPadding(false);
        listScroll.setPadding(0, dp(4), 0, dp(4));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(listScroll, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f), dp(8)));

        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            list.removeAllViews();
            counter.setText(getString(R.string.ultimate_world_clock_counter, draft.size()));
            String query = search.getText() == null ? "" : search.getText().toString().trim();
            TextView selectedTitle = label(getResources().getQuantityString(R.plurals.ultimate_world_clock_selected, draft.size(), draft.size()), 14, true);
            list.addView(selectedTitle, bottomMargin(wrapParams(), dp(8)));
            if (draft.isEmpty()) {
                TextView empty = label(R.string.ultimate_world_clock_empty, 14, false);
                empty.setTextColor(onSurfaceVariantColor());
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, dp(24), 0, dp(24));
                list.addView(empty, wrapParams());
            }
            for (WorldClockEntry entry : draft) {
                final int selectedIndex = draft.indexOf(entry);
                Runnable remove = () -> {
                    draft.remove(entry);
                    rebuild[0].run();
                };
                Runnable up = selectedIndex > 0 ? () -> {
                    WorldClockEntry value = draft.remove(selectedIndex);
                    draft.add(selectedIndex - 1, value);
                    rebuild[0].run();
                } : null;
                Runnable down = selectedIndex + 1 < draft.size() ? () -> {
                    WorldClockEntry value = draft.remove(selectedIndex);
                    draft.add(selectedIndex + 1, value);
                    rebuild[0].run();
                } : null;
                list.addView(worldClockRow(entry, true, remove, up, down),
                        bottomMargin(wrapParams(), dp(8)));
            }

            TextView resultsTitle = label(R.string.ultimate_world_clock_results, 14, true);
            list.addView(resultsTitle, topMargin(bottomMargin(wrapParams(), dp(8)), dp(12)));
            int shown = 0;
            for (WorldClockEntry entry : WorldClockCatalog.search(query)) {
                if (draft.contains(entry)) continue;
                if (shown++ >= 30) break;
                Runnable add = draft.size() < WorldClockRepository.MAX_SELECTED ? () -> {
                    draft.add(entry);
                    rebuild[0].run();
                } : null;
                list.addView(worldClockRow(entry, false, add, null, null),
                        bottomMargin(wrapParams(), dp(8)));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { rebuild[0].run(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        rebuild[0].run();

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        MaterialButton cancel = new MaterialButton(this);
        cancel.setText(R.string.ultimate_cancel);
        cancel.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        cancel.setTextColor(primaryColor());
        MaterialButton save = new MaterialButton(this);
        save.setText(R.string.ultimate_save);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        actions.addView(cancel, actionParams);
        actions.addView(save, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        content.addView(actions, topMargin(wrapParams(), dp(8)));

        AlertDialog dialog = new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this).setView(content).create();
        dialogRef[0] = dialog;
        cancel.setOnClickListener(view -> dialog.dismiss());
        save.setOnClickListener(view -> {
            worldRepository.save(draft);
            markChanged("world_clock");
            dialog.dismiss();
            showPage(Page.STYLE);
        });
        dialog.setOnShowListener(unused -> {
            Window window = dialog.getWindow();
            if (window == null) return;
            Rect bounds = WindowMetricsCalculator.getOrCreate()
                    .computeCurrentWindowMetrics(this).getBounds();
            int width = Math.min(dp(560), Math.max(1, bounds.width() - dp(48)));
            int height = Math.min(dp(720), Math.max(1, bounds.height() - dp(32)));
            window.setLayout(width, height);

            // MaterialAlertDialog draws a 24dp vertical inset around its panel. Giving the custom
            // content the remaining exact height lets the weighted city list absorb all
            // compression while the header, search field, and action row stay reachable.
            int contentHeight = Math.max(1, Math.min(dp(560), height - dp(48)));
            ViewGroup.LayoutParams contentParams = content.getLayoutParams();
            if (contentParams != null) {
                contentParams.height = contentHeight;
                content.setLayoutParams(contentParams);
            }
            content.setMinimumHeight(contentHeight);

            // AlertDialogLayout itself is wrap_content. On a short landscape window it may
            // constrain the custom panel below the requested content height after the first
            // measure pass. Clamp to the smallest measured ancestor so the weighted city list,
            // rather than the pinned Cancel/Save row, absorbs that final bit of compression.
            content.post(() -> {
                int measuredLimit = contentHeight;
                View ancestor = content;
                while (ancestor.getParent() instanceof View) {
                    ancestor = (View) ancestor.getParent();
                    if (ancestor == window.getDecorView()) break;
                    if (ancestor.getHeight() > 0) {
                        measuredLimit = Math.min(measuredLimit, ancestor.getHeight());
                    }
                }
                if (measuredLimit >= content.getHeight()) return;
                ViewGroup.LayoutParams fittedParams = content.getLayoutParams();
                if (fittedParams == null) return;
                content.setMinimumHeight(0);
                fittedParams.height = measuredLimit;
                content.setLayoutParams(fittedParams);
            });
        });
        dialog.show();
    }

    private View worldClockRow(WorldClockEntry entry, boolean selected, Runnable primary,
            Runnable up, Runnable down) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardElevation(0f);
        card.setUseCompatPadding(false);
        card.setRadius(dp(20));
        card.setCardBackgroundColor(selected
                ? MaterialColors.layer(surfaceContainerColor(), primaryColor(), 0.16f)
                : surfaceContainerColor());

        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(16), dp(12), dp(20), dp(10));

        LinearLayout information = new LinearLayout(this);
        information.setOrientation(LinearLayout.HORIZONTAL);
        information.setGravity(Gravity.CENTER_VERTICAL);
        TextView flag = label(entry.getFlagEmoji(), 18, true);
        flag.setGravity(Gravity.CENTER);
        information.addView(flag, new LinearLayout.LayoutParams(dp(38), dp(56)));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = label(entry.getCity(), 15, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView detail = label(entry.getCountry() + "\n" + entry.getZoneId(), 12, false);
        detail.setTextColor(onSurfaceVariantColor());
        detail.setMaxLines(2);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(name, wrapParams());
        labels.addView(detail, wrapParams());
        information.addView(labels, new LinearLayout.LayoutParams(0, dp(56), 1f));

        TextView time = label(ClockTimeText.align(currentWorldTime(entry)), 15, true);
        time.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        time.setSingleLine(true);
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(dp(76), dp(56));
        timeParams.setMarginStart(dp(8));
        information.addView(time, timeParams);
        item.addView(information, wrapParams());

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        if (selected) {
            addSmallButton(controls, R.drawable.ultimate_ic_move_up,
                    R.string.ultimate_world_clock_move_up, up, up == null);
            addSmallButton(controls, R.drawable.ultimate_ic_move_down,
                    R.string.ultimate_world_clock_move_down, down, down == null);
            addSmallButton(controls, R.drawable.ultimate_ic_delete,
                    R.string.ultimate_world_clock_remove, primary, false);
        } else {
            addSmallButton(controls, R.drawable.ultimate_ic_add,
                    R.string.ultimate_world_clock_add, primary, primary == null);
        }
        item.addView(controls, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), dp(2)));
        card.addView(item, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private void addSmallButton(LinearLayout parent, int iconRes, int descriptionRes,
            Runnable action, boolean disabled) {
        MaterialButton button = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialIconButtonStyle);
        button.setText(null);
        button.setIconResource(iconRes);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(0);
        button.setIconSize(dp(24));
        button.setIconTint(ColorStateList.valueOf(onSurfaceVariantColor()));
        button.setContentDescription(getString(descriptionRes));
        button.setTooltipText(getString(descriptionRes));
        button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        button.setStrokeColor(ColorStateList.valueOf(Color.TRANSPARENT));
        button.setStrokeWidth(0);
        button.setCornerRadius(dp(24));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(dp(48));
        button.setMinHeight(dp(48));
        button.setPadding(0, 0, 0, 0);
        button.setElevation(0f);
        button.setEnabled(!disabled);
        button.setAlpha(disabled ? 0.38f : 1f);
        button.setOnClickListener(view -> { if (action != null) action.run(); });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(48), dp(48));
        if (parent.getChildCount() > 0) params.setMarginStart(dp(4));
        parent.addView(button, params);
    }

    private MaterialButton worldClockIconButton(int iconRes, int descriptionRes) {
        MaterialButton button = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialIconButtonStyle);
        button.setText(null);
        button.setIconResource(iconRes);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(0);
        button.setIconSize(dp(24));
        button.setIconTint(ColorStateList.valueOf(onSurfaceVariantColor()));
        button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        button.setStrokeWidth(0);
        button.setCornerRadius(dp(24));
        button.setContentDescription(getString(descriptionRes));
        button.setTooltipText(getString(descriptionRes));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(dp(48));
        button.setMinHeight(dp(48));
        button.setPadding(0, 0, 0, 0);
        button.setElevation(0f);
        return button;
    }

    private View addScaleDialogRow(LinearLayout body, int titleRes, float current,
            float minimum, float maximum, FloatChange change, String source) {
        return addActionRow(body, titleRes,
                getString(R.string.ultimate_dp_value, Math.round(current)),
                R.drawable.ultimate_ic_chevron_right,
                () -> showDpScaleDialog(titleRes, current, minimum, maximum, change, source));
    }

    private void showDpScaleDialog(int titleRes, float current, float minimum, float maximum,
            FloatChange change, String source) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(8), dp(24), 0);
        TextView value = label(getString(R.string.ultimate_dp_value, Math.round(current)), 16, true);
        Slider slider = new Slider(this);
        int min = Math.round(minimum);
        int max = Math.round(maximum);
        slider.setValueFrom(min);
        slider.setValueTo(max);
        slider.setStepSize(1f);
        slider.setValue(Math.max(min, Math.min(max, Math.round(current))));
        slider.setContentDescription(getString(titleRes));
        slider.addOnChangeListener((control, selected, fromUser) ->
                value.setText(getString(R.string.ultimate_dp_value, Math.round(selected))));
        content.addView(value, wrapParams());
        content.addView(slider, topMargin(wrapParams(), dp(8)));
        new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this).setTitle(titleRes).setView(content)
                .setNegativeButton(R.string.ultimate_cancel, null)
                .setPositiveButton(R.string.ultimate_apply, (dialog, which) -> {
                    change.apply(slider.getValue());
                    markChanged(source);
                }).show();
    }

    private String currentWorldTime(WorldClockEntry entry) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone(entry.getZoneId()));
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        if (!repository.isUse24Hour()) {
            hour %= 12;
            if (hour == 0) hour = 12;
        }
        String value = String.format(Locale.US, "%02d:%02d", hour,
                calendar.get(Calendar.MINUTE));
        return value;
    }

    /**
     * Font family and weight for one theme. Every clock style and calendar theme gets its own
     * pair, keyed by {@code scopeId}, so a face chosen for the poster does not follow the user
     * into the analog dial.
     */
    private void addTypographySettings(LinearLayout body, String scopeId, Page pageToRefresh) {
        addSectionLabel(body, R.string.ultimate_typography_section, 22);
        addFontChoice(body, scopeId, pageToRefresh, false);
        addWeightSlider(body, scopeId, pageToRefresh, false);
        if (com.clockmods.background.ScriptFontPreferences.hasSeparateScript(repository.getClockLanguage())) {
            addFontChoice(body, scopeId, pageToRefresh, true);
            addWeightSlider(body, scopeId, pageToRefresh, true);
        }
        // Every clock style sizes its own time, date, and supporting text. Pro Classic is the one
        // exception: its three controls live in its own appearance sections below, because that
        // face predates the per-style keys and the legacy view reads the global ones.
        if (!UltimateClockStyles.STYLE_PRO_CLASSIC.equals(scopeId)) {
            addScaleSlider(body, R.string.ultimate_time_size,
                    repository.getTimeFontScaleSetting(scopeId), ClockPreferences.MIN_FONT_SCALE,
                    ClockPreferences.MAX_FONT_SCALE,
                    value -> repository.setTimeFontScale(scopeId, value),
                    "time_font_scale:" + scopeId, pageToRefresh);
            addScaleSlider(body, R.string.ultimate_date_size,
                    repository.getDateFontScaleSetting(scopeId), ClockPreferences.MIN_FONT_SCALE,
                    ClockPreferences.MAX_DATE_FONT_SCALE,
                    value -> repository.setDateFontScale(scopeId, value),
                    "date_font_scale:" + scopeId, pageToRefresh);
            addScaleSlider(body, R.string.ultimate_supporting_text_size,
                    repository.getSupportingFontScaleSetting(scopeId),
                    ClockPreferences.MIN_SUPPORTING_FONT_SCALE,
                    ClockPreferences.MAX_SUPPORTING_FONT_SCALE,
                    value -> repository.setSupportingFontScale(scopeId, value),
                    "supporting_font_scale:" + scopeId, pageToRefresh);
        }
    }

    /**
     * Discrete Material slider over the weights the chosen family actually ships. The stops are
     * per-family, so Roboto shows nine and Google Sans three; a slider offering nine positions for
     * a three-weight font would be six positions that quietly do nothing.
     */
    private void addFontChoice(LinearLayout body, String scopeId, Page page, boolean script) {
        String language = repository.getClockLanguage();
        java.util.List<FontCatalog.FontOption> options = com.clockmods.background.ScriptFontPreferences.options(script ? language : "en");
        String selected = script ? repository.getScriptFontFamily(scopeId) : repository.getFontFamily(scopeId);
        String[] names = new String[options.size()]; int selectedIndex = 0;
        for (int i = 0; i < options.size(); i++) {
            names[i] = FontCatalog.displayName(this, options.get(i).id);
            if (options.get(i).id.equals(selected)) selectedIndex = i;
        }
        int title = !script ? R.string.font_western : language.equals("ja") ? R.string.font_script_japanese
                : language.equals("ko") ? R.string.font_script_korean : R.string.font_script_chinese;
        final int initial = selectedIndex;
        addActionRow(body, title, names[initial], R.drawable.ultimate_ic_chevron_right,
                () -> showSingleChoiceDialog(title, names, initial, index -> {
                    FontCatalog.FontOption chosen = options.get(index);
                    if (script) {
                        repository.setScriptFontFamily(scopeId, chosen.id);
                        repository.setScriptFontWeight(scopeId, chosen.nearestWeight(repository.getScriptFontWeight(scopeId)));
                    } else {
                        repository.setFontFamily(scopeId, chosen.id);
                        repository.setFontWeight(scopeId, chosen.nearestWeight(repository.getFontWeight(scopeId)));
                    }
                }, "font_family", true));
    }

    private void addWeightSlider(LinearLayout body, String scopeId, Page pageToRefresh, boolean script) {
        FontCatalog.FontOption option =
                FontCatalog.optionForLanguage((script ? repository.getScriptFontFamily(scopeId) : repository.getFontFamily(scopeId)), script ? repository.getClockLanguage() : "en");
        int[] weights = option.availableWeights();
        int selectedIndex = option.indexOfNearestWeight((script ? repository.getScriptFontWeight(scopeId) : repository.getFontWeight(scopeId)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(8), 0, dp(4));
        TextView title = label(R.string.ultimate_font_weight, 16, false);
        row.addView(title, wrapParams());
        TextView value = label(weightLabel(weights[selectedIndex]), 13, false);
        value.setTextColor(onSurfaceVariantColor());
        row.addView(value, topMargin(wrapParams(), dp(2)));

        Slider slider = new Slider(this);
        slider.setValueFrom(0f);
        // A Slider needs a range, and a single-weight family would give it valueFrom == valueTo.
        // None ship that way today, but the guard keeps a future one-weight font from crashing.
        slider.setValueTo(Math.max(1, weights.length - 1));
        slider.setStepSize(1f);
        slider.setValue(Math.min(selectedIndex, Math.max(1, weights.length - 1)));
        slider.setTickVisible(weights.length <= 9);
        slider.setEnabled(weights.length > 1);
        slider.setContentDescription(getString(R.string.ultimate_font_weight));
        slider.setLabelFormatter(position -> weightLabel(
                option.weightAt(Math.round(position))));
        slider.addOnChangeListener((control, position, fromUser) ->
                value.setText(weightLabel(option.weightAt(Math.round(position)))));
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override public void onStartTrackingTouch(Slider control) { }

            // Committed on release rather than on every change: dragging across nine stops would
            // otherwise write nine times and re-render the preview for each. showPage() rebuilds
            // this whole body, so it must run after the release — rebuilding mid-release detaches
            // the slider while its own finish animation still references it, and the next measure
            // touches a stale child (ViewGroup.resolvePadding on a null view).
            @Override public void onStopTrackingTouch(Slider control) {
                row.post(() -> {
                    if (script) repository.setScriptFontWeight(scopeId, option.weightAt(Math.round(control.getValue())));
                    else repository.setFontWeight(scopeId, option.weightAt(Math.round(control.getValue())));
                    markChanged("font_weight");
                    showPage(pageToRefresh);
                });
            }
        });
        row.addView(slider, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), dp(4)));
        body.addView(row, wrapParams());
    }

    /** "Regular", "SemiBold" … for a numeric weight. Names are the CSS/OpenType convention. */
    private String weightLabel(int weight) {
        switch (weight) {
            case 100: return "Thin";
            case 200: return "ExtraLight";
            case 300: return "Light";
            case 400: return "Regular";
            case 500: return "Medium";
            case 600: return "SemiBold";
            case 700: return "Bold";
            case 800: return "ExtraBold";
            case 900: return "Black";
            default: return String.valueOf(weight);
        }
    }

    private void addProClassicTimeAppearanceSettings(LinearLayout body) {
        addSectionLabel(body, R.string.ultimate_time_appearance_section, 22);
        addScaleSlider(body, R.string.ultimate_time_size,
                repository.getTimeFontScaleSetting(), ClockPreferences.MIN_FONT_SCALE,
                ClockPreferences.MAX_FONT_SCALE, repository::setTimeFontScale,
                "time_font_scale", Page.STYLE);
        addActionRow(body, R.string.ultimate_time_color,
                colorSummary(repository.getTimeColor()), R.drawable.ultimate_ic_chevron_right,
                () -> showColorDialog(R.string.ultimate_time_color,
                        R.string.ultimate_time_color_picker, repository.getTimeColor(),
                        repository::setTimeColor, "time_color"));
        addSwitch(body, R.string.ultimate_blink_colon,
                R.string.ultimate_blink_colon_summary, repository.isBlinkColon(), value -> {
                    repository.setBlinkColon(value);
                    markChanged("blink_colon");
                });
        addDigitTransitionControls(body, UltimateClockStyles.STYLE_PRO_CLASSIC);
        MaterialSwitch smallSeconds = addSwitch(body, R.string.ultimate_small_seconds,
                R.string.ultimate_small_seconds_summary, repository.isSmallSeconds(), value -> {
                    repository.setSmallSeconds(value);
                    markChanged("small_seconds");
                });
        setSwitchPreferenceEnabled(smallSeconds, repository.isShowSeconds());
        addSwitch(body, R.string.ultimate_portrait_stacked,
                R.string.ultimate_portrait_stacked_summary, repository.isPortraitStacked(), value -> {
                    repository.setPortraitStacked(value);
                    markChanged("portrait_stacked");
                });
    }

    /** One name table for every transition chooser, so the two rows cannot drift apart. */
    private String[] transitionNames() {
        return new String[] {
                getString(R.string.ultimate_transition_fade),
                getString(R.string.ultimate_transition_slide_up),
                getString(R.string.ultimate_transition_slide_down),
                getString(R.string.ultimate_transition_scale),
                getString(R.string.ultimate_transition_flip),
                getString(R.string.ultimate_transition_slide_right),
                getString(R.string.ultimate_transition_scan)
        };
    }

    private void addDigitTransitionControls(LinearLayout body, String styleId) {
        boolean proClassic = UltimateClockStyles.STYLE_PRO_CLASSIC.equals(styleId);
        boolean enabled = proClassic ? repository.isAnimateTimeChanges()
                : ultimatePreferences.isDigitAnimationEnabled(styleId);
        String transition = proClassic ? repository.getTimeTransition()
                : ultimatePreferences.getDigitTransition(styleId);
        final View[] transitionRow = new View[1];
        addSwitch(body, R.string.ultimate_animate_time_changes,
                R.string.ultimate_animate_time_changes_summary, enabled, value -> {
                    if (proClassic) repository.setAnimateTimeChanges(value);
                    else ultimatePreferences.setDigitAnimationEnabled(styleId, value);
                    markChanged("animate_time_changes");
                    if (transitionRow[0] != null) setViewTreeEnabled(transitionRow[0], value);
                });
        String[] transitionNames = transitionNames();
        transitionRow[0] = addActionRow(body, R.string.ultimate_time_transition,
                transitionNames[transitionIndex(transition)],
                R.drawable.ultimate_ic_chevron_right, () -> showSingleChoiceDialog(
                        R.string.ultimate_time_transition, transitionNames,
                        transitionIndex(proClassic ? repository.getTimeTransition()
                                : ultimatePreferences.getDigitTransition(styleId)), value -> {
                            if (proClassic) repository.setTimeTransition(transitionForIndex(value));
                            else ultimatePreferences.setDigitTransition(styleId,
                                    transitionForIndex(value));
                        },
                        "time_transition", true));
        setViewTreeEnabled(transitionRow[0], enabled);
    }

    private void addProClassicDateAppearanceSettings(LinearLayout body) {
        addSectionLabel(body, R.string.ultimate_date_appearance_section, 22);
        addScaleSlider(body, R.string.ultimate_date_size,
                repository.getDateFontScaleSetting(), ClockPreferences.MIN_FONT_SCALE,
                ClockPreferences.MAX_DATE_FONT_SCALE, repository::setDateFontScale,
                "date_font_scale", Page.STYLE);
        addActionRow(body, R.string.ultimate_date_color,
                colorSummary(repository.getDateColor()), R.drawable.ultimate_ic_chevron_right,
                () -> showColorDialog(R.string.ultimate_date_color,
                        R.string.ultimate_date_color_picker, repository.getDateColor(),
                        repository::setDateColor, "date_color"));
        MaterialSwitch dualLine = addSwitch(body, R.string.ultimate_date_lunar_dual_line,
                R.string.ultimate_date_lunar_dual_line_summary,
                repository.isDateLunarDualLine(), value -> {
                    repository.setDateLunarDualLine(value);
                    markChanged("date_lunar_dual_line");
                });
        setSwitchPreferenceEnabled(dualLine, repository.isShowLunar());
    }

    private void addProClassicWeatherAppearanceSettings(LinearLayout body) {
        addSectionLabel(body, R.string.ultimate_weather_appearance_section, 22);
        MaterialSwitch detailed = addSwitch(body, R.string.ultimate_weather_detailed,
                R.string.ultimate_weather_detailed_summary, repository.isWeatherDetailed(),
                value -> {
                    repository.setWeatherDetailed(value);
                    markChanged("weather_detailed");
                });
        setSwitchPreferenceEnabled(detailed, repository.isWeatherEnabled());
        // The weather summary and the detail carousel are the supporting rows here, so they get
        // the supporting size; the date and lunar rows keep the date one.
        addScaleSlider(body, R.string.ultimate_supporting_text_size,
                repository.getSupportingFontScaleSetting(), ClockPreferences.MIN_SUPPORTING_FONT_SCALE,
                ClockPreferences.MAX_SUPPORTING_FONT_SCALE, repository::setSupportingFontScale,
                "supporting_font_scale", Page.STYLE);
        String weatherTransition = repository.getWeatherTransition();
        String[] names = transitionNames();
        addActionRow(body, R.string.ultimate_weather_transition,
                names[transitionIndex(weatherTransition)],
                R.drawable.ultimate_ic_chevron_right, () -> showSingleChoiceDialog(
                        R.string.ultimate_weather_transition, names,
                        transitionIndex(repository.getWeatherTransition()), value ->
                                repository.setWeatherTransition(transitionForIndex(value)),
                        "weather_transition", true));
    }

    /** Detailed weather and its carousel transition for the Ultimate faces, tuned per style. */
    private void addUltimateWeatherAppearanceSettings(LinearLayout body, String styleId) {
        addSectionLabel(body, R.string.ultimate_weather_appearance_section, 22);
        MaterialSwitch detailed = addSwitch(body, R.string.ultimate_weather_detailed,
                R.string.ultimate_weather_detailed_summary, repository.isWeatherDetailed(),
                value -> {
                    repository.setWeatherDetailed(value);
                    markChanged("weather_detailed");
                });
        setSwitchPreferenceEnabled(detailed, repository.isWeatherEnabled());
        String[] names = transitionNames();
        addActionRow(body, R.string.ultimate_weather_transition,
                names[transitionIndex(ultimatePreferences.getWeatherTransition(styleId))],
                R.drawable.ultimate_ic_chevron_right, () -> showSingleChoiceDialog(
                        R.string.ultimate_weather_transition, names,
                        transitionIndex(ultimatePreferences.getWeatherTransition(styleId)),
                        value -> ultimatePreferences.setWeatherTransition(styleId,
                                transitionForIndex(value)),
                        "weather_transition", true));
    }

    private View backgroundPage() {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.ultimate_background_source_section);
        String backgroundMode = ultimatePreferences.getBackgroundMode();
        if (UltimateClockPreferences.BACKGROUND_MODE_IMAGE.equals(backgroundMode)
                && !repository.hasImage()) {
            backgroundMode = UltimateClockPreferences.BACKGROUND_MODE_THEME;
            ultimatePreferences.setBackgroundMode(backgroundMode);
        }
        if (UltimateClockPreferences.BACKGROUND_MODE_IMAGE.equals(backgroundMode)) {
            repository.useImage();
        } else {
            repository.useColor();
        }
        int backgroundPosition = UltimateClockPreferences.BACKGROUND_MODE_COLOR.equals(
                backgroundMode) ? 1 : UltimateClockPreferences.BACKGROUND_MODE_IMAGE.equals(
                backgroundMode) ? 2 : 0;
        addSegmented(body, new int[] {R.string.ultimate_background_theme,
                        R.string.ultimate_background_solid_color,
                        R.string.ultimate_background_image}, backgroundPosition, value -> {
                    if (value == 0) {
                        ultimatePreferences.setBackgroundMode(
                                UltimateClockPreferences.BACKGROUND_MODE_THEME);
                        repository.useColor();
                        markChanged("background_mode");
                    } else if (value == 1) {
                        ultimatePreferences.setBackgroundMode(
                                UltimateClockPreferences.BACKGROUND_MODE_COLOR);
                        repository.useColor();
                        markChanged("background_mode");
                    } else if (repository.hasImage()) {
                        ultimatePreferences.setBackgroundMode(
                                UltimateClockPreferences.BACKGROUND_MODE_IMAGE);
                        repository.useImage();
                        markChanged("background_mode");
                    } else {
                        showPage(Page.BACKGROUND);
                        launchImagePicker();
                    }
                });
        addActionRow(body, R.string.ultimate_background_color,
                colorSummary(repository.getCurrentColor()), R.drawable.ultimate_ic_chevron_right,
                () -> showColorDialog(R.string.ultimate_background_color,
                        R.string.ultimate_background_color_picker, repository.getCurrentColor(),
                        color -> {
                            repository.setCurrentColor(color);
                            ultimatePreferences.setBackgroundMode(
                                    UltimateClockPreferences.BACKGROUND_MODE_COLOR);
                        }, "background_color"));
        addActionRow(body, R.string.ultimate_background_import,
                repository.hasImage() ? R.string.ultimate_background_replace_summary
                        : R.string.ultimate_background_import_summary,
                R.drawable.ultimate_ic_chevron_right, this::launchImagePicker);

        addSectionLabel(body, R.string.ultimate_display_section);
        addSwitch(body, R.string.ultimate_avoid_display_cutout,
                R.string.ultimate_avoid_display_cutout_summary,
                repository.isAvoidDisplayCutout(), value -> {
                    repository.setAvoidDisplayCutout(value);
                    markChanged("avoid_display_cutout");
                });
        addSectionLabel(body, R.string.ultimate_dimming_section, 22);
        addSwitch(body, R.string.ultimate_dim_background,
                R.string.ultimate_dim_background_summary, repository.isDimBackground(), value -> {
                    repository.setDimBackground(value);
                    markChanged("dim_background");
                });
        View[] dimRows = new View[2];
        addSwitch(body, R.string.ultimate_schedule_dim_background,
                R.string.ultimate_schedule_dim_background_summary,
                repository.isScheduleDimBackground(), value -> {
                    repository.setScheduleDimBackground(value);
                    markChanged("schedule_dim_background");
                    for (View row : dimRows) setViewTreeEnabled(row, value);
                });
        View dimStart = addActionRow(body, R.string.ultimate_dim_start,
                formatMinutes(repository.getDimStartMinutes()),
                R.drawable.ultimate_ic_chevron_right, () -> showTimePicker(
                        R.string.ultimate_dim_start, repository.getDimStartMinutes(),
                        repository::setDimStartMinutes, "dim_start", Page.BACKGROUND));
        View dimEnd = addActionRow(body, R.string.ultimate_dim_end,
                formatMinutes(repository.getDimEndMinutes()),
                R.drawable.ultimate_ic_chevron_right, () -> showTimePicker(
                        R.string.ultimate_dim_end, repository.getDimEndMinutes(),
                        repository::setDimEndMinutes, "dim_end", Page.BACKGROUND));
        setViewTreeEnabled(dimStart, repository.isScheduleDimBackground());
        setViewTreeEnabled(dimEnd, repository.isScheduleDimBackground());
        dimRows[0] = dimStart;
        dimRows[1] = dimEnd;
        return scrollable(body);
    }

    private View timeDatePage() {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.ultimate_time_section);
        addSwitch(body, R.string.ultimate_use_24_hour,
                R.string.ultimate_use_24_hour_summary, repository.isUse24Hour(), value -> {
                    repository.setUse24Hour(value);
                    markChanged("use_24_hour");
                });
        addSwitch(body, R.string.ultimate_show_seconds,
                R.string.ultimate_show_seconds_summary, repository.isShowSeconds(), value -> {
                    repository.setShowSeconds(value);
                    markChanged("show_seconds");
                });

        addSectionLabel(body, R.string.ultimate_time_sync_section, 22);
        final View[] syncRowRef = new View[1];
        addSwitch(body, R.string.ultimate_network_time,
                R.string.ultimate_network_time_summary, repository.isUseNetworkTime(), value -> {
                    repository.setUseNetworkTime(value);
                    markChanged("network_time");
                    // Update the row in place: rebuilding the page here replaced every view while
                    // the switch was still animating, which read as a flash.
                    if (syncRowRef[0] != null) setViewTreeEnabled(syncRowRef[0], value);
                });
        int[] syncMinutes = {30, 60, 360, 1440};
        String[] syncNames = {
                getString(R.string.ultimate_sync_30_minutes),
                getString(R.string.ultimate_sync_1_hour),
                getString(R.string.ultimate_sync_6_hours),
                getString(R.string.ultimate_sync_1_day)
        };
        int syncIndex = indexOfValue(syncMinutes, repository.getSyncIntervalMinutes());
        View syncRow = addActionRow(body, R.string.ultimate_sync_interval,
                syncNames[syncIndex], R.drawable.ultimate_ic_chevron_right,
                () -> showSingleChoiceDialog(R.string.ultimate_sync_interval, syncNames,
                        indexOfValue(syncMinutes, repository.getSyncIntervalMinutes()), value ->
                                repository.setSyncIntervalMinutes(syncMinutes[value]),
                        "sync_interval", true));
        syncRowRef[0] = syncRow;
        setViewTreeEnabled(syncRow, repository.isUseNetworkTime());
        String[] regionNames = getResources().getStringArray(R.array.region_names);
        int regionIndex = RegionTimeZones.indexOfZoneId(repository.getTimeZoneId());
        addActionRow(body, R.string.ultimate_time_zone, regionNames[regionIndex],
                R.drawable.ultimate_ic_chevron_right, () -> showSingleChoiceDialog(
                        R.string.ultimate_time_zone, regionNames,
                        RegionTimeZones.indexOfZoneId(repository.getTimeZoneId()), value ->
                                repository.setTimeZoneId(RegionTimeZones.ZONE_IDS[value]),
                        "time_zone", true));

        addSectionLabel(body, R.string.ultimate_date_section, 22);
        addSwitch(body, R.string.ultimate_show_lunar,
                R.string.ultimate_show_lunar_summary, repository.isShowLunar(), value -> {
                    repository.setShowLunar(value);
                    markChanged("show_lunar");
                });
        addActionRow(body, R.string.ultimate_date_format, currentDatePattern(),
                R.drawable.ultimate_ic_chevron_right, this::showDatePatternEditor);
        return scrollable(body);
    }

    private View weatherPage() {
        LinearLayout body = pageBody(0);
        final View[] weatherControlsRef = new View[1];
        final View[] locationRowRef = new View[1];
        final boolean[] manualLocationRef = new boolean[1];
        showMainSwitch(R.string.ultimate_weather_enabled,
                repository.isWeatherEnabled(), value -> {
                    repository.setWeatherEnabled(value);
                    markChanged("weather_enabled");
                    updateWeatherControlsEnabled(weatherControlsRef[0], locationRowRef[0],
                            manualLocationRef[0], value);
                });

        addSectionLabel(body, R.string.ultimate_custom_message_section, 10);
        String message = repository.getCustomMessage();
        addActionRow(body, R.string.ultimate_custom_message,
                message.length() == 0 ? getString(R.string.ultimate_custom_message_empty) : message,
                R.drawable.ultimate_ic_chevron_right, this::showCustomMessageEditor);

        LinearLayout weatherControls = new LinearLayout(this);
        weatherControls.setOrientation(LinearLayout.VERTICAL);
        addSectionLabel(weatherControls, R.string.ultimate_weather_location_section, 22);
        boolean manualLocation = ClockPreferences.WEATHER_LOCATION_MANUAL.equals(
                repository.getWeatherLocationMode());
        manualLocationRef[0] = manualLocation;
        addSegmented(weatherControls, new int[] {R.string.ultimate_weather_location_auto,
                        R.string.ultimate_weather_location_manual}, manualLocation ? 1 : 0, value -> {
                    boolean manual = value == 1;
                    repository.setWeatherLocationMode(manual
                            ? ClockPreferences.WEATHER_LOCATION_MANUAL
                            : ClockPreferences.WEATHER_LOCATION_AUTOMATIC);
                    manualLocationRef[0] = manual;
                    markChanged("weather_location_mode");
                    updateWeatherControlsEnabled(weatherControlsRef[0], locationRowRef[0],
                            manual, repository.isWeatherEnabled());
                });
        View locationRow = addActionRow(weatherControls,
                R.string.ultimate_weather_choose_location, weatherLocationSummary(),
                R.drawable.ultimate_ic_chevron_right, () -> WeatherLocationChooser.show(this,
                        repository.getWeatherProvince(), repository.getWeatherCity(),
                        repository.getWeatherDistrict(), new WeatherLocationChooser.Listener() {
                            @Override
                            public void onLocationSelected(
                                    WeatherLocationCatalog.LocationEntry location) {
                                repository.setManualWeatherLocation(location.locationId,
                                        location.province, location.city, location.district,
                                        location.latitude, location.longitude);
                                repository.setWeatherLocationMode(
                                        ClockPreferences.WEATHER_LOCATION_MANUAL);
                                markChanged("weather_location");
                                showPage(Page.WEATHER);
                            }
                        }));

        addSectionLabel(weatherControls, R.string.ultimate_weather_temperature_section, 22);
        int temperatureUnitIndex = ClockPreferences.WEATHER_UNIT_FAHRENHEIT.equals(
                repository.getWeatherTemperatureUnit()) ? 1 : 0;
        addSegmented(weatherControls, new int[] {
                        R.string.ultimate_weather_celsius,
                        R.string.ultimate_weather_fahrenheit}, temperatureUnitIndex, value -> {
                    repository.setWeatherTemperatureUnit(value == 1
                            ? ClockPreferences.WEATHER_UNIT_FAHRENHEIT
                            : ClockPreferences.WEATHER_UNIT_CELSIUS);
                    markChanged("weather_temperature_unit");
                });

        addSectionLabel(weatherControls, R.string.ultimate_weather_refresh_section, 22);
        int[] weatherMinutes = {10, 30, 60, 180, 360, 720};
        String[] weatherIntervals = {
                getString(R.string.ultimate_weather_10_minutes),
                getString(R.string.ultimate_weather_30_minutes),
                getString(R.string.ultimate_weather_1_hour),
                getString(R.string.ultimate_weather_3_hours),
                getString(R.string.ultimate_weather_6_hours),
                getString(R.string.ultimate_weather_12_hours)
        };
        int intervalIndex = indexOfValue(weatherMinutes, repository.getWeatherIntervalMinutes());
        addActionRow(weatherControls, R.string.ultimate_weather_refresh_interval,
                weatherIntervals[intervalIndex], R.drawable.ultimate_ic_chevron_right,
                () -> showSingleChoiceDialog(R.string.ultimate_weather_refresh_interval,
                        weatherIntervals,
                        indexOfValue(weatherMinutes, repository.getWeatherIntervalMinutes()),
                        value -> repository.setWeatherIntervalMinutes(weatherMinutes[value]),
                        "weather_interval", true));

        addSectionLabel(weatherControls, R.string.ultimate_weather_icon_section, 22);
        addSwitch(weatherControls, R.string.ultimate_weather_icon_fill,
                R.string.ultimate_weather_icon_fill_summary, repository.isWeatherIconFill(),
                value -> {
                    repository.setWeatherIconFill(value);
                    markChanged("weather_icon_fill");
                });
        addSwitch(weatherControls, R.string.ultimate_weather_dynamic_color,
                R.string.ultimate_weather_dynamic_color_summary,
                repository.isWeatherIconDynamicColor(), value -> {
                    repository.setWeatherIconDynamicColor(value);
                    markChanged("weather_icon_dynamic_color");
                });
        body.addView(weatherControls, wrapParams());

        weatherControlsRef[0] = weatherControls;
        locationRowRef[0] = locationRow;
        updateWeatherControlsEnabled(weatherControls, locationRow, manualLocation,
                repository.isWeatherEnabled());
        View attribution = getLayoutInflater().inflate(R.layout.weather_attribution, body, false);
        attribution.setOnClickListener(view -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.qweather.com")));
            } catch (android.content.ActivityNotFoundException ignored) {
                // Dedicated clock devices may not have a browser.
            }
        });
        body.addView(attribution);
        return scrollable(body);
    }

    /** The month themes, in the appearance block next to the clock styles. */
    private View calendarStylePage() {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.ultimate_calendar_style_section);
        String selectedId = addCalendarThemes(body);
        if (addThemeDefaults(body,true,selectedId)) return scrollable(body);
        String scopeId = ClockPreferences.calendarScope(selectedId);
        addStatusSettings(body, scopeId, Page.CALENDAR_STYLE);
        addTypographySettings(body, scopeId, Page.CALENDAR_STYLE);
        return scrollable(body);
    }



    /** What the calendar does, not how it looks; the themes moved to {@link #calendarStylePage()}. */
    private View calendarPage() {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.ultimate_calendar_week_section);
        int weekStart = repository.getCalendarWeekStart()
                == ClockPreferences.CALENDAR_WEEK_START_MONDAY ? 1 : 0;
        addSegmented(body, new int[] {R.string.ultimate_calendar_sunday,
                        R.string.ultimate_calendar_monday}, weekStart, value -> {
                    repository.setCalendarWeekStart(value == 1
                            ? ClockPreferences.CALENDAR_WEEK_START_MONDAY
                            : ClockPreferences.CALENDAR_WEEK_START_SUNDAY);
                    markChanged("calendar_week_start");
                });
        addSwitch(body, R.string.ultimate_calendar_highlight_weekends,
                R.string.ultimate_calendar_highlight_weekends_summary,
                repository.isCalendarHighlightWeekends(), value -> {
                    repository.setCalendarHighlightWeekends(value);
                    markChanged("calendar_highlight_weekends");
                });
        return scrollable(body);
    }

    /**
     * Installed calendar themes in installation order, followed by the store entry.
     *
     * @return the id of the currently selected calendar theme.
     */
    private String addCalendarThemes(LinearLayout body) {
        com.clockmods.background.ThemeLibrary library = themeLibrary(true);
        String selectedId = library.selected();
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout gallery = new LinearLayout(this);
        gallery.setPadding(0, dp(4), dp(20), dp(8));
        for (String id : library.installed()) {
            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(dp(8));
            card.setCardElevation(0f);
            card.setTag(id);
            card.setContentDescription(getString(R.string.ultimate_style_choose, themeName(true, id)));
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(10), dp(10), dp(10), dp(10));
            content.addView(themePreview(true, id), new LinearLayout.LayoutParams(-1, dp(88)));
            TextView name = label(themeName(true, id), 15, true);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            content.addView(name, topMargin(wrapParams(), dp(6)));
            StoreThemes.Variant variant = StoreThemes.find(id);
            TextView summary = label(variant == null ? getString(UltimateCalendarStyles.resolve(id)
                    .getMetadata().getSummaryRes()) : variant.author + " · v" + variant.version, 12, false);
            summary.setMaxLines(1);
            summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
            content.addView(summary);
            card.addView(content);
            card.setOnClickListener(v -> { library.select(id); themeLibraryChanged(true); });
            attachThemeDelete(card, true, id);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(190), dp(172));
            params.setMarginEnd(dp(10));
            gallery.addView(card, params);
            calendarThemeCards.add(card);
        }
        gallery.addView(themeStoreEntry(true, dp(190), dp(172)));
        scroll.addView(gallery);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, dp(188)));
        body.addView(label(R.string.theme_library_hint, 12, false), topMargin(wrapParams(), dp(16)));
        updateCalendarThemeCards(selectedId);
        return selectedId;
    }

    private void updateCalendarThemeCards(String selectedId) {
        for (int i = 0; i < calendarThemeCards.size(); i++) {
            MaterialCardView card = calendarThemeCards.get(i);
            boolean selected = String.valueOf(card.getTag()).equals(selectedId);
            card.setStrokeWidth(dp(selected ? 2 : 1));
            card.setStrokeColor(selected ? primaryColor() : withAlpha(onSurfaceVariantColor(), 0.55f));
            card.setCardBackgroundColor(surfaceContainerColor());
            card.setStateDescription(selected ? getString(R.string.ultimate_style_selected,
                    themeName(true, selectedId)) : null);
        }
    }

    private View chimePage() {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.alarm_settings);
        String[] alarmKeys = {com.clockmods.pro.alarm.AlarmPreferences.SWIPE, com.clockmods.pro.alarm.AlarmPreferences.RANDOM, com.clockmods.pro.alarm.AlarmPreferences.VOLUME, com.clockmods.pro.alarm.AlarmPreferences.POWER};
        int[] alarmTitles = {R.string.alarm_swipe_controls, R.string.alarm_random_buttons, R.string.alarm_volume_snooze, R.string.alarm_power_snooze};
        int[] alarmSummaries = {R.string.alarm_swipe_controls_summary, R.string.alarm_random_buttons_summary, R.string.alarm_volume_snooze_summary, R.string.alarm_power_snooze_summary};
        for (int i = 0; i < alarmKeys.length; i++) {
            String key = alarmKeys[i];
            addSwitch(body, alarmTitles[i], alarmSummaries[i], com.clockmods.pro.alarm.AlarmPreferences.enabled(this, key), value ->
                    com.clockmods.pro.alarm.AlarmPreferences.settings(this).edit().putBoolean(key, value).apply());
        }
        LinearLayout rampGroup = new LinearLayout(this);
        rampGroup.setOrientation(LinearLayout.VERTICAL);
        rampGroup.setPaddingRelative(dp(4), 0, dp(4), dp(8));
        TextView rampLabel = label("", 14, false);
        rampLabel.setTextColor(onSurfaceVariantColor());
        RangeSlider rampSlider = new RangeSlider(this);
        rampSlider.setValueFrom(0f);
        rampSlider.setValueTo(100f);
        rampSlider.setStepSize(5f);
        int rampMin = com.clockmods.pro.alarm.AlarmPreferences.volumeRampMin(this);
        int rampMax = com.clockmods.pro.alarm.AlarmPreferences.volumeRampMax(this);
        rampSlider.setValues((float) rampMin, (float) rampMax);
        rampLabel.setText(getString(R.string.alarm_volume_ramp_range, rampMin, rampMax));
        rampSlider.setContentDescription(getString(R.string.alarm_volume_ramp));
        rampSlider.addOnChangeListener((slider, value, fromUser) -> {
            java.util.List<Float> values = slider.getValues();
            int low = Math.round(values.get(0));
            int high = Math.round(values.get(1));
            com.clockmods.pro.alarm.AlarmPreferences.setVolumeRampRange(this, low, high);
            rampLabel.setText(getString(R.string.alarm_volume_ramp_range, low, high));
        });
        holdScrollWhileTouching(rampSlider);
        rampGroup.addView(rampLabel);
        rampGroup.addView(rampSlider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        MaterialSwitch rampSwitch = addSwitch(body, R.string.alarm_volume_ramp,
                R.string.alarm_volume_ramp_summary,
                com.clockmods.pro.alarm.AlarmPreferences.enabled(this,
                        com.clockmods.pro.alarm.AlarmPreferences.VOLUME_RAMP), value -> {
                    com.clockmods.pro.alarm.AlarmPreferences.settings(this).edit()
                            .putBoolean(com.clockmods.pro.alarm.AlarmPreferences.VOLUME_RAMP, value)
                            .apply();
                    setViewTreeEnabled(rampGroup, value);
                });
        body.addView(rampGroup, wrapParams());
        setViewTreeEnabled(rampGroup, rampSwitch.isChecked());
        body.addView(label(R.string.alarm_access_summary, 14, false));
        int[] accessTitles = {R.string.alarm_access_exact, R.string.alarm_access_fullscreen, R.string.alarm_access_notifications, R.string.alarm_access_app};
        for (int i = 0; i < accessTitles.length; i++) {
            final int kind = i;
            addActionRow(body, accessTitles[i], "", R.drawable.ultimate_ic_chevron_right, () -> com.clockmods.pro.alarm.AlarmAccess.settings(this, kind));
        }
        int manufacturerHelp = com.clockmods.pro.alarm.AlarmAccess.manufacturerHelp();
        if (manufacturerHelp != 0) body.addView(label(manufacturerHelp, 14, false));
        addSectionLabel(body, R.string.ultimate_chime_cues_section);
        final View[] animationRowRef = new View[1];
        Runnable syncChimeRows = () -> {
            if (animationRowRef[0] == null) return;
            setViewTreeEnabled(animationRowRef[0], repository.isHourlyChimeEnabled()
                    || repository.isHalfHourChimeEnabled());
        };
        addSwitch(body, R.string.ultimate_hourly_chime,
                R.string.ultimate_hourly_chime_summary, repository.isHourlyChimeEnabled(), value -> {
                    repository.setHourlyChimeEnabled(value);
                    markChanged("hourly_chime");
                    syncChimeRows.run();
                });
        addSwitch(body, R.string.ultimate_half_hour_chime,
                R.string.ultimate_half_hour_chime_summary,
                repository.isHalfHourChimeEnabled(), value -> {
                    repository.setHalfHourChimeEnabled(value);
                    markChanged("half_hour_chime");
                    syncChimeRows.run();
                });

        String[] animationIds = {ClockPreferences.CHIME_RADIAL,
                ClockPreferences.CHIME_RIPPLE, ClockPreferences.CHIME_PULSE,
                ClockPreferences.CHIME_AURORA, ClockPreferences.CHIME_ORBIT,
                ClockPreferences.CHIME_COMET};
        String[] animationNames = {getString(R.string.ultimate_chime_radial),
                getString(R.string.ultimate_chime_ripple),
                getString(R.string.ultimate_chime_pulse),
                getString(R.string.ultimate_chime_aurora),
                getString(R.string.ultimate_chime_orbit),
                getString(R.string.ultimate_chime_comet)};
        int selectedAnimation = 0;
        for (int index = 0; index < animationIds.length; index++) {
            if (animationIds[index].equals(repository.getChimeAnimation())) {
                selectedAnimation = index;
                break;
            }
        }
        int initialAnimation = selectedAnimation;
        View animationRow = addActionRow(body, R.string.ultimate_chime_animation,
                animationNames[selectedAnimation], R.drawable.ultimate_ic_chevron_right,
                () -> showSingleChoiceDialog(R.string.ultimate_chime_animation, animationNames,
                        initialAnimation,
                        index -> repository.setChimeAnimation(animationIds[index]),
                        "chime_animation", true));
        animationRowRef[0] = animationRow;
        syncChimeRows.run();

        addSectionLabel(body, R.string.ultimate_chime_quiet_section, 22);
        final View[] quietRowRefs = new View[2];
        Runnable syncQuietRows = () -> {
            boolean quiet = repository.isHourlyChimeQuietEnabled();
            if (quietRowRefs[0] != null) setViewTreeEnabled(quietRowRefs[0], quiet);
            if (quietRowRefs[1] != null) setViewTreeEnabled(quietRowRefs[1], quiet);
        };
        addSwitch(body, R.string.ultimate_chime_quiet_hours,
                R.string.ultimate_chime_quiet_hours_summary,
                repository.isHourlyChimeQuietEnabled(), value -> {
                    repository.setHourlyChimeQuietEnabled(value);
                    markChanged("chime_quiet_hours");
                    syncQuietRows.run();
                });
        View quietStart = addActionRow(body, R.string.ultimate_chime_quiet_start,
                formatMinutes(repository.getHourlyChimeQuietStart()),
                R.drawable.ultimate_ic_chevron_right, () -> showTimePicker(
                        R.string.ultimate_chime_quiet_start,
                        repository.getHourlyChimeQuietStart(),
                        repository::setHourlyChimeQuietStart,
                        "chime_quiet_start", Page.CHIME));
        View quietEnd = addActionRow(body, R.string.ultimate_chime_quiet_end,
                formatMinutes(repository.getHourlyChimeQuietEnd()),
                R.drawable.ultimate_ic_chevron_right, () -> showTimePicker(
                        R.string.ultimate_chime_quiet_end,
                        repository.getHourlyChimeQuietEnd(),
                        repository::setHourlyChimeQuietEnd,
                        "chime_quiet_end", Page.CHIME));
        setViewTreeEnabled(quietStart, repository.isHourlyChimeQuietEnabled());
        setViewTreeEnabled(quietEnd, repository.isHourlyChimeQuietEnabled());
        quietRowRefs[0] = quietStart;
        quietRowRefs[1] = quietEnd;
        syncQuietRows.run();
        return scrollable(body);
    }

    private View systemPage() {
        LinearLayout body = pageBody(0);
        addSectionLabel(body, R.string.ultimate_anti_burn_section, 0);
        AntiBurnPreferences antiBurn = new AntiBurnPreferences(this);
        final View[] antiBurnRows = new View[2];
        final MaterialSwitch[] antiBurnAutoDim = new MaterialSwitch[1];
        Runnable syncAntiBurnRows = () -> {
            boolean enabled = antiBurn.isEnabled();
            if (antiBurnRows[0] != null) setViewTreeEnabled(antiBurnRows[0], enabled);
            if (antiBurnRows[1] != null) setViewTreeEnabled(antiBurnRows[1], enabled);
            if (antiBurnAutoDim[0] != null) setSwitchPreferenceEnabled(antiBurnAutoDim[0], enabled);
        };
        MaterialSwitch enabledSwitch = addSwitch(body, R.string.ultimate_anti_burn_enabled,
                R.string.ultimate_anti_burn_summary, antiBurn.isEnabled(), value -> {
                    antiBurn.setEnabled(value);
                    markChanged("anti_burn_enabled");
                    syncAntiBurnRows.run();
                });
        View periodRow = addActionRow(body, R.string.ultimate_anti_burn_period,
                getString(R.string.ultimate_minutes_value, antiBurn.getPeriodMinutes()),
                R.drawable.ultimate_ic_chevron_right, () -> showSingleChoiceDialog(
                        R.string.ultimate_anti_burn_period,
                        new String[] {getString(R.string.ultimate_minutes_value, 1),
                                getString(R.string.ultimate_minutes_value, 10),
                                getString(R.string.ultimate_minutes_value, 30),
                                getString(R.string.ultimate_minutes_value, 60)},
                        antiBurn.getPeriodMinutes() == 1 ? 0 : antiBurn.getPeriodMinutes() == 30 ? 2
                                : antiBurn.getPeriodMinutes() == 60 ? 3 : 1,
                        value -> {
                            antiBurn.setPeriodMinutes(new int[] {1, 10, 30, 60}[value]);
                            markChanged("anti_burn_period");
                            showPage(Page.SYSTEM);
                        }, "anti_burn_period", false));
        View amplitudeRow = addScaleDialogRow(body, R.string.ultimate_anti_burn_amplitude,
                antiBurn.getAmplitudeDp(), 0f, 12f, antiBurn::setAmplitudeDp,
                "anti_burn_amplitude");
        MaterialSwitch autoDimSwitch = addSwitch(body, R.string.ultimate_anti_burn_auto_dim,
                R.string.ultimate_anti_burn_auto_dim_summary, antiBurn.isAutoDim(), value -> {
                    antiBurn.setAutoDim(value);
                    markChanged("anti_burn_auto_dim");
                });
        setViewTreeEnabled(periodRow, enabledSwitch.isChecked());
        setViewTreeEnabled(amplitudeRow, enabledSwitch.isChecked());
        setSwitchPreferenceEnabled(autoDimSwitch, enabledSwitch.isChecked());
        antiBurnRows[0] = periodRow;
        antiBurnRows[1] = amplitudeRow;
        antiBurnAutoDim[0] = autoDimSwitch;
        syncAntiBurnRows.run();
        addSectionLabel(body, R.string.timing_tools_section);
        android.content.SharedPreferences screenSettings = com.clockmods.pro.timer.TimingScreenOn.settings(this);
        String timingKey = com.clockmods.pro.timer.TimingScreenOn.KEY;
        addSwitch(body, R.string.timing_keep_screen_on, R.string.timing_keep_screen_on_summary,
                screenSettings.getBoolean(timingKey, false), value -> {
                    screenSettings.edit().putBoolean(timingKey, value).apply();
                    markChanged(timingKey);
                });
        addSectionLabel(body, R.string.ultimate_orientation_section);
        int orientation = repository.getScreenOrientation();
        int orientationPosition = orientation == ClockPreferences.ORIENTATION_PORTRAIT ? 1
                : orientation == ClockPreferences.ORIENTATION_LANDSCAPE ? 2 : 0;
        addSegmented(body, new int[] {R.string.ultimate_orientation_follow,
                        R.string.ultimate_orientation_portrait,
                        R.string.ultimate_orientation_landscape}, orientationPosition, value -> {
                    int mode = value == 1 ? ClockPreferences.ORIENTATION_PORTRAIT
                            : value == 2 ? ClockPreferences.ORIENTATION_LANDSCAPE
                            : ClockPreferences.ORIENTATION_FOLLOW_SYSTEM;
                    repository.setScreenOrientation(mode);
                    markChanged("screen_orientation");
                });
        addSectionLabel(body, R.string.ultimate_language_section, 22);
        String[] languageValues = {ClockPreferences.LANGUAGE_SIMPLIFIED,
                ClockPreferences.LANGUAGE_TRADITIONAL, ClockPreferences.LANGUAGE_ENGLISH,
                ClockPreferences.LANGUAGE_JAPANESE, ClockPreferences.LANGUAGE_KOREAN};
        String[] languageLabels = {getString(R.string.ultimate_language_simplified),
                getString(R.string.ultimate_language_traditional),
                getString(R.string.ultimate_language_english),
                getString(R.string.ultimate_language_japanese),
                getString(R.string.ultimate_language_korean)};
        addDropdownRow(body, R.string.ultimate_language_section, languageLabels,
                indexOfValue(languageValues, repository.getClockLanguage()), value -> {
                    repository.setClockLanguage(languageValues[value]);
                    markChanged(CHANGE_SOURCE_CLOCK_LANGUAGE);
                });
        addActionRow(body, R.string.calendar_import_title, R.string.calendar_import_summary,
                R.drawable.ultimate_ic_language, () -> startActivity(new Intent(this, CalendarManagerActivity.class)));
        addActionRow(body, R.string.font_import_title, R.string.font_import_summary,
                R.drawable.ultimate_ic_language, () -> startActivity(new Intent(this, FontManagerActivity.class)));
        if (repository.canToggleChineseCalendar()) {
            addSwitch(body, R.string.chinese_calendar_title, R.string.chinese_calendar_summary,
                    repository.isChineseCalendarEnabled(), value -> {
                        repository.setChineseCalendarEnabled(value);
                        markChanged("show_chinese_calendar");
                    });
        }
        addSwitch(body, R.string.ultimate_auto_start,
                R.string.ultimate_auto_start_summary, repository.isAutoStart(), value -> {
                    repository.setAutoStart(value);
                    AutoStartManager.setEnabled(this, value);
                    if (value) AutoStartManager.requestHomeRole(this);
                    markChanged("auto_start");
                });
        return scrollable(body);
    }

    private LinearLayout pageBody(int introRes) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        currentPageBody = body;
        int horizontalPadding = getResources().getDimensionPixelSize(
                R.dimen.ultimate_settings_page_padding_horizontal);
        body.setPadding(horizontalPadding, dp(12), horizontalPadding, dp(32));
        if (introRes != 0) {
            TextView intro = label(introRes, 14, false);
            intro.setTextColor(onSurfaceVariantColor());
            intro.setLineSpacing(0f, 1.15f);
            body.addView(intro, wrapParams());
        }
        return body;
    }

    private View scrollable(LinearLayout body) {
        NestedScrollView scroll = new NestedScrollView(this);
        scroll.setId(R.id.ultimate_settings_scroll);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        currentScrollView = scroll;
        return scroll;
    }

    private void setShellTitle(int titleRes) {
        CharSequence title = getText(titleRes);
        shellTitle = title;
        setTitle(title);
        if (collapsingToolbar != null) collapsingToolbar.setTitle(title);
        if (toolbar != null) toolbar.setTitle((CharSequence) null);
        updateCollapsingToolbarHeight(title);
        if (collapsingToolbar != null) {
            collapsingToolbar.post(() -> updateCollapsingToolbarHeight(shellTitle));
        }
    }

    private void updateCollapsingToolbarHeight(CharSequence title) {
        if (collapsingToolbar == null) return;
        int containerWidth = collapsingToolbar.getWidth();
        if (containerWidth <= 0 && rootLayout != null) containerWidth = rootLayout.getWidth();
        if (containerWidth <= 0) {
            containerWidth = getResources().getDisplayMetrics().widthPixels;
        }
        int titleWidth = Math.max(dp(1), containerWidth - dp(48));

        TextPaint scaledPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        scaledPaint.setTypeface(Typeface.create("sans", Typeface.NORMAL));
        scaledPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 36f,
                getResources().getDisplayMetrics()));
        StaticLayout titleLayout = StaticLayout.Builder.obtain(
                        title == null ? "" : title, 0, title == null ? 0 : title.length(),
                        scaledPaint, titleWidth)
                .setIncludePad(true)
                .setMaxLines(2)
                .build();

        TextPaint baselinePaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        baselinePaint.setTypeface(scaledPaint.getTypeface());
        baselinePaint.setTextSize(36f * getResources().getDisplayMetrics().density);
        StaticLayout baselineLayout = StaticLayout.Builder.obtain(
                        "Ag", 0, 2, baselinePaint, titleWidth)
                .setIncludePad(true)
                .setMaxLines(1)
                .build();

        int baseHeight = dp(179);
        int measuredHeight = baseHeight
                + Math.max(0, titleLayout.getHeight() - baselineLayout.getHeight());
        int availableHeight = rootLayout != null && rootLayout.getHeight() > 0
                ? rootLayout.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int mainSwitchHeight = 0;
        if (mainSwitchHost != null && mainSwitchHost.getVisibility() == View.VISIBLE) {
            mainSwitchHeight = mainSwitchHost.getMeasuredHeight();
            if (mainSwitchHeight <= 0) mainSwitchHeight = dp(88);
        }
        int maximumHeight = Math.max(baseHeight,
                availableHeight - dp(96) - mainSwitchHeight);
        int heightPx = Math.min(measuredHeight, maximumHeight);
        ViewGroup.LayoutParams params = collapsingToolbar.getLayoutParams();
        if (params.height != heightPx) {
            params.height = heightPx;
            collapsingToolbar.setLayoutParams(params);
        }
    }

    private void addSectionLabel(LinearLayout parent, int textRes) {
        addSectionLabel(parent, textRes, 18);
    }

    private void addSectionLabel(LinearLayout parent, int textRes, int topMarginDp) {
        TextView title = label(textRes, 13, true);
        title.setTextColor(primaryColor());
        title.setAllCaps(false);
        title.setContentDescription(getString(textRes));
        title.setAccessibilityHeading(true);
        parent.addView(title, topMargin(wrapParams(), dp(topMarginDp)));
    }

    private NavigationGroup addNavigationGroup(LinearLayout parent, int topMarginRes) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackground(roundedRectangle(settingsHomeContainerColor(),
                getResources().getDimension(
                        R.dimen.ultimate_settings_home_group_radius)));
        container.setClipToOutline(true);
        NavigationGroup group = new NavigationGroup(container);
        LinearLayout.LayoutParams params = wrapParams();
        params.topMargin = getResources().getDimensionPixelSize(topMarginRes);
        parent.addView(container, params);
        return group;
    }

    private void addCategory(NavigationGroup group, Page page, int titleRes, int summaryRes,
            int iconRes, Runnable action) {
        if (!group.items.isEmpty()) {
            View separator = new View(this);
            separator.setBackgroundColor(settingsHomeCanvasColor());
            group.container.addView(separator, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    getResources().getDimensionPixelSize(
                            R.dimen.ultimate_settings_home_divider_height)));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(getResources().getDimensionPixelSize(
                R.dimen.ultimate_settings_home_row_height));
        row.setPaddingRelative(dp(16), dp(8), dp(16), dp(8));
        row.setFocusable(true);
        row.setClickable(true);
        ImageView leadingIcon = new ImageView(this);
        leadingIcon.setImageResource(iconRes);
        leadingIcon.setImageTintList(ColorStateList.valueOf(onSurfaceVariantColor()));
        leadingIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(leadingIcon, new LinearLayout.LayoutParams(dp(24), dp(24)));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(titleRes, 16, false);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView summary = label(summaryRes, 12, false);
        summary.setTextColor(onSurfaceVariantColor());
        summary.setMaxLines(2);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(title, wrapParams());
        text.addView(summary, topMargin(wrapParams(), dp(1)));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.setMarginStart(dp(12));
        row.addView(text, textParams);
        row.setContentDescription(getString(titleRes) + ", " + getString(summaryRes));
        row.setOnClickListener(view -> action.run());
        group.container.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        NavigationItem item = new NavigationItem(row, title, summary, leadingIcon);
        group.items.add(item);
        navigationItems.put(page, item);
        updateNavigationGroupPositions(group);
    }

    private void updateNavigationGroupPositions(NavigationGroup group) {
        for (int index = 0; index < group.items.size(); index++) {
            group.items.get(index).position = rowPosition(index, group.items.size());
        }
    }

    private static RowPosition rowPosition(int index, int count) {
        if (count <= 1) return RowPosition.SINGLE;
        if (index == 0) return RowPosition.FIRST;
        if (index == count - 1) return RowPosition.LAST;
        return RowPosition.MIDDLE;
    }

    private void updateNavigationSelection(Page selectedPage) {
        for (Page page : navigationItems.keySet()) {
            NavigationItem item = navigationItems.get(page);
            if (item == null) continue;
            boolean selected = page == selectedPage;
            item.row.setSelected(selected);
            item.row.setActivated(selected);
            item.row.setBackground(navigationBackground(selected, item.position));
            item.title.setTextColor(onSurfaceColor());
            item.summary.setTextColor(onSurfaceVariantColor());
            item.leadingIcon.setImageTintList(ColorStateList.valueOf(onSurfaceVariantColor()));
            item.row.setStateDescription(selected
                    ? getString(R.string.ultimate_settings_selected_state) : null);
        }
    }

    private RippleDrawable navigationBackground(boolean selected, RowPosition position) {
        float[] radii = navigationCornerRadii(position);
        GradientDrawable content = roundedRectangle(
                selected ? settingsHomeSelectedColor() : Color.TRANSPARENT, radii);
        GradientDrawable mask = roundedRectangle(Color.WHITE, radii);
        ColorStateList ripple = ColorStateList.valueOf(
                withAlpha(onSurfaceVariantColor(), 0.18f));
        return new RippleDrawable(ripple, content, mask);
    }

    private float[] navigationCornerRadii(RowPosition position) {
        float radius = getResources().getDimension(
                R.dimen.ultimate_settings_home_group_radius);
        switch (position) {
            case FIRST:
                return new float[] {radius, radius, radius, radius, 0f, 0f, 0f, 0f};
            case LAST:
                return new float[] {0f, 0f, 0f, 0f, radius, radius, radius, radius};
            case MIDDLE:
                return new float[8];
            case SINGLE:
            default:
                return new float[] {radius, radius, radius, radius,
                        radius, radius, radius, radius};
        }
    }

    private GradientDrawable roundedRectangle(int color, float radius) {
        return roundedRectangle(color, new float[] {radius, radius, radius, radius,
                radius, radius, radius, radius});
    }

    private GradientDrawable roundedRectangle(int color, float[] radii) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setColor(color);
        shape.setCornerRadii(radii);
        return shape;
    }

    private View addActionRow(LinearLayout parent, int titleRes, int summaryRes, int iconRes,
            Runnable action) {
        return addActionRow(parent, getString(titleRes), getString(summaryRes), iconRes, action);
    }

    private void showMainSwitch(int titleRes, boolean checked, BooleanChange change) {
        if (mainSwitchHost == null) return;
        mainSwitchHost.removeAllViews();
        mainSwitchHost.setVisibility(View.VISIBLE);
        addMainSwitch(mainSwitchHost, titleRes, checked, change);
    }

    private void hideMainSwitch() {
        if (mainSwitchHost == null) return;
        mainSwitchHost.removeAllViews();
        mainSwitchHost.setVisibility(View.GONE);
    }

    private MaterialSwitch addMainSwitch(LinearLayout parent, int titleRes, boolean checked,
            BooleanChange change) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.HORIZONTAL);
        holder.setGravity(Gravity.CENTER_VERTICAL);
        holder.setMinimumHeight(dp(64));
        holder.setPaddingRelative(dp(24), dp(8), dp(16), dp(8));
        holder.setFocusable(true);
        holder.setClickable(true);

        TextView title = label(titleRes, 16, false);
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        holder.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch control = new MaterialSwitch(this);
        control.setChecked(checked);
        control.setClickable(false);
        control.setFocusable(false);
        control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchParams.setMarginStart(dp(16));
        holder.addView(control, switchParams);

        holder.setContentDescription(getString(titleRes));
        holder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        // The compat delegate, not the platform one: AccessibilityNodeInfo.setChecked(boolean)
        // was replaced by an int-valued form that does not exist on every release this app
        // supports, and AccessibilityNodeInfoCompat is what picks the right one per device.
        ViewCompat.setAccessibilityDelegate(holder, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(control.isChecked());
            }
        });
        applyMainSwitchAppearance(holder, title, checked);
        control.setOnCheckedChangeListener((button, value) -> {
            applyMainSwitchAppearance(holder, title, value);
            change.apply(value);
        });
        holder.setOnClickListener(view -> control.setChecked(!control.isChecked()));
        parent.addView(holder, wrapParams());
        return control;
    }

    private void applyMainSwitchAppearance(LinearLayout holder, TextView title, boolean checked) {
        int foreground = checked ? onPrimaryContainerColor() : onSurfaceColor();
        int background = checked ? primaryContainerColor() : surfaceContainerColor();
        title.setTextColor(foreground);
        ColorStateList rippleColor = ColorStateList.valueOf(withAlpha(foreground, 0.14f));
        if (holder.getBackground() instanceof RippleDrawable) {
            RippleDrawable ripple = (RippleDrawable) holder.getBackground();
            ((GradientDrawable) ripple.getDrawable(0)).setColor(background);
            ripple.setColor(rippleColor);
        } else {
            GradientDrawable content = roundedRectangle(background, dp(32));
            GradientDrawable mask = roundedRectangle(Color.WHITE, dp(32));
            holder.setBackground(new RippleDrawable(rippleColor, content, mask));
        }
    }

    private View addActionRow(LinearLayout parent, int titleRes, CharSequence summary, int iconRes,
            Runnable action) {
        return addActionRow(parent, getString(titleRes), summary, iconRes, action);
    }

    private View addActionRow(LinearLayout parent, CharSequence titleValue,
            CharSequence summaryValue, int iconRes, Runnable action) {
        return addActionRow(parent, titleValue, summaryValue, iconRes, action, null);
    }

    private View addActionRow(LinearLayout parent, CharSequence titleValue,
            CharSequence summaryValue, int iconRes, Runnable action, TextView[] summaryRef) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(72));
        row.setPaddingRelative(dp(4), dp(12), dp(4), dp(12));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackgroundResource(selectableItemBackground());
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = label(titleValue, 16, false);
        TextView summary = label(summaryValue, 14, false);
        if (summaryRef != null) summaryRef[0] = summary;
        summary.setTextColor(onSurfaceVariantColor());
        text.addView(title, wrapParams());
        text.addView(summary, topMargin(wrapParams(), dp(2)));
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setContentDescription(titleValue + ", " + summaryValue);
        row.setOnClickListener(view -> action.run());
        parent.addView(row, wrapParams());
        return row;
    }

    /**
     * One row that shows the current choice and opens the choices right below it. A row of chips
     * could not hold every option on narrow portrait screens, where each label was ellipsised.
     */
    private View addDropdownRow(LinearLayout parent, int titleRes, String[] options,
            int selected, IntChange change) {
        int safeSelected = selected < 0 || selected >= options.length ? 0 : selected;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPaddingRelative(dp(4), dp(12), dp(4), dp(12));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackgroundResource(selectableItemBackground());

        TextView value = label(options[safeSelected], 16, false);
        value.setMaxLines(1);
        value.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(value, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView caret = new ImageView(this);
        caret.setImageResource(R.drawable.expand_more_24);
        caret.setImageTintList(ColorStateList.valueOf(onSurfaceVariantColor()));
        caret.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams caretParams = new LinearLayout.LayoutParams(dp(24), dp(24));
        caretParams.setMarginStart(dp(12));
        row.addView(caret, caretParams);
        row.setContentDescription(getString(titleRes) + ", " + options[safeSelected]);

        ListPopupWindow popup = new ListPopupWindow(this);
        popup.setModal(true);
        popup.setAnchorView(row);
        popup.setInputMethodMode(ListPopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setBackgroundDrawable(roundedRectangle(surfaceContainerColor(), dp(16)));
        popup.setAdapter(new BaseAdapter() {
            @Override public int getCount() {
                return options.length;
            }

            @Override public Object getItem(int position) {
                return options[position];
            }

            @Override public long getItemId(int position) {
                return position;
            }

            @Override public View getView(int position, View convertView, ViewGroup viewGroup) {
                TextView item = new TextView(UltimateSettingsActivity.this);
                item.setText(options[position]);
                item.setTextSize(15);
                item.setTextColor(position == safeSelected ? primaryColor() : onSurfaceColor());
                item.setTypeface(null, position == safeSelected ? Typeface.BOLD : Typeface.NORMAL);
                item.setPadding(dp(20), dp(14), dp(20), dp(14));
                item.setBackgroundResource(selectableItemBackground());
                return item;
            }
        });
        popup.setOnItemClickListener((parentView, view, position, id) -> {
            popup.dismiss();
            if (position != safeSelected) change.apply(position);
        });
        row.setOnClickListener(view -> {
            popup.setWidth(Math.max(row.getWidth(), dp(200)));
            popup.show();
        });
        parent.addView(row, wrapParams());
        return row;
    }

    private MaterialSwitch addSwitch(LinearLayout parent, int titleRes, int summaryRes,
            boolean checked, BooleanChange change) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.HORIZONTAL);
        holder.setGravity(Gravity.CENTER_VERTICAL);
        holder.setMinimumHeight(dp(72));
        holder.setPaddingRelative(dp(4), dp(12), dp(4), dp(12));
        holder.setFocusable(true);
        holder.setClickable(true);
        holder.setBackgroundResource(selectableItemBackground());

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = label(titleRes, 16, false);
        TextView summary = label(summaryRes, 14, false);
        summary.setTextColor(onSurfaceVariantColor());
        text.addView(title, wrapParams());
        text.addView(summary, topMargin(wrapParams(), dp(2)));
        holder.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch control = new MaterialSwitch(this);
        control.setChecked(checked);
        control.setClickable(false);
        control.setFocusable(false);
        control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchParams.setMarginStart(dp(16));
        holder.addView(control, switchParams);
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        summary.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        holder.setContentDescription(getString(titleRes) + ", " + getString(summaryRes));
        holder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        // The compat delegate, not the platform one: AccessibilityNodeInfo.setChecked(boolean)
        // was replaced by an int-valued form that does not exist on every release this app
        // supports, and AccessibilityNodeInfoCompat is what picks the right one per device.
        ViewCompat.setAccessibilityDelegate(holder, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(control.isChecked());
            }
        });
        control.setOnCheckedChangeListener((button, value) -> change.apply(value));
        holder.setOnClickListener(view -> {
            if (control.isEnabled()) control.setChecked(!control.isChecked());
        });
        parent.addView(holder, wrapParams());
        return control;
    }

    private MaterialButtonToggleGroup addSegmented(LinearLayout parent, int[] labels, int checked,
            IntChange change) {
        MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(this);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        group.setContentDescription(getString(R.string.ultimate_page_accessibility));
        int[] ids = new int[labels.length];
        for (int i = 0; i < labels.length; i++) {
            MaterialButton button = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            ids[i] = View.generateViewId();
            button.setId(ids[i]);
            button.setText(labels[i]);
            button.setTextSize(13);
            button.setAllCaps(false);
            button.setMaxLines(1);
            button.setEllipsize(android.text.TextUtils.TruncateAt.END);
            button.setInsetTop(0);
            button.setInsetBottom(0);
            button.setMinHeight(dp(48));
            button.setContentDescription(getString(labels[i]));
            group.addView(button, new LinearLayout.LayoutParams(0, dp(48), 1f));
        }
        int safeChecked = checked < 0 || checked >= ids.length ? 0 : checked;
        group.check(ids[safeChecked]);
        group.addOnButtonCheckedListener((toggleGroup, checkedId, isChecked) -> {
            if (!isChecked) return;
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == checkedId) {
                    change.apply(i);
                    return;
                }
            }
        });
        LinearLayout.LayoutParams groupParams = topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)), dp(6));
        groupParams.bottomMargin = dp(8);
        parent.addView(group, groupParams);
        return group;
    }

    private TextView label(int textRes, int sizeSp, boolean strong) {
        return label(getString(textRes), sizeSp, strong);
    }

    private TextView label(CharSequence value, int sizeSp, boolean strong) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sizeSp);
        text.setTextColor(onSurfaceColor());
        text.setTypeface(strong ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        text.setLineSpacing(0f, 1.12f);
        return text;
    }

    private void showSingleChoiceDialog(int titleRes, String[] items, int selected,
            IntChange change, String source, boolean refreshPage) {
        int safeSelected = selected < 0 || selected >= items.length ? 0 : selected;
        Page pageToRefresh = currentPage;
        new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setSingleChoiceItems(items, safeSelected, (dialog, which) -> {
                    change.apply(which);
                    markChanged(source);
                    dialog.dismiss();
                    if (refreshPage) showPage(pageToRefresh);
                })
                .setNegativeButton(R.string.ultimate_cancel, null)
                .show();
    }

    private View addScaleSlider(LinearLayout body, int titleRes, float current,
            float minimum, float maximum, FloatChange change, String source,
            Page pageToRefresh) {
        int minPercent = Math.round(minimum * 100f);
        int maxPercent = Math.round(maximum * 100f);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(8), 0, dp(4));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title = label(titleRes, 16, false);
        labels.addView(title, wrapParams());
        header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(header, wrapParams());
        TextView value = label(current == 0f ? getString(R.string.font_size_auto) : percentSummary(current), 13, false);
        value.setTextColor(onSurfaceVariantColor());
        labels.addView(value, topMargin(wrapParams(), dp(2)));
        Slider slider = new Slider(this);
        slider.setValueFrom(minPercent);
        slider.setValueTo(maxPercent);
        slider.setStepSize(1f);
        slider.setTickVisible(false);
        slider.setTrackStopIndicatorSize(0);
        slider.setValue(Math.max(minPercent, Math.min(maxPercent,
                Math.round(current * 100f))));
        slider.setContentDescription(getString(titleRes));
        slider.setLabelFormatter(selected ->
                getString(R.string.ultimate_percent_value, Math.round(selected)));
        boolean fontSize = titleRes == R.string.ultimate_time_size
                || titleRes == R.string.ultimate_date_size
                || titleRes == R.string.ultimate_supporting_text_size;
        TextView warning = label(R.string.font_size_overflow_warning, 12, false);
        warning.setTextColor(onSurfaceVariantColor());
        warning.setVisibility(fontSize && current > 1f ? View.VISIBLE : View.GONE);
        if (fontSize) {
            com.google.android.material.button.MaterialButton automatic = new com.google.android.material.button.MaterialButton(this);
            automatic.setText(R.string.font_size_auto);
            automatic.setCheckable(true);
            automatic.setChecked(current == 0f);
            automatic.setOnClickListener(view -> {
                change.apply(0f);
                markChanged(source);
                showPage(pageToRefresh);
            });
            automatic.setMinWidth(dp(64));
            automatic.setMinimumWidth(dp(64));
            LinearLayout.LayoutParams automaticParams = new LinearLayout.LayoutParams(-2, dp(48));
            automaticParams.setMarginStart(dp(12));
            header.addView(automatic, automaticParams);
        }
        final boolean[] trackingTouch = {false};
        slider.addOnChangeListener((control, selected, fromUser) -> {
            value.setText(percentSummary(selected / 100f));
            warning.setVisibility(fontSize && selected > 100f ? View.VISIBLE : View.GONE);
            // Keyboard and accessibility adjustments have no touch-release callback.
            if (fromUser && !trackingTouch[0]) {
                change.apply(selected / 100f);
                markChanged(source);
            }
        });
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override public void onStartTrackingTouch(Slider control) {
                trackingTouch[0] = true;
            }

            @Override public void onStopTrackingTouch(Slider control) {
                trackingTouch[0] = false;
                float selected = control.getValue() / 100f;
                if (Math.abs(selected - current) < .001f) return;
                row.post(() -> {
                    change.apply(selected);
                    markChanged(source);
                    showPage(pageToRefresh);
                });
            }
        });
        row.addView(slider, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), dp(4)));
        row.addView(warning, wrapParams());
        body.addView(row, wrapParams());
        return row;
    }

    private void showStylePaletteDialog(ClockStyle style) {
        String id = style.getMetadata().getId();
        ClockPalette[] draft = {ultimatePreferences.getPalette(id)};
        int[] role = {0};
        int[] labels = {R.string.ultimate_palette_background, R.string.ultimate_palette_panel,
                R.string.ultimate_palette_accent};
        Rect dialogBounds = WindowMetricsCalculator.getOrCreate()
                .computeCurrentWindowMetrics(this).getBounds();
        boolean wideLayout = dialogBounds.width() >= dp(600)
                && dialogBounds.width() > dialogBounds.height();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(wideLayout ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(8), dp(24), dp(12));
        // Settings may be embedded in a narrow detail pane. The clock itself returns to the
        // full display, so use maximum bounds to keep its crop and adaptive text sample aligned.
        Rect windowBounds = WindowMetricsCalculator.getOrCreate()
                .computeMaximumWindowMetrics(this).getBounds();
        int[] previewViewport = clockPreviewViewport(windowBounds.width(), windowBounds.height(),
                repository.getScreenOrientation());
        UltimateThemePreviewView preview = new UltimateThemePreviewView(this, style);
        preview.setTargetViewport(previewViewport[0], previewViewport[1], dp(130));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        previewParams.gravity = wideLayout ? Gravity.TOP : Gravity.CENTER_HORIZONTAL;
        if (wideLayout) previewParams.setMarginEnd(dp(24));
        FrameLayout previewFrame = new FrameLayout(this);
        previewFrame.addView(preview, new FrameLayout.LayoutParams(-2, -2));
        content.addView(previewFrame, previewParams);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        content.addView(controls, new LinearLayout.LayoutParams(
                wideLayout ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, wideLayout ? 1f : 0f));
        boolean imageBackground = UltimateClockPreferences.BACKGROUND_MODE_IMAGE.equals(
                ultimatePreferences.getBackgroundMode()) && repository.hasImage();
        LinearLayout solidControls = new LinearLayout(this);
        solidControls.setOrientation(LinearLayout.VERTICAL);
        LinearLayout blurControls = new LinearLayout(this);
        blurControls.setOrientation(LinearLayout.VERTICAL);
        final MaterialSwitch blurSwitch;
        if (imageBackground) {
            blurSwitch = addSwitch(controls, R.string.ultimate_palette_gaussian_blur,
                    R.string.ultimate_palette_gaussian_blur_summary, draft[0].gaussianBlur, enabled -> {
                        draft[0] = draft[0].withGaussianBlur(enabled);
                        solidControls.setVisibility(enabled ? View.GONE : View.VISIBLE);
                        blurControls.setVisibility(enabled ? View.VISIBLE : View.GONE);
                        preview.setPalette(draft[0]);
                    });
            CircularProgressIndicator progress = new CircularProgressIndicator(this);
            progress.setIndeterminate(true);
            progress.setIndicatorSize(dp(22));
            progress.setTrackThickness(dp(2));
            progress.setContentDescription(getString(R.string.ultimate_palette_gaussian_blur_loading));
            progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            progress.setVisibility(View.GONE);
            FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.TOP | Gravity.END);
            position.topMargin = dp(8);
            position.setMarginEnd(dp(8));
            previewFrame.addView(progress, position);
            preview.setBlurLoadingListener(loading -> progress.setVisibility(loading ? View.VISIBLE : View.GONE));
            preview.setAwaitingBackground(true);
        } else {
            blurSwitch = null;
        }
        solidControls.setVisibility(imageBackground && draft[0].gaussianBlur ? View.GONE : View.VISIBLE);
        blurControls.setVisibility(imageBackground && draft[0].gaussianBlur ? View.VISIBLE : View.GONE);
        controls.addView(blurControls);
        Slider strengthSlider = addBlurSlider(blurControls, R.string.ultimate_palette_blur_strength,
                draft[0].blurStrength, percent -> {
                    draft[0] = draft[0].withBlurStrength(percent);
                    preview.setPalette(draft[0]);
                });
        Slider brightnessSlider = addBlurSlider(blurControls, R.string.ultimate_palette_blur_brightness,
                draft[0].blurBrightness, percent -> {
                    draft[0] = draft[0].withBlurBrightness(percent);
                    preview.setPalette(draft[0]);
                });
        controls.addView(solidControls);
        // The card shadow only reads against a solid surface — the frosted cards already carry
        // their own edge — so the switch lives with the solid controls and hides with the blur.
        addSwitch(solidControls, R.string.ultimate_palette_card_shadow,
                R.string.ultimate_palette_card_shadow_summary, draft[0].cardShadow, enabled -> {
                    draft[0] = draft[0].withCardShadow(enabled);
                    preview.setPalette(draft[0]);
                });
        ColorPickerView picker = new ColorPickerView(this);
        picker.setColor(draft[0].background);
        picker.setAccessibilityLabel(getString(labels[0]));
        addSegmented(solidControls, labels, 0, selected -> {
            role[0] = selected;
            picker.setColor(draft[0].color(selected));
            picker.setAccessibilityLabel(getString(labels[selected]));
        });
        solidControls.addView(picker, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(180)));
        TextView hint = label(R.string.ultimate_palette_adaptive, 12, false);
        hint.setPadding(0, dp(12), 0, 0);
        solidControls.addView(hint);
        picker.setOnColorChangedListener(color -> {
            draft[0] = draft[0].withColor(role[0], color);
            preview.setPalette(draft[0]);
        });
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout holder = new FrameLayout(this);
        int holderHeight = Math.min(dp(600),
                Math.max(1, dialogBounds.height() - dp(160)));
        holder.setMinimumHeight(holderHeight);
        holder.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        AlertDialog dialog = new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(R.string.ultimate_style_palette)
                .setView(holder)
                .setNegativeButton(R.string.ultimate_cancel, null)
                .setNeutralButton(R.string.ultimate_restore_default, null)
                .setPositiveButton(R.string.ultimate_apply, (d, which) -> {
                    ultimatePreferences.setPalette(id, draft[0]);
                    markChanged("style_palette");
                    showPage(Page.STYLE);
                }).create();
        dialog.setOnShowListener(d -> {
            Window window = dialog.getWindow();
            if (window != null) {
                int width = Math.min(dp(620), Math.max(1, dialogBounds.width() - dp(32)));
                int height = Math.min(dp(720), Math.max(1, dialogBounds.height() - dp(32)));
                window.setLayout(width, height);
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                draft[0] = StoreThemes.defaults(id);
                if (blurSwitch != null) blurSwitch.setChecked(false);
                strengthSlider.setValue(draft[0].blurStrength);
                brightnessSlider.setValue(draft[0].blurBrightness);
                picker.setColor(draft[0].color(role[0]));
                preview.setPalette(draft[0]);
            });
        });
        dialog.show();
        if (imageBackground) {
            imageExecutor.execute(() -> {
                Bitmap loaded;
                try {
                    loaded = repository.loadImage(previewViewport[0], previewViewport[1]);
                } catch (java.io.IOException | RuntimeException exception) {
                    loaded = null;
                }
                Bitmap image = loaded;
                runOnUiThread(() -> {
                    if (!dialog.isShowing() || isDestroyed()) {
                        if (image != null) image.recycle();
                        return;
                    }
                    preview.setPreviewBackground(image == null ? null : ClockBackground.image(
                            image, repository.getCurrentColor(), repository.isDimBackground()));
                });
            });
        }
    }

    private Slider addBlurSlider(LinearLayout parent, int titleRes, int current, IntChange change) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        boolean sideBySide = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams columnParams = new LinearLayout.LayoutParams(
                sideBySide ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, sideBySide ? 1f : 0f);
        if (sideBySide && parent.getChildCount() > 0) columnParams.setMarginStart(dp(16));
        parent.addView(column, columnParams);
        String title = getString(titleRes);
        TextView value = label(getString(R.string.ultimate_palette_slider_value, title, current), 14, true);
        value.setPadding(0, dp(8), 0, 0);
        column.addView(value);
        Slider slider = new Slider(this);
        slider.setValueFrom(0f);
        slider.setValueTo(100f);
        slider.setStepSize(1f);
        slider.setTickVisible(false);
        slider.setTrackStopIndicatorSize(0);
        slider.setValue(current);
        slider.setContentDescription(title);
        slider.setLabelFormatter(number -> getString(R.string.ultimate_percent_value, Math.round(number)));
        slider.addOnChangeListener((control, selected, fromUser) -> {
            int percent = Math.round(selected);
            value.setText(getString(R.string.ultimate_palette_slider_value, title, percent));
            if (fromUser) change.apply(percent);
        });
        column.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return slider;
    }

    private void showColorDialog(int titleRes, int accessibilityRes, int current,
            IntChange change, String source) {
        ColorPickerView picker = new ColorPickerView(this);
        picker.setColor(current);
        picker.setAccessibilityLabel(getString(accessibilityRes));
        FrameLayout holder = new FrameLayout(this);
        holder.setPadding(dp(24), dp(8), dp(24), 0);
        holder.addView(picker, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(230)));
        Page pageToRefresh = currentPage;
        new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setView(holder)
                .setNegativeButton(R.string.ultimate_cancel, null)
                .setPositiveButton(R.string.ultimate_apply, (dialog, which) -> {
                    change.apply(picker.getColor());
                    markChanged(source);
                    showPage(pageToRefresh);
                })
                .show();
    }

    private void showTimePicker(int titleRes, int initialMinutes, IntChange change,
            String source, Page pageToRefresh) {
        int normalized = ((initialMinutes % (24 * 60)) + 24 * 60) % (24 * 60);
        // MaterialTimePicker rather than the platform TimePickerDialog: a DialogFragment, so the
        // choice survives a rotation, and it follows the app's own 24-hour preference.
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(repository.isUse24Hour()
                        ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(normalized / 60)
                .setMinute(normalized % 60)
                .setTitleText(titleRes)
                .build();
        picker.addOnPositiveButtonClickListener(view -> {
            change.apply(picker.getHour() * 60 + picker.getMinute());
            markChanged(source);
            showPage(pageToRefresh);
        });
        picker.show(getSupportFragmentManager(), "settings-time");
    }

    private void showDatePatternEditor() {
        String clockLanguage = repository.getClockLanguage();
        boolean english = ClockPreferences.LANGUAGE_ENGLISH.equals(clockLanguage);
        DateFormatter.Lang lang = LocaleManager.dateLang(clockLanguage);
        String current = repository.getDatePattern();
        TextInputLayout field = new TextInputLayout(this, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        field.setHint(DateFormatter.defaultPattern(lang));
        TextInputEditText input = new TextInputEditText(field.getContext());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(DateFormatter.MAX_PATTERN_LENGTH)});
        input.setText(current);
        input.setSelection(input.length());
        // LinearLayout params, not FrameLayout's: TextInputLayout is a LinearLayout and hands
        // these straight to its inner input frame, so anything else is a ClassCastException.
        field.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Live preview: today rendered through the pattern as it is typed, so the row the clock
        // will actually show is visible before Apply is pressed. A half-typed draft reports itself
        // here rather than turning the field red on every keystroke.
        TextView preview = label("", 14, false);
        LinearLayout content = dialogContent();
        content.addView(field, wrapParams());
        content.addView(preview, topMargin(wrapParams(), dp(12)));
        content.addView(datePatternHelpButton(english),
                topMargin(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT), dp(4)));

        // Apply is greyed out while the draft is unusable, so the preview line is the single place
        // that explains why -- no field error saying the same thing a second time.
        final Button[] applyButton = new Button[1];
        Runnable refreshPreview = () -> {
            String draft = input.getText() == null ? "" : input.getText().toString().trim();
            boolean valid = DateFormatter.isValidPattern(draft);
            if (valid) {
                preview.setTextColor(primaryColor());
                preview.setText(getString(R.string.date_format_preview,
                        DateFormatter.format(draft, previewCalendar(), lang)));
            } else {
                preview.setTextColor(errorColor());
                preview.setText(R.string.date_format_custom_invalid);
            }
            if (applyButton[0] != null) {
                applyButton[0].setEnabled(valid);
            }
        };
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                refreshPreview.run();
            }
        });
        refreshPreview.run();

        AlertDialog dialog = new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(R.string.ultimate_date_format)
                .setMessage(R.string.ultimate_date_format_help)
                .setView(content)
                .setNegativeButton(R.string.ultimate_cancel, null)
                .setNeutralButton(R.string.ultimate_restore_default, (ignored, which) -> {
                    String value = DateFormatter.defaultPattern(lang);
                    saveDatePattern(clockLanguage, value);
                })
                .setPositiveButton(R.string.ultimate_apply, (ignored, which) -> {
                    String value = input.getText() == null ? ""
                            : input.getText().toString().trim();
                    if (DateFormatter.isValidPattern(value)) {
                        saveDatePattern(clockLanguage, value);
                    }
                })
                .create();
        dialog.setOnShowListener(ignored -> {
            applyButton[0] = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            refreshPreview.run();
        });
        dialog.show();
    }

    /**
     * Text button opening the full token reference. The short line under the dialog title only
     * names the common fields; the table of every token, its Chinese-numeral variants and the
     * quoting rules lives in {@code date_format_help_body_*} and would swamp the editor inline.
     */
    private MaterialButton datePatternHelpButton(boolean english) {
        MaterialButton help = new MaterialButton(this, null,
                androidx.appcompat.R.attr.borderlessButtonStyle);
        help.setText(R.string.date_format_help_button);
        help.setAllCaps(false);
        help.setInsetTop(0);
        help.setInsetBottom(0);
        help.setOnClickListener(view -> new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(R.string.date_format_help_title)
                .setMessage(english ? R.string.date_format_help_body_en
                        : R.string.date_format_help_body_cn)
                .setPositiveButton(R.string.ultimate_got_it, null)
                .show());
        return help;
    }

    /** Now, in the clock's own time zone, so the preview matches the clock's date row exactly. */
    private Calendar previewCalendar() {
        String zoneId = repository.getTimeZoneId();
        TimeZone zone = zoneId == null || zoneId.isEmpty()
                ? TimeZone.getDefault() : TimeZone.getTimeZone(zoneId);
        return Calendar.getInstance(zone, Locale.getDefault());
    }

    private void saveDatePattern(String language, String value) {
        if (!repository.saveDatePattern(language, value)) return;
        markChanged("date_format");
        showPage(Page.TIME_DATE);
    }

    private void showCustomMessageEditor() {
        // A filled Material text field rather than a bare EditText: the outline, hint and error
        // affordances match every other dialog in the app.
        TextInputLayout field = new TextInputLayout(this, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        field.setHint(getString(R.string.ultimate_custom_message_hint));
        // The two affordances a free-text field earns natively: a clear-text icon (the message is
        // optional, so wiping it is a first-class action) and a counter, so the 200-character cap
        // is something the user can see coming rather than a keystroke that silently stops landing.
        field.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        field.setCounterEnabled(true);
        field.setCounterMaxLength(ClockPreferences.MAX_CUSTOM_MESSAGE_LENGTH);
        TextInputEditText input = new TextInputEditText(field.getContext());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(ClockPreferences.MAX_CUSTOM_MESSAGE_LENGTH)});
        input.setText(repository.getCustomMessage());
        input.setSelection(input.length());
        // LinearLayout params, not FrameLayout's: TextInputLayout is a LinearLayout and hands
        // these straight to its inner input frame, so anything else is a ClassCastException.
        field.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout content = dialogContent();
        content.addView(field, wrapParams());
        new com.clockmods.ultimate.navigation.PredictiveAlertDialogBuilder(this)
                .setTitle(R.string.ultimate_custom_message)
                .setView(content)
                .setNegativeButton(R.string.ultimate_cancel, null)
                .setPositiveButton(R.string.ultimate_apply, (dialog, which) -> {
                    repository.setCustomMessage(input.getText() == null
                            ? "" : input.getText().toString());
                    markChanged("custom_message");
                    showPage(Page.WEATHER);
                })
                .show();
    }

    /**
     * Padded holder for a dialog's custom content. The inset belongs here and not on the field:
     * padding set on a TextInputLayout eats into its own outline box instead of insetting it.
     */
    private LinearLayout dialogContent() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = dp(20);
        content.setPadding(side, dp(4), side, 0);
        return content;
    }

    private String currentDatePattern() {
        return repository.getDatePattern();
    }

    private String weatherLocationSummary() {
        String province = repository.getWeatherProvince();
        String city = repository.getWeatherCity();
        String district = repository.getWeatherDistrict();
        StringBuilder summary = new StringBuilder();
        appendLocationPart(summary, province);
        appendLocationPart(summary, city);
        appendLocationPart(summary, district);
        return summary.length() == 0
                ? getString(R.string.ultimate_weather_location_not_set) : summary.toString();
    }

    private static void appendLocationPart(StringBuilder value, String part) {
        if (part == null || part.length() == 0) return;
        if (value.length() > 0) value.append(" / ");
        value.append(part);
    }

    private String percentSummary(float scale) {
        return getString(R.string.ultimate_percent_value, Math.round(scale * 100f));
    }

    private static String colorSummary(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    private static CharSequence formatMinutes(int minutes) {
        int normalized = ((minutes % (24 * 60)) + 24 * 60) % (24 * 60);
        return ClockTimeText.align(String.format(Locale.getDefault(), "%02d:%02d",
                normalized / 60, normalized % 60));
    }

    private static int indexOfValue(int[] values, int value) {
        for (int index = 0; index < values.length; index++) {
            if (values[index] == value) return index;
        }
        return 0;
    }

    private static int indexOfValue(String[] values, String value) {
        for (int index = 0; index < values.length; index++) {
            if (values[index].equals(value)) return index;
        }
        return 0;
    }

    private static int transitionIndex(String transition) {
        if (ClockPreferences.TRANSITION_SLIDE_UP.equals(transition)) return 1;
        if (ClockPreferences.TRANSITION_SLIDE_DOWN.equals(transition)) return 2;
        if (ClockPreferences.TRANSITION_SCALE.equals(transition)) return 3;
        if (ClockPreferences.TRANSITION_FLIP.equals(transition)) return 4;
        if (ClockPreferences.TRANSITION_SLIDE_RIGHT.equals(transition)) return 5;
        if (ClockPreferences.TRANSITION_SCAN.equals(transition)) return 6;
        return 0;
    }

    private static String transitionForIndex(int index) {
        if (index == 1) return ClockPreferences.TRANSITION_SLIDE_UP;
        if (index == 2) return ClockPreferences.TRANSITION_SLIDE_DOWN;
        if (index == 3) return ClockPreferences.TRANSITION_SCALE;
        if (index == 4) return ClockPreferences.TRANSITION_FLIP;
        if (index == 5) return ClockPreferences.TRANSITION_SLIDE_RIGHT;
        if (index == 6) return ClockPreferences.TRANSITION_SCAN;
        return ClockPreferences.TRANSITION_FADE;
    }

    /** Keep the settings page still while a horizontal slider is dragged. */
    private static void holdScrollWhileTouching(View view) {
        view.setOnTouchListener((target, event) -> {
            int action = event.getActionMasked();
            target.getParent().requestDisallowInterceptTouchEvent(
                    action != android.view.MotionEvent.ACTION_UP
                            && action != android.view.MotionEvent.ACTION_CANCEL);
            return false;
        });
    }

    private static void setViewTreeEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : 0.45f);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                setDescendantsEnabled(group.getChildAt(index), enabled);
            }
        }
    }

    private static void setSwitchPreferenceEnabled(MaterialSwitch control, boolean enabled) {
        View parent = control == null ? null : (View) control.getParent();
        if (parent == null) {
            if (control != null) control.setEnabled(enabled);
            return;
        }
        setViewTreeEnabled(parent, enabled);
    }

    private static void updateWeatherControlsEnabled(View weatherControls, View locationRow,
            boolean manualLocation, boolean weatherEnabled) {
        if (weatherControls == null || locationRow == null) return;
        // Reset the nested row before dimming the whole group so disabled alpha is not compounded.
        setViewTreeEnabled(locationRow, true);
        setViewTreeEnabled(weatherControls, weatherEnabled);
        if (weatherEnabled) setViewTreeEnabled(locationRow, manualLocation);
    }

    private static void setDescendantsEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                setDescendantsEnabled(group.getChildAt(index), enabled);
            }
        }
    }

    private void buildStyleSpecs() {
        styleSpecs.clear();
        for (String installedId : themeLibrary(false).installed()) {
            ClockStyle style = StoreThemes.clock(styleRegistry, installedId, android.os.Build.VERSION.SDK_INT);
            if (!style.getMetadata().supportsApi(android.os.Build.VERSION.SDK_INT)) continue;
            String id = style.getMetadata().getId();
            int nameRes = styleNameResource(id);
            int summaryRes = styleSummaryResource(id);
            String name = nameRes == 0 ? style.getMetadata().getName() : getString(nameRes);
            String summary = summaryRes == 0
                    ? style.getMetadata().getDescription() : getString(summaryRes);
            StoreThemes.Variant variant = StoreThemes.find(id);
            if (variant != null) summary = variant.author + " · v" + variant.version;
            styleSpecs.add(new StyleSpec(style, name, summary));
        }
    }

    private String selectedStyleId() {
        String value = ultimatePreferences.getStyleId();
        return StoreThemes.clock(styleRegistry, value, android.os.Build.VERSION.SDK_INT)
                .getMetadata().getId();
    }

    private void updateStyleCards(String selectedId) {
        for (int i = 0; i < styleCards.size() && i < styleSpecs.size(); i++) {
            MaterialCardView card = styleCards.get(i);
            boolean selected = styleSpecs.get(i).id.equals(selectedId);
            card.setStrokeWidth(dp(selected ? 2 : 1));
            card.setStrokeColor(selected ? primaryColor() : withAlpha(onSurfaceVariantColor(), 0.55f));
            card.setCardBackgroundColor(surfaceContainerColor());
            card.setStateDescription(selected ? getString(R.string.ultimate_style_selected,
                    styleSpecs.get(i).name) : null);
        }
    }

    private static int styleNameResource(String id) {
        if (STYLE_PRO_CLASSIC.equals(id)) return R.string.ultimate_style_pro_classic_name;
        if (STYLE_GLASS_ATELIER.equals(id)) return R.string.ultimate_style_glass_name;
        if (STYLE_NOIR_INSTRUMENT.equals(id)) return R.string.ultimate_style_noir_name;
        if (STYLE_PAPER_STATION.equals(id)) return R.string.ultimate_style_paper_name;
        if (STYLE_ORBIT_NEON.equals(id)) return R.string.ultimate_style_orbit_name;
        if (STYLE_DIGITAL_GRID.equals(id)) return R.string.ultimate_style_grid_name;
        if (STYLE_TYPOGRAPHIC.equals(id)) return R.string.ultimate_style_typographic_name;
        if (UltimateClockStyles.STYLE_DUAL_BLOCKS.equals(id)) return R.string.ultimate_style_dual_blocks_name;
        if (UltimateClockStyles.STYLE_ORBIT.equals(id)) return R.string.ultimate_style_orbit_migrated_name;
        if (UltimateClockStyles.STYLE_BUBBLES.equals(id)) return R.string.ultimate_style_bubbles_name;
        if (UltimateClockStyles.STYLE_BLEND.equals(id)) return R.string.ultimate_style_blend_name;
        if (UltimateClockStyles.STYLE_RIBBON.equals(id)) return R.string.ultimate_style_ribbon_name;
        return 0;
    }

    private static int styleSummaryResource(String id) {
        if (STYLE_PRO_CLASSIC.equals(id)) return R.string.ultimate_style_pro_classic_summary;
        if (STYLE_GLASS_ATELIER.equals(id)) return R.string.ultimate_style_glass_summary;
        if (STYLE_NOIR_INSTRUMENT.equals(id)) return R.string.ultimate_style_noir_summary;
        if (STYLE_PAPER_STATION.equals(id)) return R.string.ultimate_style_paper_summary;
        if (STYLE_ORBIT_NEON.equals(id)) return R.string.ultimate_style_orbit_summary;
        if (STYLE_DIGITAL_GRID.equals(id)) return R.string.ultimate_style_grid_summary;
        if (STYLE_TYPOGRAPHIC.equals(id)) return R.string.ultimate_style_typographic_summary;
        if (UltimateClockStyles.STYLE_DUAL_BLOCKS.equals(id)) return R.string.ultimate_style_dual_blocks_summary;
        if (UltimateClockStyles.STYLE_ORBIT.equals(id)) return R.string.ultimate_style_orbit_migrated_summary;
        if (UltimateClockStyles.STYLE_BUBBLES.equals(id)) return R.string.ultimate_style_bubbles_summary;
        if (UltimateClockStyles.STYLE_BLEND.equals(id)) return R.string.ultimate_style_blend_summary;
        if (UltimateClockStyles.STYLE_RIBBON.equals(id)) return R.string.ultimate_style_ribbon_summary;
        return 0;
    }

    private void launchImagePicker() {
        Intent picker;
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            picker = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
        } else {
            picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*");
        }
        try {
            imagePickerLauncher.launch(picker);
        } catch (RuntimeException ignored) {
            // A device without a document provider simply leaves the previous background intact.
        }
    }

    private void onSubpageClosed(ActivityResult result) {
        if (result.getResultCode() == RESULT_OK) {
            settingsChanged = true;
            Intent data = result.getData();
            if (data != null) {
                String source = data.getStringExtra(EXTRA_CHANGE_SOURCE);
                lastChangeSource = source == null ? "" : source;
            }
        }
        syncExternalChanges();
        if (!isActivityEmbedded()) selectedSubPage = Page.STYLE;
        updateEmbeddingChrome();
        if (settingsChanged) publishResult();
    }

    private void importBackground(Uri uri) {
        imageExecutor.execute(() -> {
            boolean success = false;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input != null) {
                    int longSide = Math.max(getResources().getDisplayMetrics().widthPixels,
                            getResources().getDisplayMetrics().heightPixels);
                    repository.saveImage(input, longSide);
                    success = true;
                }
            } catch (IOException | SecurityException ignored) {
                success = false;
            }
            final boolean imported = success;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (imported) {
                    ultimatePreferences.setBackgroundMode(
                            UltimateClockPreferences.BACKGROUND_MODE_IMAGE);
                    repository.useImage();
                    markChanged("background_image");
                    showPage(Page.BACKGROUND);
                    Toast.makeText(this, R.string.ultimate_background_imported,
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, R.string.ultimate_background_import_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void markChanged(String source) {
        UltimateSettingsChangeTracker.record(this, source);
        settingsChanged = true;
        lastChangeSource = source == null ? "" : source;
        publishResult();
    }

    private void syncExternalChanges() {
        if (UltimateSettingsChangeTracker.revision(this) == settingsRevisionAtOpen) return;
        settingsChanged = true;
        String source = UltimateSettingsChangeTracker.lastSource(this);
        lastChangeSource = source == null ? "" : source;
    }

    private void publishResult() {
        Intent result = new Intent()
                .putExtra(EXTRA_SETTINGS_CHANGED, true)
                .putExtra(EXTRA_STYLE_ID, selectedStyleId())
                .putExtra(EXTRA_CHANGE_SOURCE, lastChangeSource);
        setResult(RESULT_OK, result);
    }

    private int selectableItemBackground() {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return value.resourceId;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams wrapParams() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams topMargin(LinearLayout.LayoutParams params, int margin) {
        params.topMargin = margin;
        return params;
    }

    static int styleGalleryTargetScrollX(int previousScrollX, int cardLeft, int cardWidth,
            int viewportWidth) {
        if (previousScrollX >= 0) return previousScrollX;
        return Math.max(0, cardLeft - Math.max(0, viewportWidth - cardWidth) / 2);
    }

    static int[] clockPreviewViewport(int windowWidth, int windowHeight, int orientation) {
        int width = Math.max(1, windowWidth);
        int height = Math.max(1, windowHeight);
        boolean shouldBePortrait = orientation == ClockPreferences.ORIENTATION_PORTRAIT;
        boolean shouldBeLandscape = orientation == ClockPreferences.ORIENTATION_LANDSCAPE;
        if ((shouldBePortrait && width > height) || (shouldBeLandscape && width < height)) {
            int swap = width;
            width = height;
            height = swap;
        }
        return new int[] {width, height};
    }

    static int[] fitClockPreviewSize(int maxWidth, int maxHeight,
            int viewportWidth, int viewportHeight) {
        int widthLimit = Math.max(1, maxWidth);
        int heightLimit = Math.max(1, maxHeight);
        int width = Math.max(1, viewportWidth);
        int height = Math.max(1, viewportHeight);
        int widthAtHeightLimit = Math.max(1,
                (int) Math.round(heightLimit * (double) width / height));
        if (widthAtHeightLimit <= widthLimit) {
            return new int[] {widthAtHeightLimit, heightLimit};
        }
        int heightAtWidthLimit = Math.max(1,
                (int) Math.round(widthLimit * (double) height / width));
        return new int[] {widthLimit, Math.min(heightLimit, heightAtWidthLimit)};
    }

    static boolean shouldShowSecondMotionControls(ClockStyle style) {
        if (style == null) return false;
        return style.getMetadata().getKind()
                != ClockStyleMetadata.Kind.DIGITAL
                && style.getMetadata().getCapabilities().supports(
                        ClockStyleCapabilities.Capability.SECONDS);
    }

    private LinearLayout.LayoutParams bottomMargin(LinearLayout.LayoutParams params, int margin) {
        params.bottomMargin = margin;
        return params;
    }

    private int surfaceColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface,
                Color.rgb(20, 20, 22));
    }

    private int surfaceContainerColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant,
                Color.rgb(38, 38, 42));
    }

    private int settingsHomeCanvasColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface,
                Color.rgb(16, 20, 24));
    }

    private int settingsHomeContainerColor() {
        return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceBright,
                Color.rgb(54, 57, 62));
    }

    private int settingsHomeSelectedColor() {
        return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceContainer,
                Color.rgb(29, 32, 36));
    }

    private int onSurfaceColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface,
                Color.WHITE);
    }

    private int onSurfaceVariantColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant,
                Color.LTGRAY);
    }

    private int primaryColor() {
        return MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary,
                Color.rgb(120, 190, 255));
    }

    private int errorColor() {
        return MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError,
                Color.rgb(255, 138, 128));
    }

    private int primaryContainerColor() {
        return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorPrimaryContainer,
                Color.rgb(31, 83, 124));
    }

    private int onPrimaryContainerColor() {
        return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnPrimaryContainer,
                Color.rgb(205, 230, 255));
    }

    private static int withAlpha(int color, float alpha) {
        return Color.argb(Math.round(Color.alpha(color) * alpha), Color.red(color),
                Color.green(color), Color.blue(color));
    }

    private enum RowPosition {
        SINGLE,
        FIRST,
        MIDDLE,
        LAST
    }

    private static final class NavigationGroup {
        final LinearLayout container;
        final List<NavigationItem> items = new ArrayList<>();

        NavigationGroup(LinearLayout container) {
            this.container = container;
        }
    }

    private static final class NavigationItem {
        final LinearLayout row;
        final TextView title;
        final TextView summary;
        final ImageView leadingIcon;
        RowPosition position = RowPosition.SINGLE;

        NavigationItem(LinearLayout row, TextView title, TextView summary,
                ImageView leadingIcon) {
            this.row = row;
            this.title = title;
            this.summary = summary;
            this.leadingIcon = leadingIcon;
        }
    }

    private static final class StyleSpec {
        final ClockStyle style;
        final String id;
        final String name;
        final String summary;

        StyleSpec(ClockStyle style, String name, String summary) {
            this.style = style;
            this.id = style.getMetadata().getId();
            this.name = name;
            this.summary = summary;
        }
    }

    /** Fixed-time preview rendered by the same SDK renderer used on the live clock. */
    private final class UltimateThemePreviewView extends View {
        private final ClockStyle style;
        // Each card previews its own style, so each carries the font chosen for that style rather
        // than the one the gallery happens to have selected.
        private final ClockTypography typography = new ClockTypography();
        private final String scopeId;
        private final int[] clockViewport;
        private ClockThemeTokens previewTokens;
        private ClockBackground previewBackground;
        private Consumer<Boolean> blurLoadingListener;
        private Future<?> blurTask;
        private int blurGeneration;
        private boolean awaitingBackground;
        private int targetViewportWidth;
        private int targetViewportHeight;
        private int maxPreviewHeight;

        UltimateThemePreviewView(Context context, ClockStyle style) {
            super(context);
            this.style = style;
            if (!detailPreviewsReady) detailPreviews.add(this);
            this.scopeId = style.getMetadata().getId();
            Rect bounds = WindowMetricsCalculator.getOrCreate()
                    .computeMaximumWindowMetrics(UltimateSettingsActivity.this).getBounds();
            clockViewport = clockPreviewViewport(bounds.width(), bounds.height(), repository.getScreenOrientation());
            previewTokens = ClockPalette.supports(scopeId)
                    ? ultimatePreferences.getPalette(scopeId).applyTo(style.getThemeTokens())
                    : style.getThemeTokens();
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void setPalette(ClockPalette palette) {
            previewTokens = palette.applyTo(style.getThemeTokens());
            typography.invalidate();
            prepareBlur();
            invalidate();
        }

        void setBlurLoadingListener(Consumer<Boolean> listener) {
            blurLoadingListener = listener;
        }

        void setAwaitingBackground(boolean awaiting) {
            awaitingBackground = awaiting;
            prepareBlur();
        }

        void setPreviewBackground(ClockBackground background) {
            previewBackground = background;
            awaitingBackground = false;
            prepareBlur();
            invalidate();
        }

        private void prepareBlur() {
            int generation = ++blurGeneration;
            if (blurTask != null) blurTask.cancel(false);
            if (!previewTokens.isGaussianBlur()) {
                reportBlurLoading(false);
                return;
            }
            if (awaitingBackground) {
                reportBlurLoading(true);
                return;
            }
            Bitmap image = previewBackground == null ? null : previewBackground.getBitmap();
            if (image == null || image.isRecycled()) {
                reportBlurLoading(false);
                return;
            }
            int strength = previewTokens.getBlurStrength();
            if (GaussianGlass.isPrepared(image, strength)) {
                reportBlurLoading(false);
                return;
            }
            reportBlurLoading(true);
            blurTask = imageExecutor.submit(() -> {
                try {
                    GaussianGlass.prepare(image, strength);
                } catch (RuntimeException | OutOfMemoryError ignored) {
                    // Keep the preview responsive and show the unblurred card on failure.
                }
                runOnUiThread(() -> {
                    if (generation != blurGeneration || isDestroyed()) return;
                    reportBlurLoading(false);
                    invalidate();
                });
            });
        }

        private void reportBlurLoading(boolean loading) {
            if (blurLoadingListener != null) blurLoadingListener.accept(loading);
        }

        void setTargetViewport(int width, int height, int maxHeight) {
            targetViewportWidth = Math.max(1, width);
            targetViewportHeight = Math.max(1, height);
            maxPreviewHeight = Math.max(1, maxHeight);
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (targetViewportWidth <= 0 || targetViewportHeight <= 0) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                return;
            }
            int widthMode = MeasureSpec.getMode(widthMeasureSpec);
            int heightMode = MeasureSpec.getMode(heightMeasureSpec);
            int maxWidth = widthMode == MeasureSpec.UNSPECIFIED
                    ? targetViewportWidth : MeasureSpec.getSize(widthMeasureSpec);
            int maxHeight = maxPreviewHeight;
            if (heightMode != MeasureSpec.UNSPECIFIED) {
                maxHeight = Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
            }
            int[] size = fitClockPreviewSize(maxWidth, maxHeight,
                    targetViewportWidth, targetViewportHeight);
            setMeasuredDimension(resolveSize(size[0], widthMeasureSpec),
                    resolveSize(size[1], heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (getWidth() <= 0 || getHeight() <= 0) return;
            if (!detailPreviewsReady) { canvas.drawColor(previewTokens.getBackgroundStartColor()); return; }
            // The thumbnail is a scaled clock, not a tiny clock window. Passing card pixels
            // to the responsive renderer would replace every theme with its compact fallback.
            int renderWidth = targetViewportWidth > 0 ? targetViewportWidth : clockViewport[0];
            int renderHeight = targetViewportHeight > 0 ? targetViewportHeight : clockViewport[1];
            Calendar calendar = Calendar.getInstance(TimeZone.getDefault(), Locale.getDefault());
            calendar.set(2026, Calendar.JUNE, 18, 10, 9, 36);
            calendar.set(Calendar.MILLISECOND, 0);
            ClockState state = ClockState.builder(calendar.getTimeInMillis())
                    .timeZone(calendar.getTimeZone())
                    .locale(Locale.getDefault())
                    .use24Hour(true)
                    .showSeconds(true)
                    .secondHandMotion(ClockState.SecondHandMotion.TICK)
                    .dateText(DateFormatter.format(repository.getDatePattern(),
                            calendar, LocaleManager.dateLang(repository.getClockLanguage())))
                    .timeZoneText("")
                    .weatherText("24℃")
                    .timeScale(repository.getTimeFontScale(scopeId)
                            / ClockPreferences.DEFAULT_TIME_FONT_SCALE)
                    .dateScale(repository.getDateFontScale(scopeId))
                    .supportingScale(repository.getSupportingFontScale(scopeId))
                    .build();
            ClockRenderContext context = new ClockRenderContext(0f, 0f, renderWidth, renderHeight,
                    getResources().getDisplayMetrics().density,
                    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f,
                            getResources().getDisplayMetrics()),
                    calendar.getTimeInMillis(), previewBackground);
            int saveCount = canvas.save();
            try {
                float scale = Math.min(getWidth() / (float) renderWidth, getHeight() / (float) renderHeight);
                canvas.drawColor(previewTokens.getBackgroundStartColor());
                canvas.translate((getWidth() - renderWidth * scale) / 2f,
                        (getHeight() - renderHeight * scale) / 2f);
                canvas.scale(scale, scale);
                style.getRenderer().render(canvas, context, state,
                        typography.apply(getContext(), previewTokens, scopeId,
                                repository.getRenderFontFamily(scopeId),
                                repository.getFontWeight(scopeId)));
            } finally {
                canvas.restoreToCount(saveCount);
            }
        }
    }

    /** Thin wrapper: the drawing itself lives with the compositions, in CalendarPreviewPainter. */
    private final class CalendarThemePreviewView extends View {
        private final CalendarPreviewPainter painter;
        private final ClockPreferences preferences;

        CalendarThemePreviewView(Context context, CalendarStyle style) {
            super(context);
            if (!detailPreviewsReady) detailPreviews.add(this);
            preferences = new ClockPreferences(context);
            painter = new CalendarPreviewPainter(style,
                    context.getResources().getDisplayMetrics().density);
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            painter.setBounds(width, height);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!detailPreviewsReady) return;
            painter.setChineseCalendarEnabled(preferences.isChineseCalendarEnabled());
            painter.draw(canvas, getWidth(), getHeight());
        }
    }
}
