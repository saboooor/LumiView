package io.github.saboooor.lumiview;

import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.type.Scaffolding;
import org.bukkit.entity.Player;

/** One level walkway with a climbable tower at each end. Build inward from the towers. */
record ScaffoldWalk(long length, int height) {
    // Each tower supports six steps in either direction. The two farthest steps can meet.
    private static final int MAX_SPAN = 13;
    private static final int WINDOW = 32;

    static Component reach(Scaffolding scaffold) {
        int distance = scaffold.getDistance();
        int left = scaffold.getMaximumDistance() - 1 - distance;
        String text = "Support distance " + distance + " · ";
        if (left < 0) return Component.text(text + "Unsupported", NamedTextColor.RED);
        if (left == 0) return Component.text(text + "Add support to extend", NamedTextColor.GOLD);
        return Component.text(text + left + " more horizontally", left == 1 ? NamedTextColor.YELLOW : NamedTextColor.AQUA);
    }

    int towerCount() {
        return Math.toIntExact(1 + Math.ceilDiv(length - 1, MAX_SPAN));
    }

    PostSpacing towers() {
        return new PostSpacing(length, towerCount());
    }

    long blocks() {
        return length + (height - 1L) * towerCount();
    }

    Component preview(Player player, Location min, boolean east, Map<Material, Long> parts) {
        if (height < 1 || height > 64) return Component.text("Hold 1–64 scaffolding to set height", NamedTextColor.GOLD);
        if ((long) min.getBlockY() + height >= min.getWorld().getMaxHeight()) {
            return Component.text("Walkway exceeds the height limit", NamedTextColor.GOLD);
        }
        var row = towers();
        var floor = min.clone().add(.5, 1.12, .5);
        int start = 0;
        if (row.posts() > WINDOW) {
            var eye = player.getEyeLocation();
            double offset = east ? eye.getX() - floor.getX() : eye.getZ() - floor.getZ();
            long nearest = Math.round(offset * (row.posts() - 1) / (length - 1));
            start = Math.clamp(nearest - WINDOW / 2, 0, row.posts() - WINDOW);
        }
        var base = new Particle.DustOptions(Color.ORANGE, 2f);
        var deck = new Particle.DustOptions(Color.AQUA, 1.6f);
        var outline = new BlockOutline(player);
        var positions = new StringJoiner(", ");
        for (int i = start; i < Math.min(start + WINDOW, row.posts()); i++) {
            long step = row.offset(i);
            var point = floor.clone().add(east ? step : 0, 0, east ? 0 : step);
            outline.dot(point, base);
            if (height > 1) outline.dot(point.clone().add(0, height - 1, 0), deck);
            if (row.posts() <= 10) positions.add(Long.toString(step + 1));
        }
        long amount = blocks();
        if (parts != null) parts.put(Material.SCAFFOLDING, amount);
        String towers = row.posts() == 1 ? "1 tower" : row.posts() + " towers";
        Component text = Component.text(towers + " · " + height + " high · " + amount + " scaffolding", NamedTextColor.GOLD);
        if (row.posts() == 1) return text;
        String detail = positions.length() > 0 ? "From " + (east ? "west" : "north") + " · " + positions
                : row.posts() > WINDOW ? "Refresh near each section" : "Build inward from both sides";
        return text.appendNewline().append(Component.text(detail, NamedTextColor.WHITE));
    }
}
