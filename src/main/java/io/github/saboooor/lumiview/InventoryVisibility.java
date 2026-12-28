package io.github.saboooor.lumiview;

import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Lockable;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.loot.Lootable;

/** Public displays must respect protection even when a player has a key or a hopper moved the item. */
final class InventoryVisibility {
    private InventoryVisibility() {}

    static boolean canDisplay(Inventory inventory) {
        return canDisplay(inventory, inventory.getHolder(false));
    }

    // A virtual menu can name a block as its holder without exposing that block's inventory.
    static boolean isPublicStorage(Inventory inventory) {
        return isPublicStorage(inventory, inventory.getHolder(false));
    }

    static boolean isPublicStorage(Inventory inventory, InventoryHolder holder) {
        return (holder instanceof Container || holder instanceof DoubleChest) && canDisplay(inventory, holder);
    }

    static boolean canDisplay(Inventory inventory, InventoryHolder holder) {
        if (holder instanceof Vehicle vehicle) {
            return vehicle.isValid() && !vehicle.isInvisible() && canDisplay(holder)
                    && inventory.equals(holder.getInventory());
        }
        if (holder instanceof DoubleChest pair) {
            return pair.getLeftSide(false) instanceof Chest left && pair.getRightSide(false) instanceof Chest right
                    && left.isPlaced() && right.isPlaced() && canDisplay(left) && canDisplay(right)
                    && inventory.equals(pair.getInventory());
        }
        if (!canDisplay(holder)) return false;
        if (!(holder instanceof Container container)) return true;
        if (!container.isPlaced()) return false;
        if (container instanceof Chest chest) {
            // A half-only view cannot prove the other half is public. Avoid loading its chunk.
            return chest.getBlockData() instanceof org.bukkit.block.data.type.Chest data
                    && data.getType() == Type.SINGLE && inventory.equals(chest.getBlockInventory());
        }
        return inventory.equals(container.getInventory());
    }

    static boolean visibleTo(InventoryHolder holder, Player viewer) {
        return !(holder instanceof Vehicle vehicle) || Sightline.tracked(viewer, vehicle);
    }

    static boolean canDisplay(InventoryHolder holder) {
        if (holder instanceof Lockable lockable && lockable.isLocked()) return false;
        return !(holder instanceof Lootable lootable) || lootable.getLootTable() == null;
    }
}
