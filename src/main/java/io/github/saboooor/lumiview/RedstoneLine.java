package io.github.saboooor.lumiview;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Start with power 15 and keep dust on both ends and the optional one-based turn. */
record RedstoneLine(long length, long turn) {
    private static final int LIMIT = 8;

    RedstoneLine(long length) { this(length, 0); }

    private boolean turnOnRepeaterSlot() { return turn > 0 && turn % 16 == 0; }

    long repeaters() {
        // A turn on a regular repeater slot costs one block of reach for the entire run.
        return (length + (turnOnRepeaterSlot() ? 1 : 0)) / 16;
    }

    long position(long number) {
        long slot = number * 16;
        if (turnOnRepeaterSlot() && slot >= turn) slot--;
        // Keeping the last block for dust can put the last repeater on the turn.
        slot = Math.min(slot, length - 1);
        return turn > 0 && slot == turn ? slot - 1 : slot;
    }

    long output() {
        long tail = repeaters() == 0 ? length : length - position(repeaters());
        return 16 - tail;
    }

    private String spacing(long count) {
        if (count == 1) return "On block " + position(1);
        if (count == 2) return "On blocks " + position(1) + " and " + position(2);
        if (turn > 0) return "First on " + position(1) + " · last on " + position(count);
        if (length % 16 == 0) return "Every 16th except last on " + position(count);
        return "Every 16th block";
    }

    Component preview(Player player, Location first, Location last, Map<Material, Long> supplies) {
        long count = repeaters();
        if (supplies != null) {
            supplies.put(Material.REDSTONE, length - count);
            if (count > 0) supplies.put(Material.REPEATER, count);
        }
        String parts = (length - count) + " dust";
        String signal = "15 in → " + output() + " out";
        long deltaX = (long) last.getBlockX() - first.getBlockX();
        long deltaZ = (long) last.getBlockZ() - first.getBlockZ();
        int dx = Long.signum(deltaX), dz = Long.signum(deltaZ);
        Component summary = Component.text(count == 0 ? parts + " · " + signal
                : parts + " + " + count + (count == 1 ? " repeater" : " repeaters"), NamedTextColor.GOLD);
        if (turn > 0) {
            var point = first.toBlockLocation().add(.5 + dx * (turn - 1), 1.15, .5);
            BlockOutline.dot(player, point, new Particle.DustOptions(Color.LIME, 2f));
            String bend = "Turn on " + turn + (dx > 0 ? " · east" : " · west") + (dz > 0 ? " then south" : " then north");
            summary = summary.appendNewline().append(Component.text(bend, NamedTextColor.GREEN));
        }
        if (count == 0) return summary;
        long end = count;
        if (count > LIMIT) {
            long near = BlockLine.nearestStep(player.getEyeLocation(), first, deltaX, deltaZ, true) + 1;
            end = Math.clamp(near / 16 + LIMIT / 2, LIMIT, count);
        }
        var dot = new Particle.DustOptions(Color.RED, 2f);
        for (long i = Math.max(1, end - LIMIT + 1); i <= end; i++) {
            long offset = position(i) - 1;
            long x = Math.min(offset, Math.abs(deltaX));
            var point = first.toBlockLocation().add(.5 + dx * x, 1.15, .5 + dz * (offset - x));
            BlockOutline.dot(player, point, dot);
        }
        signal += " · " + count + (count == 1 ? " redstone tick" : " redstone ticks");
        return summary
                .appendNewline().append(Component.text(spacing(count), NamedTextColor.RED))
                .appendNewline().append(Component.text(signal, NamedTextColor.WHITE));
    }
}
