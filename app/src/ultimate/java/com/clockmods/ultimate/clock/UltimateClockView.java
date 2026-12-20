package com.clockmods.ultimate.clock;

import com.clockmods.ultimate.themes.StoreThemes;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.MotionEvent;
import android.view.GestureDetector;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import com.clockmods.R;
import com.clockmods.LocaleManager;
import com.clockmods.background.BackgroundDimSchedule;
import com.clockmods.background.BackgroundRepository;
import com.clockmods.background.ClockPreferences;
import com.clockmods.background.FontCatalog;
import com.clockmods.calendar.LunarCalendar;
import com.clockmods.sdk.clock.ClockBackground;
import com.clockmods.sdk.clock.ClockOverlayBounds;
import com.clockmods.sdk.clock.ClockRenderContext;
import com.clockmods.sdk.clock.ClockState;
import com.clockmods.sdk.clock.MessageMarqueeLayout;
import com.clockmods.sdk.clock.WeatherCarousel;
import com.clockmods.sdk.clock.ClockStyle;
import com.clockmods.sdk.clock.ClockStyleCapabilities;
import com.clockmods.sdk.clock.ClockStyleMetadata;
import com.clockmods.sdk.clock.ClockStyleRegistry;
import com.clockmods.sdk.clock.ClockThemeTokens;
import com.clockmods.sdk.clock.WorldClockEntry;
import com.clockmods.time.NetworkTimeProvider;
import com.clockmods.ui.ClockDigitTransitionTiming;
import com.clockmods.ui.DateFormatter;
import com.clockmods.weather.WeatherModels;
import com.clockmods.weather.WeatherModels.WeatherState;
import com.clockmods.weather.WeatherTemperatureFormatter;
import java.io.IOException;
import java.util.Calendar;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lifecycle-aware host for SDK clock styles. Styles draw only through the Canvas contract; this
 * class owns time, preferences, accessibility, and foreground/background frame scheduling.
 */
