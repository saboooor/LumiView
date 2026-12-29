package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Only offer a draft for a known material. Never copy book text into chat or a command. */
record RequestPlan(boolean packed, boolean drafts) {
    static final int MAX_QUANTITY = 999_999_999;

    // Only emit complete, parseable shopping lists. Never use custom names or book text.
    static Component copyList(Map<Material, Long> amounts) {
        return copyList(amounts, "Copy list");
    }

    // A trade can run out of stock before reaching the goal. Crafting has no such limit.
    static Component batches(Map<Material, Long> ingredients, String title, long quantity, int output, long stock) {
        if (quantity <= 0 || output <= 0 || stock <= 0) return null;
        long batches = Math.min(stock, Math.ceilDiv(quantity, output));
        if (batches > MAX_QUANTITY) return null;
        long made = batches * output;
        var totals = new LinkedHashMap<Material, Long>();
        for (var entry : ingredients.entrySet()) {
            long count = entry.getValue();
            if (count <= 0 || count > MAX_QUANTITY / batches) return null;
            totals.put(entry.getKey(), count * batches);
        }
        String label = title + " " + (made < quantity ? made + "/" : "") + quantity;
        if (made > quantity) label += " · " + (made - quantity) + " spare";
        return copyList(totals, label);
    }

    static Component copyList(Map<Material, Long> amounts, String title) {
        if (amounts.isEmpty() || amounts.size() > ShelfSearch.MAX_TERMS) return null;
        var lines = new ArrayList<String>(amounts.size());
        for (var entry : amounts.entrySet()) {
            long count = entry.getValue();
            if (count < 1 || count > MAX_QUANTITY) return null;
            lines.add("?" + count + "x =" + ItemIds.id(entry.getKey()));
        }
        var button = NoteItems.copy(title, String.join("\n", lines));
        int first = 0, page = 1;
        while (first < lines.size()) {
            int end = pageEnd(lines, first);
            if (first == 0 && end == lines.size()) break;
            String slice = String.join("\n", lines.subList(first, end));
            if (end < lines.size()) slice += "\n+page";
            button = button.appendSpace().append(NoteItems.copy("P" + page++, slice));
            first = end;
        }
        return button;
    }

    // The book editor rejects pastes over 14 rows. Budget 18 ASCII characters across 114 pixels
    // and allow the ID to wrap as a separate word after the quantity. Reserve one row for +page.
    private static int pageEnd(List<String> lines, int first) {
        int rows = 0;
        for (int i = first; i < lines.size(); i++) {
            String line = lines.get(i);
            rows += line.length() <= 18 ? 1 : 1 + Math.ceilDiv(line.length() - line.indexOf(' ') - 1, 18);
            if (i > first && rows > (i == lines.size() - 1 ? 14 : 13)) return i;
        }
        return lines.size();
    }

    private static LinkedHashMap<Material, Long> goals(ShelfSearch search) {
        var needs = new LinkedHashMap<Material, Long>();
        if (search != null) {
            for (var term : search.terms()) {
                var id = term.goalId();
                if (id == null) continue;
                var type = ItemIds.parse(id);
                if (type != null) needs.putIfAbsent(type, (long) term.requested());
            }
        }
        return needs;
    }

    record Shared(Component text, Map<Material, Long> goals, ItemStack modifier) {}

    // The ordinary list shares full goals. Only an explicit shortage request reads owner's stock.
    static Shared share(Player owner, ItemStack book, RequestPlan subtract) {
        if (book.getType() != Material.WRITABLE_BOOK) return null;
        // Continuation pages are private even when the owner shares their first page.
        var selected = goals(ShelfSearch.from(owner, book, 1));
        if (subtract != null && !selected.isEmpty()) {
            var inventory = owner.getInventory();
            subtract.count(inventory, selected, inventory.getHeldItemSlot());
            selected.values().removeIf(amount -> amount == 0);
        }
        return shared(selected, null);
    }

    static Shared shared(Map<Material, Long> selected, ItemStack modifier) {
        var copy = copyList(selected);
        if (copy == null) return null;
        String title = selected.size() == 1 ? "1 material" : selected.size() + " materials";
        var text = Component.text("Shared goals · " + title + " ", NamedTextColor.GOLD).append(copy);
        return new Shared(text, Collections.unmodifiableMap(selected), modifier == null ? null : modifier.clone());
    }

