package io.github.saboooor.lumiview;

import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.RedstoneWire;
import org.bukkit.entity.Player;

/** Mark ports on the selected block without looking inside or querying neighboring blocks. */
final class CircuitTrace {
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
    private static final Particle.DustOptions INPUT = new Particle.DustOptions(Color.AQUA, 1.4f);
    private static final Particle.DustOptions OUTPUT = new Particle.DustOptions(Color.LIME, 1.8f);
    private static final Particle.DustOptions CONTROL = new Particle.DustOptions(Color.ORANGE, 1.2f);

    private CircuitTrace() {}

    static String wire(Player player, Location base, RedstoneWire wire) {
        var outline = new BlockOutline(player);
        var center = base.clone().add(.5, .14, .5);
        var links = new StringJoiner(" ");
        for (var side : SIDES) {
            var connection = wire.getFace(side);
            if (connection == RedstoneWire.Connection.NONE) continue;
            boolean up = connection == RedstoneWire.Connection.UP;
            links.add(side.name().substring(0, 1) + (up ? "↑" : ""));
            outline.dot(center.clone().add(side.getModX() * .42, up ? .68 : 0, side.getModZ() * .42),
                    up ? CONTROL : INPUT);
        }
        if (links.length() > 0) return "Wire · " + links;
        outline.dot(center, INPUT);
        return "Wire · Dot";
    }

    // The facing property of a repeater or comparator points toward the main input.
    static String diode(Player player, Location base, BlockFace input) {
        var outline = new BlockOutline(player);
        var center = base.clone().add(.5, .28, .5);
        double x = input.getModX() * .42, z = input.getModZ() * .42;
        outline.dot(center.clone().add(x, 0, z), INPUT);
        outline.dot(center.clone().subtract(x, 0, z), OUTPUT);
        outline.dot(center.clone().add(z, 0, -x), CONTROL);
        outline.dot(center.subtract(z, 0, -x), CONTROL);
        return "Flow · " + input.name().toLowerCase(Locale.ROOT) + " → "
                + input.getOppositeFace().name().toLowerCase(Locale.ROOT);
    }
}
