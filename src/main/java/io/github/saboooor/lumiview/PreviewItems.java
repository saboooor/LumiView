package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.inventory.ItemStack;

final class PreviewItems {
    private PreviewItems() {}

    record Stock(ItemStack item, long total) {}

    static List<ItemStack> select(ItemStack[] contents, int offset) {
        List<ItemStack> unique = firstUnique(contents, offset + 3);
        List<ItemStack> result = new ArrayList<>(3);
        for (int index = offset; index < unique.size(); index++) result.add(display(unique.get(index)));
        return result;
    }

    static Stock stock(ItemStack[] contents, int index, boolean includeTotal) {
        if (index < 0 || index >= 6) return null;
        List<ItemStack> unique = firstUnique(contents, index + 1);
        if (index >= unique.size()) return null;
        ItemStack selected = unique.get(index);
        if (!includeTotal) return new Stock(display(selected), 0);
        // Count all matching stacks, including duplicates after the last visible slot.
        long total = 0;
        for (ItemStack stack : contents) {
            if (stack != null && !stack.isEmpty() && selected.isSimilar(stack)) total += stack.getAmount();
        }
        return new Stock(display(selected), total);
    }

    private static List<ItemStack> firstUnique(ItemStack[] contents, int limit) {
        List<ItemStack> unique = new ArrayList<>();
        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty()) continue;
            // Ignore stack counts, but preserve differences such as names and enchantments.
            if (containsSimilar(unique, stack)) continue;
            unique.add(stack);
            if (unique.size() == limit) break;
        }
        return unique;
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
