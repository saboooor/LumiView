package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Private shopping lists and packing lists for the viewer's own supplies. */
record CarriedStorage(ActivityLabels labels) implements SneakInspections.Tool {
    private static final int ROWS = 5;

    static boolean supports(Material type) {
        return bundle(type) || shulker(type);
    }

    static boolean shulker(Material type) {
        String name = type.name();
        return type == Material.SHULKER_BOX || !name.startsWith("LEGACY_") && name.endsWith("_SHULKER_BOX");
    }

    static boolean bundle(Material type) {
        return type == Material.BUNDLE || type != null && type.name().endsWith("_BUNDLE");
    }

    // Read-only references, one per unit. Adjacent copies can point to the same stack.
    static List<ItemStack> bundlePieces(ItemStack bundle, int limit) {
        var entries = ItemComponents.packedContents(bundle);
        if (entries == null || entries.isEmpty() || entries.size() > limit) return null;
        var pieces = new ArrayList<ItemStack>(limit);
        for (var entry : entries) {
            if (entry == null || entry.isEmpty()) return null;
            int count = entry.getAmount();
            if (count < 1 || count > limit - pieces.size()) return null;
            for (int i = 0; i < count; i++) pieces.add(entry);
        }
        return pieces;
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        Material main = held.getType();
        boolean checklist = main == Material.WRITABLE_BOOK;
        if (!checklist && !supports(main)) return;
        var offhand = player.getInventory().getItemInOffHand();
        Material type = offhand.getType();
        if (type != Material.PAPER && type != (checklist ? Material.CHEST : Material.WRITABLE_BOOK)) return;
        ShelfSearch search = null;
        if (checklist || type == Material.WRITABLE_BOOK) {
            search = ShelfSearch.from(player, checklist ? held : offhand);
            if (search == null || search.terms().isEmpty()) return;
        }
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        Component text;
        if (!checklist) text = preview(held, search);
        else if (type == Material.CHEST) text = withPacked(search, player.getInventory());
        else text = checklist(search, player.getInventory());
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static Component checklist(ShelfSearch search, PlayerInventory inventory) {
        return progress(search, search.onHand(inventory), search.hasGoals() ? "Ready · " : "On hand · ");
    }

    static Component withPacked(ShelfSearch search, PlayerInventory inventory) {
        var storage = Arrays.asList(inventory.getStorageContents());
        int held = inventory.getHeldItemSlot();
        long[] totals = search.count(storage, held);
        var reader = new PackedReader<>(search::packed);
        for (int slot = 0; slot < storage.size(); slot++) {
            if (slot == held) continue;
            var box = storage.get(slot);
            var packed = reader.read(box);
            if (packed == null) continue;
            // Unpack one level only. Contents are per item, including custom stackable boxes.
            for (int i = 0; i < totals.length; i++) totals[i] += packed[i] * box.getAmount();
        }
        return progress(search, totals, "On hand + packed · ");
    }

    // Paper copies each contained stack. Reuse only the last visible box's result within one scan.
    static final class PackedReader<T> {
        private final BiFunction<ItemStack, List<ItemStack>, T> count;
        private ItemStack previous;
        private T value;

        PackedReader(Function<List<ItemStack>, T> count) {
            this((box, contents) -> contents.isEmpty() ? null : count.apply(contents));
        }

        PackedReader(BiFunction<ItemStack, List<ItemStack>, T> count) { this.count = count; }

        T read(ItemStack box) {
            if (box == null || box.isEmpty() || !supports(box.getType())) return null;
            if (previous != null && box.equals(previous)) return value;
            var contents = ItemComponents.packedContents(box);
            if (contents == null) return null;
            value = count.apply(box, contents);
            previous = box;
            return value;
        }
    }

    private static Component progress(ShelfSearch search, long[] counts, String heading) {
        int found = 0;
        var lines = Component.text();
        for (int i = 0; i < counts.length; i++) {
            var entry = search.terms().get(i);
            if (entry.complete(counts[i])) found++;
            lines.appendNewline().append(progressEntry(entry, counts[i]));
        }
        return Component.text(heading + found + "/" + counts.length, NamedTextColor.GOLD).append(lines.build());
    }

    static Component progressEntry(ShelfSearch.Term entry, long count) {
        String goal = entry.requested() > 0 ? "/" + entry.requested() : "";
        return Component.text(ActivityLabels.abbreviate(entry.phrase()) + " × " + count + goal,
                entry.complete(count) ? NamedTextColor.GREEN : count > 0 ? NamedTextColor.YELLOW : NamedTextColor.RED);
    }

    static Component preview(ItemStack held, ShelfSearch search) {
        var contents = ItemComponents.packedContents(held);
        return contents == null ? null : summary(BookReading.sharedCover(held), contents, search);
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
            text.appendNewline().append(BookReading.sharedCover(item))
                    .append(Component.text(" × " + entry.getValue(), NamedTextColor.GREEN));
        }
        return text.build();
    }
}
