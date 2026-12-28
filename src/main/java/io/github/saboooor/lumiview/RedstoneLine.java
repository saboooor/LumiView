package io.github.saboooor.lumiview;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** A straight line of dust, powered at 15 on the first block and ending with live dust. */
record RedstoneLine(long length) {
    long repeaters() {
        // Each repeater occupies one block and allows up to 15 more dust.
        return length / 16;
    }

    long position(long number) {
        // Count from one. Move the final repeater back if it would replace the last dust.
        return Math.min(number * 16, length - 1);
    }

    long output() {
        long tail = repeaters() == 0 ? length : length - position(repeaters());
        return 16 - tail;
    }

    private String spacing(long count) {
        if (count == 1) return "On block " + position(1);
        if (count == 2) return "On blocks 16 and " + position(2);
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
        if (count == 0) return Component.text(parts + " · " + signal, NamedTextColor.GOLD);
        int dx = Integer.compare(last.getBlockX(), first.getBlockX());
        int dz = Integer.compare(last.getBlockZ(), first.getBlockZ());
        var dot = new Particle.DustOptions(Color.RED, 2f);
        for (long i = Math.max(1, count - 7); i <= count; i++) {
            long offset = position(i) - 1;
            var point = first.toBlockLocation().add(.5 + dx * offset, 1.15, .5 + dz * offset);
            BlockOutline.dot(player, point, dot);
        }
        parts += " + " + count + (count == 1 ? " repeater" : " repeaters");
        signal += " · " + count + (count == 1 ? " redstone tick" : " redstone ticks");
        return Component.text(parts, NamedTextColor.GOLD)
                .appendNewline().append(Component.text(spacing(count), NamedTextColor.RED))
                .appendNewline().append(Component.text(signal, NamedTextColor.WHITE));
    }
}
