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

/** One stair per rise on both slopes, with bottom slabs capping an odd width. */
record GableRoof(long width, long length, boolean east) {
    private static final Particle.DustOptions STAIR = new Particle.DustOptions(Color.ORANGE, 1.6f);
    private static final Particle.DustOptions CAP = new Particle.DustOptions(Color.AQUA, 1.8f);

    static boolean tool(ItemStack item) {
        return item != null && item.getType().name().endsWith("_STAIRS") && NoteItems.visible(item);
    }

    static Component preview(Player player, Location min, BlockMeasurements.Size span, Material stairs,
                             Map<Material, Long> parts) {
        long width = Math.min(span.x(), span.z()), length = Math.max(span.x(), span.z());
        if (span.y() != 1 || width < 2) {
            return Component.text("Roof · Mark a level rectangle at least 2 × 2", NamedTextColor.GOLD);
        }
        long rise = (width + 1) / 2;
        if (min.getBlockY() + rise >= min.getWorld().getMaxHeight()) {
            return Component.text("Roof exceeds the height limit", NamedTextColor.GOLD);
        }
        if (width > Long.MAX_VALUE / length) return Component.text("Roof too large", NamedTextColor.GOLD);
        boolean east = span.x() >= span.z();
        boolean odd = width % 2 != 0;
        long count = (width - width % 2) * length;
        if (parts != null) {
            var slab = odd ? Material.getMaterial(stairs.name().replace("_STAIRS", "_SLAB")) : null;
            if (!odd || slab != null) {
                parts.put(stairs, count);
                if (odd) parts.put(slab, length);
            }
        }
        new GableRoof(width, length, east).draw(player, min);
        String heading = east ? "E–W" : "N–S";
        var roof = Component.text("Gable · Ridge " + heading + " · " + rise + " high", NamedTextColor.GOLD);
        return roof.appendNewline().append(Component.text(count + " stairs" + (odd ? " + " + length + " slabs" : ""),
                NamedTextColor.GREEN));
    }

    private void draw(Player player, Location min) {
        // Follow the builder with one cross section and short runs along the eaves and ridge.
        var eye = player.getEyeLocation();
        long x = (long) eye.getBlockX() - min.getBlockX(), z = (long) eye.getBlockZ() - min.getBlockZ();
        long section = Math.clamp(east ? x : z, 0L, length - 1);
        long start = Math.clamp((east ? z : x) - 16, 0L, Math.max(0L, width - 32));
        for (long row = start; row < Math.min(start + 32, width); row++) {
            mark(player, min, section, row);
        }
        long along = Math.clamp(section - 8, 0L, Math.max(0L, length - 16));
        for (long step = along; step < Math.min(along + 16, length); step++) {
            if (step == section) continue;
            mark(player, min, step, 0);
            mark(player, min, step, width - 1);
            if (width > 2) {
                mark(player, min, step, width / 2);
                if (width % 2 == 0) mark(player, min, step, width / 2 - 1);
            }
        }
    }

    private void mark(Player player, Location min, long step, long row) {
        long opposite = width - 1 - row;
        boolean cap = row == opposite;
        double y = 1 + Math.min(row, opposite) + (cap ? .25 : .5);
        var point = min.clone().add((east ? step : row) + .5, y, (east ? row : step) + .5);
        BlockOutline.dot(player, point, cap ? CAP : STAIR);
    }
}
