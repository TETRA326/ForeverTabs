package dev.forevertabs;

import dev.forevertabs.mixin.CreativeModeTabAccessor;
import dev.forevertabs.mixin.CreativeModeTabsAccessor;
import java.io.BufferedWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;

public final class TabBuilder {
    /** One built section of one of our tabs. */
    public record SectionData(String key, TabConfig.Section section, List<ItemStack> items, ItemStack icon, boolean hasHeader) {}

    /** A header row in the current item list of a tab. */
    public record Header(int row, SectionData data) {}

    private static final class Entry {
        final ItemStack stack;
        final ResourceLocation id;
        final String key;
        final Set<ResourceLocation> tabs = new LinkedHashSet<>();

        Entry(ItemStack stack, ResourceLocation id, String key) {
            this.stack = stack;
            this.id = id;
            this.key = key;
        }
    }

    public static final Map<CreativeModeTab, List<SectionData>> SECTIONS = new IdentityHashMap<>();
    public static final Map<CreativeModeTab, List<Header>> HEADERS = new IdentityHashMap<>();
    private static final Map<CreativeModeTab, ResourceLocation> OUR_TAB_IDS = new IdentityHashMap<>();
    private static boolean running;

    public static void afterBuildAll(CreativeModeTab.ItemDisplayParameters params) {
        if (running) return;
        running = true;
        try {
            build();
            applyTabOrder();
        } catch (Throwable t) {
            ForeverTabs.LOG.error("[Forever Tabs] Building tabs failed", t);
        } finally {
            running = false;
        }
    }

    public static boolean rebuildNow() {
        CreativeModeTab.ItemDisplayParameters p = CreativeModeTabsAccessor.forevertabs$getCachedParameters();
        applyTabOrder();
        if (p == null) return false;
        CreativeModeTabsAccessor.forevertabs$buildAll(p);
        return true;
    }

    public static ItemStack stackOf(String id) {
        try {
            if (id != null) {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                if (item != Items.AIR) return new ItemStack(item);
            }
        } catch (Exception ignored) {
        }
        return new ItemStack(Items.BOOK);
    }

    public static boolean isOurs(CreativeModeTab tab) {
        return SECTIONS.containsKey(tab);
    }

    public static String collapseKey(CreativeModeTab tab, SectionData d) {
        ResourceLocation id = OUR_TAB_IDS.get(tab);
        return (id == null ? "?" : id.getPath()) + "/" + d.key();
    }

    private static final Map<String, ItemStack> ICON_CACHE = new HashMap<>();

    public static void clearIconCache() {
        ICON_CACHE.clear();
    }

    /** Jump-bar icon for a section: the user's override if set, otherwise the configured/default icon. */
    public static ItemStack iconFor(CreativeModeTab tab, SectionData d) {
        String key = collapseKey(tab, d);
        String override = TabConfig.get().icon_overrides.get(key);
        if (override == null) return d.icon();
        return ICON_CACHE.computeIfAbsent(key + "=" + override, k -> stackOf(override));
    }

    private static String keyOf(ItemStack s, ResourceLocation id) {
        return id + "|" + s.getComponentsPatch();
    }

    // ------------------------------------------------------------------ tab order

    private static Field sortedField;

    @SuppressWarnings("unchecked")
    private static List<CreativeModeTab> mutableSortedTabs() {
        try {
            if (sortedField == null) {
                for (Field f : CreativeModeTabRegistry.class.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(null);
                    if (v instanceof ArrayList<?> l && !l.isEmpty() && l.get(0) instanceof CreativeModeTab) {
                        sortedField = f;
                        break;
                    }
                }
            }
            return sortedField == null ? null : (List<CreativeModeTab>) sortedField.get(null);
        } catch (Exception e) {
            ForeverTabs.LOG.warn("[Forever Tabs] Cannot reorder tabs", e);
            return null;
        }
    }

