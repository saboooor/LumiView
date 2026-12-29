package io.github.saboooor.lumiview;

import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Axis;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Evenly spaced positions along a row, including both endpoints. */
record PostSpacing(long length, int posts) {
    static Component preview(Player player, Location min, long x, long y, long z, int posts,
                             Map<Material, Long> parts) {
        if (posts < 2 || posts > 64) return Component.text("Hold 2–64 sticks, one per post", NamedTextColor.GOLD);
        long length = Math.max(x, Math.max(y, z));
        if (x + y + z != length + 2) {
            return Component.text("Posts · mark a straight row or column", NamedTextColor.GOLD);
        }
        if (length < posts) return Component.text("Mark at least " + posts + " blocks for " + posts + " posts", NamedTextColor.GOLD);
        BlockMeasurements.sampleParts(player, parts, posts, null);
        var start = BlockOutline.marker(player, min, x - 1, y - 1, z - 1);
        return new PostSpacing(length, posts).draw(player, start, x > 1 ? Axis.X : y > 1 ? Axis.Y : Axis.Z);
    }

    // Round each ideal position separately. Anchor ties to the same end even when measuring in reverse.
    long offset(int index) {
        return BlockLine.offset(length - 1, index, posts - 1);
    }

    private Component draw(Player player, Location start, Axis axis) {
        var dot = new Particle.DustOptions(Color.YELLOW, 1.8f);
        var outline = new BlockOutline(player);
        var positions = new StringJoiner(", ");
        for (int i = 0; i < posts; i++) {
            long step = offset(i);
            var point = start.clone().add(axis == Axis.X ? step : 0, axis == Axis.Y ? step : 0, axis == Axis.Z ? step : 0);
            outline.dot(point, dot);
            if (posts <= 10 && length <= 999) positions.add(Long.toString(step + 1));
        }
        long between = (length - 1) / (posts - 1) - 1;
        boolean even = (length - 1) % (posts - 1) == 0;
        String gap = even ? Long.toString(between) : between + "–" + (between + 1);
        String unit = even && between == 1 ? " block" : " blocks";
        var text = Component.text(posts + " posts · " + gap + unit + " between", NamedTextColor.GOLD);
        if (positions.length() == 0) return text;
        String from = switch (axis) { case X -> "west"; case Y -> "bottom"; case Z -> "north"; };
        return text.appendNewline().append(Component.text("From " + from + " · " + positions, NamedTextColor.WHITE));
    }
}
