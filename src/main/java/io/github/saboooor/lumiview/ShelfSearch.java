package io.github.saboooor.lumiview;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.WritableBookMeta;

/** Match public shelf previews or the searcher's own items against a sample or shopping list. */
record ShelfSearch(ItemStack sample, List<String> terms) {
    // Searches run on the server thread. Cache only the finite set of material names.
    private static final Map<Material, Target> MATERIALS = new EnumMap<>(Material.class);

    static ShelfSearch from(ItemStack held) {
        if (held.isEmpty() || ItemComponents.hidesTooltip(held)) return null;
        if (held.getType() == Material.WRITABLE_BOOK && held.getItemMeta() instanceof WritableBookMeta book
                && book.getPageCount() > 0) {
            var terms = book.getPage(1).lines().map(String::stripLeading)
                    .filter(line -> line.startsWith("?"))
                    .map(line -> normalize(line.substring(1))).filter(term -> !term.isEmpty())
                    .distinct().limit(12).toList();
            return new ShelfSearch(held, terms);
        }
        return new ShelfSearch(held, List.of());
    }

    private static String normalize(String value) {
        return value.replace('_', ' ').strip().toLowerCase(Locale.ROOT);
    }

    boolean matches(ItemStack preview) {
        if (terms.isEmpty()) return sample.isSimilar(preview);
        var target = target(preview);
        if (target == null) return false;
        for (String term : terms) if (target.matches(term)) return true;
        return false;
    }

    // Count each phrase independently. Skip the actual list even when searching for books.
    long[] onHand(PlayerInventory inventory) {
        long[] counts = new long[terms.size()];
        ItemStack[] items = inventory.getStorageContents();
        int hand = inventory.getHeldItemSlot();
        for (int slot = 0; slot < items.length; slot++) {
            ItemStack item = items[slot];
            if (slot == hand || item == null || item.isEmpty()) continue;
            var target = target(item);
            if (target == null) continue;
            for (int i = 0; i < counts.length; i++) {
                if (target.matches(terms.get(i))) counts[i] += item.getAmount();
            }
        }
        return counts;
    }

    private record Target(String material, String name) {
        boolean matches(String term) { return material.contains(term) || name.contains(term); }
    }

    private static Target target(ItemStack item) {
        if (ItemComponents.hidesTooltip(item)) return null;
        var plain = MATERIALS.computeIfAbsent(item.getType(), type -> new Target(normalize(type.name()), ""));
        var name = ItemComponents.customName(item);
        return name == null ? plain : new Target(plain.material(), normalize(PlainTextComponentSerializer.plainText().serialize(name)));
    }
}