public class UltimateClockView extends FrameLayout {
    private static final long MILLIS_PER_SECOND = 1000L;
    private static final long MINUTE_REFRESH_MILLIS = 60_000L;
    private static final long WEATHER_DETAIL_HOLD_MILLIS = 3_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!shouldRunFrames()) return;
            invalidate();
            scheduleNextFrame();
        }
    };

    private ClockStyleRegistry styleRegistry;
    private UltimateClockPreferences preferences;
    private String styleId = UltimateClockPreferences.DEFAULT_STYLE_ID;
    private ClockState.SecondHandMotion secondHandMotion =
            UltimateClockPreferences.DEFAULT_SECOND_HAND_MOTION;
    private String backgroundMode = UltimateClockPreferences.DEFAULT_BACKGROUND_MODE;
    private boolean showSeconds = true;
    private boolean animateDigits;
    private ClockState.TimeTransition digitTransition = ClockState.TimeTransition.FADE;
    private ClockDigitTransitionTracker digitTracker = new ClockDigitTransitionTracker();
    private long transitionTimeKey = -1L;
    private long transitionStartedUptime;
    private boolean use24Hour;
    private Locale locale;
    private TimeZone timeZone;
    private String customDateText = "";
    private String customTimeZoneText = "";
    private String weatherText = "";
    private String customMessage = "";
    private String statusText = "";
    // Weather-only carousel: the summary followed by each detail metric (or a loading/error
    // message). The user's message is appended as the final rotation item by
    // {@link #rebuildWeatherCarousel()}.
    private final List<String> weatherItems = new ArrayList<String>();
    private final List<String> weatherCarousel = new ArrayList<String>();
    private WeatherCarousel carousel = new WeatherCarousel(new ArrayList<>(), false);
    private final MessageMarqueeLayout messageLayout = new MessageMarqueeLayout();
    private long weatherTransitionStartedUptime;
    private String previousWeatherText = "";
    private ClockState.TimeTransition weatherTransition = ClockState.TimeTransition.FADE;
    private boolean messageActive;
    private boolean messageContinuous;
    private String lastContentDescription;
    private BackgroundRepository backgroundRepository;
    private final ClockTypography typography = new ClockTypography();
    private ClockThemeTokens paletteTokens;
    private WorldClockRepository worldClockRepository;
    private List<WorldClockEntry> worldClocks = new ArrayList<WorldClockEntry>();
    private final HorizontalScrollView worldClockScroller;
    private final View worldClockCards;
    private ClockState worldClockState;
    private ClockRenderContext worldClockContext;
    private ClockThemeTokens worldClockTheme;
    private GestureDetector gestureDetector;
    private boolean controlGesture;
    private String fontFamily = ClockPreferences.DEFAULT_FONT_FAMILY;
    private int fontWeight = FontCatalog.DEFAULT_WEIGHT;
    private float timeScale = 1f;
    private float dateScale = 1f;
    private float supportingScale = 1f;
    private final Object workerLock = new Object();
    private ExecutorService imageExecutor;
    private NetworkTimeProvider networkTimeProvider;
    private Bitmap backgroundBitmap;
    private int loadedWidth;
    private int loadedHeight;
    private String datePattern = ClockPreferences.DEFAULT_DATE_PATTERN_CN;
    private DateFormatter.Lang dateLanguage = DateFormatter.Lang.CHINESE;
    private boolean showLunar;
    private boolean requestedRunning;
    private boolean attached;
    private boolean windowVisible = true;
    private boolean windowFocused = true;
    private float bottomOverlayInset;
    private int contentInsetLeft;
    private int contentInsetTop;
    private int contentInsetRight;
    private int contentInsetBottom;
    private ClockOverlayBounds statusOverlay;
    private StatusOverlayPlateListener statusOverlayPlateListener;
    private boolean statusOverlayBlurred;
    private int statusOverlayContent;
    private boolean statusOverlayPlatePosted;

    /**
     * Notified when the plate drawn behind the host's status overlay changes.
     *
     * <p>A face rendering with Gaussian blur frosted every other surface it owns, so it draws the
     * capsule's plate too and the host has to get out of the way. Which of the two is standing
     * depends on state the host cannot see — whether the background bitmap has arrived, whether the
     * user turned blur on — so the view reports it instead of the host guessing.</p>
     */
    public interface StatusOverlayPlateListener {
        /**
         * @param blurred     true when this frame drew a frosted plate, so the host must drop its
         *                    own capsule and let it show through
         * @param contentColor the colour the overlay's own content reads on, or 0 when there is no
         *                    plate
         */
        void onStatusOverlayPlate(boolean blurred, int contentColor);
    }

    public UltimateClockView(Context context) {
        this(context, null);
    }

    public UltimateClockView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        worldClockScroller = new HorizontalScrollView(context) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) {
                return hasScrollableCities() && super.onInterceptTouchEvent(event);
            }

            @Override public boolean onTouchEvent(MotionEvent event) {
                return hasScrollableCities() && super.onTouchEvent(event);
            }

            private boolean hasScrollableCities() {
                return canScrollHorizontally(-1) || canScrollHorizontally(1);
            }

            @Override protected void onScrollChanged(int x, int y, int oldX, int oldY) {
                super.onScrollChanged(x, y, oldX, oldY);
                // Scrolling normally only moves the child's cached display list. Glass needs a
                // fresh sample at its new position on every drag/fling frame, even with seconds off.
                if (getChildCount() > 0) getChildAt(0).invalidate();
            }
        };
        worldClockScroller.setHorizontalScrollBarEnabled(false);
        worldClockScroller.setHorizontalFadingEdgeEnabled(false);
        worldClockScroller.setClipToPadding(false);
        worldClockScroller.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        worldClockCards = new View(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = (int) Math.ceil(UltimateClockStyles.worldClockContentWidth(
                        worldClocks.size(), contentWidth(), contentHeight(),
                        getResources().getDisplayMetrics().density));
                setMeasuredDimension(width, MeasureSpec.getSize(heightSpec));
            }

            @Override protected void onDraw(Canvas canvas) {
                if (worldClockState != null && worldClockContext != null) {
                    UltimateClockStyles.drawWorldClockCards(canvas, worldClockContext,
                            worldClockState, worldClockTheme, getHeight(),
                            worldClockScroller.getLeft() + getLeft() - worldClockScroller.getScrollX(),
                            worldClockScroller.getTop() + getTop() - worldClockScroller.getScrollY());
                }
            }
        };
        worldClockScroller.addView(worldClockCards, new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        addView(worldClockScroller, new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        styleRegistry = UltimateClockStyles.sharedRegistry();
        preferences = new UltimateClockPreferences(context);
        locale = Locale.getDefault();
        timeZone = TimeZone.getDefault();
        use24Hour = DateFormat.is24HourFormat(context);
        reloadPreferences();
        setFocusable(true);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    /** Applies the shared Ultimate settings contract without replacing the host registry. */
    public final void reloadPreferences() {
        if (preferences == null) return;
        String previousStyleId = styleId;
        styleId = preferences.getStyleId();
        org.mods.themes.StudioSurface.bind(this,styleId,StoreThemes.version(styleId));
        secondHandMotion = preferences.getSecondHandMotion();
        backgroundMode = preferences.getBackgroundMode();
        reloadDigitTransition();
        reloadWeatherTransition();
        if (!styleId.equals(previousStyleId)) resetDigitTransition();
        if (worldClockRepository == null) {
            worldClockRepository = new WorldClockRepository(getContext());
        }
        ClockStyle resolved = styleRegistry.resolveForApi(StoreThemes.renderer(styleId), Build.VERSION.SDK_INT);
        worldClocks = worldClockRepository.isEnabled()
                && resolved.getMetadata().getCapabilities().supports(
                ClockStyleCapabilities.Capability.WORLD_CLOCK)
                ? worldClockRepository.getSelected() : new ArrayList<WorldClockEntry>();
        worldClockScroller.scrollTo(0, 0);
        worldClockScroller.setVisibility(worldClocks.isEmpty() ? GONE : VISIBLE);
        requestLayout();
        reloadTypography();
        invalidateAndReschedule();
    }

    /**
     * Reads the font chosen for the current style. Done here rather than in {@code onDraw} so no
     * frame ever touches SharedPreferences; the style id is part of the key, so switching styles
     * has to re-read it.
     */
    private void reloadTypography() {
        BackgroundRepository repository = backgroundRepository != null
                ? backgroundRepository : new BackgroundRepository(getContext());
        fontFamily = repository.getRenderFontFamily(styleId);
        fontWeight = repository.getFontWeight(styleId);
        timeScale = repository.getTimeFontScale(styleId)
                / ClockPreferences.DEFAULT_TIME_FONT_SCALE;
        dateScale = repository.getDateFontScale(styleId);
        supportingScale = repository.getSupportingFontScale(styleId);
        ClockThemeTokens base = styleRegistry.resolveForApi(StoreThemes.renderer(styleId), Build.VERSION.SDK_INT).getThemeTokens();
        paletteTokens = ClockPalette.supports(styleId)
                ? preferences.getPalette(styleId).applyTo(base) : base;
        typography.invalidate();
    }

    public void setPreferences(UltimateClockPreferences value) {
        if (value == null) throw new IllegalArgumentException("preferences must not be null");
        preferences = value;
        reloadPreferences();
    }

    public UltimateClockPreferences getPreferences() {
        return preferences;
    }

    public void setStyleRegistry(ClockStyleRegistry registry) {
        if (registry == null || registry.size() == 0) {
            throw new IllegalArgumentException("A non-empty style registry is required");
        }
        styleRegistry = registry;
        reloadTypography();
        invalidate();
    }

    public ClockStyleRegistry getStyleRegistry() {
        return styleRegistry;
    }

    public void setStyleId(String value) {
        String previousStyleId = styleId;
        styleId = value == null ? UltimateClockPreferences.DEFAULT_STYLE_ID : value.trim();
        if (styleId.length() == 0) styleId = UltimateClockPreferences.DEFAULT_STYLE_ID;
        if (preferences != null) preferences.setStyleId(styleId);
        reloadDigitTransition();
        reloadWeatherTransition();
        if (!styleId.equals(previousStyleId)) resetDigitTransition();
        reloadTypography();
        requestLayout();
        invalidate();
    }

    public String getStyleId() {
        return styleId;
    }

    public void setSecondHandMotion(ClockState.SecondHandMotion value) {
        secondHandMotion = value == null ? ClockState.SecondHandMotion.TICK : value;
        if (preferences != null) preferences.setSecondHandMotion(secondHandMotion);
        invalidateAndReschedule();
    }

    public ClockState.SecondHandMotion getSecondHandMotion() {
        return secondHandMotion;
    }

    public void setShowSeconds(boolean show) {
        showSeconds = show;
        invalidateAndReschedule();
    }

    public boolean isShowSeconds() {
        return showSeconds;
    }

    public void setUse24Hour(boolean use24Hour) {
        this.use24Hour = use24Hour;
        invalidate();
    }

    public boolean isUse24Hour() {
        return use24Hour;
    }

    public void setLocale(Locale value) {
        locale = value == null ? Locale.getDefault() : value;
        invalidate();
    }

    public Locale getLocale() {
        return locale;
    }

    public void setTimeZone(TimeZone value) {
        timeZone = value == null ? TimeZone.getDefault() : (TimeZone) value.clone();
        invalidate();
    }

    public void setTimeZoneId(String id) {
        if (id == null || id.trim().length() == 0) setTimeZone(TimeZone.getDefault());
        else setTimeZone(TimeZone.getTimeZone(id.trim()));
    }

    public TimeZone getTimeZone() {
        return (TimeZone) timeZone.clone();
    }

    /** An empty value restores automatic locale-aware date formatting. */
    public void setDateText(String value) {
        customDateText = value == null ? "" : value.trim();
        invalidate();
    }

    public void setTimeZoneText(String value) {
        customTimeZoneText = value == null ? "" : value.trim();
        invalidate();
    }

    public void setWeatherText(String value) {
        setWeatherMessage(value == null ? "" : value.trim());
        invalidate();
    }

    public void setStatusText(String value) {
        statusText = value == null ? "" : value.trim();
        invalidate();
    }

    /** Compatibility bridge for the existing weather controller used by the Ultimate fragment. */
    public void setWeatherState(WeatherState state) {
        if (state == null) {
            weatherItems.clear();
            weatherText = "";
            rebuildWeatherCarousel();
            invalidateAndReschedule();
            return;
        }
        if (state.data != null) {
            WeatherModels.WeatherDisplayData data = state.data;
            StringBuilder text = new StringBuilder();
            String location = WeatherModels.locationText(data.city, data.district);
            appendPart(text, location);
            appendPart(text, WeatherTemperatureFormatter.format(data.temperature,
                    weatherTemperatureUnit()));
            appendPart(text, data.text);
            String summary = text.toString();
            List<String> items = new ArrayList<String>();
            items.add(summary);
            if (data.detail != null) {
                items.addAll(data.detail.carouselItems(detailLabels(),
                        weatherTemperatureUnit()));
            }
            weatherItems.clear();
            weatherItems.addAll(items);
            weatherText = summary;
        } else {
            weatherItems.clear();
            if (state.message != null && state.message.length() > 0) {
                weatherItems.add(state.message);
            }
            weatherText = state.message == null ? "" : state.message;
        }
        rebuildWeatherCarousel();
        invalidateAndReschedule();
    }

    public void setWeatherMessage(String message) {
        weatherItems.clear();
        if (message != null && message.length() > 0) weatherItems.add(message);
        weatherText = message == null ? "" : message;
        rebuildWeatherCarousel();
        invalidateAndReschedule();
    }

    /** The rotation is the weather items followed by the user's message as its own field. */
    private void rebuildWeatherCarousel() {
        weatherCarousel.clear();
        weatherCarousel.addAll(weatherItems);
        if (customMessage.length() > 0) weatherCarousel.add(customMessage);
        resetWeatherTransition();
    }

    /** Localized labels/units for the detailed weather carousel (follows interface language). */
    private WeatherModels.WeatherDetail.DetailLabels detailLabels() {
        return new WeatherModels.WeatherDetail.DetailLabels(
                getContext().getString(R.string.weather_feels_format),
                getContext().getString(R.string.weather_humidity_format),
                getContext().getString(R.string.weather_wind_scale_format),
                getContext().getString(R.string.weather_precip_format),
                getContext().getString(R.string.weather_air_format),
                getContext().getString(R.string.weather_warning_suffix));
    }

    private String weatherTemperatureUnit() {
        return backgroundRepository == null
                ? new ClockPreferences(getContext()).getWeatherTemperatureUnit()
                : backgroundRepository.getWeatherTemperatureUnit();
    }

    /** Reserves room for a host overlay without shrinking the rendered background. */
    public void setBottomOverlayInset(float inset) {
        bottomOverlayInset = Math.max(0f, inset);
        requestLayout();
        invalidate();
    }

    /** Reserves a cutout-safe content rectangle without shrinking the background image. */
    public void setContentInsets(int left, int top, int right, int bottom) {
        left = Math.max(0, left);
        top = Math.max(0, top);
        right = Math.max(0, right);
        bottom = Math.max(0, bottom);
        if (contentInsetLeft == left && contentInsetTop == top
                && contentInsetRight == right && contentInsetBottom == bottom) return;
        contentInsetLeft = left;
        contentInsetTop = top;
        contentInsetRight = right;
        contentInsetBottom = bottom;
        requestLayout();
        invalidate();
    }

    private int contentWidth() {
        return Math.max(1, getMeasuredWidth() - contentInsetLeft - contentInsetRight);
    }

    private int contentHeight() {
        return Math.max(1, getMeasuredHeight() - contentInsetTop - contentInsetBottom);
    }

    /**
     * Reports the box a host overlay occupies — the status capsule — so a style keeps its own
     * metadata clear of it. Like the bottom inset this only moves content; the background still
     * covers the whole view. Pass {@code null} when nothing is overlaid.
     */
    public void setStatusOverlay(ClockOverlayBounds bounds) {
        if (bounds == null ? statusOverlay == null : bounds.equals(statusOverlay)) return;
        statusOverlay = bounds;
        invalidate();
    }

    /** Observes whether the view, not the host, is drawing the overlay's frosted plate. */
    public void setStatusOverlayPlateListener(StatusOverlayPlateListener listener) {
        statusOverlayPlateListener = listener;
    }

    /** The background repository still supplies clock settings; style renderers own their surface. */
    public void setBackgroundRepository(BackgroundRepository repository) {
        backgroundRepository = repository;
        if (repository != null) {
            reloadTypography();
            setShowSeconds(repository.isShowSeconds());
            setUse24Hour(repository.isUse24Hour());
            String zone = repository.getTimeZoneId();
            setTimeZoneId(zone);
            String language = repository.getClockLanguage();
            boolean english = ClockPreferences.LANGUAGE_ENGLISH.equals(language);
            setLocale(com.clockmods.LocaleManager.resolveLocale(repository.getClockLanguage()));
            dateLanguage = LocaleManager.dateLang(language);
            datePattern = repository.getDatePattern();
            showLunar = repository.isShowLunarInApp();
            customDateText = "";
            setStatusText("");
            String message = repository.getCustomMessage();
            customMessage = message == null ? "" : message.trim();
            rebuildWeatherCarousel();
            configureNetworkTime(repository);
        }
        reloadPreferences();
        requestBackgroundReload();
        invalidate();
    }

    public BackgroundRepository getBackgroundRepository() {
        return backgroundRepository;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        synchronized (workerLock) {
            attached = true;
            imageExecutor = Executors.newSingleThreadExecutor();
            networkTimeProvider = new NetworkTimeProvider();
        }
        if (backgroundRepository != null) configureNetworkTime(backgroundRepository);
        requestBackgroundReload();
        updateFrameLoop();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        cancelTicker();
        ExecutorService executor;
        NetworkTimeProvider provider;
        synchronized (workerLock) {
            executor = imageExecutor;
            imageExecutor = null;
            provider = networkTimeProvider;
            networkTimeProvider = null;
        }
        if (executor != null) executor.shutdownNow();
        if (provider != null) provider.shutdown();
        replaceBackgroundBitmap(null, 0, 0);
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width != loadedWidth || height != loadedHeight) requestBackgroundReload();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        windowVisible = visibility == View.VISIBLE;
        updateFrameLoop();
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        windowFocused = hasWindowFocus;
        updateFrameLoop();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (changedView == this) {
            windowVisible = visibility == View.VISIBLE;
            updateFrameLoop();
        }
    }

    /** Starts frame delivery; callers should pair this with {@link #stop()} from onPause. */
    public void start() {
        requestedRunning = true;
        updateFrameLoop();
    }

    /** Stops all scheduled invalidations immediately. */
    public void stop() {
        requestedRunning = false;
        cancelTicker();
        resetDigitTransition();
    }

    public boolean isRunning() {
        return requestedRunning && shouldRunFrames();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (StoreThemes.studio(styleId) && getChildAt(getChildCount()-1) instanceof org.mods.themes.StudioSurface) return;
        if (getWidth() <= 0 || getHeight() <= 0) return;
        long now = currentTimeMillis();
        ClockStyle style = styleRegistry.resolveForApi(StoreThemes.renderer(styleId), Build.VERSION.SDK_INT);
        ClockState.SecondHandMotion motion = resolveSecondHandMotion(
                style, showSeconds, secondHandMotion);
        boolean supportsDigitTransition = style.getMetadata().getCapabilities().supports(
                ClockStyleCapabilities.Capability.DIGIT_TRANSITION);
        long timeKey = showSeconds && style.getMetadata().getCapabilities().supports(
                ClockStyleCapabilities.Capability.SECONDS) ? now / MILLIS_PER_SECOND
                : now / MINUTE_REFRESH_MILLIS;
        long uptime = SystemClock.uptimeMillis();
        if (transitionTimeKey != timeKey) {
            boolean adjacentTick = transitionTimeKey >= 0L && timeKey == transitionTimeKey + 1L;
            transitionTimeKey = timeKey;
            transitionStartedUptime = animateDigits && supportsDigitTransition && adjacentTick
                    ? uptime : 0L;
            if (transitionStartedUptime > 0L && shouldRunFrames()) {
                cancelTicker();
                postOnAnimation(ticker);
            }
        }
        float transitionProgress = transitionStartedUptime == 0L ? 1f
                : Math.min(1f, (uptime - transitionStartedUptime)
                        / (float) transitionDurationMillis(digitTransition));
        if (transitionProgress >= 1f) transitionStartedUptime = 0L;
        // The supporting line rotates its weather summary, detail items and the user's message.
        // Each item holds for its own duration (longer for a message that has to scroll through),
        // then a change is animated with the carousel's own transition, which the user tunes apart
        // from the digits.
        long weatherDuration = weatherTransitionDurationMillis(weatherTransition);
        if (carousel.advance(uptime, messageLayout.displayMillis, weatherDuration)) {
            weatherTransitionStartedUptime = uptime;
            previousWeatherText = carousel.previous;
            if (shouldRunFrames()) { cancelTicker(); postOnAnimation(ticker); }
        }
        weatherText = carousel.text();
        messageActive = carousel.messageActive();
        messageContinuous = carousel.continuous();
        float weatherProgress = weatherTransitionStartedUptime == 0L ? 1f
                : Math.min(1f, (uptime - weatherTransitionStartedUptime) / (float) weatherDuration);
        if (weatherProgress >= 1f) weatherTransitionStartedUptime = 0L;
        long messageElapsed = messageActive ? carousel.elapsed(uptime) : 0L;
        ClockState state = ClockState.builder(now)
                .timeZone(timeZone)
                .locale(locale)
                .use24Hour(use24Hour)
                .showSeconds(showSeconds)
                .secondHandMotion(motion)
                .dateText(dateText(now))
                // The main face no longer exposes a GMT/zone badge. The actual zone remains in
                // the accessibility description and in the world-clock editor.
                .timeZoneText("")
                .weatherText(weatherText)
                .statusText(statusText)
                .worldClocks(worldClocks)
                .timeScale(timeScale)
                .dateScale(dateScale)
                .supportingScale(supportingScale)
                .timeTransition(digitTransition)
                .timeTransitionProgress(digitTransition == ClockState.TimeTransition.SCAN
                        ? transitionProgress
                        : ClockDigitTransitionTiming.easeOutCubic(transitionProgress))
                .weatherTransition(weatherTransition)
                .previousWeatherText(previousWeatherText)
                .weatherTransitionProgress(weatherProgress)
                .previousMessageActive(carousel.previousMessage)
                .previousMessageScrollElapsedMillis(carousel.previousMessageElapsed)
                .messageActive(messageActive)
                .messageContinuous(messageContinuous)
                .messageScrollElapsedMillis(messageElapsed)
                .build();
        float right = Math.max(contentInsetLeft, getWidth() - contentInsetRight);
        float bottom = Math.max(contentInsetTop, getHeight() - contentInsetBottom);
        ClockRenderContext renderContext = new ClockRenderContext(
                contentInsetLeft, contentInsetTop, right, bottom,
                getResources().getDisplayMetrics().density,
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f,
                            getResources().getDisplayMetrics()), now,
                createBackground(now), bottomOverlayInset, 0f, true, statusOverlay,
                new ClockOverlayBounds(0f, 0f, getWidth(), getHeight()));
        ClockThemeTokens theme = typography.apply(getContext(), paletteTokens, styleId,
                fontFamily, fontWeight);
        worldClockState = state;
        worldClockContext = renderContext;
        worldClockTheme = theme;
        worldClockCards.invalidate();
        int saveCount = canvas.save();
        try {
            UltimateClockStyles.renderWithDigitTracker((c, rc, st, th) ->
                    UltimateClockStyles.renderWithMessageLayout(style.getRenderer(), c, rc, st, th, messageLayout), canvas,
                    renderContext, state, theme,
                    animateDigits && supportsDigitTransition ? digitTracker : null);
        } finally {
            canvas.restoreToCount(saveCount);
        }
        drawStatusOverlayPlate(canvas, renderContext, theme);
        updateContentDescription(state, style);
    }

    /** A sweep covers ground, so it is given longer than the in-place transitions. */
    private static long transitionDurationMillis(ClockState.TimeTransition transition) {
        if (transition == ClockState.TimeTransition.SCAN) {
            return ClockDigitTransitionTiming.SCAN_DURATION_MILLIS;
        }
        if (transition == ClockState.TimeTransition.SLIDE_RIGHT) {
            return ClockDigitTransitionTiming.SLIDE_DURATION_MILLIS;
        }
        return ClockDigitTransitionTiming.DURATION_MILLIS;
    }

    /**
     * The carousel line sweeps a whole sentence where the clock sweeps one glyph, so it is given
     * its own, longer run instead of finishing in step with the digits.
     */
    private static long weatherTransitionDurationMillis(ClockState.TimeTransition transition) {
        if (transition == ClockState.TimeTransition.SCAN) {
            return ClockDigitTransitionTiming.SCAN_DURATION_MILLIS;
        }
        if (transition == ClockState.TimeTransition.SLIDE_RIGHT) {
            return ClockDigitTransitionTiming.SUPPORTING_DURATION_MILLIS;
        }
        return ClockDigitTransitionTiming.DURATION_MILLIS;
    }

    /**
     * Frosts the plate under the host's status overlay the way the face frosts its own cards.
     *
     * <p>Only when the face really renders with Gaussian blur — which needs an image background, not
     * just the switch — because the flat capsule the host draws for every other face is the right
     * look there. {@link GaussianGlass#create} hands back the face's own cached glass, so the plate
     * is the same frosted sample its cards use rather than a second blur of the same image.</p>
     */
    private void drawStatusOverlayPlate(Canvas canvas, ClockRenderContext context,
            ClockThemeTokens theme) {
        ClockOverlayBounds bounds = statusOverlay;
        GaussianGlass glass = bounds == null ? null : GaussianGlass.create(context, theme);
        if (glass == null) {
            reportStatusOverlayPlate(false, 0);
            return;
        }
        RectF plate = new RectF(bounds.getLeft(), bounds.getTop(), bounds.getRight(),
                bounds.getBottom());
        float radius = plate.height() * .5f;
        glass.roundRect(canvas, plate, radius, radius, 0, 0f, 0f, 0f);
        ClockPalette palette = glass.paletteAt(plate.left, plate.top, plate.width(),
                plate.height());
        reportStatusOverlayPlate(true, palette.onPanel);
    }

    /**
     * Posts the plate's state to the host rather than calling it here: the host reacts by restyling
     * its own view, and a draw pass has no business relaying out a sibling.
     */
    private void reportStatusOverlayPlate(boolean blurred, int contentColor) {
        if (statusOverlayBlurred == blurred && statusOverlayContent == contentColor) return;
        statusOverlayBlurred = blurred;
        statusOverlayContent = contentColor;
        if (statusOverlayPlateListener == null || statusOverlayPlatePosted) return;
        statusOverlayPlatePosted = true;
        post(() -> {
            statusOverlayPlatePosted = false;
            if (statusOverlayPlateListener != null) {
                statusOverlayPlateListener.onStatusOverlayPlate(
                        statusOverlayBlurred, statusOverlayContent);
            }
        });
    }

    /** Observe double taps before dispatching the stream to the native city scroller. */
    public void setGestureDetector(GestureDetector detector) {
        gestureDetector = detector;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            android.view.View top = getChildAt(getChildCount()-1);
            controlGesture = top instanceof org.mods.themes.StudioSurface
                    && ((org.mods.themes.StudioSurface)top).handlesTouch(event.getX()-top.getLeft(),event.getY()-top.getTop());
        }
        if (!controlGesture && gestureDetector != null) gestureDetector.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                && worldClockScroller.getVisibility() == VISIBLE
                && worldClockStripBounds().contains(event.getX(), event.getY())
                && getParent() != null) {
            // Keep the outer destination pager from stealing city gestures, even when they fit.
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        boolean handled = super.dispatchTouchEvent(event);
        if ((event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) && getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        return handled;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        if (worldClockScroller.getVisibility() == GONE) return;
        RectF strip = worldClockStripBounds();
        float density = getResources().getDisplayMetrics().density;
        float faceHeight = strip.top - contentInsetTop
                - Math.min(density * 8f, contentHeight() * .025f);
        int inset = Math.round(UltimateClockStyles.worldClockContentInset(styleId,
                contentWidth(), faceHeight, density));
        worldClockScroller.setPadding(inset, 0, inset, 0);
        worldClockScroller.measure(MeasureSpec.makeMeasureSpec(contentWidth(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.round(strip.height()), MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (worldClockScroller.getVisibility() == GONE) return;
        RectF strip = worldClockStripBounds();
        worldClockScroller.layout(contentInsetLeft, Math.round(strip.top),
                contentInsetLeft + contentWidth(),
                Math.round(strip.top) + worldClockScroller.getMeasuredHeight());
    }

    private RectF worldClockStripBounds() {
        return UltimateClockStyles.worldClockStripBounds(contentInsetLeft, contentInsetTop,
                contentInsetLeft + contentWidth(), contentInsetTop + contentHeight(),
                getResources().getDisplayMetrics().density, bottomOverlayInset);
    }

    private void invalidateAndReschedule() {
        invalidate();
        updateFrameLoop();
    }

    private void updateFrameLoop() {
        cancelTicker();
        if (shouldRunFrames()) {
            ticker.run();
        }
    }

    private boolean shouldRunFrames() {
        return requestedRunning && attached && windowVisible && windowFocused
                && getVisibility() == View.VISIBLE && getWidth() > 0 && getHeight() > 0;
    }

    private void scheduleNextFrame() {
        if (!shouldRunFrames()) return;
        if (transitionStartedUptime > 0L || weatherTransitionStartedUptime > 0L
                || messageNeedsFrames()) {
            postOnAnimation(ticker);
            return;
        }
        long delay;
        ClockStyle style = styleRegistry.resolveForApi(StoreThemes.renderer(styleId), Build.VERSION.SDK_INT);
        ClockState.SecondHandMotion motion = resolveSecondHandMotion(
                style, showSeconds, secondHandMotion);
        if (motion == ClockState.SecondHandMotion.SWEEP) {
            postOnAnimation(ticker);
            return;
        }
        long now = currentTimeMillis();
        if (motion == ClockState.SecondHandMotion.OFF) {
            delay = MINUTE_REFRESH_MILLIS - (now % MINUTE_REFRESH_MILLIS);
        } else {
            delay = MILLIS_PER_SECOND - (now % MILLIS_PER_SECOND);
        }
        // A rotating supporting line needs a frame on every item change, even when the seconds
        // hand is off and the digits are otherwise idle. The item boundary is uptime-based because
        // a scrolling message stretches its own window.
        if (weatherCarousel.size() > 1 && weatherTransitionStartedUptime == 0L) {
            long duration = messageActive ? messageLayout.displayMillis : WEATHER_DETAIL_HOLD_MILLIS;
            delay = Math.min(delay, Math.max(1L, carousel.started + duration - SystemClock.uptimeMillis()));
        }
        handler.postDelayed(ticker, Math.max(1L, delay));
    }

    /**
     * The message marquee needs a frame every animation tick while it is on screen. Inside the
     * rotation the window is bounded, but a message that is the only item scrolls indefinitely, so
     * it is only kept animated when it is plausibly long enough to overflow.
     */
    private boolean messageNeedsFrames() {
        if (!messageActive) return false;
        return messageLayout.distance > 0f
                && (messageContinuous || carousel.elapsed(SystemClock.uptimeMillis()) < messageLayout.displayMillis - 1000L);
    }

    static ClockState.SecondHandMotion resolveSecondHandMotion(ClockStyle style,
            boolean showSeconds, ClockState.SecondHandMotion requestedMotion) {
        ClockStyleCapabilities capabilities = style.getMetadata().getCapabilities();
        if (!showSeconds
                || !capabilities.supports(ClockStyleCapabilities.Capability.SECONDS)) {
            return ClockState.SecondHandMotion.OFF;
        }
        // Motion choices describe a physical second hand. Digital-only faces intentionally hide
        // that setting, so an OFF value saved by a previous analog face must not silently remove
        // their numeric seconds. The separate "show seconds" preference remains authoritative.
        if (style.getMetadata().getKind() == ClockStyleMetadata.Kind.DIGITAL) {
            return ClockState.SecondHandMotion.TICK;
        }
        ClockState.SecondHandMotion safeMotion = requestedMotion == null
                ? ClockState.SecondHandMotion.TICK : requestedMotion;
        if (safeMotion == ClockState.SecondHandMotion.OFF) {
            return ClockState.SecondHandMotion.OFF;
        }
        if (safeMotion == ClockState.SecondHandMotion.SWEEP
                && !capabilities.supports(
                        ClockStyleCapabilities.Capability.SMOOTH_SECONDS)) {
            return ClockState.SecondHandMotion.TICK;
        }
        return safeMotion;
    }

    private void cancelTicker() {
        handler.removeCallbacks(ticker);
        removeCallbacks(ticker);
    }

    private void reloadDigitTransition() {
        BackgroundRepository repository = backgroundRepository != null
                ? backgroundRepository : new BackgroundRepository(getContext());
        boolean proClassic = UltimateClockStyles.STYLE_PRO_CLASSIC.equals(styleId);
        animateDigits = proClassic ? repository.isAnimateTimeChanges()
                : preferences.isDigitAnimationEnabled(styleId);
        String transition = proClassic ? repository.getTimeTransition()
                : preferences.getDigitTransition(styleId);
        digitTransition = transitionForName(transition);
    }

    private void reloadWeatherTransition() {
        BackgroundRepository repository = backgroundRepository != null
                ? backgroundRepository : new BackgroundRepository(getContext());
        boolean proClassic = UltimateClockStyles.STYLE_PRO_CLASSIC.equals(styleId);
        String transition = proClassic ? repository.getWeatherTransition()
                : preferences.getWeatherTransition(styleId);
        weatherTransition = transitionForName(transition);
    }

    private static ClockState.TimeTransition transitionForName(String transition) {
        if (ClockPreferences.TRANSITION_SLIDE_UP.equals(transition)) {
            return ClockState.TimeTransition.SLIDE_UP;
        } else if (ClockPreferences.TRANSITION_SLIDE_DOWN.equals(transition)) {
            return ClockState.TimeTransition.SLIDE_DOWN;
        } else if (ClockPreferences.TRANSITION_SCALE.equals(transition)) {
            return ClockState.TimeTransition.SCALE;
        } else if (ClockPreferences.TRANSITION_FLIP.equals(transition)) {
            return ClockState.TimeTransition.FLIP;
        } else if (ClockPreferences.TRANSITION_SLIDE_RIGHT.equals(transition)) {
            return ClockState.TimeTransition.SLIDE_RIGHT;
        } else if (ClockPreferences.TRANSITION_SCAN.equals(transition)) {
            return ClockState.TimeTransition.SCAN;
        }
        return ClockState.TimeTransition.FADE;
    }

    private void resetDigitTransition() {
        transitionTimeKey = -1L;
        transitionStartedUptime = 0L;
        digitTracker = new ClockDigitTransitionTracker();
        resetWeatherTransition();
    }

    private void resetWeatherTransition() {
        carousel = new WeatherCarousel(new ArrayList<>(weatherCarousel), !customMessage.isEmpty());
        messageLayout.displayMillis = 3000L;
        weatherTransitionStartedUptime = 0L;
        previousWeatherText = "";
        messageActive = false;
        messageContinuous = false;
    }

    private String dateText(long now) {
        if (customDateText.length() > 0) return customDateText;
        Calendar calendar = Calendar.getInstance(timeZone, locale);
        calendar.setTimeInMillis(now);
        String date = DateFormatter.format(datePattern, calendar, dateLanguage);
        if (!showLunar) return date;
        String lunar = LunarCalendar.format(calendar);
        return lunar.length() == 0 ? date : date + " | " + lunar;
    }

    private String timeZoneText() {
        if (customTimeZoneText.length() > 0) return customTimeZoneText;
        return timeZone.getDisplayName(timeZone.inDaylightTime(new Date()), TimeZone.SHORT, locale);
    }

    private long currentTimeMillis() {
        NetworkTimeProvider provider = networkTimeProvider;
        return provider == null ? System.currentTimeMillis() : provider.currentTimeMillis();
    }

    private void configureNetworkTime(BackgroundRepository repository) {
        NetworkTimeProvider provider = networkTimeProvider;
        if (provider == null || repository == null) return;
        provider.setEnabled(repository.isUseNetworkTime());
        provider.setSyncIntervalMinutes(repository.getSyncIntervalMinutes());
    }

    private ClockBackground createBackground(long now) {
        BackgroundRepository repository = backgroundRepository;
        if (repository == null) return null;
        boolean dimmed = shouldDimBackground(now);
        if (UltimateClockPreferences.BACKGROUND_MODE_IMAGE.equals(backgroundMode)) {
            if (backgroundBitmap != null && !backgroundBitmap.isRecycled()) {
                return ClockBackground.image(backgroundBitmap, repository.getCurrentColor(), dimmed);
            }
            return ClockBackground.color(repository.getCurrentColor(), dimmed);
        }
        if (UltimateClockPreferences.BACKGROUND_MODE_COLOR.equals(backgroundMode)) {
            return ClockBackground.color(repository.getCurrentColor(), dimmed);
        }
        return ClockBackground.theme(dimmed);
    }

    private boolean shouldDimBackground(long now) {
        BackgroundRepository repository = backgroundRepository;
        if (repository == null) return false;
        if (repository.isDimBackground()) return true;
        if (!repository.isScheduleDimBackground()) return false;
        Calendar calendar = Calendar.getInstance(timeZone, locale);
        calendar.setTimeInMillis(now);
        int currentMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60
                + calendar.get(Calendar.MINUTE);
        return BackgroundDimSchedule.isActive(currentMinutes,
                repository.getDimStartMinutes(), repository.getDimEndMinutes());
    }

    private void requestBackgroundReload() {
        final BackgroundRepository repository = backgroundRepository;
        if (repository == null || getWidth() <= 0 || getHeight() <= 0) return;
        final int requestedWidth = getWidth();
        final int requestedHeight = getHeight();
        final ClockThemeTokens requestedTheme = paletteTokens;
        synchronized (workerLock) {
            if (!attached || imageExecutor == null || imageExecutor.isShutdown()) return;
            imageExecutor.execute(() -> {
                Bitmap loaded = null;
                if (ClockPreferences.MODE_IMAGE.equals(repository.getBackgroundMode())) {
                    try {
                        loaded = repository.loadImage(requestedWidth, requestedHeight);
                    } catch (IOException | OutOfMemoryError ignored) {
                        loaded = null;
                    }
                }
                if (loaded != null && requestedTheme != null && requestedTheme.isGaussianBlur()) {
                    try {
                        GaussianGlass.prepare(loaded, requestedTheme.getBlurStrength());
                    } catch (RuntimeException | OutOfMemoryError ignored) {
                        // Show the image with solid cards if blur preparation cannot finish.
                    }
                }
                final Bitmap result = loaded;
                handler.post(() -> {
                    if (attached) {
                        replaceBackgroundBitmap(result, requestedWidth, requestedHeight);
                    } else if (result != null && !result.isRecycled()) {
                        result.recycle();
                    }
                });
            });
        }
    }

    private void replaceBackgroundBitmap(Bitmap bitmap, int width, int height) {
        if (backgroundBitmap != null && backgroundBitmap != bitmap
                && !backgroundBitmap.isRecycled()) {
            backgroundBitmap.recycle();
        }
        backgroundBitmap = bitmap;
        loadedWidth = width;
        loadedHeight = height;
        invalidate();
    }

    private void updateContentDescription(ClockState state, ClockStyle style) {
        Calendar calendar = state.newCalendar();
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        String time = String.format(locale, "%02d:%02d", hour, calendar.get(Calendar.MINUTE));
        if (!use24Hour) {
            int display = hour % 12;
            if (display == 0) display = 12;
            time = String.format(locale, "%02d:%02d", display, calendar.get(Calendar.MINUTE));
        }
        StringBuilder description = new StringBuilder(style.getMetadata().getName())
                .append(", ").append(time)
                .append(", ").append(state.getDateText())
                .append(", ").append(timeZoneText());
        appendDescription(description, state.getWeatherText());
        appendDescription(description, state.getStatusText());
        appendDescription(description,
                getContext().getString(R.string.open_settings_accessibility));
        String value = description.toString();
        if (!value.equals(lastContentDescription)) {
            lastContentDescription = value;
            setContentDescription(value);
        }
    }

    private static void appendPart(StringBuilder target, String value) {
        if (value != null && value.trim().length() > 0) {
            if (target.length() > 0) target.append(' ');
            target.append(value.trim());
        }
    }

    private static void appendDescription(StringBuilder target, String value) {
        if (value != null && value.length() > 0) target.append(", ").append(value);
    }
}
