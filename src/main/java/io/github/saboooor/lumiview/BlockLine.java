package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Mark one block per step along the longest axis, working back from the most recent corner. */
final class BlockLine {
    private static final int LIMIT = 64;

    private BlockLine() {}

    static Component preview(Player player, Location first, Location last) {
        long dx = (long) first.getBlockX() - last.getBlockX();
        long dy = (long) first.getBlockY() - last.getBlockY();
        long dz = (long) first.getBlockZ() - last.getBlockZ();
        long steps = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        var start = BlockOutline.marker(player, last, dx, dy, dz);
        var dot = new Particle.DustOptions(Color.LIME, 1.6f);
        for (int i = 0; i <= steps && i < LIMIT; i++) {
            var point = start.clone().add(offset(dx, i, steps), offset(dy, i, steps), offset(dz, i, steps));
            BlockOutline.dot(player, point, dot);
        }
        double distance = Math.hypot(Math.hypot(dx, dy), dz);
        String unit = steps == 0 ? " block" : " blocks";
        var text = Component.text("Line · " + (steps + 1) + unit + String.format(Locale.ROOT, " · %.2f m", distance),
                NamedTextColor.GREEN);
        return steps < LIMIT ? text : text.appendNewline().append(Component.text("Last " + LIMIT + " marked", NamedTextColor.GRAY));
    }

    // Halfway ties always go to the greater coordinate, including when the line runs backwards.
    static long offset(long delta, int index, long steps) {
        return steps == 0 ? 0 : Math.floorDiv(delta * index + steps / 2, steps);
    }
}
