package io.github.saboooor.lumiview;

import java.util.List;
import java.util.Locale;
import java.util.NavigableSet;
import java.util.TreeSet;
import org.bukkit.Material;

/** Exact vanilla item IDs for typed commands and shopping lists. */
final class ItemIds {
    private ItemIds() {}

    static String id(Material type) {
        return type.name().toLowerCase(Locale.ROOT);
    }

    // Check before case conversion. Some Unicode letters can expand into a different ASCII item ID.
    static boolean ascii(String name) {
        for (int i = 0; i < name.length(); i++) if (name.charAt(i) > 127) return false;
        return true;
    }

    static Material parse(String name) {
        if (!ascii(name)) return null;
        String key = name.toUpperCase(Locale.ROOT);
        if (key.startsWith("MINECRAFT:")) key = key.substring("MINECRAFT:".length());
        if (key.startsWith("LEGACY_")) return null;
        var type = Material.getMaterial(key);
        return type != null && type.isItem() && !type.isAir() ? type : null;
    }

    static Material parse(String[] args, int first, int end) {
        return parse(words(args, first, end));
    }

    private static String words(String[] args, int first, int end) {
        return first + 1 == end ? args[first] : String.join("_", List.of(args).subList(first, end));
    }

    // Build the sorted index only on the first tab completion.
    private static final class Index {
        private static final NavigableSet<String> IDS = new TreeSet<>();
        static {
            for (Material type : Material.values()) {
                if (parse(type.name()) != null) IDS.add(id(type));
            }
        }
    }

    static List<String> complete(String[] args, int first) {
        return complete(Index.IDS, args, first);
    }

    static List<String> complete(NavigableSet<String> names, String[] args, int first) {
        String raw = words(args, first, args.length);
        if (!ascii(raw)) return List.of();
        String input = raw.toLowerCase(Locale.ROOT);
        String namespace = input.startsWith("minecraft:") ? "minecraft:" : "";
        String prefix = input.substring(namespace.length());
        // The client only replaces the final word, including when earlier words use spaces.
        int offset = input.length() - args[args.length - 1].length();
        return names.tailSet(prefix, true).stream().takeWhile(name -> name.startsWith(prefix))
                .limit(32).map(name -> (namespace + name).substring(offset)).toList();
    }
}
