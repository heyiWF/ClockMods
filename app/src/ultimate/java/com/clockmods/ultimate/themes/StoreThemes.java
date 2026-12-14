package com.clockmods.ultimate.themes;

import android.content.Context;
import android.util.AtomicFile;
import com.clockmods.BuildConfig;
import com.clockmods.sdk.clock.ClockRenderer;
import com.clockmods.sdk.clock.ClockStyle;
import com.clockmods.sdk.clock.ClockStyleMetadata;
import com.clockmods.sdk.clock.ClockStyleRegistry;
import com.clockmods.sdk.clock.ClockThemeTokens;
import com.clockmods.ultimate.clock.ClockPalette;
import org.json.JSONException;
import org.json.JSONObject;
import org.mods.themes.ThemeFeed;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Each variant has a permanent preference scope and delegates drawing to one host renderer. */
public final class StoreThemes {
    private static final String PRODUCT = "clockmods";
    private static final List<String> CLOCKS = Arrays.asList("ultimate.dual_blocks", "ultimate.orbit",
            "ultimate.bubbles", "ultimate.blend", "ultimate.ribbon");
    private static final List<String> CALENDARS = Arrays.asList("calendar.graphite", "calendar.carbon",
            "calendar.paper", "calendar.poster", "calendar.agenda");
    private static final List<String> CLOCK_COLORS = Arrays.asList("background", "panel", "accent");
    private static final List<String> CALENDAR_COLORS = Arrays.asList("backgroundStart", "backgroundEnd",
            "panel", "panelStroke", "text", "secondary", "day", "weekday", "accent", "weatherIcon",
            "forecastIcon", "today", "todayFill", "restBadge", "workBadge", "weekend", "suitable",
            "avoid", "selectionFill", "selectionStroke");
    private static volatile StoreThemes current = new StoreThemes();
    private static AtomicFile cache;
    private static android.app.Application app;
    private static volatile java.util.concurrent.FutureTask<Void> loading;
    private final ThemeFeed feed;
    private final Map<String, Variant> variants;

    private StoreThemes() {
        feed = null;
        variants = Collections.emptyMap();
    }

    StoreThemes(ThemeFeed feed) throws JSONException {
        this.feed = feed;
        Map<String, Variant> result = new LinkedHashMap<>();
        for (ThemeFeed.Item item : feed.items.values()) result.put(item.id, new Variant(item));
        variants = Collections.unmodifiableMap(result);
    }

    public static final class Variant {
        public final String id, title, author, renderer;
        public final int version;
        public final boolean calendar, listed;
        private final Map<String, Integer> values = new HashMap<>();

        public final ThemeFeed.Item entry;
        private Variant(ThemeFeed.Item item) throws JSONException {
            entry = item;
            JSONObject m = item.manifest;
            ThemeFeed.only(m, "schemaVersion", "id", "version", "title", "author", "renderer", "options");
            require(Integer.valueOf(1).equals(m.get("schemaVersion")) && item.assets.length() == 0);
            id = item.id;
            version = item.version;
            renderer = item.renderer;
            calendar = CALENDARS.contains(renderer);
            require(calendar || CLOCKS.contains(renderer));
            require(id.startsWith(calendar ? "remote.calendar." : "remote.clock."));
            title = label(m.get("title"));
            author = label(m.get("author"));
            listed = item.listed;
            JSONObject options = m.getJSONObject("options");
            for (Iterator<String> it = options.keys(); it.hasNext();) {
                String key = it.next();
                Object value = options.get(key);
                if ((calendar ? CALENDAR_COLORS : CLOCK_COLORS).contains(key)) {
                    require(value instanceof String && ((String) value).matches(
                            calendar ? "#[0-9a-fA-F]{8}" : "#[fF]{2}[0-9a-fA-F]{6}"));
                    values.put(key, (int) Long.parseLong(((String) value).substring(1), 16));
                } else if (!calendar && ("cardShadow".equals(key) || "blur".equals(key))) {
                    values.put(key, (Boolean) value ? 1 : 0);
                } else {
                    require(calendar ? "cornerRadiusDp".equals(key) :
                            "blurStrength".equals(key) || "blurBrightness".equals(key));
                    int number = (Integer) value;
                    require(number >= 0 && number <= (calendar ? 48 : 100));
                    values.put(key, number);
                }
            }
        }

