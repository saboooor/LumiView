package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Check an upright pattern with the aimed block directly under the future head. */
final class GolemFrame {
    private static final Particle.DustOptions HEAD = new Particle.DustOptions(Color.ORANGE, 1.8f);
    private static final Particle.DustOptions ADD = new Particle.DustOptions(Color.AQUA, 1.6f);
    private static final Particle.DustOptions CLEAR = new Particle.DustOptions(Color.RED, 1.6f);

    private final List<Block> gaps = new ArrayList<>();
    private final List<Block> obstacles = new ArrayList<>();
    private int missing;

    static boolean tool(Material type) {
        return type == Material.CARVED_PUMPKIN || type == Material.JACK_O_LANTERN;
    }

    static boolean support(Material type) {
        return type == Material.IRON_BLOCK || type == Material.SNOW_BLOCK || ItemComponents.copperBlock(type);
    }

    static void inspect(Player viewer) {
        var eye = viewer.getEyeLocation();
        var hit = Sightline.block(viewer, eye, 6);
        if (hit == null) return;
        var neck = hit.getHitBlock();
        var type = neck.getType();
        if (support(type)) viewer.sendActionBar(check(viewer, eye, neck, type));
    }

    static Component check(Player viewer, Location eye, Block neck, Material type) {
        var world = neck.getWorld();
        boolean iron = type == Material.IRON_BLOCK;
        boolean snow = type == Material.SNOW_BLOCK;
        if (neck.getY() >= world.getMaxHeight() - 1 || (iron || snow) && neck.getY() <= world.getMinHeight()) {
            return Component.text("Golem frame · Outside build height", NamedTextColor.GOLD);
        }
        var center = neck.getLocation().add(.5, .5, .5);
        boolean east = Math.abs(eye.getZ() - center.getZ()) >= Math.abs(eye.getX() - center.getX());
        GolemFrame frame;
        if (iron) {
            if (!Sightline.availableSquare(viewer, center, 1)) {
                return Component.text("Iron golem · Move closer to see the whole frame", NamedTextColor.GRAY);
            }
            // Score both arms and all four air corners. Break a tie across the player's view.
            var x = arms(neck, 1, 0);
            var z = arms(neck, 0, 1);
            if (x.changes() != z.changes()) east = x.changes() < z.changes();
            frame = east ? x : z;
        } else frame = new GolemFrame();
        if (iron || snow) frame.require(neck.getRelative(0, -1, 0), type);
        var head = neck.getRelative(0, 1, 0);
        if (head.isEmpty()) BlockOutline.dot(viewer, center.clone().add(0, 1, 0), HEAD);
        else frame.obstacles.add(head);
        for (var gap : frame.gaps) BlockOutline.dot(viewer, gap.getLocation().add(.5, .5, .5), ADD);
        for (var obstacle : frame.obstacles) {
            var point = obstacle.getLocation().add(.5, .5, .5);
            BlockOutline.dot(viewer, BlockOutline.surface(point, eye, east ? 1 : 0, 1, east ? 0 : 1), CLEAR);
        }
        String name = iron ? "Iron golem " + (east ? "E–W" : "N–S") : snow ? "Snow golem" : "Copper golem";
        if (frame.changes() == 0) return Component.text(name + " · Frame ready · Place head on top", NamedTextColor.GREEN);
        if (frame.missing > 0) name += " · Add " + frame.missing + (iron ? " iron" : " snow");
        if (!frame.obstacles.isEmpty()) name += " · Clear " + frame.obstacles.size();
        return Component.text(name, NamedTextColor.YELLOW);
    }

    private static GolemFrame arms(Block neck, int x, int z) {
        var frame = new GolemFrame();
        for (int side = -1; side <= 1; side += 2) {
            frame.require(neck.getRelative(x * side, 0, z * side), Material.IRON_BLOCK);
            for (int y = -1; y <= 1; y += 2) {
                var corner = neck.getRelative(x * side, y, z * side);
                if (!corner.isEmpty()) frame.obstacles.add(corner);
            }
        }
        return frame;
    }

    private void require(Block block, Material type) {
        if (block.getType() == type) return;
        missing++;
        if (block.isEmpty()) gaps.add(block);
        else obstacles.add(block);
    }

    private int changes() {
        return missing + obstacles.size();
    }
}
