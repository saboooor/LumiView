package io.github.saboooor.lumiview;

import java.math.BigInteger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Center a regular nine-block grid inside a level field, independent of corner order. */
final class IrrigationGrid {
    private IrrigationGrid() {}

    static Component preview(Player viewer, Location min, BlockMeasurements.Size field, BigInteger area) {
        if (field.y() != 1 || area.equals(BigInteger.ONE)) {
            return Component.text("Water · mark a level field", NamedTextColor.GOLD);
        }
        if (min.getWorld().getEnvironment() == World.Environment.NETHER) {
            return Component.text("Water normally evaporates in the Nether", NamedTextColor.GOLD);
        }
        long across = Math.ceilDiv(field.x(), 9);
        long along = Math.ceilDiv(field.z(), 9);
        long water = across * along;
        long west = margin(field.x()), north = margin(field.z());
        var base = min.clone().add(west + .5, 1.12, north + .5);
        draw(viewer, base, across, along);
        var soil = area.subtract(BigInteger.valueOf(water));
        return Component.text(water + (water == 1 ? " water tile" : " water tiles")
                        + " · " + soil + (soil.equals(BigInteger.ONE) ? " crop" : " crops"), NamedTextColor.GOLD)
                .appendNewline().append(Component.text("First · " + (west + 1) + " from west · " + (north + 1)
                        + " from north", NamedTextColor.WHITE));
    }

    // Split the unused space between the two ends. Both margins stay within the four-block reach.
    private static long margin(long length) {
        return ((length - 1) % 9) / 2;
    }

    private static void draw(Player viewer, Location base, long across, long along) {
        // A saved plan may span distant chunks. Refresh follows the viewer without walking the field.
        var eye = viewer.getEyeLocation();
        long startX = first(eye.getX() - base.getX(), across);
        long startZ = first(eye.getZ() - base.getZ(), along);
        var water = new Particle.DustOptions(Color.AQUA, 2f);
        for (long x = startX; x < Math.min(startX + 8, across); x++) {
            for (long z = startZ; z < Math.min(startZ + 8, along); z++) {
                BlockOutline.dot(viewer, base.clone().add(x * 9, 0, z * 9), water);
            }
        }
    }

    private static long first(double offset, long count) {
        return Math.clamp((long) Math.floor(offset / 9) - 3, 0, Math.max(0, count - 8));
    }
}
