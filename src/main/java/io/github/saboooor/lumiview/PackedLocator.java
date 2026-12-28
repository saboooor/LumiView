package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Locate matching items in the viewer's carried containers, without opening them. */
final class PackedLocator {
    private static final int LIMIT = 5;

    private PackedLocator() {}

    static Component locate(Player viewer, String label, String words, ItemPresentations offers) {
        if (viewer.isDead() || !HologramGroup.ACTIVITY.visibleTo(viewer)) {
            return Component.text("Show holograms and activity to search carried containers.", NamedTextColor.GRAY);
        }
        var inventory = viewer.getInventory();
        ShelfSearch search;
        if (words == null) {
            var held = inventory.getItemInMainHand();
            if (held.isEmpty() && offers != null) {
                var request = offers.request(viewer);
                if (request != null) return results(inventory, ShelfSearch.request(request.type()), request.amount());
            }
            search = ShelfSearch.from(viewer, held);
        } else {
            search = ShelfSearch.phrase(words);
        }
        if (search == null) {
            return Component.text("Hold a sample or shopping list, or use /" + label + " locate packed <words...>.", NamedTextColor.GRAY);
        }
        return results(inventory, search, 0);
    }

    private record Match(int slot, ItemStack box, long amount) {
        Component line() {
            String position = slot < 0 ? "Offhand" : slot < 9 ? "Hotbar " + (slot + 1)
                    : "Row " + slot / 9 + " · Slot " + (slot % 9 + 1);
            // Chat must not inherit click events, hover text or extra lines from an item name.
            var name = ActivityLabels.caption(ItemComponents.customName(box));
            return Component.text(position + " · ", NamedTextColor.AQUA)
                    .append(name == null ? Component.translatable(box.getType(), NamedTextColor.WHITE)
                            : Component.text(name, NamedTextColor.WHITE))
                    .append(Component.text(" × " + amount, NamedTextColor.GREEN));
        }
    }

    static Component results(PlayerInventory inventory, ShelfSearch search, int requested) {
        var reader = new CarriedStorage.PackedReader<>(items -> count(items, search));
        var matches = new ArrayList<Match>();
        var storage = inventory.getStorageContents();
        long total = 0, loose = 0;
        for (int i = 0; i <= storage.length; i++) {
            boolean offhand = i == storage.length;
            var box = offhand ? inventory.getItemInOffHand() : storage[i];
            if (requested > 0 && box != null && search.matches(box)) loose += box.getAmount();
            Long perBox = reader.read(box);
            if (perBox == null || perBox == 0) continue;
            long amount = perBox * box.getAmount();
            matches.add(new Match(offhand ? -1 : i, box, amount));
            total += amount;
        }
        var text = Component.text();
        if (requested > 0) {
            long missing = requested - loose - total;
            text.append(Component.text("Requested × " + requested, NamedTextColor.GOLD))
                    .appendNewline().append(Component.text("Loose " + loose + " · Packed " + total, NamedTextColor.WHITE))
                    .append(missing <= 0 ? Component.text(" · Ready", NamedTextColor.GREEN)
                            : Component.text(" · Need " + missing, NamedTextColor.YELLOW));
        } else if (matches.isEmpty()) {
            return Component.text("No matches in carried boxes or bundles.", NamedTextColor.GRAY);
        } else {
            text.append(Component.text("Packed matches × " + total, NamedTextColor.GOLD));
        }
        matches.sort(Comparator.comparingLong(Match::amount).reversed());
        for (int i = 0; i < Math.min(matches.size(), LIMIT); i++) text.appendNewline().append(matches.get(i).line());
        int more = matches.size() - LIMIT;
        if (more > 0) text.appendNewline().append(Component.text("+ " + more + (more == 1 ? " more slot" : " more slots"),
                NamedTextColor.GRAY));
        return text.build();
    }

    private static long count(List<ItemStack> items, ShelfSearch search) {
        long total = 0;
        for (var item : items) {
            // A stack matching two shopping list entries still occupies just one slot.
            if (!item.isEmpty() && search.matches(item)) total += item.getAmount();
        }
        return total;
    }
}