    static Component read(Player owner, String label, boolean packed) {
        if (packed && (owner.isDead() || !HologramGroup.ACTIVITY.visibleTo(owner))) {
            return Component.text("Show holograms and activity to search carried containers.", NamedTextColor.GRAY);
        }
        var inventory = owner.getInventory();
        var held = inventory.getItemInMainHand();
        var search = held.getType() == Material.WRITABLE_BOOK ? ShelfSearch.from(owner, held) : null;
        var needs = goals(search);
        if (needs.isEmpty()) {
            return Component.text("Hold a book and quill with a quantity and exact item ID on page one, like ?64x oak_log.",
                    NamedTextColor.GRAY);
        }
        return new RequestPlan(packed, true).check(inventory, label, needs, inventory.getHeldItemSlot(),
                needs.size() < search.terms().size());
    }

    // The sample itself can be useful here. Only a book supplying its own list is excluded.
    Component supplies(PlayerInventory inventory, String label, Map<Material, Long> parts) {
        return check(inventory, label, new LinkedHashMap<>(parts), -1, false);
    }

    private Component check(PlayerInventory inventory, String label, Map<Material, Long> needs, int excluded, boolean skipped) {
        count(inventory, needs, excluded);
        var text = Component.text().append(Component.text(packed ? "Private list · Loose + packed"
                : "Private list · Exact item quantities", NamedTextColor.AQUA));
        String base = "/" + label + " present ";
        for (var entry : needs.entrySet()) {
            Material type = entry.getKey();
            long amount = entry.getValue();
            text.appendNewline().append(Component.translatable(type, NamedTextColor.WHITE));
            if (amount == 0) {
                text.append(Component.text(" · Ready", NamedTextColor.GREEN));
            } else {
                text.append(Component.text(" · Need " + amount, NamedTextColor.YELLOW));
                if (drafts) {
                    String goal = amount + " " + ItemIds.id(type);
                    text.appendSpace().append(draft("[Nearby]", NamedTextColor.GOLD, base + goal)).appendSpace()
                            .append(draft("[Private]", NamedTextColor.AQUA, base + "private " + goal));
                }
            }
        }
        if (skipped) {
            text.appendNewline().append(Component.text("Skipped partial names, duplicates or lines without quantities.", NamedTextColor.GRAY));
        }
        needs.values().removeIf(amount -> amount == 0);
        var copy = copyList(needs, "Copy missing");
        if (copy != null) {
            if (drafts) {
                text.appendNewline().append(Component.text("Empty your main hand and click to draft. Aim at one player for Private. "
                        + "Review before sending.", NamedTextColor.AQUA));
            }
            text.appendNewline().append(copy).append(Component.text(" · Shopping list of shortages", NamedTextColor.GRAY));
        }
        return text.build();
    }

    private static Component draft(String button, NamedTextColor color, String command) {
        return Component.text(button, color).hoverEvent(Component.text(command)).clickEvent(ClickEvent.suggestCommand(command));
    }

    private void count(PlayerInventory inventory, Map<Material, Long> needs, int excluded) {
        var storage = inventory.getStorageContents();
        var offhand = inventory.getItemInOffHand();
        for (int slot = 0; slot < storage.length; slot++) {
            if (slot != excluded) subtract(needs, storage[slot], 1);
        }
        subtract(needs, offhand, 1);
        if (!packed || complete(needs)) return;
        var reader = new CarriedStorage.PackedReader<List<ItemStack>>(contents -> contents);
        for (int slot = 0; slot <= storage.length; slot++) {
            if (slot == excluded && slot < storage.length) continue;
            var item = slot == storage.length ? offhand : storage[slot];
            var contents = reader.read(item);
            if (contents == null) continue;
            for (var inside : contents) subtract(needs, inside, item.getAmount());
            if (complete(needs)) return;
        }
    }

    private static boolean complete(Map<Material, Long> needs) {
        for (long missing : needs.values()) if (missing > 0) return false;
        return true;
    }

    private static void subtract(Map<Material, Long> needs, ItemStack item, int copies) {
        if (item == null || item.isEmpty() || copies < 1) return;
        Material type = item.getType();
        var left = needs.get(type);
        if (left == null || left == 0 || ItemComponents.hidesName(item)) return;
        needs.put(type, Math.max(0, left - (long) item.getAmount() * copies));
    }
}
