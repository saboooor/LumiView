package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A private preflight check without starting an item use. */
final class ProjectileReading implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.TRIDENT || player.getInventory().getItemInOffHand().getType() != Material.PAPER) return;
        var trident = ItemComponents.trident(held);
        if (trident != null) player.sendActionBar(trident.status(player, held));
    }

    record Trident(Integer remaining, int riptide, int loyalty) {
        Component status(Player player, ItemStack held) {
            Component line;
            if (remaining != null && remaining <= 1) {
                line = Component.text("Repair first", NamedTextColor.RED);
            } else {
                int ticks = player.getCooldown(held);
                if (ticks > 0) {
                    line = Component.text("Cooldown " + ActivityLabels.duration(ticks), NamedTextColor.YELLOW);
                } else if (riptide > 0) {
                    line = player.isInWater() || player.isInRain() ? Component.text("Spin ready", NamedTextColor.GREEN)
                            : Component.text("Need water or rain", NamedTextColor.YELLOW);
                } else {
                    line = Component.text("Throw ready", NamedTextColor.GREEN).append(loyalty > 0
                            ? Component.text(" · Loyalty " + loyalty, NamedTextColor.AQUA)
                            : Component.text(" · No Loyalty", NamedTextColor.GOLD));
                }
            }
            if (riptide > 0) line = Component.text("Riptide " + riptide + " · ", NamedTextColor.AQUA).append(line);
            String wear = remaining == null ? "Unbreakable" : remaining + " durability";
            return line.append(Component.text(" · " + wear, NamedTextColor.WHITE));
        }
    }
}
