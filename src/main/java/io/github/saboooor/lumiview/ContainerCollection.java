package io.github.saboooor.lumiview;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** A double-click can collect from both inventories, regardless of which slot was clicked. */
record ContainerCollection(Inventory source, ItemStack sample, long total, int held) {
    static ContainerCollection capture(Inventory source, ItemStack cursor) {
        if (cursor == null || cursor.isEmpty() || cursor.getAmount() >= cursor.getMaxStackSize()
                || !InventoryVisibility.isPublicStorage(source)) return null;
        MatchingStacks matches = MatchingStacks.in(source, cursor);
        if (matches.first() == null) return null;
        // Only the container's copy can become the public animation.
        return new ContainerCollection(source, matches.first().clone(), matches.total(), cursor.getAmount());
    }

    ItemStack collectedBy(Player player) {
        if (!source.equals(player.getOpenInventory().getTopInventory())
                || !InventoryVisibility.isPublicStorage(source)) return null;
        ItemStack cursor = player.getItemOnCursor();
        if (cursor == null || cursor.isEmpty() || !sample.isSimilar(cursor)) return null;
        int gained = cursor.getAmount() - held;
        if (gained <= 0) return null;
        long removed = total - MatchingStacks.in(source, sample).total();
        if (removed <= 0 || removed > gained) return null;
        sample.setAmount((int) removed);
        return sample;
    }
}
