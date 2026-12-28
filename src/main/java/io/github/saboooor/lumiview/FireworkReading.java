package io.github.saboooor.lumiview;

import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Check the selected stack before a flight or compare firework designs without lighting one. */
record FireworkReading(ActivityLabels labels) implements SneakInspections.Tool {
    static boolean supports(Material type) {
        return type == Material.FIREWORK_ROCKET || type == Material.FIREWORK_STAR;
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.ELYTRA && !supports(held.getType())) return;
        if (player.getInventory().getItemInOffHand().getType() != Material.PAPER) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var result = reading(held, player.getInventory());
        if (result != null) labels.showPrivateText(player, Sightline.label(eye, hit), result, 100);
    }

    static Component reading(ItemStack held, PlayerInventory inventory) {
        if (held.getType() == Material.ELYTRA) return wings(held);
        if (held.getType() == Material.FIREWORK_STAR) {
            var star = ItemComponents.star(held);
            return star == null ? null : Component.text("Firework star", NamedTextColor.GOLD)
                    .appendNewline().append(design(star));
        }
        var rocket = ItemComponents.rocket(held);
        if (rocket == null) return null;
        int flight = rocket.flightDuration();
        long matching = MatchingStacks.in(inventory, held).total();
        var result = Component.text("Flight " + flight + " · " + matching + " matching", NamedTextColor.GOLD)
                .appendNewline().append(Component.text(fuse(flight), NamedTextColor.AQUA)).appendNewline();
        var chest = inventory.getChestplate();
        if (chest != null && chest.getType() == Material.ELYTRA) {
            var line = wings(chest);
            if (line != null) result = result.append(line).appendNewline();
        }
        var stars = rocket.effects();
        if (stars.isEmpty()) return result.append(Component.text("No explosive stars", NamedTextColor.GREEN));
        int count = stars.size();
        result = result.append(Component.text("Explosive · " + count + (count == 1 ? " star" : " stars"), NamedTextColor.RED));
        for (int i = 0; i < Math.min(3, count); i++) result = result.appendNewline().append(design(stars.get(i)));
        if (count > 3) result = result.appendNewline().append(Component.text("+" + (count - 3) + " more", NamedTextColor.GRAY));
        return result;
    }

    private static Component wings(ItemStack item) {
        var wear = ItemComponents.gliderWear(item);
        if (wear == null) return null;
        String label = "Elytra · " + wear.remaining() + "/" + wear.maximum() + " · ";
        // Vanilla checks for breakage before gliding and attempts one damage every 20 flight ticks.
        if (wear.remaining() <= 1) return Component.text(label + "Repair before flight", NamedTextColor.RED);
        return Component.text(label + ActivityLabels.duration((wear.remaining() - 1L) * 20) + " base", NamedTextColor.AQUA);
    }

    static String fuse(int flight) {
        // Two random draws add 0–5 and 0–6 ticks. The rocket expires when life first exceeds its lifetime.
        int first = (flight + 1) * 10 + 1;
        return String.format(Locale.ROOT, "Fuse · %.2f–%.2fs", first / 20.0, (first + 11) / 20.0);
    }

    private static Component design(FireworkEffect effect) {
        var line = Component.text().color(NamedTextColor.WHITE)
                .append(Component.translatable(effect.getType().translationKey()));
        if (effect.hasTrail()) line.append(Component.text(" · Trail"));
        if (effect.hasFlicker()) line.append(Component.text(" · Flicker"));
        if (!effect.getColors().isEmpty()) colors(line, effect.getColors());
        if (!effect.getFadeColors().isEmpty()) {
            line.append(Component.text(" →"));
            colors(line, effect.getFadeColors());
        }
        return line.build();
    }

    private static void colors(TextComponent.Builder line, List<Color> colors) {
        int shown = Math.min(8, colors.size());
        line.appendSpace();
        for (int i = 0; i < shown; i++) line.append(Component.text("■", TextColor.color(colors.get(i).asRGB())));
        if (colors.size() > shown) line.append(Component.text("+" + (colors.size() - shown), NamedTextColor.GRAY));
    }
}
