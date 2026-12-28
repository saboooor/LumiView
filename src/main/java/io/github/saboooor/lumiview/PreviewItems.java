package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import org.bukkit.inventory.ItemStack;

final class PreviewItems {
    private PreviewItems() {}

    record Stock(ItemStack item, long total) {}

    // Rotating shelves need the unique count to wrap the last page. Keep the fixed first
    // page on the short scan below. Normalized stack keys compare all metadata except count.
    static List<Stock> page(Iterable<ItemStack> contents, long page, int width, int offset, boolean includeTotals) {
        var unique = new LinkedHashMap<ItemStack, Long>();
        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty()) continue;
            ItemStack key = stack.asOne();
            if (includeTotals) unique.merge(key, (long) stack.getAmount(), Long::sum);
            else unique.putIfAbsent(key, 0L);
        }
        if (unique.isEmpty()) return List.of();
        int start = (int) (page % Math.ceilDiv(unique.size(), width)) * width + offset;
        return unique.entrySet().stream().skip(start).limit(3)
                .map(entry -> new Stock(entry.getKey(), entry.getValue())).toList();
    }

    static List<ItemStack> select(Iterable<ItemStack> contents, int offset) {
        List<ItemStack> unique = firstUnique(contents.iterator(), offset + 3);
        List<ItemStack> result = new ArrayList<>(3);
        for (int index = offset; index < unique.size(); index++) result.add(display(unique.get(index)));
        return result;
    }

    static Stock stock(Iterable<ItemStack> contents, int index, boolean includeTotal) {
        if (index < 0 || index >= 6) return null;
        Iterator<ItemStack> slots = contents.iterator();
        List<ItemStack> unique = firstUnique(slots, index + 1);
        if (index >= unique.size()) return null;
        ItemStack selected = unique.get(index);
        if (!includeTotal) return new Stock(display(selected), 0);
        // Selection stopped at the first matching stack. Only later slots can add to it.
        long total = selected.getAmount();
        while (slots.hasNext()) {
            ItemStack stack = slots.next();
            if (stack != null && !stack.isEmpty() && selected.isSimilar(stack)) total += stack.getAmount();
        }
        return new Stock(display(selected), total);
    }

    private static List<ItemStack> firstUnique(Iterator<ItemStack> slots, int limit) {
        List<ItemStack> unique = new ArrayList<>(limit);
        while (slots.hasNext()) {
            ItemStack stack = slots.next();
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
