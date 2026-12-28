package io.github.saboooor.lumiview;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A private preflight check without starting an item use. */
final class ProjectileReading implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        if (type != Material.TRIDENT && type != Material.CROSSBOW) return;
        if (player.getInventory().getItemInOffHand().getType() != Material.PAPER) return;
        if (type == Material.TRIDENT) {
            var trident = ItemComponents.trident(held);
            if (trident != null) player.sendActionBar(trident.status(player, held));
            return;
        }
        var load = ItemComponents.charged(held);
        if (load == null) return;
        var line = loaded(load);
        if (line != null) player.sendActionBar(line);
    }

    static Component loaded(List<ItemStack> projectiles) {
        if (projectiles.isEmpty()) return Component.text("Crossbow · Unloaded", NamedTextColor.GRAY);
        if (projectiles.size() > 3) return null;
        Component description = null;
        for (var shot : projectiles) {
            var line = payload(shot, projectiles.size() > 1);
            if (line == null) return null;
            // Compare only visible details. Check every slot even after finding a mismatch.
            if (description == null) description = line;
            else if (!description.equals(line)) description = Component.text("Mixed projectiles", NamedTextColor.YELLOW);
        }
        return Component.text("Loaded × " + projectiles.size() + " · ", NamedTextColor.GOLD).append(description);
    }

    private static Component payload(ItemStack shot, boolean multiple) {
        if (!NoteItems.visible(shot)) return null;
        return switch (shot.getType()) {
            case ARROW -> Component.text("Arrow", NamedTextColor.WHITE);
            case SPECTRAL_ARROW -> Component.text("Spectral arrow", NamedTextColor.YELLOW);
            case TIPPED_ARROW -> {
                var brew = ItemComponents.brew(shot);
                if (brew == null) yield null;
                var line = Component.text("Tipped arrow · ", NamedTextColor.AQUA);
                var effects = brew.effects();
                if (effects.isEmpty()) yield line.append(Component.translatable("effect.none", NamedTextColor.GRAY));
                var first = effects.getFirst();
                line = line.append(PotionReading.effectName(first.getType().translationKey(), first.getAmplifier()));
                yield effects.size() == 1 ? line : line.append(Component.text(" +" + (effects.size() - 1), NamedTextColor.GRAY));
            }
            case FIREWORK_ROCKET -> {
                var rocket = ItemComponents.rocket(shot);
                if (rocket == null) yield null;
                int stars = rocket.effects().size();
                yield Component.text("Rocket · " + stars + (stars == 1 ? " star" : " stars") + (multiple ? " each" : ""),
                        stars > 0 ? NamedTextColor.RED : NamedTextColor.WHITE);
            }
            default -> null;
        };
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
