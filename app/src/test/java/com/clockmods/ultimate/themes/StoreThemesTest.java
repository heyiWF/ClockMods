package com.clockmods.ultimate.themes;

import com.clockmods.background.ThemeLibrary;
import com.clockmods.testing.MemorySharedPreferences;
import com.clockmods.ultimate.clock.ClockPalette;
import java.util.Arrays;
import org.junit.Test;
import org.mods.themes.ThemeFeed;
import static org.junit.Assert.*;

public class StoreThemesTest {
    private static final String WIRE = "{\"product\":\"clockmods\",\"revision\":1,\"schemaVersion\":1,\"items\":["
            + "{\"listed\":true,\"assets\":{},\"manifest\":{\"id\":\"remote.clock.mint\",\"schemaVersion\":1,"
            + "\"version\":1,\"title\":\"Mint\",\"author\":\"Demo\",\"renderer\":\"ultimate.orbit\","
            + "\"options\":{\"accent\":\"#FF123456\",\"blurStrength\":42}}}]}";

    @Test public void backendSnapshotContainsBothNativeFamilies() throws Exception {
        String json;
        try (java.io.InputStream stream = getClass().getResourceAsStream("/clockmods-catalog.json")) {
            assertNotNull(stream);
            json = new java.util.Scanner(stream, "UTF-8").useDelimiter("\\A").next();
        }
        ThemeFeed feed = new ThemeFeed("clockmods", json, null);
        assertEquals(2, feed.items.size());
        new StoreThemes(feed);
        assertEquals("calendar.agenda", feed.items.get("remote.calendar.moss").renderer);
        assertEquals("ultimate.orbit", feed.items.get("remote.clock.mint").renderer);
    }

    @Test public void variantsAndScopedOverrides() throws Exception {
        java.lang.reflect.Field field = StoreThemes.class.getDeclaredField("current");
        field.setAccessible(true);
        Object original = field.get(null);
        try {
            ThemeFeed feed = new ThemeFeed("clockmods", WIRE, null);
            field.set(null, new StoreThemes(feed));
            MemorySharedPreferences prefs = new MemorySharedPreferences();
            ThemeLibrary library = new ThemeLibrary(prefs, new MemorySharedPreferences(), false,
                    Arrays.asList("ultimate.orbit"));
            String id = "remote.clock.mint";
            assertFalse(library.isInstalled(id));
            library.install(id);
            library.favorite(id);
            library.select(id);
            assertEquals("ultimate.orbit", StoreThemes.renderer(id));
            ClockPalette defaults = StoreThemes.defaults(id);
            assertEquals(0xFF123456, defaults.accent);
            StoreThemes.saveOverrides(prefs, id, defaults.withColor(0, 0xFF112233));
            assertFalse(prefs.contains("palette_accent__" + id));
            String v2 = WIRE.replace("revision\":1", "revision\":2").replace("version\":1", "version\":2")
                    .replace("123456", "ABCDEF").replace("true", "false");
            field.set(null, new StoreThemes(new ThemeFeed("clockmods", v2, feed)));
            assertEquals(0xFFABCDEF, StoreThemes.defaults(id).accent);
            assertEquals(0xFF112233, prefs.getInt("palette_background__" + id, 0));
            assertFalse(library.catalog().contains(id));
            assertTrue(library.isFavorite(id));
            assertEquals(id, library.selected());
            assertTrue(library.remove(id));
            assertFalse(prefs.contains("palette_background__" + id));
        } finally { field.set(null, original); }
    }

    @Test public void rejectIncompatibleOptions() {
        for (String bad : Arrays.asList(WIRE.replace("remote.clock", "calendar"), WIRE.replace("42", "101"),
                WIRE.replace("ultimate.orbit", "pro.classic"), WIRE.replace("accent", "script"),
                WIRE.replace("FF123456", "00123456"))) {
            assertThrows(Exception.class, () -> new StoreThemes(new ThemeFeed("clockmods", bad, null)));
        }
    }
}
