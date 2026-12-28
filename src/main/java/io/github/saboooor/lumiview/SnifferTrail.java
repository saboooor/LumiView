package io.github.saboooor.lumiview;

import java.util.Collection;
import java.util.HashSet;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sniffer;

/** Show the sniffer's remembered sites without asking its AI to search for a new one. */
final class SnifferTrail {
    private static final Particle.DustOptions MARKER = new Particle.DustOptions(Color.ORANGE, 1.8f);

    private SnifferTrail() {}

    static Component show(Player viewer, Sniffer sniffer) {
        String state = switch (sniffer.getState()) {
            case IDLING -> "Idle";
            case FEELING_HAPPY -> "Happy";
            case SCENTING -> "Scenting";
            case SNIFFING -> "Sniffing";
            case SEARCHING -> "Searching";
            case DIGGING -> "Digging";
            case RISING -> "Rising";
        };
        var line = Component.text("Sniffer · " + state, NamedTextColor.GOLD);
        Collection<Location> history;
        try {
            history = sniffer.getExploredLocations();
        } catch (NullPointerException unavailable) {
            // Paper 26.3 dereferences a null level when a remembered dimension is unloaded.
            return line.append(Component.text(" · Dig history unavailable", NamedTextColor.GRAY));
        }
        int marked = mark(viewer, history);
        if (marked == 0) return line.append(Component.text(" · No visible dig sites", NamedTextColor.GRAY));
        return line.append(Component.text(" · " + marked + (marked == 1 ? " dig site" : " dig sites"), NamedTextColor.AQUA));
    }

    private static int mark(Player viewer, Collection<Location> history) {
        var eye = viewer.getEyeLocation();
        var world = eye.getWorld();
        var seen = new HashSet<Location>();
        int checked = 0, marked = 0;
        for (var site : history) {
            // The server keeps the latest position plus up to twenty previous ones.
            if (++checked > 21) break;
            if (site.getWorld() != world || site.getY() < world.getMinHeight() || site.getY() + 1 >= world.getMaxHeight()) continue;
            var point = site.toBlockLocation().add(.5, 1.1, .5);
            double distance = eye.distance(point);
            if (!(distance > 0 && distance <= 12) || !seen.add(point)) continue;
            var direction = point.toVector().subtract(eye.toVector()).normalize();
            if (Sightline.loadedRange(eye, direction, distance, viewer) < distance) continue;
            if (world.rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true) != null) continue;
            BlockOutline.dot(viewer, point, MARKER);
            marked++;
        }
        return marked;
    }
}
