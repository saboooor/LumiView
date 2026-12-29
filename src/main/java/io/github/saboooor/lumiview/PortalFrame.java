package io.github.saboooor.lumiview;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Mark only the four straight runs around an empty vanilla portal opening. */
final class PortalFrame {
    private PortalFrame() {}

    static Component preview(Player player, Location min, BlockMeasurements.Size size, Map<Material, Long> parts) {
        long width = Math.max(size.x(), size.z()), height = size.y();
        if (Math.min(size.x(), size.z()) != 1 || width < 4 || width > 23 || height < 5 || height > 23) {
            return Component.text("Portal · mark a vertical wall\n4–23 wide · 5–23 tall", NamedTextColor.GOLD);
        }
        Material material = ItemComponents.portalSupply();
        if (material == null) return Component.text("Portal · No frame item available", NamedTextColor.GRAY);
        boolean alongX = size.x() > 1;
        var start = BlockOutline.marker(player, min, size.x() - 1, height - 1, size.z() - 1);
        var dust = new Particle.DustOptions(Color.PURPLE, 1.7f);
        var outline = new BlockOutline(player);
        // Mark blocks on exactly one edge, at most 84 dots.
        for (int column = 0; column < width; column++) {
            boolean side = column == 0 || column == width - 1;
            for (int row = 0; row < height; row++) {
                if (side == (row == 0 || row == height - 1)) continue;
                outline.dot(start.clone().add(alongX ? column : 0, row, alongX ? 0 : column), dust);
            }
        }
        long count = 2 * (width + height - 4);
        if (parts != null) parts.put(material, count);
        long have = MatchingStacks.visible(player.getInventory(), material);
        String name = ItemIds.id(material).replace('_', ' ');
        String supply = "Have " + have + (have >= count ? " · Ready" : " · Need " + (count - have));
        return Component.text("Portal opening · " + (width - 2) + " × " + (height - 2), NamedTextColor.LIGHT_PURPLE)
                .appendNewline().append(Component.text(count + " " + name + " · " + (count + 4) + " with corners", NamedTextColor.GOLD))
                .appendNewline().append(Component.text(supply, NamedTextColor.WHITE));
    }
}
