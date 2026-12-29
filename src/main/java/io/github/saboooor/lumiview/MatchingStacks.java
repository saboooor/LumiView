package io.github.saboooor.lumiview;

import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Count matching storage items without assuming which slots a click will use. */
record MatchingStacks(ItemStack first, long total) {
    static String position(int slot) {
        if (slot < 0 || slot == 40) return "Offhand";
        if (slot < 9) return "Hotbar " + (slot + 1);
        return slot < 36 ? "Row " + slot / 9 + " · Slot " + (slot % 9 + 1) : "Equipment";
    }

    static boolean visibleType(ItemStack item, Material type) {
        return item != null && item.getType() == type && !ItemComponents.hidesName(item);
    }

    static long visible(PlayerInventory inventory, Material type) {
        long count = visible(inventory.getStorageContents(), type);
        var offhand = inventory.getItemInOffHand();
        if (visibleType(offhand, type)) count += offhand.getAmount();
        return count;
    }

    static long visible(ItemStack[] storage, Material type) {
        long count = 0;
        for (var item : storage) {
            if (visibleType(item, type)) count += item.getAmount();
        }
        return count;
    }

    static MatchingStacks in(Inventory inventory, ItemStack target) {
        return in(inventory.getStorageContents(), target);
    }

    // Storage includes the hotbar but excludes the offhand and armor.
    static long carried(ItemStack[] storage, ItemStack offhand, ItemStack target) {
        long extra = target == offhand || target.isSimilar(offhand) ? offhand.getAmount() : 0;
        return in(storage, target).total() + extra;
    }

    private static MatchingStacks in(ItemStack[] storage, ItemStack target) {
        ItemStack first = null;
        long total = 0;
        for (ItemStack item : storage) {
            if (item == null || item.isEmpty() || !target.isSimilar(item)) continue;
            if (first == null) first = item;
            total += item.getAmount();
        }
        return new MatchingStacks(first, total);
    }
}
