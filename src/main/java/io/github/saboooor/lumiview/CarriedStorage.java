package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.LinkedHashMap;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Private shopping lists and packing lists for the viewer's own supplies. */
record CarriedStorage(ActivityLabels labels) implements SneakInspections.Tool {
    private static final int ROWS = 5;
    private static final NamespacedKey LOCK = NamespacedKey.minecraft("lock");

    static boolean supports(Material type) {
        String name = type.name();
        return !name.startsWith("LEGACY_") && (type == Material.SHULKER_BOX || name.endsWith("_SHULKER_BOX")
                || type == Material.BUNDLE || name.endsWith("_BUNDLE"));
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        Material main = held.getType();
        boolean checklist = main == Material.WRITABLE_BOOK;
        if (!checklist && !supports(main)) return;
        var offhand = player.getInventory().getItemInOffHand();
        Material type = offhand.getType();
        if (type != Material.PAPER && (checklist || type != Material.WRITABLE_BOOK)) return;
        ShelfSearch search = null;
        if (checklist || type == Material.WRITABLE_BOOK) {
            search = ShelfSearch.from(player, checklist ? held : offhand);
            if (search == null || search.terms().isEmpty()) return;
        }
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var text = checklist ? checklist(search, player.getInventory()) : preview(held, search);
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static Component checklist(ShelfSearch search, PlayerInventory inventory) {
        return progress(search, search.onHand(inventory), search.hasGoals() ? "Ready · " : "On hand · ");
    }

    private static Component progress(ShelfSearch search, long[] counts, String heading) {
        int found = 0;
        var lines = Component.text();
        for (int i = 0; i < counts.length; i++) {
            var entry = search.terms().get(i);
            String term = entry.phrase();
            if (term.codePointCount(0, term.length()) > 24) term = term.substring(0, term.offsetByCodePoints(0, 24)) + "…";
            boolean complete = counts[i] >= Math.max(1, entry.requested());
            if (complete) found++;
            String goal = entry.requested() > 0 ? "/" + entry.requested() : "";
            lines.appendNewline().append(Component.text(term + " × " + counts[i] + goal,
                    complete ? NamedTextColor.GREEN : counts[i] > 0 ? NamedTextColor.YELLOW : NamedTextColor.RED));
        }
        return Component.text(heading + found + "/" + counts.length, NamedTextColor.GOLD).append(lines.build());
    }

    static Component preview(ItemStack held, ShelfSearch search) {
        boolean bundle = held.getType().name().endsWith("BUNDLE");
        var display = held.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (ItemComponents.hides(display, DataComponentTypes.CUSTOM_NAME, DataComponentTypes.ITEM_NAME,
                bundle ? DataComponentTypes.BUNDLE_CONTENTS : DataComponentTypes.CONTAINER)) return null;
        // Paper exposes the lock component through its registry without a typed accessor.
        if (held.hasData(DataComponentTypes.CONTAINER_LOOT) || held.hasData(Registry.DATA_COMPONENT_TYPE.getOrThrow(LOCK))) return null;
        if (bundle) {
            var contents = held.getData(DataComponentTypes.BUNDLE_CONTENTS);
            return contents == null ? null : summary(held.effectiveName(), contents.contents(), search);
        }
        var contents = held.getData(DataComponentTypes.CONTAINER);
        return contents == null ? null : summary(held.effectiveName(), contents.contents(), search);
    }

    static Component summary(Component title, List<ItemStack> contents, ShelfSearch search) {
        if (search != null && search.hasGoals()) {
            return Component.text().append(title).append(progress(search, search.packed(contents), " · Packed ")).build();
        }
        var counts = new LinkedHashMap<ItemStack, Long>();
        boolean empty = true;
        for (ItemStack item : contents) {
            if (item.isEmpty()) continue;
            empty = false;
            if (search == null ? ItemComponents.hidesName(item) : !search.matches(item)) continue;
            counts.merge(item.asOne(), (long) item.getAmount(), Long::sum);
        }
        if (counts.isEmpty()) {
            if (!empty && search == null) return null;
            String message = search == null ? "Empty" : "No matches";
            return title.append(Component.newline()).append(Component.text(message, NamedTextColor.GRAY));
        }
        var text = Component.text().append(title);
        if (search != null) text.append(Component.text(" · Matches", NamedTextColor.AQUA));
        int rows = 0;
        for (var entry : counts.entrySet()) {
            if (rows++ == ROWS) {
                text.appendNewline().append(Component.text("+ " + (counts.size() - ROWS) + " more", NamedTextColor.GRAY));
                break;
            }
            var item = entry.getKey();
            text.appendNewline().append(BookReading.sharedCover(item, ItemComponents.writtenBook(item)))
                    .append(Component.text(" × " + entry.getValue(), NamedTextColor.GREEN));
        }
        return text.build();
    }
}
