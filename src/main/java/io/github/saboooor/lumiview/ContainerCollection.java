package io.github.saboooor.lumiview;

import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** A double-click can collect from both inventories, regardless of which slot was clicked. */
record ContainerCollection(Inventory source, ItemStack sample, long total, int held) {
    private record Matches(ItemStack first, long total) {}

    static ContainerCollection capture(Inventory source, ItemStack cursor) {
        if (cursor == null || cursor.isEmpty() || cursor.getAmount() >= cursor.getMaxStackSize()
                || !publicContainer(source)) return null;
        Matches matches = matching(source, cursor);
        if (matches.first() == null) return null;
        // Only the container's copy can become the public animation.
        return new ContainerCollection(source, matches.first().clone(), matches.total(), cursor.getAmount());
    }

    ItemStack collectedBy(Player player) {
        if (!source.equals(player.getOpenInventory().getTopInventory()) || !publicContainer(source)) return null;
        ItemStack cursor = player.getItemOnCursor();
        if (cursor == null || cursor.isEmpty() || !sample.isSimilar(cursor)) return null;
        int gained = cursor.getAmount() - held;
        if (gained <= 0) return null;
        long removed = total - matching(source, sample).total();
        if (removed <= 0 || removed > gained) return null;
        sample.setAmount((int) removed);
        return sample;
    }

    private static Matches matching(Inventory inventory, ItemStack target) {
        ItemStack first = null;
        long total = 0;
        for (ItemStack item : inventory.getStorageContents()) {
            if (item == null || item.isEmpty() || !target.isSimilar(item)) continue;
            if (first == null) first = item;
            total += item.getAmount();
        }
        return new Matches(first, total);
    }

    private static boolean publicContainer(Inventory source) {
        var holder = source.getHolder(false);
        if (holder instanceof DoubleChest pair) {
            return pair.getLeftSide(false) instanceof Chest left && pair.getRightSide(false) instanceof Chest right
                    && left.isPlaced() && right.isPlaced() && !left.isLocked() && !right.isLocked()
                    && left.getLootTable() == null && right.getLootTable() == null && source.equals(pair.getInventory());
        }
        return holder instanceof Container container && container.isPlaced()
                && LumiViewPlugin.safeToPreview(container) && source.equals(container.getInventory());
    }
}
