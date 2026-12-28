package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Only offer a draft for a known material. Never copy book text into chat or a command. */
final class RequestPlan {
    private RequestPlan() {}

    static Component read(Player owner, String label) {
        var inventory = owner.getInventory();
        var held = inventory.getItemInMainHand();
        var search = held.getType() == Material.WRITABLE_BOOK ? ShelfSearch.from(owner, held) : null;
        var needs = new LinkedHashMap<Material, Integer>();
        if (search != null) {
            for (var term : search.terms()) {
                if (term.requested() == 0) continue;
                var type = ItemPresentations.material(term.phrase().replace(' ', '_'));
                if (type != null) needs.putIfAbsent(type, term.requested());
            }
        }
        if (needs.isEmpty()) {
            return Component.text("Hold a book and quill with a quantity and exact item ID on page one, like ?64x oak_log.",
                    NamedTextColor.GRAY);
        }
        count(inventory, needs);
        var text = Component.text().append(Component.text("Private list · Exact item quantities", NamedTextColor.AQUA));
        boolean missing = false;
        for (var entry : needs.entrySet()) {
            Material type = entry.getKey();
            int amount = entry.getValue();
            text.appendNewline().append(Component.translatable(type, NamedTextColor.WHITE));
            if (amount == 0) {
                text.append(Component.text(" · Ready", NamedTextColor.GREEN));
            } else {
                missing = true;
                String command = "/" + label + " present " + amount + " " + type.name().toLowerCase(Locale.ROOT);
                text.append(Component.text(" · Need " + amount + " ", NamedTextColor.YELLOW))
                        .append(Component.text("[Draft]", NamedTextColor.GOLD)
                                .hoverEvent(Component.text(command)).clickEvent(ClickEvent.suggestCommand(command)));
            }
        }
        if (needs.size() < search.terms().size()) {
            text.appendNewline().append(Component.text("Skipped partial names, duplicates or lines without quantities.", NamedTextColor.GRAY));
        }
        if (missing) {
            text.appendNewline().append(Component.text("Empty your main hand, then click Draft. Review before sending.",
                    NamedTextColor.AQUA));
        }
        return text.build();
    }

    private static void count(PlayerInventory inventory, Map<Material, Integer> needs) {
        var storage = inventory.getStorageContents();
        int book = inventory.getHeldItemSlot();
        for (int slot = 0; slot < storage.length; slot++) {
            if (slot != book) subtract(needs, storage[slot]);
        }
        subtract(needs, inventory.getItemInOffHand());
    }

    private static void subtract(Map<Material, Integer> needs, ItemStack item) {
        if (item == null || item.isEmpty()) return;
        Material type = item.getType();
        var left = needs.get(type);
        if (left == null || left == 0 || ItemComponents.hidesName(item)) return;
        needs.put(type, Math.max(0, left - item.getAmount()));
    }
}
