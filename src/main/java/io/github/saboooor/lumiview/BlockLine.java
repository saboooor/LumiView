package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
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

    static Component preview(Player player, Location first, Location last, boolean connected, Map<Material, Long> parts) {
        long dx = (long) first.getBlockX() - last.getBlockX();
        long dy = (long) first.getBlockY() - last.getBlockY();
        long dz = (long) first.getBlockZ() - last.getBlockZ();
        long steps = connected ? Math.abs(dx) + Math.abs(dy) + Math.abs(dz)
                : Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        boolean follow = parts != null;
        BlockMeasurements.sampleParts(player, parts, steps + 1, null);
        var start = BlockOutline.marker(player, last, dx, dy, dz);
        int count = (int) Math.min(steps + 1, LIMIT);
        long skip = 0;
        if (follow && steps >= LIMIT) {
            var eye = player.getEyeLocation();
            double x = (double) eye.getBlockX() - last.getBlockX();
            double y = (double) eye.getBlockY() - last.getBlockY();
            double z = (double) eye.getBlockZ() - last.getBlockZ();
            double projection = (x * dx + y * dy + z * dz) / ((double) dx * dx + (double) dy * dy + (double) dz * dz);
            skip = Math.clamp(Math.round(projection * steps) - LIMIT / 2, 0, steps + 1 - LIMIT);
        }
        var outline = new BlockOutline(player);
        if (connected) {
            drawConnected(outline, start, dx, dy, dz, skip, count);
        } else {
            var dot = new Particle.DustOptions(Color.LIME, 1.6f);
            for (long i = skip; i < skip + count; i++) {
                var point = start.clone().add(offset(dx, i, steps), offset(dy, i, steps), offset(dz, i, steps));
                outline.dot(point, dot);
            }
        }
        double distance = Math.hypot(Math.hypot(dx, dy), dz);
        String unit = steps == 0 ? " block" : " blocks";
        String title = connected ? "Connected" : "Line";
        var text = Component.text(title + " · " + (steps + 1) + unit + String.format(Locale.ROOT, " · %.2f m", distance),
                connected ? NamedTextColor.GOLD : NamedTextColor.GREEN);
        if (steps < LIMIT) return text;
        long end = steps + 1 - skip;
        String marked = follow ? "Marked " + (end - LIMIT + 1) + "–" + end + " from first" : "Last " + LIMIT + " marked";
        return text.appendNewline().append(Component.text(marked, NamedTextColor.GRAY));
    }

    private static void drawConnected(BlockOutline outline, Location start, long dx, long dy, long dz, long skip, int count) {
        var dot = new Particle.DustOptions(Color.ORANGE, 1.6f);
        long[] lengths = {Math.abs(dx), Math.abs(dy), Math.abs(dz)};
        // Reverse the tie order too, so the same extra blocks fill a corner in either direction.
        boolean forward = (dx != 0 ? dx : dy != 0 ? dy : dz) > 0;
        long[] crossed = crossings(lengths, skip, forward);
        for (int i = 0; i < count; i++) {
            if (i != 0) crossed[nextAxis(lengths, crossed, forward)]++;
            var point = start.clone().add(Long.signum(dx) * crossed[0], Long.signum(dy) * crossed[1],
                    Long.signum(dz) * crossed[2]);
            outline.dot(point, dot);
        }
    }

    static long[] crossings(long[] lengths, long skip, boolean forward) {
        long[] crossed = new long[3];
        if (skip == 0) return crossed;
        // At a given fraction each axis has crossed its nearest whole number of faces.
        // Rounding three axes differs from the intended total by at most one. Start
        // just before that total, then resolve the last few crossings in normal tie order.
        long steps = lengths[0] + lengths[1] + lengths[2];
        long before = Math.max(0, skip - 2);
        for (int axis = 0; axis < 3; axis++) crossed[axis] = offset(lengths[axis], before, steps);
        long done = crossed[0] + crossed[1] + crossed[2];
        while (done++ < skip) crossed[nextAxis(lengths, crossed, forward)]++;
        return crossed;
    }

    static int nextAxis(long[] lengths, long[] crossed, boolean forward) {
        int next = -1;
        for (int i = 0; i < 3; i++) {
            int axis = forward ? i : 2 - i;
            if (crossed[axis] == lengths[axis]) continue;
            // The next face is (crossed + 1/2) / length along the segment. Compare without rounding.
            if (next < 0 || earlier(2 * crossed[axis] + 1, lengths[axis], 2 * crossed[next] + 1, lengths[next])) {
                next = axis;
            }
        }
        return next;
    }

    // Cross-products can exceed 64 bits at opposite integer coordinates.
    private static boolean earlier(long a, long b, long c, long d) {
        long left = Math.multiplyHigh(a, d), right = Math.multiplyHigh(c, b);
        return left == right ? Long.compareUnsigned(a * d, c * b) < 0 : left < right;
    }

    // Halfway ties always go to the greater coordinate, including when the line runs backwards.
    static long offset(long delta, long index, long steps) {
        if (steps == 0 || delta == 0) return 0;
        long length = Math.abs(delta);
        long rounding = delta < 0 ? (steps - 1) / 2 : steps / 2;
        if (index <= (Long.MAX_VALUE - rounding) / length) return Long.signum(delta) * ((length * index + rounding) / steps);
        return Long.signum(delta) * BigInteger.valueOf(length).multiply(BigInteger.valueOf(index))
                .add(BigInteger.valueOf(rounding)).divide(BigInteger.valueOf(steps)).longValueExact();
    }
}
