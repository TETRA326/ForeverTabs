package dev.forevertabs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.FMLPaths;

public final class TabConfig {
    public static final class Banner {
        /** basic | sprite | texture | none */
        public String type = "basic";
        public String color = "#555555";
        public String sprite;
        public String texture;
        public int width = 162;
        public int height = 18;
        /** For "texture": number of 162x18 frames stacked vertically. */
        public int frames = 1;
        public int frame_ms = 100;
    }

    public static final class Section {
        public String id;
        public String title;
        /** Item shown in the jump bar. Defaults to the first item in the section. */
        public String icon;
        public Banner banner;
        public Boolean label;
        public List<String> include = new ArrayList<>();
        public List<String> exclude = new ArrayList<>();
        public boolean skip_placed = false;
        public boolean auto_leftovers = false;
        public List<String> leftover_exclude_tabs = new ArrayList<>();
    }

    public static final class Tab {
        public String id;
        public String title;
        public String icon;
        public int process_priority = 0;
        /** false = items in this tab still count as unplaced (so they can also show up in leftovers). */
        public boolean counts_as_placed = true;
        public List<Section> sections = new ArrayList<>();
    }

    public static final class Root {
        /** Order of creative tabs (tab ids, see dump.txt). Tabs not listed keep their place after these. */
        public List<String> tab_order = new ArrayList<>();
        /** "original" or "alphabetical" for tabs not in tab_order. */
        public String sort_rest = "original";
        public boolean jump_bar = true;
        /** Max icons per jump-bar column. */
        public int jump_bar_rows = 7;
        /** "tab/section" -> item id, set by right-clicking a jump-bar icon. */
        public Map<String, String> icon_overrides = new LinkedHashMap<>();
        public boolean collapsible_headers = true;
        public boolean order_button = true;
        public List<String> hide_tab_namespaces = new ArrayList<>();
        public List<String> hide_tabs = new ArrayList<>();
        public List<String> keep_tabs = new ArrayList<>();
        public List<String> hide_tabs_by_item_namespace = new ArrayList<>();
        public double hide_if_item_namespace_share = 0.5;
        /** item matcher -> tab id: puts those leftover items under that tab's header in the auto-leftover sections. */
        public Map<String, String> leftover_assign = new LinkedHashMap<>();
        /** Items never shown in any of our tabs (e.g. fake header items from other mods). */
        public List<String> ignore_items = new ArrayList<>();
        public boolean write_dump = true;
        public List<Tab> tabs = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static Root root = new Root();
    private static final Set<String> COLLAPSED = new LinkedHashSet<>();

    public static Root get() {
        return root;
    }

    public static Set<String> collapsed() {
        return COLLAPSED;
    }

    public static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve("forevertabs");
    }

    public static String sanitize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
    }

    public static void load() {
        Path dir = dir();
        Path file = dir.resolve("tabs.json");
        try {
            Files.createDirectories(dir.resolve("banners"));
            copyIfMissing("/forevertabs/default_tabs.json", file);
            copyIfMissing("/forevertabs/banner_template.png", dir.resolve("banners").resolve("_TEMPLATE.png"));
            copyIfMissing("/forevertabs/banner_template_guide.png", dir.resolve("banners").resolve("_TEMPLATE_GUIDE.png"));
            copyIfMissing("/forevertabs/README.txt", dir.resolve("README.txt"));
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                Root parsed = GSON.fromJson(r, Root.class);
                if (parsed != null) root = parsed;
            }
        } catch (Exception e) {
            ForeverTabs.LOG.error("[Forever Tabs] Could not read {}; keeping previous config", file, e);
        }
        try {
            Path state = dir.resolve("state.json");
            if (Files.exists(state)) {
                try (Reader r = Files.newBufferedReader(state, StandardCharsets.UTF_8)) {
                    JsonObject o = GSON.fromJson(r, JsonObject.class);
                    COLLAPSED.clear();
                    if (o != null && o.has("collapsed")) o.getAsJsonArray("collapsed").forEach(e -> COLLAPSED.add(e.getAsString()));
                }
            }
        } catch (Exception e) {
            ForeverTabs.LOG.warn("[Forever Tabs] Could not read state.json", e);
        }
    }

    public static void save() {
        Path file = dir().resolve("tabs.json");
        try {
            if (Files.exists(file)) Files.copy(file, dir().resolve("tabs.json.bak"), StandardCopyOption.REPLACE_EXISTING);
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
        } catch (Exception e) {
            ForeverTabs.LOG.error("[Forever Tabs] Could not save {}", file, e);
        }
    }

    public static void saveState() {
        try {
            JsonObject o = new JsonObject();
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            COLLAPSED.forEach(a::add);
            o.add("collapsed", a);
            try (Writer w = Files.newBufferedWriter(dir().resolve("state.json"), StandardCharsets.UTF_8)) {
                GSON.toJson(o, w);
            }
        } catch (Exception e) {
            ForeverTabs.LOG.warn("[Forever Tabs] Could not save state.json", e);
        }
    }

    private static void copyIfMissing(String resource, Path target) throws Exception {
        if (Files.exists(target)) return;
        try (InputStream in = TabConfig.class.getResourceAsStream(resource)) {
            if (in != null) Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
