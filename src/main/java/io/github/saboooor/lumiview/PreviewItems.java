package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

final class PreviewItems {
    private PreviewItems() {}

    record Stock(ItemStack item, long total) {}

    // Most containers hold just one variant of each material. Only build normalized
    // keys for materials that actually have different names, enchantments or other data.
    private static final class Variants {
        private ItemStack first;
        private HashSet<ItemStack> keys;

        boolean add(ItemStack stack) {
            if (first == null) {
                first = stack;
                return true;
            }
            if (keys == null) {
                if (first == stack || first.isSimilar(stack)) return false;
                keys = new HashSet<>();
                keys.add(key(first));
            }
            return keys.add(key(stack));
        }

        private static ItemStack key(ItemStack stack) {
            return stack.getAmount() == 1 ? stack : stack.asOne();
        }
    }

    // Rotation needs the unique count to wrap. Live references never leave this scan.
    static List<ItemStack> page(Iterable<ItemStack> contents, long page, int width, int offset) {
        var types = new HashMap<Material, Variants>();
        var unique = new ArrayList<ItemStack>();
        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty()) continue;
            if (types.computeIfAbsent(stack.getType(), ignored -> new Variants()).add(stack)) unique.add(stack);
        }
        if (unique.isEmpty()) return List.of();
        int start = (int) (page % Math.ceilDiv(unique.size(), width)) * width + offset;
        return window(unique, start);
    }

    static List<ItemStack> select(Iterable<ItemStack> contents, int offset) {
        int limit = offset + 3;
        List<ItemStack> unique = new ArrayList<>(limit);
        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty() || containsSimilar(unique, stack)) continue;
            unique.add(stack);
            if (unique.size() == limit) break;
        }
        return window(unique, offset);
    }

    private static List<ItemStack> window(List<ItemStack> unique, int start) {
        List<ItemStack> result = new ArrayList<>(3);
        int end = Math.min(start + 3, unique.size());
        for (int index = start; index < end; index++) result.add(display(unique.get(index)));
        return result;
    }

    static long total(Iterable<ItemStack> contents, ItemStack shown) {
        long total = 0;
        for (ItemStack stack : contents) {
            if (stack != null && !stack.isEmpty() && shown.isSimilar(stack)) total += stack.getAmount();
        }
        return total;
    }

    private static ItemStack display(ItemStack source) {
        ItemStack display = source.clone();
        display.setAmount(1);
        return display;
    }

    private static boolean containsSimilar(List<ItemStack> items, ItemStack stack) {
        for (int i = 0; i < items.size(); i++) {
            ItemStack item = items.get(i);
            if (item == stack || item.isSimilar(stack)) return true;
        }
        return false;
    }
}