        public int option(String key, int fallback) {
            Integer value = values.get(key);
            return value == null ? fallback : value;
        }

        ClockPalette palette() {
            ClockPalette base = ClockPalette.DEFAULT;
            return new ClockPalette(option("background", base.background), option("panel", base.panel),
                    option("accent", base.accent), option("blur", 0) != 0,
                    option("blurStrength", base.blurStrength), option("blurBrightness", base.blurBrightness))
                    .withCardShadow(option("cardShadow", 1) != 0);
        }

        private static String label(Object value) {
            String text = (String) value;
            require(!text.trim().isEmpty() && text.length() <= 80);
            for (int i = 0; i < text.length(); i++) require(!Character.isISOControl(text.charAt(i)));
            return text;
        }

        private static void require(boolean ok) {
            if (!ok) throw new IllegalArgumentException("Unsupported theme definition");
        }
    }

    public static void initialize(Context context) {
        app = (android.app.Application) context.getApplicationContext();
        cache = new AtomicFile(new File(context.getFilesDir(), "theme-catalog-v1.json"));
        if (!cache.getBaseFile().exists()) return;
        loading = new java.util.concurrent.FutureTask<>(() -> {
            loadCache();
            return null;
        });
        new Thread(loading, "ThemeCatalog").start();
    }

    // Only a remote selection or the store itself needs to wait for a cold cache.
    private static void awaitCache() {
        java.util.concurrent.FutureTask<Void> task = loading;
        if (task == null) return;
        try {
            task.get();
            loading = null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        } catch (java.util.concurrent.ExecutionException ex) {
            throw new IllegalStateException(ex.getCause());
        }
    }

    private static void loadCache() {
        try (FileInputStream input = cache.openRead()) {
            long size = input.getChannel().size();
            if (size > 2 * ThemeFeed.MAX_BYTES) throw new java.io.IOException("Catalog too large");
            byte[] bytes = new byte[(int) size];
            new java.io.DataInputStream(input).readFully(bytes);
            current = new StoreThemes(new ThemeFeed(PRODUCT, new String(bytes, StandardCharsets.UTF_8), null));
        } catch (FileNotFoundException firstRun) {
            // Bundled themes are always usable offline.
        } catch (Exception invalid) {
            android.util.Log.w("StoreThemes", "Ignoring invalid theme cache", invalid);
        }
    }

    /** Serialize the two stores. Publish a complete immutable snapshot only after disk commit. */
    public static synchronized boolean refresh() throws Exception {
        if (BuildConfig.THEME_ORIGIN.isEmpty()) return false;
        awaitCache();
        ThemeFeed previous = current.feed;
        ThemeFeed next = ThemeFeed.fetch(BuildConfig.THEME_ORIGIN, PRODUCT, previous);
        if (next == previous || (previous != null && previous.schema == next.schema && previous.revision == next.revision)) return false;
        StoreThemes validated = new StoreThemes(next);
        // Stage every installed update before the catalog points at it. On failure the
        // current version and all user overrides remain valid.
        for (Variant value : validated.variants.values()) {
            if (!value.listed || value.entry.details.optString("design").isEmpty()) continue;
            String prefs = value.calendar ? "clock_prefs" : "clockmods_ultimate_style";
            String order = app.getSharedPreferences(prefs, 0).getString("theme_library_order", "");
            if (Arrays.asList(order.split("[^a-z0-9.-]+")).contains(value.id)) prepare(value);
        }
        FileOutputStream output = cache.startWrite();
        try {
            output.write(next.json.getBytes(StandardCharsets.UTF_8));
            cache.finishWrite(output);
        } catch (Exception failure) {
            cache.failWrite(output);
            throw failure;
        }
        current = validated;
        return true;
    }

