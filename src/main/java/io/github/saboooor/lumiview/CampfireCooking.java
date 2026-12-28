package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Campfire;
import org.bukkit.inventory.ItemStack;

/** Public next completion and private per-dish readings use the same active slots. */
final class CampfireCooking {
    private CampfireCooking() {}

    private static boolean lit(Campfire fire) {
        return fire.getBlockData() instanceof org.bukkit.block.data.type.Campfire data && data.isLit();
    }

    // Zero is ready. A disabled slot or missing recipe has no countdown.
    private static int remaining(Campfire fire, int slot, ItemStack item) {
        if (item == null || item.isEmpty() || fire.isCookingDisabled(slot)) return -1;
        int total = fire.getCookTimeTotal(slot);
        return total <= 0 ? -1 : Math.max(0, total - Math.max(0, fire.getCookTime(slot)));
    }

    static Component summary(Campfire fire) {
        if (!lit(fire)) return null;
        int cooking = 0;
        int next = Integer.MAX_VALUE;
        for (int i = 0; i < fire.getSize(); i++) {
            int ticks = remaining(fire, i, fire.getItem(i));
            if (ticks < 0) continue;
            cooking++;
            next = Math.min(next, ticks);
        }
        if (cooking == 0) return null;
        String prefix = cooking > 1 ? "Next in " : "";
        String time = next == 0 ? "Ready" : prefix + Math.ceilDiv(next, 20) + "s";
        return Component.text(cooking + " cooking", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text(time, NamedTextColor.WHITE));
    }

    static Component details(Campfire fire) {
        if (!lit(fire)) return null;
        Component reading = null;
        for (int i = 0; i < fire.getSize(); i++) {
            ItemStack item = fire.getItem(i);
            int ticks = remaining(fire, i, item);
            if (ticks < 0 || PacketHolograms.tooltipItem(item) == null) continue;
            reading = reading == null ? Component.empty() : reading.append(Component.newline());
            reading = reading.append(item.effectiveName()).append(ticks == 0
                    ? Component.text(" · Ready", NamedTextColor.GREEN)
                    : Component.text(" · " + ActivityLabels.duration(ticks), NamedTextColor.GOLD));
        }
        return reading;
    }
}
