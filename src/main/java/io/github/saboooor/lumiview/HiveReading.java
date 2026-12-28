package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Beehive;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Player;

/** Check an exit or a free-flying bee without opening a hive or fetching distant blocks. */
final class HiveReading {
    private HiveReading() {}

    static Component memory(Player viewer, Bee bee, boolean flower) {
        var line = bee.hasNectar() ? Component.text("Carrying nectar", NamedTextColor.GOLD)
                : Component.text("No nectar", NamedTextColor.GRAY);
        if (!flower) {
            int delay = bee.getCannotEnterHiveTicks();
            if (delay > 0) line = line.append(Component.text(" · Hive delay " + ActivityLabels.duration(delay), NamedTextColor.YELLOW));
        }
        var site = flower ? bee.getFlower() : bee.getHive();
        if (site == null) return line.append(Component.text(flower ? " · No flower saved" : " · No hive saved", NamedTextColor.GRAY));
        var world = viewer.getWorld();
        if (site.getWorld() != world || !Sightline.available(world, viewer, site.getBlockX() >> 4, site.getBlockZ() >> 4)) {
            return line.append(Component.text(flower ? " · Flower out of view" : " · Hive out of view", NamedTextColor.GRAY));
        }
        // The bee can remember a block that has since been moved or removed.
        String label = flower ? " · Saved flower · " : " · Saved hive · ";
        return line.append(Component.text(label + CompassReading.bearing(viewer.getLocation(), site), NamedTextColor.AQUA));
    }

    static void inspect(Player viewer, Block block) {
        Material type = block.getType();
        if (type != Material.BEEHIVE && type != Material.BEE_NEST) return;
        if (!(block.getState(false) instanceof Beehive hive)
                || !(hive.getBlockData() instanceof org.bukkit.block.data.type.Beehive data)) return;
        var text = honey(data.getHoneyLevel(), data.getMaximumHoneyLevel()).append(Component.text(" · ", NamedTextColor.GRAY))
                .append(smoke(hive));
        BlockFace face = data.getFacing();
        int x = block.getX() + face.getModX(), z = block.getZ() + face.getModZ();
        if (Sightline.available(block.getWorld(), viewer, x >> 4, z >> 4)) {
            // Vanilla checks for an empty collision shape, even for partial blocks.
            boolean clear = block.getRelative(face).isPassable();
            String direction = face.name().toLowerCase(Locale.ROOT);
            text = text.append(Component.text(" · Exit " + direction + (clear ? " clear" : " blocked"),
                    clear ? NamedTextColor.GREEN : NamedTextColor.RED));
            mark(viewer, block, face, clear);
        }
        viewer.sendActionBar(text);
    }

    private static void mark(Player viewer, Block block, BlockFace face, boolean clear) {
        if (block.getY() + 1 >= block.getWorld().getMaxHeight()) return;
        var dust = new Particle.DustOptions(clear ? Color.LIME : Color.ORANGE, 1.4f);
        var center = block.getLocation().add(.5, 1.08, .5);
        var forward = face.getDirection();
        BlockOutline.dot(viewer, center.clone().add(forward.clone().multiply(.45)), dust);
        var base = center.add(forward.multiply(.22));
        double dx = face.getModZ() * .17, dz = face.getModX() * .17;
        BlockOutline.dot(viewer, base.clone().add(dx, 0, dz), dust);
        BlockOutline.dot(viewer, base.subtract(dx, 0, dz), dust);
    }

    static Component honey(int level, int maximum) {
        return Component.text("Honey " + level + "/" + maximum, NamedTextColor.GOLD);
    }

    static Component smoke(Beehive hive) {
        return hive.isSedated() ? Component.text("Smoke detected", NamedTextColor.GREEN)
                : Component.text("No smoke", NamedTextColor.RED);
    }
}
