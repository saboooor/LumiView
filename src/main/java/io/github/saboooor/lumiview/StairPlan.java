package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Leave both floors intact. Number the intervening blocks uphill, reserving the bend as a landing. */
record StairPlan(long rise, long run, long landing) {
    private static final int LIMIT = 64;

    static Component preview(Player viewer, Location first, Location last) {
        boolean up = first.getBlockY() < last.getBlockY();
        Location low = up ? first : last, high = up ? last : first;
        long rise = (long) high.getBlockY() - low.getBlockY();
        if (rise == 0) return Component.text("Stairs · mark floors at different heights", NamedTextColor.GOLD);

        long dx = (long) high.getBlockX() - low.getBlockX(), dz = (long) high.getBlockZ() - low.getBlockZ();
        // Travel along X first from the first mark. Reversing the selection chooses the other corner.
        long turn = dx == 0 || dz == 0 ? 0 : Math.abs(up ? dx : dz);
        var plan = new StairPlan(rise, Math.abs(dx) + Math.abs(dz), turn);
        long missing = rise - plan.slots();
        if (missing > 0) {
            return Component.text("Stairs · allow " + missing + " more horizontal block" + (missing == 1 ? "" : "s"),
                    NamedTextColor.GOLD);
        }

        plan.draw(viewer, low, dx, dz, up);
        String x = dx > 0 ? "east" : "west", z = dz > 0 ? "south" : "north";
        var facing = new StringJoiner(" · ");
        if (turn == 0) {
            facing.add(rise + " " + (dx == 0 ? z : x));
        } else {
            long before = plan.height(turn);
            if (before > 0) facing.add(before + " " + (up ? x : z));
            if (before < rise) facing.add((rise - before) + " " + (up ? z : x));
        }
        long flat = plan.run - 1 - rise;
        return Component.text("Add " + rise + (rise == 1 ? " stair" : " stairs")
                        + " · " + flat + (flat == 1 ? " block" : " blocks"), NamedTextColor.GOLD)
                .appendNewline().append(Component.text("Face " + facing, NamedTextColor.WHITE));
    }

    private long slots() { return run - 1 - (landing == 0 ? 0 : 1); }

    private long height(long index) {
        // Round the cumulative rise. Skipping the corner keeps the path level when turning.
        long slot = landing > 0 && index >= landing ? index - 1 : index;
        long count = slots();
        if (slot <= (Long.MAX_VALUE - count / 2) / rise) return (rise * slot + count / 2) / count;
        return BigInteger.valueOf(rise).multiply(BigInteger.valueOf(slot)).add(BigInteger.valueOf(count / 2))
                .divide(BigInteger.valueOf(count)).longValueExact();
    }

    private void draw(Player viewer, Location low, long dx, long dz, boolean xFirst) {
        // Project onto each leg, then follow the closer one as the viewer walks and refreshes.
        var eye = viewer.getEyeLocation();
        long x = ((long) eye.getBlockX() - low.getBlockX()) * Long.signum(dx);
        long z = ((long) eye.getBlockZ() - low.getBlockZ()) * Long.signum(dz);
        long near = x + z;
        if (landing > 0) {
            long along = xFirst ? x : z, beyond = xFirst ? z : x;
            long a = Math.clamp(along, 0, landing), b = Math.clamp(beyond, 0, run - landing);
            near = Math.hypot(along - a, beyond) <= Math.hypot(along - landing, beyond - b) ? a : landing + b;
        }
        long start = Math.clamp(near - LIMIT / 2, 1, Math.max(1, run - LIMIT));
        var base = low.toBlockLocation().add(.5, 1.12, .5);
        var stair = new Particle.DustOptions(Color.ORANGE, 1.6f);
        var block = new Particle.DustOptions(Color.AQUA, 1.6f);
        var corner = new Particle.DustOptions(Color.LIME, 2f);
        long previous = height(start - 1);
        for (long i = start; i < Math.min(run, start + LIMIT); i++) {
            long eastWest = xFirst ? Math.min(i, Math.abs(dx)) : Math.max(0, i - Math.abs(dz));
            long level = height(i);
            var point = base.clone().add(Long.signum(dx) * eastWest, level, Long.signum(dz) * (i - eastWest));
            BlockOutline.dot(viewer, point, i == landing ? corner : level > previous ? stair : block);
            previous = level;
        }
    }
}
