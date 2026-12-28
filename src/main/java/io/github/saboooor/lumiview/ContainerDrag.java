package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Paper supplies proposed final stacks in raw view slots, including the player's own inventory. */
record ContainerDrag(ItemStack sample, Map<Integer, Integer> expected) {
    static ContainerDrag capture(Map<Integer, ItemStack> proposed, int size) {
        ItemStack sample = null;
        Map<Integer, Integer> expected = new HashMap<>();
        for (var entry : proposed.entrySet()) {
            int slot = entry.getKey();
            if (slot < 0 || slot >= size) continue;
            ItemStack next = entry.getValue();
            if (next == null || next.isEmpty()) continue;
            if (sample == null) sample = next.clone();
            else if (!sample.isSimilar(next)) return null;
            expected.put(slot, next.getAmount());
        }
        return sample == null ? null : new ContainerDrag(sample, expected);
    }

    int addedTo(Inventory target) {
        long added = 0;
        for (var entry : expected.entrySet()) {
            ItemStack before = target.getItem(entry.getKey());
            int count = entry.getValue();
            if (before != null && !before.isEmpty()) {
                if (!sample.isSimilar(before) || before.getAmount() > count) return 0;
                count -= before.getAmount();
            }
            added += count;
        }
        // A creative drag can fill several full stacks. Display at most one legal stack.
        return (int) Math.min(added, sample.getMaxStackSize());
    }

    ItemStack confirmed(Inventory target, int moved) {
        ItemStack stored = null;
        for (var entry : expected.entrySet()) {
            stored = target.getItem(entry.getKey());
            if (stored == null || stored.getAmount() != entry.getValue() || !sample.isSimilar(stored)) return null;
        }
        if (stored == null || stored.getAmount() == moved) return stored;
        return stored.asQuantity(moved);
    }
}
