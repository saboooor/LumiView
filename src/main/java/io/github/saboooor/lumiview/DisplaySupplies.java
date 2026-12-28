package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Count carried sets and plan a repeat without mutating live items during protection checks. */
record DisplaySupplies(PlacedStack display, List<Slot> slots) {
    record Slot(int index, ItemStack before, ItemStack after) {}

    record Supply(ItemStack sample, int needed, long carried) {}

    static boolean visible(PlacedStack group) {
        return group.showsSupplies() && group.items().stream().noneMatch(ItemComponents::hidesName);
    }

    static boolean fitsBundle(List<ItemStack> pieces) {
        if (pieces.isEmpty() || pieces.size() > PlacedStack.MAX_ITEMS) return false;
        // Add a fraction of 1 / stack limit per piece. Four factors of at most 99 fit in an int.
        int used = 0, capacity = 1;
        for (var piece : pieces) {
            int limit = piece.getMaxStackSize();
            if (piece.getAmount() != 1 || limit < 1 || limit > 99) return false;
            used = used * limit + capacity;
            capacity *= limit;
            if (used > capacity) return false;
        }
        return true;
    }

    static PlacedStack unpack(ItemStack bundle, float rotation) {
        var entries = ItemComponents.packedContents(bundle);
        if (entries == null || entries.isEmpty() || entries.size() > PlacedStack.MAX_ITEMS) return null;
        var pieces = new ArrayList<ItemStack>();
        for (var entry : entries) {
            if (entry == null || entry.isEmpty() || entry.getAmount() < 1
                    || entry.getAmount() > PlacedStack.MAX_ITEMS - pieces.size()) return null;
            // PlacedStack detaches one piece per position, including adjacent identical entries.
            for (int i = 0; i < entry.getAmount(); i++) pieces.add(entry);
        }
        try {
            var display = new PlacedStack(pieces, rotation);
            return visible(display) ? display : null;
        } catch (IllegalArgumentException unsupportedOrMixed) {
            return null;
        }
    }

    static List<Supply> count(List<ItemStack> samples, PlayerInventory inventory) {
        // Placed pieces are detached single items. Keep the order of first appearance.
        var visible = new LinkedHashMap<ItemStack, Integer>();
        for (var sample : samples) {
            if (!ItemComponents.hidesName(sample)) visible.merge(sample, 1, Integer::sum);
        }
        if (visible.isEmpty()) return List.of();
        var storage = inventory.getStorageContents();
        var offhand = inventory.getItemInOffHand();
        var supplies = new ArrayList<Supply>(visible.size());
        visible.forEach((item, needed) -> supplies.add(new Supply(item, needed, MatchingStacks.carried(storage, offhand, item))));
        return supplies;
    }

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
