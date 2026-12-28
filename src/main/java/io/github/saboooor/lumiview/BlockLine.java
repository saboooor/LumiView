package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Plot a thin or face-connected line, working back from the most recent corner. */
final class BlockLine {
    private static final int LIMIT = 64;

    private BlockLine() {}

    // Project onto both legs of a horizontal route. Return the distance from its start along the closer leg.
    static long nearestStep(Location eye, Location start, long dx, long dz, boolean xFirst) {
        long x = ((long) eye.getBlockX() - start.getBlockX()) * Long.signum(dx);
        long z = ((long) eye.getBlockZ() - start.getBlockZ()) * Long.signum(dz);
        if (dx == 0 || dz == 0) return Math.clamp(x + z, 0, Math.abs(dx) + Math.abs(dz));
        long along = xFirst ? x : z, beyond = xFirst ? z : x;
        long turn = Math.abs(xFirst ? dx : dz);
        long a = Math.clamp(along, 0, turn), b = Math.clamp(beyond, 0, Math.abs(xFirst ? dz : dx));
        return Math.hypot(along - a, beyond) <= Math.hypot(along - turn, beyond - b) ? a : turn + b;
    }

    static Component preview(Player player, Location first, Location last, boolean connected) {
        long dx = (long) first.getBlockX() - last.getBlockX();
        long dy = (long) first.getBlockY() - last.getBlockY();
        long dz = (long) first.getBlockZ() - last.getBlockZ();
        long steps = connected ? Math.abs(dx) + Math.abs(dy) + Math.abs(dz)
                : Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        var start = BlockOutline.marker(player, last, dx, dy, dz);
        int count = (int) Math.min(steps + 1, LIMIT);
        if (connected) {
            drawConnected(player, start, dx, dy, dz, count);
        } else {
            var dot = new Particle.DustOptions(Color.LIME, 1.6f);
            for (int i = 0; i < count; i++) {
                var point = start.clone().add(offset(dx, i, steps), offset(dy, i, steps), offset(dz, i, steps));
                BlockOutline.dot(player, point, dot);
            }
        }
        double distance = Math.hypot(Math.hypot(dx, dy), dz);
        String unit = steps == 0 ? " block" : " blocks";
        String title = connected ? "Connected" : "Line";
        var text = Component.text(title + " · " + (steps + 1) + unit + String.format(Locale.ROOT, " · %.2f m", distance),
                connected ? NamedTextColor.GOLD : NamedTextColor.GREEN);
        return steps < LIMIT ? text : text.appendNewline().append(Component.text("Last " + LIMIT + " marked", NamedTextColor.GRAY));
    }

    private static void drawConnected(Player player, Location start, long dx, long dy, long dz, int count) {
        var dot = new Particle.DustOptions(Color.ORANGE, 1.6f);
        long[] lengths = {Math.abs(dx), Math.abs(dy), Math.abs(dz)};
        int[] crossed = new int[3];
        // Reverse the tie order too, so the same extra blocks fill a corner in either direction.
        boolean forward = (dx != 0 ? dx : dy != 0 ? dy : dz) > 0;
        BlockOutline.dot(player, start, dot);
        for (int i = 1; i < count; i++) {
            crossed[nextAxis(lengths, crossed, forward)]++;
            var point = start.clone().add(Long.signum(dx) * crossed[0], Long.signum(dy) * crossed[1],
                    Long.signum(dz) * crossed[2]);
            BlockOutline.dot(player, point, dot);
        }
    }

    static int nextAxis(long[] lengths, int[] crossed, boolean forward) {
        int next = -1;
        for (int i = 0; i < 3; i++) {
            int axis = forward ? i : 2 - i;
            if (crossed[axis] == lengths[axis]) continue;
            // The next face is (crossed + 1/2) / length along the segment. Compare without rounding.
            if (next < 0 || (2L * crossed[axis] + 1) * lengths[next] < (2L * crossed[next] + 1) * lengths[axis]) {
                next = axis;
            }
        }
        return next;
    }

    // Halfway ties always go to the greater coordinate, including when the line runs backwards.
    static long offset(long delta, int index, long steps) {
        return steps == 0 ? 0 : Math.floorDiv(delta * index + steps / 2, steps);
    }
}
