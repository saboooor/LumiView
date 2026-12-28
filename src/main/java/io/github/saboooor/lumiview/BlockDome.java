package io.github.saboooor.lumiview;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** An open-bottomed half ellipsoid. Count the shell once and draw just the requested layer. */
record BlockDome(BlockEllipse base) {
    private static final Particle.DustOptions SIDE = new Particle.DustOptions(Color.AQUA, 1.6f);
    private static final Particle.DustOptions TOP = new Particle.DustOptions(Color.LIME, 1.6f);

    static Component preview(Player viewer, Location floor, BlockMeasurements.Size size, int requested,
                             Map<Material, Long> parts) {
        if (size.y() != 1 || size.x() < 3 || size.z() < 3 || size.x() > 31 || size.z() > 31) {
            return Component.text("Dome · Mark a level floor, 3–31 per side", NamedTextColor.GOLD);
        }
        int layers = (int) (Math.min(size.x(), size.z()) + 1) / 2;
        if ((long) floor.getBlockY() + layers >= floor.getWorld().getMaxHeight()) {
            return Component.text("Dome exceeds the height limit", NamedTextColor.GOLD);
        }
        var dome = new BlockDome(new BlockEllipse((int) size.x(), (int) size.z()));
        int layer = Math.clamp(requested, 1, layers);
        int stride = dome.base.height() + 2;
        int[] heights = dome.columns();
        int total = 0, count = 0;
        for (int x = 0; x < size.x(); x++) {
            for (int z = 0; z < size.z(); z++) {
                int i = (x + 1) * stride + z + 1;
                int top = heights[i];
                if (top == 0) continue;
                // Keep the top and every cell with an exposed horizontal face. The padding is empty.
                int neighbor = Math.min(Math.min(heights[i - 1], heights[i + 1]),
                        Math.min(heights[i - stride], heights[i + stride]));
                int bottom = Math.min(top, neighbor + 1);
                total += top - bottom + 1;
                if (layer < bottom || layer > top) continue;
                count++;
                var point = floor.clone().add(x + .5, layer + .5, z + .5);
                BlockOutline.dot(viewer, point, layer == top ? TOP : SIDE);
            }
        }
        if (parts != null) {
            var sample = viewer.getInventory().getItemInMainHand();
            var material = sample != null && BlockMeasurements.sampleBlock(sample) ? sample.getType() : Material.SNOW_BLOCK;
            parts.put(material, (long) total);
        }
        return Component.text("Dome · " + total + " blocks", NamedTextColor.AQUA).appendNewline()
                .append(Component.text("Layer " + layer + "/" + layers + " · Y " + (floor.getBlockY() + layer)
                        + " · " + count + " blocks", NamedTextColor.GREEN));
    }

    int[] columns() {
        int stride = base.height() + 2;
        int[] heights = new int[(base.width() + 2) * stride];
        int diameter = Math.min(base.width(), base.height());
        int scale = base.width() * base.height();
        for (int x = 0; x < base.width(); x++) {
            for (int z = 0; z < base.height(); z++) {
                int margin = base.margin(x, z);
                if (margin < 0) continue;
                // Layer one is the equator. Divide before taking the root to keep exact boundary cells.
                int squared = margin * diameter * diameter / (4 * scale * scale);
                heights[(x + 1) * stride + z + 1] = 1 + (int) Math.sqrt(squared);
            }
        }
        return heights;
    }
}
