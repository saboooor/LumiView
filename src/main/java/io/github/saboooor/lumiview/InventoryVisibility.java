package io.github.saboooor.lumiview;

import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Lockable;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.loot.Lootable;

/** Public displays must respect protection even when a player has a key or a hopper moved the item. */
final class InventoryVisibility {
    private InventoryVisibility() {}

    static boolean canDisplay(Inventory inventory) {
        InventoryHolder holder = inventory.getHolder(false);
        if (holder instanceof DoubleChest pair) {
            return pair.getLeftSide(false) instanceof Chest left && pair.getRightSide(false) instanceof Chest right
                    && canDisplay(left) && canDisplay(right);
        }
        return canDisplay(holder);
    }

    static boolean canDisplay(InventoryHolder holder) {
        if (holder instanceof Lockable lockable && lockable.isLocked()) return false;
        return !(holder instanceof Lootable lootable) || lootable.getLootTable() == null;
    }
}
