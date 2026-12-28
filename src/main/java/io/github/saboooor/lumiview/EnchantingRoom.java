package io.github.saboooor.lumiview;

import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Trace both bookshelf rings from the inside, stopping at blocked gaps. */
record EnchantingRoom(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.LAPIS_LAZULI || ItemComponents.hidesName(held)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.ENCHANTING_TABLE) return;
        var power = Tag.ENCHANTMENT_POWER_PROVIDER;
        var gap = Tag.ENCHANTMENT_POWER_TRANSMITTER;
        if (power == null || gap == null) return;
        var text = survey(player, hit.getHitBlock(), power::isTagged, gap::isTagged);
        if (text != null) labels.showInspection(player, Sightline.label(eye, hit), text);
    }

    static Component survey(Player player, Block table, Predicate<Material> power, Predicate<Material> gap) {
        var world = table.getWorld();
        // A partial count could tell a player to replace working shelves.
        for (int x = (table.getX() - 2) >> 4; x <= (table.getX() + 2) >> 4; x++) {
            for (int z = (table.getZ() - 2) >> 4; z <= (table.getZ() + 2) >> 4; z++) {
                if (!Sightline.available(world, player, x, z)) return null;
            }
        }

        var center = table.getLocation().add(.5, .5, .5);
        var active = new Particle.DustOptions(Color.LIME, 1.4f);
        var empty = new Particle.DustOptions(Color.AQUA, 1f);
        var blocked = new Particle.DustOptions(Color.ORANGE, 1.6f);
        int count = 0;
        for (int y = 0; y <= 1 && table.getY() + y < world.getMaxHeight(); y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    if (!gap.test(table.getRelative(dx, y, dz).getType())) {
                        BlockOutline.dot(player, center.clone().add(dx * .4, y, dz * .4), blocked);
                        continue;
                    }
                    // Each side gap serves three shelves. Each diagonal serves only its corner.
                    int spread = dx == 0 || dz == 0 ? 1 : 0;
                    for (int offset = -spread; offset <= spread; offset++) {
                        int x = dx == 0 ? offset : 2 * dx;
                        int z = dz == 0 ? offset : 2 * dz;
                        var shelf = table.getRelative(x, y, z);
                        if (power.test(shelf.getType())) {
                            count++;
                            BlockOutline.dot(player, center.clone().add(x * .7, y, z * .7), active);
                        } else if (shelf.isEmpty()) {
                            BlockOutline.dot(player, center.clone().add(x, y, z), empty);
                        }
                    }
                }
            }
        }
        var text = Component.text("Active bookshelves · " + count, NamedTextColor.AQUA).appendNewline();
        return text.append(count >= 15 ? Component.text("Full power · Level 30", NamedTextColor.GREEN)
                : Component.text((15 - count) + " more for level 30", NamedTextColor.GOLD));
    }
}
