package io.github.saboooor.lumiview;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A private preflight check without starting an item use. */
final class ProjectileReading implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        if (type != Material.TRIDENT && type != Material.CROSSBOW && type != Material.BOW) return;
        var offhand = player.getInventory().getItemInOffHand();
        boolean rod = type == Material.TRIDENT && ItemComponents.lightningRod(offhand);
        if (!rod && offhand.getType() != Material.PAPER) return;
        if (type == Material.TRIDENT) {
            var trident = ItemComponents.trident(held);
            if (trident != null) player.sendActionBar(rod ? trident.channel(player, held) : trident.status(player, held));
            return;
        }
        Component line;
        if (type == Material.BOW) {
            if (ItemComponents.hidesName(held)) return;
            line = next(player, "Next");
        } else {
            var load = ItemComponents.charged(held);
            if (load == null) return;
            line = load.isEmpty() ? next(player, "Unloaded") : loaded(load);
        }
        if (line != null) player.sendActionBar(line);
    }

    private static Component next(Player player, String label) {
        var inventory = player.getInventory();
        var prefix = Component.text(label + " · ", NamedTextColor.GOLD);
        // With paper in the offhand, both weapons search the inventory in slot order for arrows.
        for (int slot = 0, size = inventory.getSize(); slot < size; slot++) {
            var item = inventory.getItem(slot);
            if (item == null || item.isEmpty() || !ItemComponents.arrow(item.getType())) continue;
            var shot = payload(item, false);
            if (shot == null) return null;
            return prefix.append(Component.text(MatchingStacks.position(slot) + " · ", NamedTextColor.AQUA))
                    .append(Component.text(item.getAmount() + " × ", NamedTextColor.WHITE)).append(shot);
        }
        return prefix.append(player.getGameMode() == GameMode.CREATIVE
                ? Component.text("Creative arrow", NamedTextColor.WHITE) : Component.text("No arrows", NamedTextColor.YELLOW));
    }

    static Component loaded(List<ItemStack> projectiles) {
        if (projectiles.isEmpty() || projectiles.size() > 3) return null;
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

    record Trident(Integer remaining, int riptide, int loyalty, boolean channeling) {
        private Component unavailable(Player player, ItemStack held) {
            if (remaining != null && remaining <= 1) return Component.text("Repair first", NamedTextColor.RED);
            int ticks = player.getCooldown(held);
            return ticks > 0 ? Component.text("Cooldown " + ActivityLabels.duration(ticks), NamedTextColor.YELLOW) : null;
        }

        Component channel(Player player, ItemStack held) {
            if (riptide > 0) return Component.text("Riptide prevents throws", NamedTextColor.YELLOW);
            if (!channeling) return Component.text("Need Channeling", NamedTextColor.YELLOW);
            var problem = unavailable(player, held);
            if (problem != null) return problem;
            var eye = player.getEyeLocation();
            var world = eye.getWorld();
            boolean storm = WeatherClock.supported(world) && world.hasStorm() && world.isThundering();
            var line = Component.text("Channeling · ", NamedTextColor.AQUA).append(storm
                    ? Component.text("Thunderstorm", NamedTextColor.GREEN)
                    : Component.text("Need thunder", NamedTextColor.YELLOW));
            var hit = Sightline.block(player, eye, 6);
            if (hit == null || !ItemComponents.rodBlock(hit.getHitBlock().getType())) {
                return line.append(Component.text(" · Aim at a rod", NamedTextColor.GRAY));
            }
            return line.append(hit.getHitBlock().getLightFromSky() == 15
                    ? Component.text(" · Rod has sky", NamedTextColor.GREEN)
                    : Component.text(" · Rod needs sky", NamedTextColor.YELLOW));
        }

        Component status(Player player, ItemStack held) {
            Component line = unavailable(player, held);
            if (line == null) {
                if (riptide > 0) {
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
