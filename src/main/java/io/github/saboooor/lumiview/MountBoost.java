package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Steerable;
import org.bukkit.entity.Strider;
import org.bukkit.inventory.ItemStack;

/** Check a steering rod and mount before riding. Never trigger the boost. */
final class MountBoost {
    private MountBoost() {}

    static boolean tool(Material held) {
        return held == Material.CARROT_ON_A_STICK || held == Material.WARPED_FUNGUS_ON_A_STICK;
    }

    static Component reading(Steerable mount, ItemStack rod, boolean creative) {
        var required = mount.getSteerMaterial();
        if (!tool(required)) return null;
        boolean pig = required == Material.CARROT_ON_A_STICK;
        if (!mount.isAdult()) {
            return Component.text(pig ? "Piglet · Wait until grown" : "Young strider · Wait until grown", NamedTextColor.YELLOW);
        }
        if (rod.getType() != required) {
            return Component.text(pig ? "Pig · Use a carrot on a stick" : "Strider · Use warped fungus on a stick",
                    NamedTextColor.YELLOW);
        }

        Component result = Component.text(pig ? "Pig" : "Strider", NamedTextColor.AQUA);
        if (mount instanceof Strider strider && strider.isShivering()) {
            result = result.append(Component.text(" · Shivering", NamedTextColor.YELLOW));
        }
        if (!mount.hasSaddle()) {
            result = result.append(Component.text(" · No saddle", NamedTextColor.YELLOW));
        } else {
            int total = mount.getBoostTicks();
            if (total > 0) {
                int left = total - mount.getCurrentBoostTicks();
                // Paper can still report an active boost at the end of its nominal duration.
                result = result.append(Component.text(left > 0 ? " · Boost ~" + ActivityLabels.duration(left)
                        : " · Boost ending", NamedTextColor.GOLD));
            } else {
                result = result.append(Component.text(" · Saddled", NamedTextColor.GREEN));
            }
        }
        if (creative) return result.append(Component.text(" · No wear in Creative", NamedTextColor.AQUA));
        var wear = ItemComponents.toolWear(rod);
        if (wear == null || wear.remaining() == 0) return result;
        // The last boost still works when fewer than seven durability points remain.
        int uses = Math.ceilDiv(wear.remaining(), pig ? 7 : 1);
        return result.append(uses == 1 ? Component.text(" · Last boost at base cost", NamedTextColor.GOLD)
                : Component.text(" · " + uses + " boosts at base cost", NamedTextColor.AQUA));
    }
}
