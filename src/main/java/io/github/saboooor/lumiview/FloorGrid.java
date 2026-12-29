package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Center an axis-aligned layout inside a level rectangle, independent of corner order. */
record FloorGrid(long across, long along, int stepX, int stepZ) {
    static Component irrigation(Player viewer, Location min, BlockMeasurements.Size field, BigInteger area) {
        if (field.y() != 1 || area.equals(BigInteger.ONE)) {
            return Component.text("Water · mark a level field", NamedTextColor.GOLD);
        }
        if (min.getWorld().getEnvironment() == World.Environment.NETHER) {
            return Component.text("Water normally evaporates in the Nether", NamedTextColor.GOLD);
        }
        var grid = new FloorGrid(Math.ceilDiv(field.x(), 9), Math.ceilDiv(field.z(), 9), 9, 9);
        long water = grid.count();
        var soil = area.subtract(BigInteger.valueOf(water));
        return Component.text(water + (water == 1 ? " water tile" : " water tiles")
                        + " · " + soil + (soil.equals(BigInteger.ONE) ? " crop" : " crops"), NamedTextColor.GOLD)
                .appendNewline().append(grid.draw(viewer, min, field, Color.AQUA));
    }

    static Component lighting(Player viewer, Location min, BlockMeasurements.Size floor, Material torch,
            Map<Material, Long> parts) {
        if (floor.y() != 1) return Component.text("Torches · mark a level floor", NamedTextColor.GOLD);
        int light = torch.createBlockData().getLightEmission();
        if (light < 2) return Component.text("Torches · too little light", NamedTextColor.GOLD);
        var grid = torches(floor.x(), floor.z(), light);
        long count = grid.count();
        if (parts != null) parts.put(torch, count);
        Component text = Component.text(count + (count == 1 ? " torch" : " torches")
                + " · Min block light " + (light - grid.reach()) + " in open air", NamedTextColor.GOLD)
                .appendNewline().append(grid.draw(viewer, min, floor, Color.ORANGE));
        if (count == 1) return text;
        String spacing = (grid.across > 1 ? " · X " + grid.stepX : "") + (grid.along > 1 ? " · Z " + grid.stepZ : "");
        return text.appendNewline().append(Component.text("Spacing" + spacing, NamedTextColor.WHITE));
    }

    // Air costs one light level per horizontal step, including both legs to a corner.
    // Prefer the fewest torches, then the brightest minimum. Even spacing keeps each edge in reach.
    static FloorGrid torches(long x, long z, int light) {
        FloorGrid best = null;
        for (int rx = 0; rx < light; rx++) {
            int rz = light - 1 - rx;
            long nx = Math.ceilDiv(x, 2 * rx + 1), nz = Math.ceilDiv(z, 2 * rz + 1);
            var grid = new FloorGrid(nx, nz, (int) Math.ceilDiv(x, nx), (int) Math.ceilDiv(z, nz));
            if (best == null || grid.count() < best.count()
                    || grid.count() == best.count() && grid.reach() < best.reach()) best = grid;
        }
        return best;
    }

    long count() { return across * along; }

    int reach() { return stepX / 2 + stepZ / 2; }

    private Component draw(Player viewer, Location min, BlockMeasurements.Size field, Color color) {
        long west = (field.x() - 1 - (across - 1) * stepX) / 2;
        long north = (field.z() - 1 - (along - 1) * stepZ) / 2;
        var base = min.clone().add(west + .5, 1.12, north + .5);
        // A saved plan may span distant chunks. Refresh follows the viewer without walking the field.
        long startX = 0, startZ = 0, endX = across, endZ = along;
        if (count() > 64) {
            var eye = viewer.getEyeLocation();
            startX = first(eye.getX() - base.getX(), across, stepX);
            startZ = first(eye.getZ() - base.getZ(), along, stepZ);
            endX = Math.min(startX + 8, across);
            endZ = Math.min(startZ + 8, along);
        }
        var outline = new BlockOutline(viewer);
        var dust = new Particle.DustOptions(color, 2f);
        for (long x = startX; x < endX; x++) {
            for (long z = startZ; z < endZ; z++) {
                outline.dot(base.clone().add(x * stepX, 0, z * stepZ), dust);
            }
        }
        return Component.text("First · " + (west + 1) + " from west · " + (north + 1) + " from north", NamedTextColor.WHITE);
    }

    private static long first(double offset, long count, int step) {
        return Math.clamp((long) Math.floor(offset / step) - 3, 0, Math.max(0, count - 8));
    }
}
