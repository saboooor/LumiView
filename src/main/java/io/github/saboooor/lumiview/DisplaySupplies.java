package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Plan a complete set from storage without mutating live items during protection checks. */
record DisplaySupplies(PlacedStack display, List<Slot> slots) {
    record Slot(int index, ItemStack before, ItemStack after) {}

    static DisplaySupplies plan(PlacedStack pattern, PlayerInventory inventory) {
        var storage = inventory.getStorageContents();
        int selected = inventory.getHeldItemSlot();
        int[] used = new int[storage.length];
        var pieces = new ArrayList<ItemStack>();
        for (var sample : pattern.items()) {
            int slot = 0;
            while (slot < storage.length) {
                var item = storage[slot];
                if (slot != selected && item != null && !item.isEmpty()
                        && item.getAmount() > used[slot] && sample.isSimilar(item)) break;
                slot++;
            }
            if (slot == storage.length) return null;
            used[slot]++;
            pieces.add(storage[slot]);
        }
        var slots = new ArrayList<Slot>();
        for (int i = 0; i < storage.length; i++) {
            if (used[i] == 0) continue;
            var before = storage[i].clone();
            int left = before.getAmount() - used[i];
            slots.add(new Slot(i, before, left == 0 ? null : before.asQuantity(left)));
        }
        // PlacedStack detaches one unit of each of the builder's items in the original order.
        return new DisplaySupplies(new PlacedStack(pieces, pattern.rotation()), List.copyOf(slots));
    }

    boolean available(PlayerInventory inventory) {
        for (var slot : slots) {
            if (!slot.before.equals(inventory.getItem(slot.index))) return false;
        }
        return true;
    }

    void spend(PlayerInventory inventory) {
        for (var slot : slots) inventory.setItem(slot.index, slot.after);
    }
}
