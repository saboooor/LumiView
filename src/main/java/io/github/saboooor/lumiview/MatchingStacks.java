package io.github.saboooor.lumiview;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Count matching storage items without assuming which slots a click will use. */
record MatchingStacks(ItemStack first, long total) {
    static MatchingStacks in(Inventory inventory, ItemStack target) {
        ItemStack first = null;
        long total = 0;
        for (ItemStack item : inventory.getStorageContents()) {
            if (item == null || item.isEmpty() || !target.isSimilar(item)) continue;
            if (first == null) first = item;
            total += item.getAmount();
        }
        return new MatchingStacks(first, total);
    }
}
