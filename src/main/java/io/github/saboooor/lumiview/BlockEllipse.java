package io.github.saboooor.lumiview;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Axis;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Plot a one-block rim from cell centers, without reading or changing any block in the selection. */
record BlockEllipse(int width, int height) {
    static Component preview(Player player, Location min, long x, long y, long z, Map<Material, Long> parts) {
        Axis normal = x == 1 ? Axis.X : y == 1 ? Axis.Y : Axis.Z;
        long width = normal == Axis.X ? z : x;
        long height = normal == Axis.Y ? z : y;
        if (x > 1 && y > 1 && z > 1 || width < 3 || height < 3 || width > 31 || height > 31) {
            return Component.text("Mark a flat wall or floor, 3–31 per side", NamedTextColor.GOLD);
        }
        return new BlockEllipse((int) width, (int) height).draw(player, min, normal, parts);
    }

    boolean inside(int u, int v) {
        return margin(u, v) >= 0;
    }

    // Remaining squared radius, scaled by (width * height)^2. A dome spends it on height.
    int margin(int u, int v) {
        // Double the coordinates to keep the same symmetry for even and odd spans.
        int dx = (2 * u + 1 - width) * height;
        int dy = (2 * v + 1 - height) * width;
        int scale = width * height;
        return scale * scale - dx * dx - dy * dy;
    }

    boolean interior(int u, int v) {
        return inside(u - 1, v) && inside(u + 1, v) && inside(u, v - 1) && inside(u, v + 1);
    }

    private Component draw(Player player, Location min, Axis normal, Map<Material, Long> parts) {
        var eye = player.getEyeLocation();
        boolean negative = switch (normal) {
            case X -> eye.getX() < min.getX();
            case Y -> eye.getY() < min.getY();
            case Z -> eye.getZ() < min.getZ();
        };
        double face = negative ? -.15 : 1.15;
        var rim = new Particle.DustOptions(Color.AQUA, 1.6f);
        var arch = new Particle.DustOptions(Color.LIME, 1.6f);
        var outline = new BlockOutline(player);
        int fill = 0, edge = 0, upper = 0;
        for (int u = 0; u < width; u++) {
            for (int v = 0; v < height; v++) {
                if (!inside(u, v)) continue;
                fill++;
                if (interior(u, v)) continue;
                edge++;
                boolean top = normal != Axis.Y && v >= height / 2;
                if (top) upper++;
                var point = switch (normal) {
                    case X -> min.clone().add(face, v + .5, u + .5);
                    case Y -> min.clone().add(u + .5, face, v + .5);
                    case Z -> min.clone().add(u + .5, v + .5, face);
                };
                outline.dot(point, top ? arch : rim);
            }
        }
        BlockMeasurements.sampleParts(player, parts, edge, null);
        String shape = width == height ? "Circle" : "Oval";
        Component result = Component.text(shape + " · Rim " + edge + " · Filled " + fill, NamedTextColor.AQUA);
        if (upper == 0) return result;
        return result.appendNewline().append(Component.text("Arch · " + upper + " blocks", NamedTextColor.GREEN));
    }
}
