package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.SulfurCube;
import org.bukkit.inventory.ItemStack;

/** Material-only previews. Never ask a cube to swallow the sample or expose nested names. */
final class SulfurReading {
    private static final String MIXED = "Mixed traits";

    private SulfurReading() {}

    static Component preview(SulfurCube cube, ItemStack sample) {
        if (cube.getFuseTicks() >= 0) return Component.text("Sulfur cube · Fuse lit", NamedTextColor.RED);
        if (!cube.isAdult()) return Component.text("Sulfur cube · Too young to swallow blocks", NamedTextColor.GRAY);
        var current = cube.getEquipped();
        boolean empty = current == null || current.isEmpty();
        if (!empty && ItemComponents.hidesName(current)) return null;
        if (sample == null || sample.isEmpty()) {
            return empty ? Component.text("Sulfur cube · Empty", NamedTextColor.AQUA)
                    : describe("Swallowed", current.getType(), NamedTextColor.AQUA);
        }
        if (ItemComponents.hidesName(sample)) return null;
        var type = sample.getType();
        if (!ItemComponents.swallowable(type)) {
            return Component.text("Sulfur cube · Cannot swallow sample", NamedTextColor.GRAY);
        }
        if (!empty && current.getType() == type) return describe("Already inside", type, NamedTextColor.YELLOW);
        return describe(empty ? "Can swallow" : "Would swap for", type, NamedTextColor.GREEN);
    }

    static Component buckets(ItemStack main, ItemStack offhand) {
        var first = ItemComponents.sulfurBlock(main);
        if (first == null) return null;
        if (offhand == null || offhand.getType() != Material.SULFUR_CUBE_BUCKET) {
            return first == Material.AIR ? Component.text("Bucket · No block", NamedTextColor.AQUA)
                    : describe("Bucket", first, NamedTextColor.AQUA);
        }
        var second = ItemComponents.sulfurBlock(offhand);
        if (second == null) return null;
        if (first == second) {
            return first == Material.AIR ? Component.text("Neither cube has a block", NamedTextColor.AQUA)
                    : describe("Same block", first, NamedTextColor.GREEN);
        }
        if (first == Material.AIR) return describe("Only offhand", second, NamedTextColor.YELLOW);
        if (second == Material.AIR) return describe("Only main hand", first, NamedTextColor.YELLOW);
        String left = trait(first);
        String right = trait(second);
        if (left != null && left.equals(right) && !left.equals(MIXED)) {
            return Component.text("Different blocks · Both " + left, NamedTextColor.GREEN);
        }
        return Component.text("Main · " + (left == null ? "Unclassified" : left)
                + " / Offhand · " + (right == null ? "Unclassified" : right), NamedTextColor.YELLOW);
    }

    private static Component describe(String action, Material type, NamedTextColor color) {
        var text = Component.text(action + " · ", color).append(Component.translatable(type, NamedTextColor.WHITE));
        String trait = trait(type);
        return trait == null ? text : text.append(Component.text(" · " + trait, NamedTextColor.GOLD));
    }

    static String trait(Material type) {
        String label = null;
        for (var tag : ItemComponents.sulfurTraits()) {
            if (tag == null || !tag.isTagged(type)) continue;
            if (label != null) return MIXED;
            var key = tag.key().value();
            String name = key.substring(key.lastIndexOf('/') + 1).replace('_', ' ');
            label = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }
        return label;
    }
}
