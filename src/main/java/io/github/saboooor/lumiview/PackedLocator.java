package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Locate matching items in the viewer's carried containers, without opening them. */
final class PackedLocator {
    private static final int LIMIT = 5;
    private static final Component HIDDEN = Component.text("Show holograms and activity to search carried containers.", NamedTextColor.GRAY);

    private PackedLocator() {}

    static Component locate(Player viewer, String label, String words, ItemPresentations offers) {
        if (viewer.isDead() || !HologramGroup.ACTIVITY.visibleTo(viewer)) return HIDDEN;
        var inventory = viewer.getInventory();
        ShelfSearch search;
        if (words == null) {
            var held = inventory.getItemInMainHand();
            if (held.isEmpty() && offers != null) {
                var request = offers.request(viewer);
                if (request != null) return results(inventory, request.search(), request.amount());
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

    static Component room(Player viewer) {
        if (viewer.isDead() || !HologramGroup.ACTIVITY.visibleTo(viewer)) return HIDDEN;
        var inventory = viewer.getInventory();
        var sample = inventory.getItemInMainHand();
        if (!NoteItems.visible(sample) || CarriedStorage.supports(sample.getType())) {
            return Component.text("Hold a visible stack other than a shulker box or bundle.", NamedTextColor.GRAY);
        }
        return room(sample, inventory.getStorageContents(), inventory.getItemInOffHand(), "Holding");
    }

    static Component room(ItemStack sample, ItemStack[] storage, ItemStack offhand, String source) {
        var reader = new CarriedStorage.PackedReader<Long>((box, items) -> (long) PackingSpace.remaining(sample, box, items));
        var result = scan(storage, offhand, reader, null, -1);
        var matches = result.slots();
        long total = result.total();
        if (matches.isEmpty()) return Component.text("No known room in carried boxes or bundles.", NamedTextColor.GRAY);
        int needed = sample.getAmount();
        // Fill the tightest whole-stack fit first, then show larger partial fits before smaller ones.
        matches.sort(Comparator.comparing((Match match) -> match.amount < needed)
                .thenComparingLong(match -> match.amount >= needed ? match.amount : -match.amount));
        var text = Component.text().append(Component.text("Room for " + total + " · " + source + " " + needed, NamedTextColor.GOLD));
        if (total < needed) text.append(Component.text(" · Left over " + (needed - total), NamedTextColor.YELLOW));
        return list(text, matches, needed);
    }

    private record Match(int slot, ItemStack box, long amount) {
        Component line(int needed) {
            // Chat must not inherit click events, hover text or extra lines from an item name.
            var name = ActivityLabels.caption(ItemComponents.customName(box));
            return Component.text(MatchingStacks.position(slot) + " · ", NamedTextColor.AQUA)
                    .append(name == null ? Component.translatable(box.getType(), NamedTextColor.WHITE)
                            : Component.text(name, NamedTextColor.WHITE))
                    .append(Component.text((needed == 0 ? " × " : " · Room ") + amount,
                            amount >= needed ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
        }
    }

    private record Scan(List<Match> slots, long total, long loose) {}

    private static Scan scan(ItemStack[] storage, ItemStack other, CarriedStorage.PackedReader<Long> reader,
                             ShelfSearch looseItems, int listSlot) {
        var matches = new ArrayList<Match>();
        long total = 0, loose = 0;
        for (int i = 0; i <= storage.length; i++) {
            boolean offhand = i == storage.length;
            var box = offhand ? other : storage[i];
            // List progress counts loose storage only, excluding the book. A requested item can be in either hand.
            if (looseItems != null && (listSlot < 0 || !offhand && i != listSlot)
                    && box != null && !box.isEmpty() && looseItems.matches(box)) loose += box.getAmount();
            Long perBox = reader.read(box);
            if (perBox == null || perBox == 0) continue;
            long amount = perBox * box.getAmount();
            matches.add(new Match(offhand ? -1 : i, box, amount));
            total += amount;
        }
        return new Scan(matches, total, loose);
    }

    static Component results(PlayerInventory inventory, ShelfSearch search, int requested) {
        return results(inventory, search, requested, -1);
    }

    static Component listEntry(PlayerInventory inventory, ShelfSearch single) {
        return results(inventory, single, single.terms().getFirst().requested(), inventory.getHeldItemSlot());
    }

    private static Component results(PlayerInventory inventory, ShelfSearch search, int requested, int listSlot) {
        var reader = new CarriedStorage.PackedReader<>(items -> count(items, search));
        var result = scan(inventory.getStorageContents(), inventory.getItemInOffHand(), reader,
                requested > 0 ? search : null, listSlot);
        var matches = result.slots();
        long total = result.total(), loose = result.loose();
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
        return list(text, matches, 0);
    }

    private static Component list(TextComponent.Builder text, List<Match> matches, int needed) {
        for (int i = 0; i < Math.min(matches.size(), LIMIT); i++) text.appendNewline().append(matches.get(i).line(needed));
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
