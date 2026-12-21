package dev.uns.client;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A local snapshot of the NEU item repository, loaded only when the browser is opened. */
final class ItemCatalog {
    record Entry(String id, String name, String icon, List<String> lore, List<Recipe> recipes) {
        ItemStack stack() {
            Identifier key = Identifier.tryParse(icon == null ? "" : icon);
            return new ItemStack(key == null ? Items.PAPER :
                BuiltInRegistries.ITEM.getOptional(key).orElse(Items.PAPER));
        }
    }
    record Recipe(String type, List<String> grid, List<String> inputs, int count, long duration, long coins) {}
    private static List<Entry> entries;
    private static Map<String, Entry> byId;
    private static Map<String, List<Entry>> usages;
    static synchronized List<Entry> all() {
        if (entries == null) {
            try (var stream = ItemCatalog.class.getResourceAsStream("/assets/uns/neu-items.json.gz")) {
                if (stream == null) throw new IllegalStateException("Missing item catalog");
                try (var reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                    Entry[] data = new Gson().fromJson(reader, Entry[].class);
                    Map<String, Entry> index = new HashMap<>();
                    for (Entry item : data) index.put(item.id(), item);
                    entries = Arrays.stream(data).sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Entry::id)).toList();
                    byId = index;
                }
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger("Uns").error("Could not load item catalog", e);
                entries = List.of(); byId = Map.of();
            }
        }
        return entries;
    }
    static Entry find(String id) { all(); return byId.get(id); }
    static synchronized List<Entry> usedIn(String id) {
        if (usages == null) {
            Map<String, Set<Entry>> index = new HashMap<>();
            for (Entry item : all()) for (Recipe recipe : item.recipes()) {
                for (String value : java.util.stream.Stream.concat(recipe.grid().stream(), recipe.inputs().stream()).toList()) {
                    if (value.isEmpty()) continue;
                    index.computeIfAbsent(ingredientId(value), key -> new LinkedHashSet<>()).add(item);
                }
            }
            usages = new HashMap<>();
            index.forEach((key, value) -> usages.put(key, List.copyOf(value)));
        }
        return usages.getOrDefault(id, List.of());
    }
    static String ingredientId(String value) {
        int colon = value.lastIndexOf(':');
        return colon > 0 && value.substring(colon + 1).matches("[0-9]+(?:\\.[0-9]+)?")
            ? value.substring(0, colon) : value;
    }
    static String quantity(String value) {
        String id = ingredientId(value);
        if (id.equals(value)) return "";
        return value.substring(id.length() + 1).replaceFirst("\\.0+$", "");
    }
    private ItemCatalog() {}
}
