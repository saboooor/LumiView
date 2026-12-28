package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.inventory.ItemStack;

/** A grindstone rolls XP once for the total cost of the removable enchantments on both inputs. */
record GrindstoneReading(int cost, int removed, int curses) {
    static GrindstoneReading single(ItemStack item) {
        if (item.getAmount() != 1) return null;
        var result = ItemComponents.grinding(item);
        return result == null || result.empty() ? null : result;
    }

    private boolean empty() {
        return removed == 0 && curses == 0;
    }

    static String experience(int total) {
        int minimum = Math.ceilDiv(total, 2);
        int maximum = minimum + Math.max(0, minimum - 1);
        return (minimum == maximum ? Integer.toString(minimum) : minimum + "–" + maximum) + " XP";
    }

    Component preview() {
        Component text = Component.text("Grindstone · " + experience(cost), NamedTextColor.AQUA);
        if (removed > 0) {
            text = text.appendNewline().append(Component.text("Removes " + removed
                    + (removed == 1 ? " enchantment" : " enchantments"), NamedTextColor.RED));
        }
        if (curses > 0) {
            text = text.appendNewline().append(Component.text(curses + (curses == 1 ? " curse stays" : " curses stay"),
                    NamedTextColor.GOLD));
        }
        return text;
    }

    static Component withExperience(Component estimate, ItemStack first, ItemStack second) {
        var left = ItemComponents.grinding(first);
        if (left == null) return estimate;
        var right = ItemComponents.grinding(second);
        if (right == null || left.empty() && right.empty() || left.cost > Integer.MAX_VALUE - right.cost) return estimate;
        return estimate.appendNewline().append(Component.text(experience(left.cost + right.cost), NamedTextColor.GREEN));
    }
}
