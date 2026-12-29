package io.github.saboooor.lumiview;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Both slopes rise inward, either a full stair or half a block per row. */
record GableRoof(long width, long length, boolean east, boolean slabs) {
    private static final Particle.DustOptions STAIR = new Particle.DustOptions(Color.ORANGE, 1.6f);
    private static final Particle.DustOptions LOWER = new Particle.DustOptions(Color.AQUA, 1.8f);
    private static final Particle.DustOptions UPPER = new Particle.DustOptions(Color.LIME, 1.8f);

    static boolean tool(ItemStack item) {
        if (item == null) return false;
        String type = item.getType().name();
        return (type.endsWith("_STAIRS") || type.endsWith("_SLAB")) && NoteItems.visible(item);
    }

    static Component preview(Player player, Location min, BlockMeasurements.Size span, Material sample,
                             Map<Material, Long> parts) {
        long width = Math.min(span.x(), span.z()), length = Math.max(span.x(), span.z());
        if (span.y() != 1 || width < 2) {
            return Component.text("Roof · Mark a level rectangle at least 2 × 2", NamedTextColor.GOLD);
        }
        boolean slabs = sample.name().endsWith("_SLAB");
        long halves = slabs ? (width + 1) / 2 : width;
        if (min.getBlockY() + (halves + 1) / 2 >= min.getWorld().getMaxHeight()) {
            return Component.text("Roof exceeds the height limit", NamedTextColor.GOLD);
        }
        if (width > Long.MAX_VALUE / length) return Component.text("Roof too large", NamedTextColor.GOLD);
        boolean east = span.x() >= span.z();
        boolean cap = !slabs && width % 2 != 0;
        long count = (cap ? width - 1 : width) * length;
        if (parts != null) {
            var slab = cap ? Material.getMaterial(sample.name().replace("_STAIRS", "_SLAB")) : null;
            if (!cap || slab != null) {
                parts.put(sample, count);
                if (cap) parts.put(slab, length);
            }
        }
        new GableRoof(width, length, east, slabs).draw(player, min);
        String heading = east ? "E–W" : "N–S";
        String rise = halves / 2 + (halves % 2 == 0 ? "" : ".5");
        var roof = Component.text("Gable · Ridge " + heading + " · " + rise + " high", NamedTextColor.GOLD);
        String cost = slabs ? count + " slabs" : count + " stairs" + (cap ? " + " + length + " slabs" : "");
        return roof.appendNewline().append(Component.text(cost, NamedTextColor.GREEN));
    }

    private void draw(Player player, Location min) {
        // Follow the builder with one cross section and short runs along the eaves and ridge.
        var eye = player.getEyeLocation();
        long x = (long) eye.getBlockX() - min.getBlockX(), z = (long) eye.getBlockZ() - min.getBlockZ();
        long section = Math.clamp(east ? x : z, 0L, length - 1);
        long start = Math.clamp((east ? z : x) - 16, 0L, Math.max(0L, width - 32));
        var outline = new BlockOutline(player);
        for (long row = start; row < Math.min(start + 32, width); row++) {
            mark(outline, min, section, row);
        }
        long along = Math.clamp(section - 8, 0L, Math.max(0L, length - 16));
        for (long step = along; step < Math.min(along + 16, length); step++) {
            if (step == section) continue;
            mark(outline, min, step, 0);
            mark(outline, min, step, width - 1);
            if (width > 2) {
                mark(outline, min, step, width / 2);
                if (width % 2 == 0) mark(outline, min, step, width / 2 - 1);
            }
        }
    }

    private void mark(BlockOutline outline, Location min, long step, long row) {
        long opposite = width - 1 - row;
        long depth = Math.min(row, opposite);
        boolean stair = !slabs && row != opposite;
        long halfSteps = slabs ? depth : depth * 2;
        double y = 1 + halfSteps * .5 + (stair ? .5 : .25);
        var marker = stair ? STAIR : halfSteps % 2 == 0 ? LOWER : UPPER;
        var point = min.clone().add((east ? step : row) + .5, y, (east ? row : step) + .5);
        outline.dot(point, marker);
    }
}
