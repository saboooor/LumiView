package io.github.saboooor.lumiview;

import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Axis;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Evenly spaced positions along a row, including both endpoints. */
record PostSpacing(long length, int posts) {
    static Component preview(Player player, Location min, long x, long y, long z, int posts) {
        if (posts < 2 || posts > 64) return Component.text("Hold 2–64 sticks, one per post", NamedTextColor.GOLD);
        long length = Math.max(x, Math.max(y, z));
        if (x + y + z != length + 2) {
            return Component.text("Posts · mark a straight row or column", NamedTextColor.GOLD);
        }
        if (length < posts) return Component.text("Mark at least " + posts + " blocks for " + posts + " posts", NamedTextColor.GOLD);
        return new PostSpacing(length, posts).draw(player, min, x > 1 ? Axis.X : y > 1 ? Axis.Y : Axis.Z);
    }

    // Round each ideal position separately. Anchor ties to the same end even when measuring in reverse.
    long offset(int index) {
        return ((length - 1) * index + (posts - 1) / 2) / (posts - 1);
    }

    private Component draw(Player player, Location min, Axis axis) {
        var start = min.clone().add(.5, .5, .5);
        // Put the markers outside the face toward the player, including on walls and ceilings.
        var eye = player.getEyeLocation();
        double dx = eye.getX() - start.getX(), dy = eye.getY() - start.getY(), dz = eye.getZ() - start.getZ();
        Axis face = switch (axis) {
            case X -> Math.abs(dy) >= Math.abs(dz) ? Axis.Y : Axis.Z;
            case Y -> Math.abs(dx) >= Math.abs(dz) ? Axis.X : Axis.Z;
            case Z -> Math.abs(dy) >= Math.abs(dx) ? Axis.Y : Axis.X;
        };
        switch (face) {
            case X -> start.add(Math.copySign(.65, dx), 0, 0);
            case Y -> start.add(0, Math.copySign(.65, dy), 0);
            case Z -> start.add(0, 0, Math.copySign(.65, dz));
        }
        var dot = new Particle.DustOptions(Color.YELLOW, 1.8f);
        var positions = new StringJoiner(", ");
        for (int i = 0; i < posts; i++) {
            long step = offset(i);
            var point = start.clone().add(axis == Axis.X ? step : 0, axis == Axis.Y ? step : 0, axis == Axis.Z ? step : 0);
            BlockOutline.dot(player, point, dot);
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
