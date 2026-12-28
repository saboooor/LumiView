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
import org.bukkit.entity.Player;

/** Check the normal exit space without releasing or inspecting individual bees. */
final class HiveReading {
    private HiveReading() {}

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
