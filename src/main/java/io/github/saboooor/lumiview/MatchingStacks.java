package io.github.saboooor.lumiview;

import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Count matching storage items without assuming which slots a click will use. */
record MatchingStacks(ItemStack first, long total) {
    static boolean visibleType(ItemStack item, Material type) {
        return item != null && item.getType() == type && !ItemComponents.hidesName(item);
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
