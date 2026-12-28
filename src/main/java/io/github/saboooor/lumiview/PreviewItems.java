package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.bukkit.inventory.ItemStack;

final class PreviewItems {
    private PreviewItems() {}

    record Stock(ItemStack item, long total) {}

    // Rotating shelves need the unique count to wrap the last page. Keep the fixed first
    // page on the short scan below. Normalized stack keys compare all metadata except count.
    static List<ItemStack> page(Iterable<ItemStack> contents, long page, int width, int offset) {
        var unique = new LinkedHashSet<ItemStack>();
        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty()) continue;
            unique.add(stack.asOne());
        }
        if (unique.isEmpty()) return List.of();
        int start = (int) (page % Math.ceilDiv(unique.size(), width)) * width + offset;
        return unique.stream().skip(start).limit(3).toList();
    }

    static List<ItemStack> select(Iterable<ItemStack> contents, int offset) {
        int limit = offset + 3;
        List<ItemStack> unique = new ArrayList<>(limit);
        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty() || containsSimilar(unique, stack)) continue;
            unique.add(stack);
            if (unique.size() == limit) break;
        }
        List<ItemStack> result = new ArrayList<>(3);
        for (int index = offset; index < unique.size(); index++) result.add(display(unique.get(index)));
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