    public static void applyTabOrder() {
        TabConfig.Root cfg = TabConfig.get();
        List<CreativeModeTab> list = mutableSortedTabs();
        if (list == null) return;
        List<Integer> slots = new ArrayList<>();
        List<CreativeModeTab> cats = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getType() == CreativeModeTab.Type.CATEGORY) {
                slots.add(i);
                cats.add(list.get(i));
            }
        }
        Map<String, Integer> rank = new HashMap<>();
        for (int i = 0; i < cfg.tab_order.size(); i++) rank.putIfAbsent(cfg.tab_order.get(i), i);
        List<CreativeModeTab> listed = new ArrayList<>();
        List<CreativeModeTab> rest = new ArrayList<>();
        for (CreativeModeTab t : cats) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(t);
            if (id != null && rank.containsKey(id.toString())) listed.add(t);
            else rest.add(t);
        }
        listed.sort(Comparator.comparingInt(t -> rank.get(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(t).toString())));
        if ("alphabetical".equalsIgnoreCase(cfg.sort_rest)) {
            rest.sort(Comparator.comparing(t -> t.getDisplayName().getString().replaceAll("§.", "").toLowerCase()));
        }
        List<CreativeModeTab> ordered = new ArrayList<>(listed);
        ordered.addAll(rest);
        for (int i = 0; i < slots.size(); i++) list.set(slots.get(i), ordered.get(i));
    }

    // ------------------------------------------------------------------ building

    private static void build() {
        TabConfig.Root cfg = TabConfig.get();
        List<CreativeModeTab> sorted = new ArrayList<>(CreativeModeTabRegistry.getSortedCreativeModeTabs());

        List<Predicate<Entry>> ignored = new ArrayList<>();
        for (String ig : cfg.ignore_items) ignored.add(matcher(ig));
        Map<String, Entry> byKey = new LinkedHashMap<>();
        Map<ResourceLocation, List<Entry>> tabEntries = new LinkedHashMap<>();
        Map<ResourceLocation, CreativeModeTab> tabById = new LinkedHashMap<>();
        for (CreativeModeTab tab : sorted) {
            ResourceLocation tid = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (tid == null || ForeverTabs.OUR_TABS.containsKey(tid)) continue;
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            tabById.put(tid, tab);
            List<Entry> list = new ArrayList<>();
            for (ItemStack s : tab.getDisplayItems()) {
                if (s.isEmpty()) continue;
                ResourceLocation iid = BuiltInRegistries.ITEM.getKey(s.getItem());
                String key = keyOf(s, iid);
                Entry probe = byKey.get(key);
                if (probe == null) {
                    Entry fresh = new Entry(s.copy(), iid, key);
                    if (ignored.stream().anyMatch(p -> p.test(fresh))) continue;
                    byKey.put(key, fresh);
                }
                Entry e = byKey.get(key);
                e.tabs.add(tid);
                list.add(e);
            }
            tabEntries.put(tid, list);
        }
        List<Entry> pool = new ArrayList<>(byKey.values());

        Set<ResourceLocation> hidden = new LinkedHashSet<>();
        for (Map.Entry<ResourceLocation, List<Entry>> te : tabEntries.entrySet()) {
            ResourceLocation tid = te.getKey();
            String s = tid.toString();
            if (cfg.keep_tabs.contains(s)) continue;
            boolean hide = cfg.hide_tabs.contains(s) || cfg.hide_tab_namespaces.contains(tid.getNamespace());
            if (!hide && !cfg.hide_tabs_by_item_namespace.isEmpty() && !te.getValue().isEmpty()) {
                long n = te.getValue().stream().filter(e -> cfg.hide_tabs_by_item_namespace.contains(e.id.getNamespace())).count();
                hide = n >= cfg.hide_if_item_namespace_share * te.getValue().size();
            }
            if (hide) hidden.add(tid);
        }

        SECTIONS.clear();
        HEADERS.clear();
        OUR_TAB_IDS.clear();
        Set<String> placedAll = new HashSet<>();
        List<TabConfig.Tab> order = new ArrayList<>(cfg.tabs);
        order.sort(Comparator.comparingInt(t -> t.process_priority));
        for (TabConfig.Tab t : order) {
            if (t.id == null) continue;
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(ForeverTabs.MODID, TabConfig.sanitize(t.id));
            CreativeModeTab tabObj = BuiltInRegistries.CREATIVE_MODE_TAB.get(rl);
            if (tabObj == null) continue;
            OUR_TAB_IDS.put(tabObj, rl);
            Set<String> placed = t.counts_as_placed ? placedAll : new HashSet<>(placedAll);
            List<SectionData> datas = new ArrayList<>();
            int index = 0;
            for (TabConfig.Section sec : t.sections) {
                index++;
                if (sec.auto_leftovers) {
                    Map<ResourceLocation, List<Entry>> groups = leftoverGroups(cfg, sec, hidden, tabEntries, placed);
                    for (Map.Entry<ResourceLocation, List<Entry>> g : groups.entrySet()) {
                        if (g.getValue().isEmpty()) continue;
                        ResourceLocation tid = g.getKey();
                        TabConfig.Section synth = new TabConfig.Section();
                        synth.id = TabConfig.sanitize("other_" + tid.getNamespace() + "_" + tid.getPath());
                        synth.title = tabById.get(tid).getDisplayName().getString().replaceAll("§.", "");
                        synth.banner = new TabConfig.Banner();
                        float hue = (Math.abs(tid.toString().hashCode()) % 360) / 360f;
                        synth.banner.color = String.format("#%06X", Mth.hsvToRgb(hue, 0.45f, 0.45f) & 0xFFFFFF);
                        datas.add(makeData(synth, synth.id, g.getValue(), placed));
                    }
                    continue;
                }
                List<Entry> items = select(sec, pool, tabEntries);
                if (sec.skip_placed) items.removeIf(e -> placed.contains(e.key));
                if (!items.isEmpty()) datas.add(makeData(sec, sec.id != null ? TabConfig.sanitize(sec.id) : "section_" + index, items, placed));
            }
            SECTIONS.put(tabObj, datas);
            assemble(tabObj);
        }

        if (cfg.write_dump) writeDump(tabEntries, tabById, hidden);
        for (ResourceLocation tid : hidden) {
            ((CreativeModeTabAccessor) tabById.get(tid)).forevertabs$setDisplayItems(new ArrayList<>());
        }
    }

    private static Map<ResourceLocation, List<Entry>> leftoverGroups(TabConfig.Root cfg, TabConfig.Section sec, Set<ResourceLocation> hidden,
                                                                     Map<ResourceLocation, List<Entry>> tabEntries, Set<String> placed) {
        Map<ResourceLocation, List<Entry>> groups = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        for (ResourceLocation tid : hidden) {
            if (sec.leftover_exclude_tabs.contains(tid.toString())) continue;
            List<Entry> left = new ArrayList<>();
            for (Entry e : tabEntries.get(tid)) {
                if (!placed.contains(e.key) && used.add(e.key)) left.add(e);
            }
            groups.put(tid, left);
        }
        for (Map.Entry<String, String> rule : cfg.leftover_assign.entrySet()) {
            Predicate<Entry> m = matcher(rule.getKey());
            ResourceLocation target;
            try {
                target = ResourceLocation.parse(rule.getValue());
            } catch (Exception ex) {
                continue;
            }
            if (!groups.containsKey(target)) continue;
            List<Entry> moved = new ArrayList<>();
            for (Map.Entry<ResourceLocation, List<Entry>> g : groups.entrySet()) {
                if (g.getKey().equals(target)) continue;
                g.getValue().removeIf(e -> {
                    if (m.test(e)) {
                        moved.add(e);
                        return true;
                    }
                    return false;
                });
            }
            groups.get(target).addAll(moved);
        }
        return groups;
    }

    private static SectionData makeData(TabConfig.Section sec, String key, List<Entry> items, Set<String> placed) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Entry e : items) {
            stacks.add(e.stack.copy());
            placed.add(e.key);
        }
        ItemStack icon = sec.icon != null ? stackOf(sec.icon) : stacks.get(0).copyWithCount(1);
        boolean header = sec.banner == null || !"none".equals(sec.banner.type);
        return new SectionData(key, sec, stacks, icon, header);
    }

    /** Rebuilds the item list of one of our tabs from its sections, honouring collapsed headers. */
    public static List<ItemStack> assemble(CreativeModeTab tab) {
        List<SectionData> datas = SECTIONS.get(tab);
        List<ItemStack> out = new ArrayList<>();
        List<Header> heads = new ArrayList<>();
        if (datas != null) {
            boolean collapsible = TabConfig.get().collapsible_headers;
            for (SectionData d : datas) {
                if (d.hasHeader()) {
                    while (out.size() % 9 != 0) out.add(ItemStack.EMPTY);
                    heads.add(new Header(out.size() / 9, d));
                    for (int i = 0; i < 9; i++) out.add(ItemStack.EMPTY);
                    if (collapsible && TabConfig.collapsed().contains(collapseKey(tab, d))) continue;
                }
                for (ItemStack s : d.items()) out.add(s.copy());
            }
        }
        ((CreativeModeTabAccessor) tab).forevertabs$setDisplayItems(out);
        HEADERS.put(tab, heads);
        return out;
    }

    private static List<Entry> select(TabConfig.Section sec, List<Entry> pool, Map<ResourceLocation, List<Entry>> tabEntries) {
        List<Predicate<Entry>> excludes = new ArrayList<>();
        for (String ex : sec.exclude) excludes.add(matcher(ex));
        Predicate<Entry> excluded = e -> excludes.stream().anyMatch(p -> p.test(e));
        List<Entry> res = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String inc : sec.include) {
            String s = inc.trim();
            if (s.startsWith("tab:")) {
                Pattern p = glob(s.substring(4));
                for (Map.Entry<ResourceLocation, List<Entry>> te : tabEntries.entrySet()) {
                    if (!p.matcher(te.getKey().toString()).matches()) continue;
                    for (Entry e : te.getValue()) {
                        if (!excluded.test(e) && seen.add(e.key)) res.add(e);
                    }
                }
                continue;
            }
            Predicate<Entry> m = matcher(s);
            boolean found = false;
            for (Entry e : pool) {
                if (m.test(e)) {
                    found = true;
                    if (!excluded.test(e) && seen.add(e.key)) res.add(e);
                }
            }
            if (!found && !s.contains("*") && !s.startsWith("@") && !s.startsWith("#")) {
                try {
                    ResourceLocation id = ResourceLocation.parse(s);
                    Item item = BuiltInRegistries.ITEM.get(id);
                    if (item != Items.AIR) {
                        ItemStack st = new ItemStack(item);
                        Entry e = new Entry(st, id, keyOf(st, id));
                        if (!excluded.test(e) && seen.add(e.key)) res.add(e);
                    }
                } catch (Exception ignored) {
                }
            }
        }
        return res;
    }

    private static Predicate<Entry> matcher(String raw) {
        String s = raw.trim();
        try {
            if (s.startsWith("#")) {
                TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(s.substring(1)));
                return e -> e.stack.is(tag);
            }
            if (s.startsWith("@")) {
                String ns = s.substring(1);
                return e -> e.id.getNamespace().equals(ns);
            }
            if (s.startsWith("tab:")) {
                Pattern p = glob(s.substring(4));
                return e -> e.tabs.stream().anyMatch(t -> p.matcher(t.toString()).matches());
            }
            if (!s.contains(":")) s = "minecraft:" + s;
            Pattern p = glob(s);
            return e -> p.matcher(e.id.toString()).matches();
        } catch (Exception ex) {
            ForeverTabs.LOG.warn("[Forever Tabs] Bad matcher '{}'", raw);
            return e -> false;
        }
    }

    private static Pattern glob(String g) {
        List<String> parts = new ArrayList<>();
        for (String part : g.split("\\*", -1)) parts.add(Pattern.quote(part));
        return Pattern.compile(String.join(".*", parts));
    }

    private static void writeDump(Map<ResourceLocation, List<Entry>> tabEntries, Map<ResourceLocation, CreativeModeTab> tabById, Set<ResourceLocation> hidden) {
        try (BufferedWriter w = Files.newBufferedWriter(TabConfig.dir().resolve("dump.txt"), StandardCharsets.UTF_8)) {
            w.write("# Every creative tab Forever Tabs saw on the last build. HIDDEN = removed from the creative screen.\n\n");
            for (Map.Entry<ResourceLocation, List<Entry>> te : tabEntries.entrySet()) {
                ResourceLocation tid = te.getKey();
                w.write((hidden.contains(tid) ? "[HIDDEN] " : "[shown]  ") + tid + "  \"" + tabById.get(tid).getDisplayName().getString() + "\"  (" + te.getValue().size() + " items)\n");
                for (Entry e : te.getValue()) w.write("    " + e.id + "\n");
                w.write("\n");
            }
        } catch (Exception ex) {
            ForeverTabs.LOG.warn("[Forever Tabs] Could not write dump.txt", ex);
        }
    }
}
