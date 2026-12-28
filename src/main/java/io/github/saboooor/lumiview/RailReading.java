package io.github.saboooor.lumiview;

import static org.bukkit.block.BlockFace.EAST;
import static org.bukkit.block.BlockFace.NORTH;
import static org.bukkit.block.BlockFace.SOUTH;
import static org.bukkit.block.BlockFace.WEST;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Rail;
import org.bukkit.block.data.type.RedstoneRail;
import org.bukkit.entity.Player;

/** Only the inspected rail's shape determines its two exits, even at a junction. */
record RailReading(BlockFace first, BlockFace second, boolean slope) {
    static RailReading of(Rail.Shape shape) {
        return switch (shape) {
            case NORTH_SOUTH -> new RailReading(NORTH, SOUTH, false);
            case EAST_WEST -> new RailReading(EAST, WEST, false);
            case NORTH_EAST -> new RailReading(NORTH, EAST, false);
            case NORTH_WEST -> new RailReading(NORTH, WEST, false);
            case SOUTH_EAST -> new RailReading(SOUTH, EAST, false);
            case SOUTH_WEST -> new RailReading(SOUTH, WEST, false);
            case ASCENDING_NORTH -> new RailReading(SOUTH, NORTH, true);
            case ASCENDING_SOUTH -> new RailReading(NORTH, SOUTH, true);
            case ASCENDING_EAST -> new RailReading(WEST, EAST, true);
            case ASCENDING_WEST -> new RailReading(EAST, WEST, true);
        };
    }

    Component text(Rail rail) {
        String start = first.name().toLowerCase(Locale.ROOT), end = second.name().toLowerCase(Locale.ROOT);
        String route = slope ? "Uphill · " + start + " → " + end : "Rail · " + start + " ↔ " + end;
        if (rail instanceof RedstoneRail special) {
            boolean on = special.isPowered();
            route += "\n" + switch (special.getMaterial()) {
                case POWERED_RAIL -> on ? "Powered · Boost" : "Unpowered · Brake";
                case DETECTOR_RAIL -> on ? "Detector · On" : "Detector · Off";
                case ACTIVATOR_RAIL -> on ? "Activator · On" : "Activator · Off";
                default -> on ? "Powered" : "Unpowered";
            };
        }
        return Component.text(route, NamedTextColor.RED);
    }

    void trace(Player player, Location block) {
        var center = block.clone().add(.5, .14, .5);
        var low = new Particle.DustOptions(Color.AQUA, 1.4f);
        var high = slope ? new Particle.DustOptions(Color.ORANGE, 1.4f) : low;
        BlockOutline.dot(player, center.clone().add(first.getModX() * .42, slope ? .08 : 0, first.getModZ() * .42), low);
        BlockOutline.dot(player, center.add(second.getModX() * .42, slope ? .92 : 0, second.getModZ() * .42), high);
    }
}
