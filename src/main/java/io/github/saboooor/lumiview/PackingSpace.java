package io.github.saboooor.lumiview;

import java.util.List;
import org.apache.commons.lang3.math.Fraction;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Estimate space for one exact stack type in a single carried container. */
final class PackingSpace {
    private PackingSpace() {}

    static int remaining(ItemStack sample, ItemStack box, List<ItemStack> contents) {
        return CarriedStorage.bundle(box.getType()) ? bundle(sample, contents) : shulker(sample, contents);
    }

    // A pickup may merge into an existing offhand stack, but can't start a new stack there.
    static int pickup(PlayerInventory inventory, ItemStack sample) {
        int limit = Math.min(inventory.getMaxStackSize(), sample.getMaxStackSize());
        if (limit <= 0) return 0;
        int count = sample.getAmount(), room = 0;
        for (var slot : inventory.getStorageContents()) {
            room += slot == null || slot.isEmpty() ? limit : mergeSpace(sample, slot, limit);
            if (room >= count) return count;
        }
        var other = inventory.getItemInOffHand();
        if (!other.isEmpty()) room += mergeSpace(sample, other, limit);
        return Math.min(room, count);
    }

    private static int mergeSpace(ItemStack sample, ItemStack stack, int limit) {
        int free = limit - stack.getAmount();
        return free > 0 && sample.isSimilar(stack) ? free : 0;
    }

    private static int shulker(ItemStack sample, List<ItemStack> contents) {
        // Paper can omit trailing empty slots from the container component.
        if (contents.size() > 27) return 0;
        int limit = sample.getMaxStackSize(), free = 27, partial = 0;
        for (var stack : contents) {
            if (stack.isEmpty()) continue;
            if (ItemComponents.hidesName(stack)) return 0;
            free--;
            partial += mergeSpace(sample, stack, limit);
        }
        return free * limit + partial;
    }

    private static int bundle(ItemStack sample, List<ItemStack> contents) {
        if (ItemComponents.specialBundleWeight(sample)) return 0;
        // One item uses 1 / its stack limit. Match the server's exact fractions for custom limits.
        try {
            var used = Fraction.ZERO;
            for (var stack : contents) {
                if (stack.isEmpty() || ItemComponents.hidesName(stack) || ItemComponents.specialBundleWeight(stack)) return 0;
                used = used.add(Fraction.getReducedFraction(stack.getAmount(), stack.getMaxStackSize()));
                if (used.compareTo(Fraction.ONE) >= 0) return 0;
            }
            return Fraction.ONE.subtract(used).multiplyBy(Fraction.getFraction(sample.getMaxStackSize(), 1)).intValue();
        } catch (ArithmeticException unsupportedWeight) {
            // Malformed or overflowing custom fractions cannot be added to a vanilla bundle.
            return 0;
        }
    }
}
