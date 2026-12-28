package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;

/** Snapshot the player's own table before the server returns the inputs. No recipes or grids are retained. */
final class CraftingNotes implements Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        // Both grids implement CraftingInventory. Only the table has nine inputs plus the result.
        if (event.getReason() != InventoryCloseEvent.Reason.PLAYER
                || !(event.getInventory() instanceof CraftingInventory table) || table.getSize() != 10
                || !(event.getPlayer() instanceof Player player) || player.getGameMode() == GameMode.SPECTATOR) return;
        var book = player.getInventory().getItemInOffHand();
        if (book.getType() != Material.WRITABLE_BOOK || ItemComponents.hidesName(book)) return;
        var site = table.getLocation();
        if (site == null || !ActivityLabels.canInspect(player, site)
                || site.getBlock().getType() != Material.CRAFTING_TABLE) return;
        var result = table.getResult();
        if (result == null || result.isEmpty() || ItemComponents.hidesName(result)) return;
        var text = note(result, table.getMatrix());
        if (text != null) player.sendMessage(text);
    }

    private static Component note(ItemStack result, ItemStack[] matrix) {
        if (matrix.length != 9) return null;
        var amounts = new LinkedHashMap<Material, Long>();
        var numbers = new LinkedHashMap<Material, Integer>();
        var grid = new StringBuilder();
        for (int slot = 0; slot < matrix.length; slot++) {
            if (slot != 0) grid.append(slot % 3 == 0 ? '\n' : ' ');
            var item = matrix[slot];
            if (item == null || item.isEmpty()) {
                grid.append('-');
                continue;
            }
            if (ItemComponents.hidesName(item)) return null;
            // A stack of 64 in one cell still represents one ingredient in this layout.
            var type = item.getType();
            amounts.merge(type, 1L, Long::sum);
            grid.append(numbers.computeIfAbsent(type, ignored -> numbers.size() + 1));
        }
        var copy = RequestPlan.copyList(amounts);
        if (copy == null) return null;
        var layout = Component.text().append(Component.text(grid.toString(), NamedTextColor.AQUA));
        amounts.forEach((type, count) -> layout.appendNewline()
                .append(Component.text(numbers.get(type) + " · " + count + " × ", NamedTextColor.GRAY))
                .append(Component.translatable(type)));
        return Component.text("Private recipe · " + result.getAmount() + " × ", NamedTextColor.GOLD)
                .append(Component.translatable(result.getType())).appendSpace()
                .append(Component.text("[Grid]", NamedTextColor.GREEN).hoverEvent(layout.build()))
                .appendSpace().append(copy);
    }
}