    public static Variant find(String id) {
        if (id == null || !id.startsWith("remote.")) return null;
        awaitCache();
        return current.variants.get(id);
    }

    private static void prepare(Variant variant) throws Exception {
        org.mods.themes.StudioFiles.prepare(app, BuildConfig.THEME_ORIGIN, variant.entry,
                variant.calendar ? "calendar" : "clock", Collections.emptyMap());
    }

    public static synchronized void acquire(String id) throws Exception {
        Variant value = find(id);
        if (value == null || !value.listed) throw new java.io.IOException("No longer available");
        prepare(value);
    }

    public static int version(String id) {
        Variant value = find(id);
        return value == null ? 1 : value.version;
    }

    public static boolean studio(String id) {
        Variant value = find(id);
        return value != null && !value.entry.details.optString("design").isEmpty();
    }

    public static void install(Context context, com.clockmods.background.ThemeLibrary library,
                               String id, Runnable done) {
        if (!studio(id)) { library.install(id); done.run(); return; }
        new Thread(() -> {
            try {
                acquire(id);
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    synchronized (StoreThemes.class) {
                        if (!org.mods.themes.StudioFiles.installed(context,id,version(id))) return;
                        library.install(id);
                    }
                    done.run();
                });
            } catch (Exception e) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        android.widget.Toast.makeText(context, com.clockmods.R.string.theme_sync_failed,
                                android.widget.Toast.LENGTH_LONG).show());
            }
        }, "InstallStudio").start();
    }

    public static String renderer(String id) {
        Variant v = find(id);
        return v == null ? id : v.renderer;
    }

    public static ClockPalette defaults(String id) {
        Variant v = find(id);
        return v == null || v.calendar ? ClockPalette.DEFAULT : v.palette();
    }

    /** A color edit must not freeze unrelated author defaults across future releases. */
    public static void saveOverrides(android.content.SharedPreferences prefs, String id, ClockPalette value) {
        ClockPalette base = defaults(id);
        android.content.SharedPreferences.Editor editor = prefs.edit();
        put(editor, "palette_background__" + id, value.background, base.background);
        put(editor, "palette_panel__" + id, value.panel, base.panel);
        put(editor, "palette_accent__" + id, value.accent, base.accent);
        put(editor, "palette_blur_strength__" + id, value.blurStrength, base.blurStrength);
        put(editor, "palette_blur_brightness__" + id, value.blurBrightness, base.blurBrightness);
        if (value.gaussianBlur == base.gaussianBlur) editor.remove("palette_blur__" + id);
        else editor.putBoolean("palette_blur__" + id, value.gaussianBlur);
        if (value.cardShadow == base.cardShadow) editor.remove("palette_card_shadow__" + id);
        else editor.putBoolean("palette_card_shadow__" + id, value.cardShadow);
        editor.apply();
    }

    private static void put(android.content.SharedPreferences.Editor editor, String key, int value, int base) {
        if (value == base) editor.remove(key);
        else editor.putInt(key, value);
    }

    public static List<String> ids(boolean calendar, boolean listedOnly) {
        awaitCache();
        List<String> result = new ArrayList<>();
        for (Variant v : current.variants.values()) {
            if (v.calendar == calendar && (!listedOnly || v.listed)) result.add(v.id);
        }
        return result;
    }

    public static ClockStyle clock(ClockStyleRegistry registry, String id, int api) {
        Variant v = find(id);
        if (v == null || v.calendar) return registry.resolveForApi(id, api);
        ClockStyle base = registry.resolveForApi(v.renderer, api);
        ClockStyleMetadata m = base.getMetadata();
        if (!v.renderer.equals(m.getId())) return base;
        return new ClockStyle() {
            private final ClockStyleMetadata metadata = new ClockStyleMetadata(v.id, v.title, v.author,
                    m.getKind(), m.getCapabilities(), v.version, m.getMinApi());
            @Override public ClockStyleMetadata getMetadata() { return metadata; }
            @Override public ClockThemeTokens getThemeTokens() { return base.getThemeTokens(); }
            @Override public ClockRenderer getRenderer() { return base.getRenderer(); }
        };
    }
}
