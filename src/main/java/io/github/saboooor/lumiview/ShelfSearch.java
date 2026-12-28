package io.github.saboooor.lumiview;

import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.WritableBookMeta;

/** Match public shelf previews or the searcher's own packed items against a sample or shopping list. */
record ShelfSearch(ItemStack sample, List<String> terms) {
    static ShelfSearch from(ItemStack held) {
        if (held.isEmpty()) return null;
        var meta = held.hasItemMeta() ? held.getItemMeta() : null;
        if (meta != null && meta.isHideTooltip()) return null;
        if (held.getType() == Material.WRITABLE_BOOK && meta instanceof WritableBookMeta book && book.getPageCount() > 0) {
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
        var meta = preview.hasItemMeta() ? preview.getItemMeta() : null;
        if (meta != null && meta.isHideTooltip()) return false;
        if (containsTerm(preview.getType().name())) return true;
        var name = meta == null ? null : meta.customName();
        return name != null && containsTerm(PlainTextComponentSerializer.plainText().serialize(name));
    }

    private boolean containsTerm(String value) {
        String name = normalize(value);
        for (String term : terms) if (name.contains(term)) return true;
        return false;
    }
}
