package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.Map;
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
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.view.StonecutterView;

/** Snapshot the player's own table before the server returns the inputs. No recipes or grids are retained. */
final class CraftingNotes implements Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getReason() != InventoryCloseEvent.Reason.PLAYER) return;
        var inventory = event.getInventory();
        if (!(inventory instanceof CraftingInventory || inventory instanceof StonecutterInventory)
                || !(event.getPlayer() instanceof Player player) || player.getGameMode() == GameMode.SPECTATOR) return;
        // Both grids implement CraftingInventory. Only the table has nine inputs plus the result.
        if (inventory instanceof CraftingInventory && inventory.getSize() != 10) return;
        var book = player.getInventory().getItemInOffHand();
        if (book.getType() != Material.WRITABLE_BOOK || ItemComponents.hidesName(book)) return;
        var site = inventory.getLocation();
        if (site == null || !ActivityLabels.canInspect(player, site)) return;
        var type = site.getBlock().getType();
        var text = switch (inventory) {
            case CraftingInventory table when type == Material.CRAFTING_TABLE -> recipe(table);
            case StonecutterInventory cutter when type == Material.STONECUTTER
                    && event.getView() instanceof StonecutterView view && view.getSelectedRecipeIndex() >= 0 -> cut(cutter);
            default -> null;
        };
        if (text != null) player.sendMessage(text);
    }

    private static boolean visible(ItemStack stack) {
        return stack != null && !stack.isEmpty() && !ItemComponents.hidesName(stack);
    }

    private static Component cut(StonecutterInventory cutter) {
        var result = cutter.getResult();
        if (!visible(result)) return null;
        var input = cutter.getInputItem();
        if (!visible(input)) return null;
        long count = input.getAmount();
        var copy = RequestPlan.copyList(Map.of(input.getType(), count));
        if (copy == null) return null;
        return Component.text("Private cut · " + count + " × ", NamedTextColor.GOLD)
                .append(Component.translatable(input.getType()))
                .append(Component.text(" → " + count * result.getAmount() + " × "))
                .append(Component.translatable(result.getType())).appendSpace().append(copy);
    }

    private static Component recipe(CraftingInventory table) {
        var result = table.getResult();
        if (!visible(result)) return null;
        var matrix = table.getMatrix();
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
